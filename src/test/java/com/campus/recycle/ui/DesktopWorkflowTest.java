package com.campus.recycle.ui;

import com.campus.recycle.application.ApplicationFacade;
import com.campus.recycle.application.ServiceBundle;
import com.campus.recycle.util.DBUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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
import java.util.function.Supplier;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

class DesktopWorkflowTest {
    @TempDir Path directory;
    private Desktop frame;
    private ApplicationFacade app;

    @Test
    void studentPublishesAndBuyerFavoritesDealsAndReviewsThroughSwing() throws Exception {
        open();
        try {
            assertFalse(showingButton("后台管理"));
            registerAndLogin("gui_seller", "界面卖家");
            assertFalse(showingButton("后台管理"));
            click("我的物品");
            idle();
            modal("发布物品", "发布物品", pane -> {
                find(pane, JTextField.class, x -> x.getColumns() == 24).setText("界面验收图书");
                find(pane, JComboBox.class, x -> x.getItemCount() > 2).setSelectedIndex(1);
            }, JOptionPane.OK_OPTION);
            await(() -> hasCell("界面验收图书"), "发布后我的物品");
            click("退出登录");
            registerAndLogin("gui_buyer", "界面买家");
            edt(() -> find(frame, JTextField.class, j -> j.isShowing() && j.getColumns() == 11).setText("界面验收图书"));
            click("查询");
            idle();
            await(() -> hasCell("界面验收图书"), "查询找到新物品");
            click("收藏 / 取消收藏");
            idle();
            click("我的收藏");
            await(() -> hasCell("界面验收图书"), "收藏列表");
            click("物品大厅");
            await(() -> hasCell("界面验收图书"), "返回物品大厅");
            modal("发起意向", "发起意向", pane -> find(pane, JTextArea.class, x -> true).setText("课后交换"), JOptionPane.OK_OPTION);
            idle();
            click("流转与评价");
            await(() -> hasCell("待确认"), "买方查看记录");
            assertFalse(edt(() -> button("确认成交").isEnabled()));
            click("退出登录");
            login("gui_seller", "gui12345");
            click("流转与评价");
            await(() -> hasCell("待确认"), "卖方查看记录");
            modal("确认成交", "确认操作", pane -> {}, JOptionPane.YES_OPTION);
            await(() -> hasCell("已成交"), "卖方确认成交");
            modal("评价对方", "评价 ·", pane -> find(pane, JTextArea.class, x -> true).setText("交换顺利"), JOptionPane.OK_OPTION);
            idle();
            click("退出登录");
            login("gui_buyer", "gui12345");
            click("流转与评价");
            idle();
            selectTab("收到的评价");
            await(() -> hasCell("交换顺利"), "买方看到评价");
            click("个人统计");
            await(() -> showingButton("导出 CSV") && edt(() -> button("导出 CSV").isEnabled()), "个人报表生成");
            Path csv = directory.resolve("个人报表.csv");
            SwingUtilities.invokeLater(() -> button("导出 CSV").doClick(0));
            await(() -> edt(() -> visibleDialog("选择导出位置") != null), "选择 CSV 位置");
            edt(() -> {
                JFileChooser chooser = find(visibleDialog("选择导出位置"), JFileChooser.class, x -> true);
                chooser.setSelectedFile(csv.toFile());
                chooser.approveSelection();
            });
            await(() -> Files.isRegularFile(csv) && edt(() -> !frame.getGlassPane().isVisible()), "CSV 已写入");
            assertTrue(Files.readString(csv).startsWith("\uFEFF"));
            assertTrue(Files.readString(csv).contains("成交记录数"));
            assertTrue(Files.readString(csv).contains("月份："));
            assertTrue(Files.isRegularFile(directory.resolve("ui.db")));
        } finally { close(); }
    }

    @Test
    void adminManagesExistingPagesAndStudentCannotSeeThemAfterLogout() throws Exception {
        open();
        try {
            login("admin", "admin123");
            click("后台管理");
            await(() -> hasCell("系统管理员"), "管理员用户表");
            selectTab("分类维护");
            idle();
            modal("新增", "新增分类", pane -> find(pane, JTextField.class, x -> x.getColumns() == 19)
                    .setText("界面测试分类"), JOptionPane.OK_OPTION);
            await(() -> hasCell("界面测试分类"), "管理员新增分类");
            edt(() -> {
                JTable grid = find(frame, JTable.class, JTable::isShowing);
                for (int i = 0; i < grid.getRowCount(); i++) {
                    if ("界面测试分类".equals(grid.getValueAt(i, 1))) grid.setRowSelectionInterval(i, i);
                }
            });
            modal("启用 / 停用", "确认操作", pane -> {}, JOptionPane.YES_OPTION);
            await(() -> hasCell("停用"), "管理员停用分类");
            selectTab("操作日志");
            idle();
            assertTrue(edt(() -> find(frame, JTable.class, JTable::isShowing).getRowCount() > 0));
            selectTab("平台统计");
            await(() -> showingButton("导出 CSV") && edt(() -> button("导出 CSV").isEnabled()), "平台报表生成");
            selectTab("活跃用户");
            assertTrue(edt(() -> find(frame, JTable.class, JTable::isShowing).getColumnCount() == 5));
            click("退出登录");
            login("student1", "123456");
            assertFalse(showingButton("后台管理"));
            assertFalse(showingButton("导出 CSV"));
        } finally { close(); }
    }

    @Test
    void dateFieldAllowsOpenBoundsAndRejectsInvalidDate() {
        assertNull(ReportPage.parseDate(" "));
        assertEquals("2026-12-06", ReportPage.parseDate("2026-12-06").toString());
        assertThrows(IllegalArgumentException.class, () -> ReportPage.parseDate("2026-02-30"));
    }

    private void open() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "桌面工作流测试需要图形会话");
        DBUtil db = DBUtil.forPath(directory.resolve("ui.db"));
        app = ApplicationFacade.create(ServiceBundle.forDatabase(db));
        app.logout();
        frame = edt(() -> {
            Desktop d = new Desktop();
            d.open(() -> { try (var conn = db.getConnection()) { return app; } });
            return d;
        });
        await(() -> showingButton("登录"), "登录界面");
    }

    private void close() {
        app.logout();
        if (frame != null) edt(frame::dispose);
    }

    private void registerAndLogin(String username, String nickname) throws Exception {
        modal("注册学生账号", "注册学生账号", pane -> {
            List<JTextField> fields = all(pane, JTextField.class).stream()
                    .filter(f -> !(f instanceof JPasswordField)).toList();
            fields.get(0).setText(username);
            fields.get(1).setText(nickname);
            find(pane, JPasswordField.class, x -> true).setText("gui12345");
        }, JOptionPane.OK_OPTION);
        idle();
        login(username, "gui12345");
    }

    private void login(String username, String password) throws Exception {
        edt(() -> {
            find(frame, JTextField.class, t -> t.isShowing() && !(t instanceof JPasswordField)).setText(username);
            find(frame, JPasswordField.class, JPasswordField::isShowing).setText(password);
        });
        click("登录");
        await(() -> showingButton("物品大厅"), "主界面");
        idle();
    }

    private void idle() throws Exception {
        await(() -> edt(() -> !frame.getGlassPane().isVisible()), "后台任务完成");
    }

    private void click(String label) throws Exception {
        idle();
        edt(() -> {
            JButton b = button(label);
            assertTrue(b.isEnabled(), label);
            b.doClick(0);
        });
    }

    private void selectTab(String label) throws Exception {
        idle();
        edt(() -> {
            for (JTabbedPane pane : all(frame, JTabbedPane.class)) {
                if (!pane.isShowing()) continue;
                for (int i = 0; i < pane.getTabCount(); i++) {
                    if (label.equals(pane.getTitleAt(i))) { pane.setSelectedIndex(i); return; }
                }
            }
            fail("未找到选项卡：" + label);
        });
    }

    private boolean showingButton(String label) {
        return edt(() -> all(frame, JButton.class).stream().anyMatch(b -> b.isShowing() && label.equals(b.getText())));
    }

    private JButton button(String label) {
        return find(frame, JButton.class, b -> b.isShowing() && label.equals(b.getText()));
    }

    private boolean hasCell(String value) {
        return edt(() -> {
            for (JTable table : all(frame, JTable.class)) {
                if (!table.isShowing()) continue;
                for (int r = 0; r < table.getRowCount(); r++)
                    for (int c = 0; c < table.getColumnCount(); c++)
                        if (value.equals(table.getValueAt(r, c))) return true;
            }
            return false;
        });
    }

    private void modal(String control, String title, java.util.function.Consumer<JOptionPane> fill, int option) throws Exception {
        idle();
        SwingUtilities.invokeLater(() -> button(control).doClick(0));
        await(() -> edt(() -> visibleDialog(title) != null), "弹窗 " + title);
        edt(() -> {
            JOptionPane pane = find(visibleDialog(title), JOptionPane.class, x -> true);
            fill.accept(pane);
            pane.setValue(option);
        });
        await(() -> edt(() -> visibleDialog(title) == null), "关闭弹窗 " + title);
    }

    private JDialog visibleDialog(String title) {
        for (Window w : frame.getOwnedWindows())
            if (w instanceof JDialog dialog && dialog.isShowing() && dialog.getTitle().startsWith(title)) return dialog;
        return null;
    }

    private void await(Supplier<Boolean> condition, String description) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        do {
            String error = edt(() -> {
                JDialog dialog = visibleDialog("未能完成");
                if (dialog == null) return null;
                return String.valueOf(find(dialog, JOptionPane.class, x -> true).getMessage());
            });
            if (error != null) fail(description + "：" + error);
            if (condition.get()) return;
            Thread.sleep(35);
        } while (System.nanoTime() < until);
        fail("等待超时：" + description);
    }

    private static <T extends Component> T find(Component root, Class<T> type, Predicate<T> filter) {
        return all(root, type).stream().filter(filter).findFirst().orElseThrow();
    }

    private static <T extends Component> List<T> all(Component component, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (type.isInstance(component)) result.add(type.cast(component));
        if (component instanceof Container container)
            for (Component child : container.getComponents()) result.addAll(all(child, type));
        return result;
    }

    private static void edt(Runnable task) { edt(() -> { task.run(); return null; }); }
    private static <T> T edt(Callable<T> task) {
        FutureTask<T> future = new FutureTask<>(task);
        SwingUtilities.invokeLater(future);
        try { return future.get(10, TimeUnit.SECONDS); }
        catch (Exception e) { throw new AssertionError(e); }
    }
}
