package com.sysinfo.toolbox;

import android.os.Build;

import java.lang.reflect.Field;

import de.robv.android.xposed.XposedBridge;

/**
 * 修改 android.os.Build 的静态字段。
 *
 * 说明：Build.MODEL 等字段不是编译期常量（初始化时调用 SystemProperties），
 * 所以其它代码读取 Build.* 时走的是 getstatic，反射改字段是有效的。
 */
public final class Spoofer {

    private Spoofer() {
    }

    /**
     * 应用伪装，返回推导出的指纹字符串（供 SystemProperties 钩子复用）。
     */
    public static String apply(DeviceProfile p) {
        String originalFingerprint = readString("FINGERPRINT");
        String fingerprint = deriveFingerprint(originalFingerprint, p);
        String flavor = p.product + "-user";

        set("BRAND", p.brand);
        set("MANUFACTURER", p.manufacturer);
        if (!set("MODEL", p.model)) {
            XposedBridge.log("[SysInfo] failed to set Build.MODEL");
        }
        set("DEVICE", p.device);
        set("PRODUCT", p.product);
        set("BOARD", p.board);
        set("HARDWARE", p.hardware);
        set("FLAVOR", flavor);
        set("DISPLAY", p.display);
        set("FINGERPRINT", fingerprint);
        set("TAGS", "release-keys");
        set("TYPE", "user");

        // SOC_* 是 Android 12（API 31）才有的字段
        if (Build.VERSION.SDK_INT >= 31) {
            set("SOC_MODEL", p.socModel);
            set("SOC_MANUFACTURER", p.socManufacturer);
        }
        return fingerprint;
    }

    /**
     * 把 brand/product/device 三段替换掉，保留原系统的 release、build id、incremental。
     * 这样指纹里的系统版本和本机真实系统一致，不会出现“Android 15 的机器带着 Android 14 指纹”这种破绽。
     */
    static String deriveFingerprint(String original, DeviceProfile p) {
        if (original != null) {
            int first = original.indexOf('/');
            int second = first < 0 ? -1 : original.indexOf('/', first + 1);
            if (second > 0) {
                int colon = original.indexOf(':', second);
                if (colon > second) {
                    return p.brand + "/" + p.product + "/" + p.device + original.substring(colon);
                }
            }
        }
        return p.brand + "/" + p.product + "/" + p.device
                + ":" + Build.VERSION.RELEASE
                + "/" + Build.ID
                + "/" + Build.VERSION.INCREMENTAL
                + ":user/release-keys";
    }

    private static String readString(String name) {
        try {
            Field field = Build.class.getDeclaredField(name);
            field.setAccessible(true);
            Object value = field.get(null);
            return value instanceof String ? (String) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean set(String name, String value) {
        try {
            Field field = Build.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(null, value);
            return true;
        } catch (Throwable ignored) {
            // 某些字段在特定 ROM 上不存在，忽略即可
            return false;
        }
    }
}
