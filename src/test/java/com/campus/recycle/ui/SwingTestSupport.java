package com.campus.recycle.ui;

import javax.swing.*;
import java.awt.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 只供可见 Swing 窗口测试使用的组件查找、事件调度与截图工具。 */
final class SwingTestSupport {
    private SwingTestSupport() {}

    static <T extends Component> T find(Component root, Class<T> type, Predicate<T> filter) {
        return all(root, type).stream().filter(filter).findFirst().orElseThrow();
    }

    static <T extends Component> List<T> all(Component component, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (type.isInstance(component)) result.add(type.cast(component));
        if (component instanceof Container container)
            for (Component child : container.getComponents()) result.addAll(all(child, type));
        return result;
    }

    static void edt(Runnable task) { edt(() -> { task.run(); return null; }); }
    static <T> T edt(Callable<T> task) {
        FutureTask<T> future = new FutureTask<>(task);
        SwingUtilities.invokeLater(future);
        try { return future.get(10, TimeUnit.SECONDS); }
        catch (Exception e) { throw new AssertionError(e); }
    }

    static boolean screenshotsEnabled() { return System.getProperty("capture.dir") != null; }
    static Path output() { return Path.of(System.getProperty("capture.dir")); }

    /** 留存当前可见 Swing 内容，排除系统标题栏和桌面上其他应用的内容。 */
    static void snapshot(String name, JRootPane content) {
        assertTrue(content.isShowing());
        content.validate();
        var image = new java.awt.image.BufferedImage(content.getWidth(), content.getHeight(),
                java.awt.image.BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            content.printAll(graphics);
            Files.createDirectories(output());
            assertTrue(javax.imageio.ImageIO.write(image, "png", output().resolve(name + ".png").toFile()));
        } catch (java.io.IOException failure) {
            throw new AssertionError(failure);
        } finally { graphics.dispose(); }
    }
}
