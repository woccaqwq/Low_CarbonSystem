package com.campus.recycle;

import com.campus.recycle.ui.Desktop;
import com.campus.recycle.util.DBUtil;
import com.campus.recycle.util.RuntimeLog;
import javax.swing.*;

public final class Main {
    private Main() {}

    public static void main(String[] args) {
        RuntimeLog.start();
        Thread.setDefaultUncaughtExceptionHandler((thread, failure) ->
                RuntimeLog.failure(Main.class, "uncaught", failure));
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (ReflectiveOperationException | UnsupportedLookAndFeelException failure) {
                RuntimeLog.failure(Main.class, "lookAndFeel", failure);
            }
            Desktop desktop = new Desktop();
            desktop.open(() -> {
                try (var connection = DBUtil.getInstance().getConnection()) {
                    return com.campus.recycle.application.ApplicationFacade.createDefault();
                }
            });
        });
    }
}
