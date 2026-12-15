package com.campus.recycle.system;

import java.awt.GraphicsEnvironment;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/** 先执行 package，再在桌面会话中单独运行。每次使用新目录和新 JVM。 */
@Tag("performance")
class ColdStartTest {
    @Test
    void executableReachesInteractiveLoginWithinFiveSeconds(@TempDir Path dir) throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "冷启动需要可显示 Swing 的桌面");
        Path jar = Path.of("target", "low-carbon-system.jar").toAbsolutePath();
        assertTrue(Files.isRegularFile(jar), "请先执行 mvn package");
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        ProcessBuilder builder = new ProcessBuilder(java.toString(), "-jar", jar.toString())
                .directory(dir.toFile()).redirectErrorStream(true).redirectOutput(dir.resolve("console.txt").toFile());
        long start = System.nanoTime();
        Process child = builder.start();
        try {
            boolean ready = false;
            while (child.isAlive() && System.nanoTime() - start < TimeUnit.SECONDS.toNanos(12)) {
                Path logs = dir.resolve("logs");
                if (Files.isDirectory(logs)) {
                    try (var files = Files.newDirectoryStream(logs, "app-*.log")) {
                        for (var file : files) {
                            if (Files.readString(file).contains("action=\"login-ready\"")) ready = true;
                        }
                    }
                }
                if (ready) break;
                Thread.sleep(10);
            }
            long elapsed = System.nanoTime() - start;
            assertTrue(ready, "未检测到可交互登录窗口");
            assertTrue(Files.size(dir.resolve("data/campus.db")) > 0);
            Files.writeString(Path.of("target/performance-baseline.txt"),
                    "新 JVM 启动至登录页面就绪 " + elapsed / 1e6 + " ms\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            assertTrue(elapsed <= TimeUnit.SECONDS.toNanos(5), "冷启动超过 5 秒");
        } finally {
            child.destroy();
            if (!child.waitFor(5, TimeUnit.SECONDS)) child.destroyForcibly().waitFor();
        }
    }
}
