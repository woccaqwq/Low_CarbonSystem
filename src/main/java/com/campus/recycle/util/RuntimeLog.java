package com.campus.recycle.util;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** 运行故障与数据库审计分开处理。调用方只传固定事件名，不传异常消息或表单内容。 */
public final class RuntimeLog {
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "campus-log");
        thread.setDaemon(true);
        return thread;
    });
    private static volatile AppLogger logger;

    private RuntimeLog() {}

    /** 首次打开日志失败时仍可启动桌面程序。 */
    public static void start() {
        try {
            logger = new AppLogger();
            Runtime.getRuntime().addShutdownHook(new Thread(RuntimeLog::stop, "campus-log-close"));
            write(RuntimeLog.class, "startup", null);
        } catch (IOException | RuntimeException unavailable) {
            System.err.println("运行日志不可用，请检查 logs 目录。");
        }
    }

    /** 出错时由后台线程写安全堆栈，日志失败不影响业务结果。 */
    public static void failure(Class<?> source, String event, Throwable cause) {
        if (logger == null || WRITER.isShutdown()) return;
        try {
            WRITER.execute(() -> write(source, event, cause));
        } catch (java.util.concurrent.RejectedExecutionException closing) {
            System.err.println("正在退出，运行日志已停止。");
        }
    }

    /** 登录控件安装后，由下一次事件循环发出一次启动完成记录。 */
    public static void ready() {
        if (logger != null && !WRITER.isShutdown()) {
            WRITER.execute(() -> write(RuntimeLog.class, "login-ready", null));
        }
    }

    private static void write(Class<?> source, String event, Throwable cause) {
        try {
            logger.log(cause == null ? AppLogger.Level.INFO : AppLogger.Level.ERROR,
                    source, event, null, event, cause == null ? "完成" : "失败", cause);
        } catch (IOException | RuntimeException unavailable) {
            System.err.println("运行日志写入失败。");
        }
    }

    private static void stop() {
        WRITER.shutdown();
        try {
            if (!WRITER.awaitTermination(3, TimeUnit.SECONDS)) WRITER.shutdownNow();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        write(RuntimeLog.class, "shutdown", null);
        try { logger.close(); }
        catch (IOException | RuntimeException unavailable) { System.err.println("运行日志关闭失败。"); }
    }
}
