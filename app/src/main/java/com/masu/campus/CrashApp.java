package com.masu.campus;

import android.app.Application;
import android.content.Context;
import android.util.Log;

public class CrashApp extends Application {

    private static final String TAG = "CrashApp";

    // 运行批次号：IDE 编译时把当前 runId 烤进这一行
    private static String RUN_ID = "c12f9461b61dcf7eb94c2c24cfcf2ae7";

    static String runId() { return RUN_ID; }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        
        // 🛡️ 核心修复：外层加一层大的 try-catch，防止调试容器加载失败导致整个 App 直接闪退红屏
        try {
            // 调试容器代码槽：反射调用，正式包无 CodeSlotLoader 则忽略。
            try {
                Class<?> c = Class.forName(getClass().getPackage().getName() + ".CodeSlotLoader");
                c.getMethod("install", Context.class).invoke(null, this);
            } catch (Throwable ignored) {
                try {
                    Class<?> c = Class.forName(getClass().getPackage().getName() + ".HotSwapLoader");
                    c.getMethod("install", Context.class).invoke(null, this);
                } catch (Throwable ignored2) { }
            }
            try {
                Class<?> d = Class.forName(getClass().getPackage().getName() + ".DiagLogger");
                d.getMethod("init", Context.class).invoke(null, this);
            } catch (Throwable ignored) { }
            try {
                Class<?> s = Class.forName(getClass().getPackage().getName() + ".DebugHostSupport");
                s.getMethod("install", Context.class).invoke(null, this);
            } catch (Throwable ignored) { }
        } catch (Throwable e) {
            // 即使调试组件加载崩溃，也只打印日志，绝对不让 App 闪退！
            Log.e(TAG, "Debug host support initialization failed safely ignored: " + e.getMessage());
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            Class<?> d = Class.forName(getClass().getPackage().getName() + ".DiagLogger");
            d.getMethod("init", Context.class).invoke(null, this);
        } catch (Throwable ignored) { }
        try {
            Class<?> s = Class.forName(getClass().getPackage().getName() + ".DebugHostSupport");
            s.getMethod("install", Context.class).invoke(null, this);
        } catch (Throwable ignored) { }
    }
}
