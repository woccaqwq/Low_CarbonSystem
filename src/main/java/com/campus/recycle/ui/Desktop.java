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
    private final JLabel identity = new JLabel();
    private final JPanel blocker = new JPanel();
    private ApplicationFacade facade;
    private boolean busy;
    private boolean firstLogin = true;
    private Runnable reload = () -> {};
    private Runnable search = () -> {};

    public Desktop() {
        super("低碳校园 · 资源循环流转");
        JPanel content = new JPanel(new BorderLayout());
        status.setBorder(BorderFactory.createEmptyBorder(6, 14, 6, 14));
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
        setSize(Math.min(area.width, 1090), Math.min(area.height, 700));
        setLocationRelativeTo(null);
        shortcut("F5", "reload", () -> reload.run());
        shortcut("control F", "search", () -> search.run());
    }

    public void open(Callable<ApplicationFacade> start) {
        screen.add(Ui.heading("正在准备校园循环系统…"), BorderLayout.CENTER);
        setVisible(true);
        run(start, result -> {
            facade = result;
            loginScreen();
        }, error -> {
            error("无法打开数据库。请检查路径和写入权限后重试。", error);
            screen.removeAll();
            screen.add(Ui.row(button("重试", () -> open(start))), BorderLayout.NORTH);
            refreshScreen();
        });
    }

    ApplicationFacade app() { return facade; }

    JButton button(String text, Runnable action) {
        JButton button = new JButton(text);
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

    void notice(String message) { status.setText(message); }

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
        while (dialog(title, form)) {
            try { return read.get(); }
            catch (IllegalArgumentException invalid) { error(invalid.getMessage(), null); }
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
        JPanel panel = new JPanel(new BorderLayout(0, 18));
        panel.add(Ui.heading("低碳校园 · 资源循环流转"), BorderLayout.NORTH);
        panel.add(Ui.form("用户名", account, "密码", password), BorderLayout.CENTER);
        panel.add(Ui.row(login, register), BorderLayout.SOUTH);
        JPanel center = new JPanel(new GridBagLayout());
        center.add(panel);
        screen.add(center);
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
        if (!dialog("注册学生账号", Ui.form("用户名（字母、数字或下划线）", user, "昵称", nick,
                "密码（6–20 位，含字母与数字）", pwd))) return;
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
        JPanel bar = Ui.row(identity, button("刷新信用", () -> run(app()::refreshCurrentUser, account -> {
            if (account.isPresent()) setIdentity(account.get()); else loginScreen();
        })), button("修改密码", this::changePassword), button("退出登录", () -> {
            app().logout();
            loginScreen();
            notice("已退出登录。");
        }));
        bar.setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));
        screen.add(bar, BorderLayout.NORTH);
        JPanel nav = new JPanel(new GridLayout(0, 1, 0, 7));
        nav.setBorder(BorderFactory.createEmptyBorder(18, 12, 15, 5));
        JPanel navigation = new JPanel(new BorderLayout());
        navigation.add(nav, BorderLayout.NORTH);
        screen.add(navigation, BorderLayout.WEST);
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
            AdminPage admin = new AdminPage(this);
            addPage(nav, panel, "后台管理", admin, admin::refresh, () -> {});
        }
        ((JButton) nav.getComponent(0)).doClick(0);
    }

    private void addPage(JPanel nav, JPanel panel, String name, JComponent content, Runnable refresh, Runnable focus) {
        nav.add(button(name, () -> {
            panel.removeAll();
            panel.add(content, BorderLayout.CENTER);
            reload = refresh;
            search = focus;
            refreshScreen();
            refresh.run();
        }));
    }

    void setIdentity(SessionUser user) {
        displayed = user;
        identity.putClientProperty("html.disable", true);
        identity.setText("%s [%s]　信用 %d".formatted(user.getNickname(), user.isAdmin() ? "管理员" : "学生", user.getCreditScore()));
    }

    private void refreshScreen() { screen.revalidate(); screen.repaint(); }
}
