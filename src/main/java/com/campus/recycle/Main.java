package com.campus.recycle;

import com.campus.recycle.ui.Desktop;
import com.campus.recycle.util.DBUtil;
import javax.swing.*;
import java.awt.*;

public final class Main {
    private Main() {}

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (ReflectiveOperationException | UnsupportedLookAndFeelException ignored) {
                // Use Swing's installed default if the native theme is unavailable.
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
