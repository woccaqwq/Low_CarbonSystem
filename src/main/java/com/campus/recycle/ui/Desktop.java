package com.campus.recycle.ui;

import com.campus.recycle.application.ApplicationFacade;
import com.campus.recycle.entity.SessionUser;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.DataAccessException;
import com.campus.recycle.exception.ErrorCode;
import com.campus.recycle.util.RuntimeLog;
import java.awt.*;
import java.awt.event.*;
import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.*;

public final class Desktop extends JFrame {
    private SessionUser displayed;
    private final JPanel screen = new JPanel(new BorderLayout());
    private final JLabel status = new JLabel(" ");
    private final JLabel identity = Theme.label("", 14, Theme.INK, true);
    private final JLabel score = Theme.label("", 12, Theme.MUTED, false);
    private final JLabel avatar = Theme.label("", 16, Theme.BLUE, true);
    private final javax.swing.Timer clearNotice = new javax.swing.Timer(4500, e -> status.setText(" "));
    private final JPanel blocker = new JPanel();
    private ApplicationFacade facade;
    private boolean busy;
    private boolean firstLogin = true;
    private Runnable reload = () -> {};
    private Runnable search = () -> {};

    public Desktop() {
        super("低碳校园 · 资源循环流转");
        JPanel content = new JPanel(new BorderLayout());
        clearNotice.setRepeats(false);
        setIconImage(Theme.image("logo"));
        status.setForeground(Theme.BLUE);
        status.setHorizontalAlignment(SwingConstants.CENTER);
        status.setBorder(Theme.pad(1, 14, 5, 14));
        content.add(screen, BorderLayout.CENTER);
        content.add(status, BorderLayout.SOUTH);
        setContentPane(content);
        blocker.setOpaque(false);
        blocker.addMouseListener(new MouseAdapter() {});
        blocker.addMouseWheelListener(MouseWheelEvent::consume);
        blocker.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        setGlassPane(blocker);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(860, 570));
        Rectangle area = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(area.width, 1366), Math.min(area.height, 810));
        setLocationRelativeTo(null);
        shortcut("F5", "reload", () -> reload.run());
        shortcut("control F", "search", () -> search.run());
    }

    public void open(Callable<ApplicationFacade> start) {
        screen.removeAll();
        JPanel startPage = new JPanel(new GridBagLayout());
        JPanel message = new JPanel(new GridLayout(0, 1, 0, 12));
        message.add(Theme.brand());
        message.add(Theme.label("正在准备校园循环系统…", 15, Theme.MUTED, false));
        startPage.add(message);
        screen.add(startPage);
        setVisible(true);
        run(start, result -> {
            facade = result;
            loginScreen();
        }, error -> {
            error("无法打开数据库。请检查路径和写入权限后重试。", error);
            message.removeAll();
            message.add(Theme.brand());
            message.add(Ui.heading("无法打开数据库"));
            message.add(Theme.primary(button("重试", () -> open(start))));
            refreshScreen();
        });
    }

    ApplicationFacade app() { return facade; }

    JButton button(String text, Runnable action) {
        JButton button = new JButton(text);
        switch (text) {
            case "查询", "确认成交", "发布物品", "新增", "发起意向", "生成报表", "导出 CSV" -> Theme.primary(button);
            case "删除", "下架", "违规下架" -> button.setForeground(Theme.RED);
        }
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addActionListener(event -> invoke(action));
        return button;
    }

    void invoke(Runnable action) {
        if (busy) return;
        try { action.run(); }
        catch (IllegalArgumentException error) { error(error.getMessage(), null); }
    }

    private void shortcut(String key, String name, Runnable action) {
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key), name);
        getRootPane().getActionMap().put(name, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) { invoke(action); }
        });
    }

    <T> void run(Callable<T> work, Consumer<T> completed) {
        run(work, completed, this::showFailure);
    }

    <T> void run(Callable<T> work, Consumer<T> completed, Consumer<Throwable> failed) {
        if (busy) return;
        busy = true;
        blocker.setVisible(true);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        clearNotice.stop();
        status.setText("处理中…");
        new SwingWorker<T, Void>() {
            private final SessionUser expected = displayed;

            @Override protected T doInBackground() throws Exception {
                if (expected != null) {
                    var current = app().refreshCurrentUser();
                    if (current.isEmpty() || !sameAccount(expected, current.get())) {
                        app().logout();
                        throw new BusinessException(ErrorCode.PERMISSION_DENIED);
                    }
                }
                return work.call();
            }
            @Override protected void done() {
                busy = false;
                blocker.setVisible(false);
                setDefaultCloseOperation(EXIT_ON_CLOSE);
                status.setText(" ");
                try {
                    T result = get();
                    if (expected != null) {
                        var current = app().currentUser();
                        if (current.isEmpty() || !sameAccount(expected, current.get())) {
                            app().logout();
                            loginScreen();
                            notice("账号状态已变更，请重新登录。");
                            return;
                        }
                        setIdentity(current.get());
                    }
                    completed.accept(result);
                }
                catch (ExecutionException error) { failed.accept(error.getCause()); }
                catch (InterruptedException error) { Thread.currentThread().interrupt(); }
                catch (RuntimeException error) { failed.accept(error); }
            }
        }.execute();
    }

    private static boolean sameAccount(SessionUser a, SessionUser b) {
        return a.getUserId() == b.getUserId() && a.getRole() == b.getRole();
    }

    void write(Runnable work, Runnable completed) {
        run(() -> { work.run(); return null; }, ignored -> completed.run());
    }

    void notice(String message) { status.setText(message); clearNotice.restart(); }

    void showFailure(Throwable cause) {
        if (cause instanceof BusinessException || cause instanceof IllegalArgumentException) {
            if (signOutVisible() && (app().currentUser().isEmpty()
                    || !sameAccount(displayed, app().currentUser().orElseThrow()))) {
                app().logout();
                loginScreen();
                error("账号状态已变更，请重新登录。", null);
                return;
            }
            error(cause.getMessage(), cause.getCause());
        } else {
            error(cause instanceof DataAccessException ? "数据库操作失败，请检查数据文件是否可访问。"
                    : "操作失败，请稍后重试。", cause);
        }
    }

    private boolean signOutVisible() { return displayed != null; }

    private void error(String message, Throwable cause) {
        if (cause != null) RuntimeLog.failure(Desktop.class, "operation", cause);
        JOptionPane.showMessageDialog(this, message, "未能完成", JOptionPane.ERROR_MESSAGE);
    }

    boolean confirm(String text) {
        return JOptionPane.showConfirmDialog(this, text, "确认操作",
                JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    }

    boolean dialog(String title, Component form) {
        return JOptionPane.showConfirmDialog(this, form, title, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION;
    }

    String prompt(String title, String label, boolean required, int limit) {
        JTextArea input = Ui.area("", 3);
        return validatedDialog(title, Ui.form(label, new JScrollPane(input)),
                () -> checkedText(input.getText(), required, limit, label));
    }

    /** 重用原表单，提示后仍保留用户输入。 */
    <T> T validatedDialog(String title, Component form, Supplier<T> read) {
        JPanel body = Theme.clear(new BorderLayout(0, 4));
        JLabel hint = Theme.label("", 13, Theme.RED, false);
        hint.setVisible(false);
        body.add(form);
        body.add(hint, BorderLayout.SOUTH);
        while (dialog(title, body)) {
            try { return read.get(); }
            catch (IllegalArgumentException invalid) {
                hint.setText(invalid.getMessage());
                hint.setVisible(true);
            }
        }
        return null;
    }

    static String checkedText(String value, boolean required, int limit, String label) {
        value = value.strip();
        if ((required && value.isEmpty()) || value.codePointCount(0, value.length()) > limit)
            throw new IllegalArgumentException(label + "须" + (required ? "填写且" : "") + "不超过 " + limit + " 字。");
        return value;
    }

    private void loginScreen() {
        displayed = null;
        identity.setText("");
        status.setText(" ");
        screen.removeAll();
        reload = () -> {};
        search = () -> {};
        JTextField account = new JTextField(19);
        JPasswordField password = new JPasswordField(19);
        JButton login = button("登录", () -> {
            String username = account.getText().strip();
            String secret = password(password);
            if (username.isEmpty() || secret.isBlank()) throw new IllegalArgumentException("请输入用户名和密码。");
            run(() -> app().login(username, secret), this::home);
        });
        JButton register = button("注册学生账号", () -> register(account));
        account.putClientProperty("JTextField.placeholderText", "请输入用户名");
        password.putClientProperty("JTextField.placeholderText", "请输入密码");
        screen.add(new AccessPanel("欢迎回来", Ui.form("用户名", account, "密码", password), login,
                Ui.row(Theme.label("还没有账号？", 14, Theme.MUTED, false), Theme.link(register, Theme.BLUE))));
        getRootPane().setDefaultButton(login);
        refreshScreen();
        account.requestFocusInWindow();
        if (firstLogin) {
            firstLogin = false;
            SwingUtilities.invokeLater(RuntimeLog::ready);
        }
    }

    private void register(JTextField account) {
        JTextField user = new JTextField(account.getText(), 19);
        JTextField nick = new JTextField(19);
        JPasswordField pwd = new JPasswordField(19);
        JPanel registration = new AccessPanel("注册学生账号",
                Ui.form("用户名（3–20 位字母、数字或下划线）", user, "昵称", nick,
                        "密码（6–20 位，含字母与数字）", pwd), null, null);
        registration.setPreferredSize(new Dimension(Math.min(890, getWidth()-70), Math.min(490, getHeight()-140)));
        if (!dialog("注册学生账号", registration)) return;
        String name = user.getText().strip();
        if (!name.matches("[A-Za-z0-9_]{3,20}")) throw new IllegalArgumentException("用户名须为 3–20 位字母、数字或下划线。");
        String nameShown = checkedText(nick.getText(), true, 30, "昵称");
        String secret = newPassword(pwd);
        write(() -> app().register(name, secret, nameShown), () -> {
            account.setText(name);
            notice("注册成功，请登录。");
        });
    }

    private void changePassword() {
        JPasswordField old = new JPasswordField(18);
        JPasswordField revised = new JPasswordField(18);
        if (!dialog("修改密码", Ui.form("旧密码", old, "新密码（6–20 位，含字母与数字）", revised))) return;
        String oldValue = password(old);
        String newValue = newPassword(revised);
        if (oldValue.isEmpty()) throw new IllegalArgumentException("请输入旧密码。");
        write(() -> app().changePassword(oldValue, newValue), () -> notice("密码已修改。"));
    }

    private static String newPassword(JPasswordField field) {
        String value = password(field);
        if (value.length() < 6 || value.length() > 20 || value.chars().noneMatch(Character::isLetter)
                || value.chars().noneMatch(Character::isDigit)) throw new IllegalArgumentException("密码须为 6–20 位且包含字母和数字。");
        return value;
    }

    private static String password(JPasswordField field) {
        char[] chars = field.getPassword();
        String value = new String(chars);
        Arrays.fill(chars, '\0');
        field.setText("");
        return value;
    }

    private void home(SessionUser user) {
        screen.removeAll();
        getRootPane().setDefaultButton(null);
        setIdentity(user);
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setBackground(Color.WHITE);
        sidebar.setPreferredSize(new Dimension(208, 0));
        sidebar.setBorder(Theme.pad(22, 14, 14, 14));
        JLabel brand = Theme.brand();
        brand.setBorder(Theme.pad(0, 8, 22, 0));
        sidebar.add(brand, BorderLayout.NORTH);

        JPanel nav = Theme.clear(new GridLayout(0, 1, 0, 5));
        JPanel menus = Theme.clear(new BorderLayout());
        menus.add(nav, BorderLayout.NORTH);
        sidebar.add(menus);
        sidebar.add(profile(), BorderLayout.SOUTH);
        screen.add(sidebar, BorderLayout.WEST);
        JPanel panel = new JPanel(new BorderLayout());
        screen.add(panel, BorderLayout.CENTER);

        ItemsPage market = new ItemsPage(this, ItemsPage.Mode.MARKET);
        addPage(nav, panel, "物品大厅", market.component(), market::open, market::focusSearch);
        ItemsPage owned = new ItemsPage(this, ItemsPage.Mode.OWN);
        addPage(nav, panel, "我的物品", owned.component(), owned::open, () -> {});
        ItemsPage favorites = new ItemsPage(this, ItemsPage.Mode.FAVORITES);
        addPage(nav, panel, "我的收藏", favorites.component(), favorites::open, () -> {});
        FlowPage flows = new FlowPage(this, user.getUserId());
        addPage(nav, panel, "流转与评价", flows, flows::refresh, () -> {});
        ReportPage personal = new ReportPage(this, false);
        addPage(nav, panel, "个人统计", personal, personal::refresh, () -> {});
        if (user.isAdmin()) {
            JPanel tools = Theme.clear(new GridLayout(0, 1, 0, 5));
            AdminPage admin = new AdminPage(this);
            admin.populate((name, page, refresh) -> addPage(tools, panel, name, page, refresh, () -> {}));
            nav.add(navButton("后台管理", "ShieldAlert", () -> switchMenu(menus, tools)));
            tools.add(navButton("返回集市", "ArrowLeft", () -> switchMenu(menus, nav)));
        }
        ((JButton) nav.getComponent(0)).doClick(0);
    }

    private void addPage(JPanel nav, JPanel panel, String name, JComponent content, Runnable refresh, Runnable focus) {
        String key = switch (name) {
            case "物品大厅" -> "Store";
            case "我的物品" -> "Package";
            case "我的收藏" -> "Heart";
            case "流转与评价" -> "ArrowLeftRight";
            case "个人统计" -> "ChartPie";
            case "用户管理" -> "Users";
            case "违规物品处理" -> "ShieldAlert";
            case "分类维护" -> "Layers";
            case "平台统计" -> "ChartColumn";
            default -> "ScrollText";
        };
        JButton entry = navButton(name, key, () -> {
            for (Component node : nav.getComponents()) {
                JButton item = (JButton) node;
                boolean active = name.equals(item.getText());
                item.setBackground(active ? new Color(0xeeeffd) : Color.WHITE);
                item.setForeground(active ? Theme.BLUE : Theme.MUTED);
                item.setFont(item.getFont().deriveFont(active ? Font.BOLD : Font.PLAIN));
            }
            panel.removeAll();
            panel.add(content, BorderLayout.CENTER);
            reload = refresh;
            search = focus;
            refreshScreen();
            refresh.run();
        });
        nav.add(entry);
    }

    private JButton navButton(String name, String icon, Runnable open) {
        JButton b = button(name, open);
        Theme.symbol(b, icon);
        b.setIconTextGap(12);
        b.setHorizontalAlignment(SwingConstants.LEFT);
        b.setPreferredSize(new Dimension(164, 43));
        b.putClientProperty("FlatLaf.style", "borderWidth: 0; focusWidth: 0; arc: 20; hoverBackground: #f2f3fd");
        return b;
    }

    private void switchMenu(JPanel host, JPanel menu) {
        host.removeAll();
        host.add(menu, BorderLayout.NORTH);
        ((JButton)menu.getComponent(0)).doClick(0);
    }

    private JPanel profile() {
        JPanel box = Theme.clear(new BorderLayout(6, 0));
        JPanel text = Theme.clear(new GridLayout(2, 1));
        text.add(identity);
        text.add(score);
        avatar.setOpaque(true);
        avatar.setHorizontalAlignment(SwingConstants.CENTER);
        avatar.setBackground(Theme.LAVENDER);
        avatar.setPreferredSize(new Dimension(37, 37));
        box.add(avatar, BorderLayout.WEST);
        box.add(text);
        JButton menu = Theme.link(new JButton(), Theme.MUTED);
        menu.setPreferredSize(new Dimension(26, 32));
        Theme.symbol(menu, "Settings");
        menu.setToolTipText("账号菜单");
        menu.getAccessibleContext().setAccessibleName("账号菜单");
        menu.setName("账号菜单");
        JPopupMenu popup = new JPopupMenu();
        popup.setLayout(new GridLayout(0, 1, 0, 3));
        popup.add(navButton("刷新信用", "RefreshCw", () -> run(app()::refreshCurrentUser, account -> {
            if (account.isPresent()) setIdentity(account.get()); else loginScreen();
        })));
        popup.add(navButton("修改密码", "KeyRound", this::changePassword));
        popup.add(navButton("退出登录", "LogOut", () -> {
            if (!confirm("确认退出当前账号并返回登录页？")) return;
            app().logout();
            loginScreen();
            notice("已退出登录。");
        }));
        for (Component c : popup.getComponents()) {
            ((JButton)c).addActionListener(e -> popup.setVisible(false));
        }
        menu.addActionListener(e -> invoke(() -> popup.show(box, 0, -popup.getPreferredSize().height-6)));
        box.add(menu, BorderLayout.EAST);
        return box;
    }

    void setIdentity(SessionUser user) {
        displayed = user;
        String name = user.getNickname();
        identity.setText(name);
        avatar.setText(name.isEmpty() ? "我" : name.substring(0, name.offsetByCodePoints(0, 1)));
        score.setText((user.isAdmin() ? "管理员" : "学生") + " · 信用 " + user.getCreditScore());
        identity.setToolTipText(name + "  " + score.getText());
    }

    private void refreshScreen() { screen.revalidate(); screen.repaint(); }
}
