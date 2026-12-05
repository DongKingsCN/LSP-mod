# SysInfoSpoof —— 单应用机型伪装 LSPosed 模块

面向 **一加 Ace Pro（ColorOS 15 / Android 15）+ KernelSU + LSPosed**，
把 **LSPosed 作用域内选中的那一个应用** 看到的机型改成 **真我 GT5 Pro（RMX3888）**。

- 不改系统全局属性，不影响其它应用、不影响 OTA；
- 只注入目标应用进程，无常驻服务、无后台线程、无定时器、无轮询，功耗可以认为为零；
- 同时覆盖 `android.os.Build.*` 和 `android.os.SystemProperties` 两条读取路径；
- 附带基础反检测（隐藏模块包名、Xposed 堆栈、Xposed 类、敏感路径）。

> 重要：这是 **Java 层** 伪装。强力反作弊（腾讯 ACE、网易易盾等）在 native 层
> 读 `/proc/cpuinfo`、GPU 字符串、屏幕分辨率、内核版本，或直接扫描
> `/proc/self/maps` 找 LSPosed，这些本模块做不到。详见文末「隐蔽性的边界」。

---

## 1. 目录结构

```
SysInfoSpoof/
├─ app/
│  ├─ build.gradle                     # 包名、签名、依赖
│  └─ src/main/
│     ├─ AndroidManifest.xml           # xposedmodule / xposedscope 声明
│     ├─ assets/xposed_init            # 模块入口类
│     ├─ res/values/arrays.xml         # 推荐作用域（可改）
│     ├─ res/values/strings.xml
│     └─ java/com/sysinfo/toolbox/
│        ├─ ModuleEntry.java           # 入口：判断目标包 → 依次安装钩子
│        ├─ TargetFilter.java          # 目标包过滤（默认用 LSPosed 作用域）
│        ├─ DeviceProfile.java         # GT5 Pro 机型参数
│        ├─ Spoofer.java               # 改 Build 静态字段 + 推导指纹
│        ├─ PropertyHooks.java         # 钩 SystemProperties.get
│        └─ StealthHooks.java          # 反检测钩子
├─ keystore/sysinfo.jks                # 固定签名（密码见 app/build.gradle）
├─ .github/workflows/build.yml         # 云端自动构建 APK
└─ build.sh                            # 有 SDK 的机器上手动构建
```

模块包名：`com.sysinfo.toolbox`，应用名「系统信息」。
**没有桌面图标是正常的**（模块不含 Activity），安装后在 LSPosed 管理器里能看到。

---

## 2. 编译（本机没有 Android SDK 也能出 APK）

> **v2 修复（2026-12-05）**：第一次 CI 在 14 秒失败，最可能是两个原因：
> ① 构建时要去 `api.xposed.info` 下载 Xposed API，该站点在境外且经常抽风；
> ② `setup-android` + `sdkmanager` 这条链路失败。
> v2 已把 Xposed API 编译桩内置到 `app/libs/xposed-api-82-stubs.jar`（只参与编译、不打进 APK），
> 并改成优先使用 GitHub runner 预装的 Android SDK，不再依赖外部 Xposed 仓库。
> **只需要替换 3 个文件即可**：`.github/workflows/build.yml`、`app/build.gradle`、新增 `app/libs/xposed-api-82-stubs.jar`。

这台电脑没有 Android SDK、C 盘空间也紧张，所以不要在本地装 Android Studio。
用 GitHub 的免费构建机，浏览器上传代码后自动产出 APK：

1. 登录 GitHub，新建一个空仓库（Private 也可以）。
2. 打开仓库页面 → **Add file → Upload files**，
   把本目录 `SysInfoSpoof` **里面的所有文件和文件夹**（不是外层文件夹本身）拖进去，
   包括隐藏目录 `.github`。Chrome 桌面版支持直接拖文件夹。
   如果 `.github` 没有上传成功，用网页的 **Add file → Create new file**，
   文件名填 `.github/workflows/build.yml`，把本仓库同名文件的内容粘贴进去即可。
3. 提交后进入 **Actions** 标签页，左侧选 **Build APK** →
   右侧 **Run workflow** → 绿色按钮运行。
4. 等 3～5 分钟，进入这次运行，页面底部 **Artifacts** 下载 `SysInfoSpoof-apk.zip`，
   解压得到 `app-release.apk`。

> 如果 `api.xposed.info` 拉取 Xposed API 失败，重跑一次即可；
> 仓库配置里已附带阿里云 Maven 镜像作为备用。

构建产物已用仓库内 `keystore/sysinfo.jks` 固定签名，以后改代码重新构建可以覆盖安装。
要换成自己的签名：

```bash
keytool -genkeypair -keystore keystore/sysinfo.jks -alias sysinfo \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass 你的密码 -keypass 你的密码 -dname "CN=YourName"
```

然后同步修改 `app/build.gradle` 里的 `storePassword / keyPassword`。

---

## 3. 安装与启用

```bash
# 电脑上（本机已有 D:\adb.exe）
adb install -r app-release.apk
```

手机上的操作：

1. 打开 **LSPosed 管理器** → 模块 → 找到「系统信息」→ 启用。
2. 点进「系统信息」的**作用域**，**只勾选你要伪装的那一个应用**（游戏）。
   不要勾系统框架、系统界面、设置，模块内部也会主动跳过这些包。
3. 回到 LSPosed 模块页，确认作用域已保存。
4. **强行停止目标应用**（设置 → 应用 → 目标应用 → 强行停止），再重新打开。
   只划掉后台不算，必须 force-stop，否则旧进程里的静态字段不会刷新。

> 想改推荐作用域里的默认包名，改 `app/src/main/res/values/arrays.xml`；
> 不想让 LSPosed 自动勾选任何应用，把 `<item>` 删掉即可。

### 验证是否生效

最简单：把 **Device Info HW** 也临时加进作用域，打开看 Model / Brand / Fingerprint
是否变成 `RMX3888` / `realme`。验证完记得把它从作用域移除。

也可以看 LSPosed 管理器 → 日志，搜索 `SysInfo`。

---

## 4. 它到底改了什么

`android.os.Build` 静态字段：

| 字段 | 伪装值 |
|---|---|
| `BRAND` / `MANUFACTURER` | `realme` |
| `MODEL` | `RMX3888` |
| `DEVICE` | `RE5C37` |
| `PRODUCT` | `RMX3888` |
| `BOARD` | `pineapple`（骁龙 8 Gen 3 平台代号） |
| `HARDWARE` | `qcom` |
| `FLAVOR` | `RMX3888-user` |
| `DISPLAY` | `RMX3888_15.0.0.1300(CN01)` |
| `SOC_MODEL` / `SOC_MANUFACTURER` | `SM8650` / `Qualcomm`（Android 12+） |
| `FINGERPRINT` | `realme/RMX3888/RE5C37:15/<本机 build id>/<本机 incremental>:user/release-keys` |
| `TAGS` / `TYPE` | `release-keys` / `user` |

指纹的做法是**保留本机真实的 Android 版本、build id、incremental**，只替换
`brand/product/device` 三段。这样不会出现「Android 15 的系统配 Android 14 指纹」
这种一眼假的情况。

`SystemProperties` 同步覆盖：`ro.product.model/brand/manufacturer/device/name`
（含 `.system.` `.vendor.` `.odm.` `.product.` `.bootimage.` 等分区变体）、
`ro.product.board`、`ro.board.platform`、`ro.hardware`、各分区
`*.build.fingerprint`、`ro.build.description/display.id/flavor/product/tags/type`、
`ro.soc.model`、`ro.soc.manufacturer`。

### 想改机型 / 版本号

编辑 `DeviceProfile.java` 里的 `GT5_PRO` 常量即可。
`board` 一定要和目标 SoC 对得上（GT5 Pro 是 `pineapple` / SM8650），
乱填反而更容易被识别。

---

## 5. 反检测部分做了什么

`StealthHooks.java` 里四件事，全部只在目标应用进程内生效：

1. **包名过滤**：`getInstalledPackages` / `getInstalledApplications` 结果里去掉
   本模块、LSPosed 管理器、Magisk、KernelSU（含 KernelSU Next）；
   查询这些包的 `getPackageInfo` / `getApplicationInfo` 抛 `NameNotFoundException`。
2. **堆栈过滤**：`Throwable.getStackTrace()` 去掉 `de.robv.android.xposed.*`、
   `org.lsposed.lspd.*`、本模块的栈帧。
3. **类加载拦截**：应用主动 `Class.forName("de.robv.android.xposed.XposedBridge")`
   时抛 `ClassNotFoundException`；框架自己加载时放行（否则 LSPosed 会崩）。
4. **文件隐藏**：`File.exists()` 对包含 `lsposed` / `xposed` / `magisk` /
   `kernelsu` / `/data/adb/modules` / `su` 等路径返回 `false`。

这些只能提高门槛，**不能**让模块在专业反作弊面前隐身。
如果你的游戏是强反作弊，重点应该放在 **Shamiko + ZygiskNext + 隐藏 LSPosed 管理器** 上，
本模块只负责机型数据。

---

## 6. 功耗

- LSPosed 只把模块注入到作用域内那一个应用，其它进程完全不加载；
- 模块没有 Service、BroadcastReceiver、ContentProvider、Activity，没有线程/定时器/轮询；
- 钩子只在目标进程启动时安装一次，之后每次读取只做一次 `HashMap.get()`；
- 不写文件、不联网、不做字符串拼接/正则。

所以额外功耗基本为 0，不会出现「挂后台掉电」的问题。

---

## 7. 隐蔽性的边界（务必看）

### 能骗过的

- 游戏/应用用 `Build.MODEL`、`Build.BRAND`、`Build.MANUFACTURER`、`Build.FINGERPRINT` 做的机型判断；
- 用 `SystemProperties.get("ro.product.model")` 等 Java 属性读取做的判断；
- 大部分「机型白名单 / 高帧率白名单 / 机型活动」类校验；
- Java 层枚举安装包、看堆栈、`Class.forName` 的初级 Xposed 检测。

### 骗不过的（Java 层无解）

- **native 直接读系统属性**：`__system_property_get()`、`Runtime.exec("getprop")` 子进程；
- **硬件信息对比**：`/proc/cpuinfo`、`/sys/devices/system/cpu`、GPU 渲染器字符串、
  Vulkan/OpenGL 信息、内核版本、`ro.boot.*`、bootloader 解锁状态；
  本机是骁龙 8+ Gen 1（SM8475 / cape），GT5 Pro 是骁龙 8 Gen 3（SM8650 / pineapple），
  只要反作弊把 `Build.SOC_MODEL` 和 `/proc/cpuinfo` 对一下就会穿帮；
- **屏幕/内存/存储/摄像头/传感器**：分辨率 2412×1080 vs 2780×1264、内存容量、相机 ID 列表等；
- **Play Integrity / SafetyNet / KeyAttestation**：机型伪装完全无效；
- **native 扫 `/proc/self/maps`**：能直接看到 LSPosed 注入的库；
- **检测 root / KernelSU**：本模块不负责隐藏 root，需要 Shamiko 等方案。

结论：**《王者荣耀》《和平精英》这类强反作弊游戏，不要指望 Java 层伪装能长期不被发现**，
轻则机型校验失效，重则封号。请只在自己能承担风险的账号上测试。

---

## 8. 常见问题

**Q：装完桌面没有图标？**
正常，模块没有 Activity。去 LSPosed 管理器看。

**Q：LSPosed 里启用了，但应用读到的还是原机型？**
1) 作用域没勾或没保存；2) 没有 force-stop 目标应用；3) 应用把机型写进了自己的缓存/配置文件，
清一下应用数据；4) 应用在 `:xxx` 子进程里读，作用域是按包生效的，正常也会覆盖；
5) 看 LSPosed 日志有没有 `[SysInfo]` 报错。

**Q：GitHub Actions 几十秒就失败了，怎么看原因？**
进入失败的运行 → 点左侧 **build** → 展开红色的那一步，把最后 20 行报错发出来。
常见原因：`api.xposed.info` 拉不到（v2 已修）、SDK 34 没装（v2 会自动装）、
仓库根目录缺少 `settings.gradle` / `app/`（确认上传时选的是文件夹里面的内容）。

**Q：改完游戏打不开 / 闪退？**
先把作用域取消勾选，force-stop 后再试。若恢复，说明是某个钩子和应用冲突，
可以在 `StealthHooks.install()` 里逐项注释排查（包名过滤 / 堆栈 / 类加载 / 文件隐藏）。

**Q：会影响系统更新或其他应用吗？**
不会。没有改 `resetprop`，没有动系统分区，只在该应用进程内改内存里的静态字段。

**Q：微信/支付宝/银行类应用能用吗？**
不建议。它们有更强的完整性校验，伪装机型没有意义，还可能触发风控。

**Q：能改 IMEI / 序列号 / Android ID 吗？**
本模块故意不做。这些属于设备唯一标识，改动会破坏 DRM、支付、账号风控，
而且 `Build.getSerial()` 需要权限，普通应用本来也读不到。

---

## 9. 免责声明

本项目仅供学习 Android 逆向、Xposed/LSPosed 原理与个人设备调试使用。
修改机型可能违反目标应用的用户协议，由此导致的封号、数据丢失、设备异常等后果由使用者自行承担。
请勿用于绕过付费、欺诈、攻击等用途。
