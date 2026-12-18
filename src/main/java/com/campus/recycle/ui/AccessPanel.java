package com.campus.recycle.ui;

import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import javax.swing.*;

/** 登录和注册共用的双栏版面。窄屏优先保留表单。 */
final class AccessPanel extends JPanel {
    private final JPanel paper = new JPanel(null) {
        @Override protected void paintComponent(Graphics g) {
            Graphics2D brush = (Graphics2D)g.create();
            brush.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            brush.setColor(Color.WHITE);
            brush.fillRoundRect(0, 0, getWidth(), getHeight(), 44, 44);
            brush.dispose();
        }
    };
    private final JPanel scene = new JPanel() {
        @Override protected void paintComponent(Graphics g) {
            Graphics2D brush = (Graphics2D)g.create();
            int w = getWidth(), h = getHeight(), d = Math.max(w, h);
            brush.clip(new RoundRectangle2D.Double(0, 0, w + 44, h, 44, 44));
            Theme.draw(brush, Theme.image("campus"), (w - d)/2, (h - d)/2, d, d);
            brush.dispose();
        }
    };
    private final JPanel content = Theme.clear(new GridBagLayout());

    AccessPanel(String title, JPanel form, JButton submit, Component secondary) {
        super(null);
        paper.setOpaque(false);
        add(paper);
        paper.add(scene);
        paper.add(content);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(0, 0, 22, 0);
        content.add(Theme.brand(), c);
        c.insets = new Insets(0, 0, 10, 0);
        content.add(Ui.heading(title), c);
        form.setBorder(null);
        content.add(form, c);
        if (submit != null) {
            submit.setPreferredSize(new Dimension(200, 44));
            content.add(Theme.primary(submit), c);
            c.fill = GridBagConstraints.NONE;
            c.anchor = GridBagConstraints.CENTER;
            c.insets = new Insets(0, 0, 0, 0);
            content.add(secondary, c);
        }
    }

    @Override public void doLayout() {
        int w = Math.min(1150, getWidth() - 50), h = Math.min(555, getHeight() - 40);
        paper.setBounds((getWidth()-w)/2, (getHeight()-h)/2, w, h);
        int col = Math.min(w, Math.max(390, w * 46 / 100));
        if (w < 735) col = w;
        scene.setBounds(0, 0, w-col, h);
        int width = Math.min(col-44, 390);
        content.setBounds(w-col+(col-width)/2, 0, width, h);
    }
}
