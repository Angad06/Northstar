package com.eza.spicyex.xposed.platform;

import java.lang.reflect.Executable;
import java.lang.reflect.Method;

/**
 * Compatibility hook facade replacing LibXposed inside Northstar's Morphe extension.
 *
 * <p>Northstar drives Spicy EX through Morphe bytecode hooks, {@code PlayerBridge},
 * {@code Application.ActivityLifecycleCallbacks}, and {@code Window.Callback} rather than
 * runtime Xposed method interception. This shim preserves the source API cleanly without
 * pulling in {@code libxposed}.
 */
public final class XpHooks {
    public interface HookHandle {
        void unhook();
    }

    private static final HookHandle NO_OP = () -> {};

    public interface Before {
        void before(XpParam param) throws Throwable;
    }

    public interface After {
        void after(XpParam param) throws Throwable;
    }

    public static final class XpParam {
        public Object thisObject;
        public Object[] args;
        public final Executable executable;
        private Object result;
        private boolean hasResult;
        private Throwable throwable;

        public XpParam(Object thisObject, Object[] args, Executable executable) {
            this.thisObject = thisObject;
            this.args = args == null ? new Object[0] : args;
            this.executable = executable;
        }

        public void setResult(Object result) {
            this.result = result;
            this.hasResult = true;
            this.throwable = null;
        }

        public Object getResult() {
            return result;
        }

        public boolean hasResult() {
            return hasResult;
        }

        public Throwable getThrowable() {
            return throwable;
        }
    }

    public interface Installation {
        void run() throws Throwable;
    }

    private XpHooks() {
    }

    public static void attach(Object unused) {
    }

    public static void unhookAll() {
    }

    public static boolean deoptimize(Executable caller) {
        return false;
    }

    public static void installGroup(Installation installation) throws Throwable {
        if (installation != null) installation.run();
    }

    public static HookHandle hook(Executable executable, String id, Before before, After after) {
        return NO_OP;
    }

    public static HookHandle hookBefore(Executable executable, Before before) {
        return NO_OP;
    }

    public static HookHandle hookBefore(Executable executable, String id, Before before) {
        return NO_OP;
    }

    public static HookHandle hookAfter(Executable executable, After after) {
        return NO_OP;
    }

    public static HookHandle hookAfter(Executable executable, String id, After after) {
        return NO_OP;
    }

    public static HookHandle findBefore(Class<?> clazz, String methodName, Before before, Class<?>... paramTypes) {
        return NO_OP;
    }

    public static HookHandle findBefore(Class<?> clazz, String methodName, String id, Before before, Class<?>... paramTypes) {
        return NO_OP;
    }

    public static HookHandle findAfter(Class<?> clazz, String methodName, After after, Class<?>... paramTypes) {
        return NO_OP;
    }

    public static HookHandle findAfter(Class<?> clazz, String methodName, String id, After after, Class<?>... paramTypes) {
        return NO_OP;
    }

    public static HookHandle findBefore(String className, ClassLoader loader, String methodName, Before before, Class<?>... paramTypes) {
        return NO_OP;
    }

    public static HookHandle findBefore(String className, ClassLoader loader, String methodName, String id, Before before, Class<?>... paramTypes) {
        return NO_OP;
    }

    public static HookHandle findAfter(String className, ClassLoader loader, String methodName, After after, Class<?>... paramTypes) {
        return NO_OP;
    }

    public static HookHandle findAfter(String className, ClassLoader loader, String methodName, String id, After after, Class<?>... paramTypes) {
        return NO_OP;
    }

    public static HookHandle hookAllConstructors(Class<?> clazz, String id, Before before) {
        return NO_OP;
    }

    public static HookHandle hookAllConstructors(Class<?> clazz, String id, After after) {
        return NO_OP;
    }

    public static HookHandle hookAllConstructors(Class<?> clazz, Before before) {
        return NO_OP;
    }

    public static HookHandle hookAllConstructors(Class<?> clazz, After after) {
        return NO_OP;
    }

    public static HookHandle hookAllMethods(Class<?> clazz, String methodName, String id, Before before) {
        return NO_OP;
    }

    public static HookHandle hookAllMethods(Class<?> clazz, String methodName, String id, After after) {
        return NO_OP;
    }

    public static HookHandle hookAllMethods(Class<?> clazz, String methodName, Before before) {
        return NO_OP;
    }

    public static HookHandle hookAllMethods(Class<?> clazz, String methodName, After after) {
        return NO_OP;
    }

    public static String id(String prefix, Executable executable) {
        if (executable instanceof Method) {
            return prefix + ":" + executable.getDeclaringClass().getName() + "#" + executable.getName();
        }
        return prefix + ":" + executable.getName();
    }
}
