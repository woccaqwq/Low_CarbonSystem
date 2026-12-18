package com.campus.recycle.ui;

import com.formdev.flatlaf.FlatLightLaf;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.FontUIResource;

/** 仅负责桌面外观。尺寸为 Swing 逻辑像素，图片由 JAR 内载入。 */
public final class Theme {
    static final Color BG = new Color(0xf8f7f4), INK = new Color(0x263044), MUTED = new Color(0x697389),
            BLUE = new Color(0x5062c9), LAVENDER = new Color(0xedeafb), LINE = new Color(0xe7e7eb),
            GREEN = new Color(0x739b83), ORANGE = new Color(0xea9154), RED = new Color(0xb84046);
    private static final int[] PAPER = {0xf9e8cc, 0xe4e4fa, 0xfbe3d5, 0xdceee4, 0xdfeafa, 0xf5e4e9, 0xeae4f8, 0xf9ebcf, 0xe4e4fa};
    private static final Map<String, BufferedImage> IMAGES = new HashMap<>();

    private Theme() {}

    public static void install() {
        FlatLightLaf.setup();
        String family = java.util.Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getAvailableFontFamilyNames(Locale.ENGLISH)).contains("Microsoft YaHei UI")
                ? "Microsoft YaHei UI" : Font.DIALOG;
        UIManager.put("defaultFont", new FontUIResource(family, Font.PLAIN, 14));
        UIManager.put("Panel.background", BG);
        UIManager.put("Label.foreground", INK);
        UIManager.put("Button.foreground", INK);
        UIManager.put("Button.background", Color.WHITE);
        UIManager.put("Button.arc", 18);
        UIManager.put("Button.minimumWidth", 0);
        UIManager.put("Button.margin", new Insets(7, 13, 7, 13));
        UIManager.put("Button.default.background", BLUE);
        UIManager.put("Component.arc", 16);
        UIManager.put("Component.focusColor", BLUE);
        UIManager.put("Component.borderColor", new Color(0xdedfe6));
        UIManager.put("Component.minimumHeight", 36);
        UIManager.put("TextComponent.arc", 16);
        UIManager.put("TextField.margin", new Insets(6, 10, 6, 10));
        UIManager.put("PasswordField.showRevealButton", true);
        UIManager.put("PasswordField.margin", new Insets(6, 10, 6, 10));
        UIManager.put("ComboBox.padding", new Insets(6, 9, 6, 7));
        UIManager.put("TabbedPane.background", BG);
        UIManager.put("TabbedPane.contentAreaColor", LINE);
        UIManager.put("TabbedPane.selectedBackground", BG);
        UIManager.put("TabbedPane.focusColor", LAVENDER);
        UIManager.put("TableHeader.separatorColor", new Color(0xfafafc));
        UIManager.put("Button.default.foreground", Color.WHITE);
        UIManager.put("Button.default.hoverBackground", new Color(0x4354b7));
        UIManager.put("Button.default.focusedBackground", BLUE);
        UIManager.put("Button.default.pressedBackground", new Color(0x384799));
        UIManager.put("TableHeader.background", new Color(0xfafafc));
        UIManager.put("TableHeader.foreground", MUTED);
        UIManager.put("TableHeader.height", 42);
        UIManager.put("Table.selectionBackground", new Color(0xe8ebfc));
        UIManager.put("Table.selectionInactiveBackground", new Color(0xeff1fc));
        UIManager.put("Table.selectionForeground", INK);
        UIManager.put("Table.foreground", INK);
        UIManager.put("Table.gridColor", LINE);
        UIManager.put("TabbedPane.underlineColor", BLUE);
        UIManager.put("TabbedPane.selectedForeground", BLUE);
        UIManager.put("TabbedPane.tabHeight", 42);
        UIManager.put("ScrollBar.width", 10);
        UIManager.put("ScrollBar.thumbArc", 10);
        UIManager.put("OptionPane.background", Color.WHITE);
        UIManager.put("OptionPane.messageForeground", INK);
        UIManager.put("OptionPane.okButtonText", "确定");
        UIManager.put("OptionPane.cancelButtonText", "取消");
        UIManager.put("OptionPane.yesButtonText", "确认");
        UIManager.put("OptionPane.noButtonText", "取消");
    }

    static EmptyBorder pad(int top, int left, int bottom, int right) {
        return new EmptyBorder(top, left, bottom, right);
    }

    static JPanel clear(LayoutManager layout) {
        JPanel p = new JPanel(layout);
        p.setOpaque(false);
        return p;
    }

    static JPanel surface(LayoutManager layout) {
        JPanel p = new JPanel(layout) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D brush = (Graphics2D)g.create();
                brush.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                brush.setColor(Color.WHITE);
                brush.fillRoundRect(0, 0, getWidth()-1, getHeight()-1, 28, 28);
                brush.setColor(LINE);
                brush.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 28, 28);
                brush.dispose();
            }
        };
        p.setOpaque(false);
        p.setBorder(pad(1, 1, 1, 1));
        return p;
    }

    static JLabel label(String text, int size, Color color, boolean bold) {
        JLabel l = new JLabel();
        l.putClientProperty("html.disable", true);
        l.setText(text);
        l.setForeground(color);
        l.setFont(l.getFont().deriveFont(bold ? Font.BOLD : Font.PLAIN, (float)size));
        return l;
    }

    static JLabel brand() {
        JLabel l = label("低碳校园", 21, INK, true);
        l.setIcon(icon("logo", 39));
        l.setIconTextGap(10);
        return l;
    }

    static JButton primary(JButton b) {
        b.setBackground(BLUE);
        b.setForeground(Color.WHITE);
        b.putClientProperty("FlatLaf.style", "hoverBackground: #4354b7; pressedBackground: #384799; borderWidth: 0");
        return b;
    }

    static JButton link(JButton b, Color color) {
        b.setForeground(color);
        b.putClientProperty("JButton.buttonType", "toolBarButton");
        b.setMargin(new Insets(4, 7, 4, 7));
        return b;
    }

    static void symbol(AbstractButton b, String key) {
        b.setIcon(icon(key, 18));
        b.setIconTextGap(7);
    }

    static BufferedImage image(String name) {
        return IMAGES.computeIfAbsent(name, k -> {
            try (var stream = Theme.class.getResourceAsStream("/ui/" + k + ".png")) {
                if (stream != null) return ImageIO.read(stream);
            } catch (IOException ignored) { /* 资源损坏时保留文字和操作。 */ }
            return new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        });
    }

    static Icon icon(String key, int size) {
        return new Icon() {
            private Color previous;
            private BufferedImage tinted;
            public int getIconWidth() { return size; }
            public int getIconHeight() { return size; }
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Color ink = c.getForeground();
                BufferedImage source = image(key);
                if (!key.equals("logo")) {
                    if (!ink.equals(previous)) {
                        previous = ink;
                        tinted = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
                        Graphics2D brush = tinted.createGraphics();
                        brush.drawImage(source, 0, 0, null);
                        brush.setComposite(AlphaComposite.SrcIn);
                        brush.setColor(ink);
                        brush.fillRect(0, 0, source.getWidth(), source.getHeight());
                        brush.dispose();
                    }
                    source = tinted;
                }
                draw(g, source, x, y, size, size);
            }
        };
    }

    static void draw(Graphics g, BufferedImage image, int x, int y, int width, int height) {
        Graphics2D copy = (Graphics2D) g.create();
        copy.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        copy.drawImage(image, x, y, width, height, null);
        copy.dispose();
    }

    static int artIndex(String value) {
        if (value.matches(".*(考研|笔记|资料).*")) return 6;
        if (value.matches(".*(键盘|鼠标).*")) return 7;
        if (value.matches(".*(相机|摄影|拍立得).*")) return 4;
        if (value.matches(".*(书|教材|课程|图册|专业课).*")) return 0;
        if (value.matches(".*(球|运动|文体|健身).*")) return 2;
        if (value.matches(".*(充电|数据线|电源).*")) return 8;
        if (value.matches(".*(耳机|数码|音响|电脑|手机).*")) return 1;
        if (value.matches(".*(灯|电器|家电).*")) return 3;
        return 5;
    }

    static JLabel avatar(String nickname) {
        String first = nickname == null || nickname.isBlank() ? "?" :
                nickname.substring(0, nickname.offsetByCodePoints(0, 1));
        JLabel avatar = label(first, 12, BLUE, true);
        avatar.setOpaque(true);
        avatar.setHorizontalAlignment(SwingConstants.CENTER);
        avatar.setPreferredSize(new Dimension(24, 24));
        avatar.setBackground(LAVENDER);
        return avatar;
    }

    static JPanel art(String title, int height) {
        int index = artIndex(title);
        JPanel picture = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D brush = (Graphics2D)g.create();
                brush.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth(), h = getHeight();
                brush.setColor(new Color(PAPER[index]));
                brush.fillRoundRect(0, 0, w, h, 24, 24);
                int dim = Math.min(w, h * 8 / 5);
                draw(brush, image("art" + index), (w-dim)/2, (h-dim*5/8)/2, dim, dim*5/8);
                brush.dispose();
            }
        };
        picture.setOpaque(false);
        picture.setPreferredSize(new Dimension(height * 8 / 5, height));
        return picture;
    }
}
