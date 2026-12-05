package com.sysinfo.toolbox;

/**
 * 目标应用过滤。
 *
 * 默认行为：只对 LSPosed 作用域里勾选的应用生效（LSPosed 本身只会把模块加载进作用域应用），
 * 因此你只需要在 LSPosed 管理器里勾选那一个游戏即可，不需要改代码。
 *
 * 如果你想把作用域勾成"系统框架"之类的大范围，也可以把 ONLY_PACKAGES 填成目标包名，
 * 这样即使被加载进其它进程也不会生效。
 */
public final class TargetFilter {

    /** 留空 = 使用 LSPosed 作用域；填写后只对列出的包（含其子进程）生效 */
    public static final String[] ONLY_PACKAGES = {
            // "com.tencent.tmgp.sgame",
    };

    /**
     * 永远不处理这些包，防止误勾选作用域把系统/桌面搞坏。
     * 以 "." 结尾的条目按前缀匹配。
     */
    private static final String[] NEVER_PACKAGES = {
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.phone",
            "com.android.bluetooth",
            "com.android.nfc",
            "com.android.vending",
            "com.android.permissioncontroller",
            "com.google.android.gms",
            "com.google.android.gsf",
            "org.lsposed.manager",
            "de.robv.android.xposed.installer",
            "com.oplus.",
            "com.coloros.",
            "com.heytap.",
    };

    private TargetFilter() {
    }

    public static boolean isTarget(String packageName) {
        if (packageName == null) {
            return false;
        }
        for (String never : NEVER_PACKAGES) {
            if (never.endsWith(".")) {
                if (packageName.startsWith(never)) {
                    return false;
                }
            } else if (packageName.equals(never)) {
                return false;
            }
        }
        if (ONLY_PACKAGES.length == 0) {
            return true;
        }
        for (String target : ONLY_PACKAGES) {
            if (packageName.equals(target) || packageName.startsWith(target + ":")) {
                return true;
            }
        }
        return false;
    }
}
