package com.sysinfo.toolbox;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 模块入口：每个进程加载时都会被调用一次。
 * 这里只做极轻量的判断，非目标包立即返回，避免任何额外开销。
 */
public final class ModuleEntry implements IXposedHookLoadPackage {

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || lpparam.packageName == null) {
            return;
        }
        if (!TargetFilter.isTarget(lpparam.packageName)) {
            return;
        }
        try {
            // 1. 覆盖 android.os.Build 的静态字段（Java 层读取 Build.* 的代码会拿到新值）
            String fingerprint = Spoofer.apply(DeviceProfile.GT5_PRO);
            // 2. 覆盖 SystemProperties（很多 SDK / 引擎直接读 ro.product.* 属性）
            PropertyHooks.install(DeviceProfile.GT5_PRO, fingerprint);
            // 3. 隐藏模块自身痕迹（可选，见 StealthHooks）
            StealthHooks.install(lpparam);
        } catch (Throwable t) {
            XposedBridge.log("[SysInfo] init failed: " + t);
        }
    }
}
