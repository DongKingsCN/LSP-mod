package com.sysinfo.toolbox;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

import java.util.HashMap;
import java.util.Map;

/**
 * 拦截 android.os.SystemProperties.get(...)。
 *
 * 很多游戏引擎、加固 SDK 不读 Build.*，而是直接读 ro.product.model 等属性；
 * 只改 Build 字段会被它们看到真实机型。这里把同一套值同步到属性读取上。
 *
 * 性能：每次 get() 只多一次 HashMap.get()，无字符串拼接、无正则、无锁，
 * 对目标应用来说开销可以忽略（毫秒级启动差异都很难测出来）。
 */
public final class PropertyHooks {

    private PropertyHooks() {
    }

    public static void install(DeviceProfile p, String fingerprint) {
        final Map<String, String> values = buildMap(p, fingerprint);
        try {
            Class<?> systemProperties = Class.forName("android.os.SystemProperties");
            XC_MethodHook hook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args == null || param.args.length == 0) {
                        return;
                    }
                    Object key = param.args[0];
                    if (!(key instanceof String)) {
                        return;
                    }
                    String override = values.get(key);
                    if (override != null) {
                        param.setResult(override);
                    }
                }
            };
            // 同时覆盖 get(String) 和 get(String, String)
            XposedBridge.hookAllMethods(systemProperties, "get", hook);
        } catch (Throwable t) {
            XposedBridge.log("[SysInfo] SystemProperties hook failed: " + t);
        }
    }

    private static Map<String, String> buildMap(DeviceProfile p, String fingerprint) {
        Map<String, String> map = new HashMap<>(96);

        putProductVariants(map, "model", p.model);
        putProductVariants(map, "brand", p.brand);
        putProductVariants(map, "manufacturer", p.manufacturer);
        putProductVariants(map, "device", p.device);
        putProductVariants(map, "name", p.product);

        map.put("ro.product.board", p.board);
        map.put("ro.board.platform", p.board);
        map.put("ro.hardware", p.hardware);

        map.put("ro.build.fingerprint", fingerprint);
        map.put("ro.bootimage.build.fingerprint", fingerprint);
        map.put("ro.vendor.build.fingerprint", fingerprint);
        map.put("ro.odm.build.fingerprint", fingerprint);
        map.put("ro.product.build.fingerprint", fingerprint);
        map.put("ro.system.build.fingerprint", fingerprint);
        map.put("ro.system_ext.build.fingerprint", fingerprint);
        map.put("ro.build.description", fingerprint);

        map.put("ro.build.display.id", p.display);
        map.put("ro.build.flavor", p.product + "-user");
        map.put("ro.build.product", p.device);
        map.put("ro.build.tags", "release-keys");
        map.put("ro.build.type", "user");

        map.put("ro.soc.model", p.socModel);
        map.put("ro.soc.manufacturer", p.socManufacturer);
        return map;
    }

    private static void putProductVariants(Map<String, String> map, String suffix, String value) {
        map.put("ro.product." + suffix, value);
        map.put("ro.product.system." + suffix, value);
        map.put("ro.product.vendor." + suffix, value);
        map.put("ro.product.odm." + suffix, value);
        map.put("ro.product.product." + suffix, value);
        map.put("ro.product.bootimage." + suffix, value);
        map.put("ro.product.system_ext." + suffix, value);
    }
}
