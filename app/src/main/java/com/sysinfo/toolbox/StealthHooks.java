package com.sysinfo.toolbox;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 基础反检测：只做 Java 层能做到、且不容易把目标应用搞崩的几件事。
 *
 * 1. 包名过滤：从 PackageManager 列表里抹掉模块自身、LSPosed 管理器、Magisk/KernelSU 等包；
 * 2. 堆栈过滤：应用遍历堆栈时看不到 Xposed / 本模块的类；
 * 3. 类加载拦截：应用主动 Class.forName("de.robv.android.xposed.XposedBridge") 时抛 ClassNotFound；
 * 4. 文件隐藏：File.exists() 对 LSPosed/Magisk/KernelSU 相关路径返回 false。
 *
 * 这些都只能提高门槛，挡不住 native 层扫描（/proc/self/maps、ptrace、硬件信息比对），
 * 也挡不住 Play Integrity / KeyAttestation。
 */
public final class StealthHooks {

    private static final Set<String> HIDDEN_PACKAGES = new HashSet<>(Arrays.asList(
            "com.sysinfo.toolbox",
            "org.lsposed.manager",
            "de.robv.android.xposed.installer",
            "com.topjohnwu.magisk",
            "me.weishu.kernelsu",
            "com.rifsxd.ksunext",
            "io.github.vvb2060.magisk"
    ));

    private static final String[] XPOSED_PREFIXES = {
            "de.robv.android.xposed.",
            "org.lsposed.lspd.",
            "com.sysinfo.toolbox."
    };

    private static final String[] SUSPICIOUS_PATHS = {
            "lsposed", "LSPosed", "edxposed", "xposed", "Xposed",
            "magisk", "kernelsu", "KernelSU",
            "/data/adb/modules", "/data/adb/ksu", "/data/adb/magisk",
            "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su"
    };

    /** 为 true 时 Thread.getStackTrace() 不做过滤，供 calledFromFramework() 使用 */
    private static final ThreadLocal<Boolean> RAW_STACK = new ThreadLocal<>();

    private StealthHooks() {
    }

    public static void install(XC_LoadPackage.LoadPackageParam lpparam) {
        hidePackages();
        hideStackTraces();
        hideThreadStackTraces();
        hideXposedClasses();
        hideSuspiciousFiles();
    }

    // ---------------------------------------------------------------- packages

    private static void hidePackages() {
        try {
            Class<?> apm = Class.forName("android.app.ApplicationPackageManager");

            XC_MethodHook filterList = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object result = param.getResult();
                    if (!(result instanceof List)) {
                        return;
                    }
                    List<?> input = (List<?>) result;
                    ArrayList<Object> output = new ArrayList<>(input.size());
                    for (Object item : input) {
                        String pkg = packageNameOf(item);
                        if (pkg == null || !HIDDEN_PACKAGES.contains(pkg)) {
                            output.add(item);
                        }
                    }
                    param.setResult(output);
                }
            };
            XposedBridge.hookAllMethods(apm, "getInstalledPackages", filterList);
            XposedBridge.hookAllMethods(apm, "getInstalledApplications", filterList);

            XC_MethodHook denyLookup = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args == null || param.args.length == 0) {
                        return;
                    }
                    Object arg = param.args[0];
                    if (arg instanceof String && HIDDEN_PACKAGES.contains(arg)) {
                        param.setThrowable(new PackageManager.NameNotFoundException((String) arg));
                    }
                }
            };
            XposedBridge.hookAllMethods(apm, "getPackageInfo", denyLookup);
            XposedBridge.hookAllMethods(apm, "getApplicationInfo", denyLookup);
        } catch (Throwable t) {
            XposedBridge.log("[SysInfo] package hook failed: " + t);
        }
    }

    private static String packageNameOf(Object item) {
        if (item instanceof PackageInfo) {
            return ((PackageInfo) item).packageName;
        }
        if (item instanceof ApplicationInfo) {
            return ((ApplicationInfo) item).packageName;
        }
        return null;
    }

    // ------------------------------------------------------------ stack traces

    private static void hideStackTraces() {
        try {
            XposedBridge.hookAllMethods(Throwable.class, "getStackTrace", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    filterStackTrace(param);
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("[SysInfo] stack hook failed: " + t);
        }
    }

    /**
     * 有些反作弊用 Thread.currentThread().getStackTrace() 而不是 Throwable，
     * 这里一并处理。RAW_STACK 用于内部调用时跳过过滤。
     */
    private static void hideThreadStackTraces() {
        try {
            XposedBridge.hookAllMethods(Thread.class, "getStackTrace", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (Boolean.TRUE.equals(RAW_STACK.get())) {
                        return;
                    }
                    filterStackTrace(param);
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("[SysInfo] thread stack hook failed: " + t);
        }
    }

    private static void filterStackTrace(XC_MethodHook.MethodHookParam param) {
        Object result = param.getResult();
        if (!(result instanceof StackTraceElement[])) {
            return;
        }
        StackTraceElement[] input = (StackTraceElement[]) result;
        ArrayList<StackTraceElement> output = new ArrayList<>(input.length);
        for (StackTraceElement element : input) {
            if (!isXposedFrame(element)) {
                output.add(element);
            }
        }
        param.setResult(output.toArray(new StackTraceElement[0]));
    }

    private static boolean isXposedFrame(StackTraceElement element) {
        String className = element.getClassName();
        if (className == null) {
            return false;
        }
        for (String prefix : XPOSED_PREFIXES) {
            if (className.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    // -------------------------------------------------------------- class load

    private static void hideXposedClasses() {
        XC_MethodHook hook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args == null || param.args.length == 0) {
                    return;
                }
                Object arg = param.args[0];
                if (!(arg instanceof String)) {
                    return;
                }
                String className = (String) arg;
                if (!isXposedClassName(className)) {
                    return;
                }
                // 框架自己加载这些类时必须放行，否则 LSPosed 会崩
                if (calledFromFramework()) {
                    return;
                }
                param.setThrowable(new ClassNotFoundException(className));
            }
        };
        try {
            XposedBridge.hookAllMethods(ClassLoader.class, "loadClass", hook);
        } catch (Throwable t) {
            XposedBridge.log("[SysInfo] loadClass hook failed: " + t);
        }
        try {
            XposedBridge.hookAllMethods(Class.class, "forName", hook);
        } catch (Throwable t) {
            XposedBridge.log("[SysInfo] forName hook failed: " + t);
        }
    }

    private static boolean isXposedClassName(String name) {
        for (String prefix : XPOSED_PREFIXES) {
            if (name.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 注意这里用 Thread.getStackTrace() 而不是 new Throwable().getStackTrace()，
     * 因为后者会被上面的堆栈过滤钩子处理，导致看不到框架帧。
     */
    private static boolean calledFromFramework() {
        RAW_STACK.set(Boolean.TRUE);
        try {
            for (StackTraceElement element : Thread.currentThread().getStackTrace()) {
                String className = element.getClassName();
                if (className == null) {
                    continue;
                }
                if (className.startsWith("de.robv.android.xposed.")
                        || className.startsWith("org.lsposed.")) {
                    return true;
                }
            }
            return false;
        } finally {
            RAW_STACK.remove();
        }
    }

    // ------------------------------------------------------------------- files

    private static void hideSuspiciousFiles() {
        try {
            XposedBridge.hookAllMethods(File.class, "exists", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object result = param.getResult();
                    if (!Boolean.TRUE.equals(result)) {
                        return;
                    }
                    Object self = param.thisObject;
                    if (!(self instanceof File)) {
                        return;
                    }
                    String path = ((File) self).getAbsolutePath();
                    if (isSuspiciousPath(path)) {
                        param.setResult(false);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("[SysInfo] file hook failed: " + t);
        }
    }

    private static boolean isSuspiciousPath(String path) {
        for (String token : SUSPICIOUS_PATHS) {
            if (path.contains(token)) {
                return true;
            }
        }
        return false;
    }
}
