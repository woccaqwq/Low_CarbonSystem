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
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import static com.campus.recycle.ui.SwingTestSupport.*;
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
            publishAndEditBook();
            findAndRequestBook();
            settleAndReviewBook();
            exportPersonalReport();
        } finally { close(); }
    }

    private void publishAndEditBook() throws Exception {
        assertFalse(showingButton("后台管理"));
        capture("01-登录");
        registerAndLogin("gui_seller", "界面卖家");
        assertFalse(showingButton("后台管理"));
        capture("03-物品大厅");
        click("我的物品");
        idle();
        modal("发布物品", "发布物品", pane -> {
            find(pane, JTextField.class, x -> x.getColumns() == 24).setText("界面验收图书");
            find(pane, JComboBox.class, x -> x.getItemCount() > 2).setSelectedIndex(1);
        }, JOptionPane.OK_OPTION);
        idle();
        capture("04-我的物品");
        click("紧凑列表");
        await(() -> hasCell("界面验收图书"), "发布后我的物品");
        modal("编辑", "编辑物品", pane -> {
            find(pane, JTextArea.class, x -> true).setText("跨校区交换，周五交接。");
            if (screenshotsEnabled()) snapshot("16-编辑物品", visibleDialog("编辑物品").getRootPane());
        }, JOptionPane.OK_OPTION);
        idle();
        assertEquals("跨校区交换，周五交接。", app.myItems(1, 20).getItems().get(0).getDescription());
        logout();
    }

    private void findAndRequestBook() throws Exception {
        registerAndLogin("gui_buyer", "界面买家");
        edt(() -> find(frame, JTextField.class, j -> j.isShowing() && j.getColumns() == 11).setText("界面验收图书"));
        click("查询");
        idle();
        click("紧凑列表");
        await(() -> hasCell("界面验收图书"), "查询找到新物品");
        click("收藏 / 取消收藏");
        idle();
        click("我的收藏");
        capture("05-我的收藏");
        click("紧凑列表");
        await(() -> hasCell("界面验收图书"), "收藏列表");
        click("物品大厅");
        await(() -> hasCell("界面验收图书"), "返回物品大厅");
        modal("发起意向", "发起意向", pane -> find(pane, JTextArea.class, x -> true).setText("课后交换"), JOptionPane.OK_OPTION);
        idle();
        click("流转与评价");
        click("紧凑列表");
        await(() -> hasCell("待确认"), "买方查看记录");
        assertFalse(edt(() -> button("确认成交").isEnabled()));
        logout();
    }

    private void settleAndReviewBook() throws Exception {
        login("gui_seller", "gui12345");
        click("流转与评价");
        click("紧凑列表");
        await(() -> hasCell("待确认"), "卖方查看记录");
        modal("确认成交", "确认操作", pane -> {}, JOptionPane.YES_OPTION);
        await(() -> hasCell("已成交"), "卖方确认成交");
        click("卡片视图");
        capture("06-流转记录");
        modal("评价对方", "评价 ·", pane -> find(pane, JTextArea.class, x -> true).setText("交换顺利"), JOptionPane.OK_OPTION);
        idle();
        logout();
        login("gui_buyer", "gui12345");
        click("流转与评价");
        click("紧凑列表");
        idle();
        selectTab("收到的评价");
        await(() -> hasCell("交换顺利"), "买方看到评价");
        click("卡片视图");
        capture("07-收到的评价");
        click("紧凑列表");
        selectTab("流转记录");
        modal("评价对方", "评价 ·", pane -> find(pane, JTextArea.class, x -> true)
                .setText("图书保存得很好"), JOptionPane.OK_OPTION);
        idle();
        assertEquals(103, app.currentUser().orElseThrow().getCreditScore());
    }

    @Test
    void cardsAndTableShareSearchAndFavoritesWithoutCountingPreviews() throws Exception {
        open();
        try {
            login("student1", "123456");
            String title = "样板验收教材";
            int child = app.enabledCategories().stream().filter(c -> !c.isRoot()).findFirst().orElseThrow().getCategoryId();
            int id = app.publishItem(com.campus.recycle.entity.ItemForm.builder().categoryId(child).title(title)
                    .description("前两章有少量铅笔笔记，可在图书馆一楼面交。").build());
            sample("无线头戴式耳机", 22, 128);
            sample("可调节护眼台灯", 41, 36);
            sample("帆布单肩包", 42, 18);
            sample("便携机械键盘", 23, 85);
            logout();
            login("student2", "123456");
            capture("22-多行物品大厅");
            assertTrue(showingButton("帆布单肩包"));
            searchFor(title);
            assertTrue(showingButton(title));
            click("收藏");
            idle();
            assertTrue(app.isFavorite(id));
            click("紧凑列表");
            assertTrue(hasCell(title));
            click("卡片视图");
            assertTrue(showingButton(title));
            assertEquals(1, app.itemDetail(id).orElseThrow().getViewCount());
            modal(title, title, pane -> {
                if (screenshotsEnabled()) snapshot("21-物品详情", visibleDialog(title).getRootPane());
            }, JOptionPane.CLOSED_OPTION);
            assertEquals(3, app.itemDetail(id).orElseThrow().getViewCount());
            click("我的收藏");
            idle();
            click("收藏");
            idle();
            assertFalse(app.isFavorite(id));
            click("物品大厅");
            idle();
            click("筛选");
            capture("19-筛选");
            click("紧凑列表");
            capture("20-紧凑列表");
            edt(() -> frame.setSize(860, 570));
            capture("23-窄窗口筛选");
            edt(() -> {
                for (String name : List.of("发起意向", "查询", "下一页", "收藏 / 取消收藏")) {
                    JButton b = button(name);
                    Rectangle visible = b.getVisibleRect();
                    assertEquals(b.getWidth(), visible.width, name);
                    assertEquals(b.getHeight(), visible.height, name);
                }
            });
            click("个人统计");
            idle();
            capture("24-窄窗口统计");
        } finally { close(); }
    }

    private void sample(String title, int category, int price) {
        app.publishItem(com.campus.recycle.entity.ItemForm.builder().categoryId(category).title(title)
                .tradeType(com.campus.recycle.entity.enums.TradeType.SALE).price(price).build());
    }

    private void exportPersonalReport() throws Exception {
        click("个人统计");
        await(() -> showingButton("导出 CSV") && edt(() -> button("导出 CSV").isEnabled()), "个人报表生成");
        capture("08-个人统计");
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
        if (screenshotsEnabled()) Files.copy(csv, output().resolve("个人报表.csv"),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    @Test
    void adminManagesExistingPagesAndStudentCannotSeeThemAfterLogout() throws Exception {
        open();
        try {
            login("admin", "admin123");
            click("后台管理");
            await(() -> hasCell("系统管理员"), "管理员用户表");
            capture("09-用户管理");
            selectRow("student2");
            modal("启用 / 禁用", "确认操作", pane -> {}, JOptionPane.YES_OPTION);
            await(() -> hasCell("禁用"), "禁用另一个学生");
            selectRow("student2");
            modal("启用 / 禁用", "确认操作", pane -> {}, JOptionPane.YES_OPTION);
            idle();
            assertFalse(hasCell("禁用"));
            click("违规物品处理");
            idle();
            capture("10-违规物品处理");
            modal("违规下架", "违规下架 ·", pane -> find(pane, JTextArea.class, x -> true)
                    .setText("验收用下架原因"), JOptionPane.OK_OPTION);
            acceptDialog("确认操作", JOptionPane.YES_OPTION);
            idle();
            click("分类维护");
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
            capture("11-分类维护");
            click("操作日志");
            idle();
            assertTrue(edt(() -> find(frame, JTable.class, JTable::isShowing).getRowCount() > 0));
            assertTrue(hasCell("ADMIN_OFFLINE"));
            capture("14-操作日志");
            click("平台统计");
            await(() -> showingButton("导出 CSV") && edt(() -> button("导出 CSV").isEnabled()), "平台报表生成");
            capture("12-平台统计");
            selectTab("月度成交图");
            capture("13-月度成交图");
            selectTab("活跃用户");
            capture("15-活跃用户");
            assertTrue(edt(() -> find(frame, JTable.class, JTable::isShowing).getColumnCount() == 5));
            logout();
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
        edt(Theme::install);
        DBUtil db = DBUtil.forPath(directory.resolve("ui.db"));
        app = ApplicationFacade.create(ServiceBundle.forDatabase(db));
        app.logout();
        frame = edt(() -> {
            Desktop d = new Desktop();
            if (screenshotsEnabled()) d.setBounds(0, 0, Integer.getInteger("capture.width"), Integer.getInteger("capture.height"));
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
            if (screenshotsEnabled()) snapshot("02-注册", visibleDialog("注册学生账号").getRootPane());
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

    private void logout() throws Exception {
        modal("退出登录", "确认操作", pane -> {}, JOptionPane.YES_OPTION);
        await(() -> showingButton("登录"), "已退出");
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
        if (List.of("退出登录", "修改密码", "刷新信用").contains(label)) {
            JButton menu = find(frame, JButton.class, b -> b.isShowing() && "账号菜单".equals(b.getName()));
            menu.doClick(0);
            for (MenuElement element : MenuSelectionManager.defaultManager().getSelectedPath()) {
                if (element instanceof JPopupMenu popup)
                    return find(popup, JButton.class, b -> label.equals(b.getText()));
            }
            throw new AssertionError("账号菜单未弹出");
        }
        return find(frame, JButton.class, b -> b.isShowing()
                && (label.equals(b.getText()) || label.equals(b.getName())));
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

    @Test
    void cancellationRequiresNonBlankReasonAndCountsUnicode() {
        assertThrows(IllegalArgumentException.class, () -> Desktop.checkedText("　 ", true, 200, "取消原因"));
        assertThrows(IllegalArgumentException.class, () -> Desktop.checkedText("字".repeat(201), true, 200, "取消原因"));
        assertEquals("📖".repeat(200), Desktop.checkedText("📖".repeat(200), true, 200, "取消原因"));
    }

    private void selectRow(String text) {
        edt(() -> {
            JTable grid = find(frame, JTable.class, JTable::isShowing);
            for (int i = 0; i < grid.getRowCount(); i++) {
                if (text.equals(grid.getValueAt(i, 0))) {
                    grid.setRowSelectionInterval(i, i);
                    return;
                }
            }
            fail("未找到记录 " + text);
        });
    }

    private void acceptDialog(String title, int option) throws Exception {
        await(() -> edt(() -> visibleDialog(title) != null), "弹窗 " + title);
        edt(() -> find(visibleDialog(title), JOptionPane.class, x -> true).setValue(option));
        await(() -> edt(() -> visibleDialog(title) == null), "关闭 " + title);
    }

    private void capture(String name) throws Exception {
        idle();
        if (screenshotsEnabled()) edt(() -> snapshot(name, frame.getRootPane()));
    }

    @Test
    void failedFormRetainsInputAndBusyWorkerBlocksAccountSwitch() throws Exception {
        open();
        try {
            login("student1", "123456");
            var gate = new java.util.concurrent.CountDownLatch(1);
            try {
                edt(() -> {
                    JButton signOut = button("退出登录");
                    frame.run(() -> gate.await(5, TimeUnit.SECONDS), done -> assertTrue(done));
                    signOut.doClick(0);
                    assertTrue(frame.getGlassPane().isVisible());
                    assertTrue(app.isLoggedIn());
                });
            } finally { gate.countDown(); }
            idle();
            click("我的物品");
            idle();
            SwingUtilities.invokeLater(() -> button("发布物品").doClick(0));
            await(() -> edt(() -> visibleDialog("发布物品") != null), "出现表单");
            edt(() -> {
                var dialog = visibleDialog("发布物品");
                find(dialog, JTextField.class, x -> x.getColumns() == 24).setText("表单保留测试");
                find(dialog, JComboBox.class, x -> x.getItemCount() > 2).setSelectedIndex(1);
                find(dialog, JComboBox.class, x -> x.getItemCount() == 2).setSelectedIndex(1);
                find(dialog, JOptionPane.class, x -> true).setValue(JOptionPane.OK_OPTION);
            });
            await(() -> edt(() -> {
                var form = visibleDialog("发布物品");
                return form != null && all(form, JLabel.class).stream().anyMatch(l ->
                        l.isShowing() && l.getText() != null && l.getText().contains("售卖价格必须大于 0"));
            }), "原表单内提示售卖价错误");
            if (screenshotsEnabled()) edt(() -> snapshot("17-校验提示", visibleDialog("发布物品").getRootPane()));
            edt(() -> {
                var dialog = visibleDialog("发布物品");
                assertEquals("表单保留测试", find(dialog, JTextField.class, x -> x.getColumns() == 24).getText());
                find(dialog, JTextField.class, x -> x.getColumns() == 12).setText("9.99");
                find(dialog, JOptionPane.class, x -> true).setValue(JOptionPane.OK_OPTION);
            });
            click("紧凑列表");
            await(() -> hasCell("表单保留测试"), "重新提交成功");
            modal("下架", "确认操作", pane -> {}, JOptionPane.YES_OPTION);
            idle();
            assertEquals("OFF_SHELF", app.myItems(1, 20).getItems().get(0).getStatus().name());
        } finally { close(); }
    }

    private void dismissError(String expected) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < end) {
            if (edt(() -> {
                var dialog = visibleDialog("未能完成");
                if (dialog == null) return false;
                var pane = find(dialog, JOptionPane.class, x -> true);
                assertTrue(String.valueOf(pane.getMessage()).contains(expected));
                pane.setValue(JOptionPane.OK_OPTION);
                return true;
            })) return;
            Thread.sleep(35);
        }
        fail("没有出现提示 " + expected);
    }

    @Test
    void cancellationAndPaginationHandleEmptyAndLongRows() throws Exception {
        open();
        try {
            login("student2", "123456");
            click("流转与评价");
            click("紧凑列表");
            idle();
            selectRowByStatus("待确认");
            String remark = edt(() -> {
                var table = find(frame, JTable.class, JTable::isShowing);
                return table.getValueAt(table.getSelectedRow(), 6).toString();
            });
            modal("取消意向", "取消意向", pane -> {
                assertNotNull(find(pane, JLabel.class, label -> "取消原因（必填）".equals(label.getText())));
                find(pane, JTextArea.class, x -> true).setText("时间不合适");
            }, JOptionPane.OK_OPTION);
            acceptDialog("确认操作", JOptionPane.YES_OPTION);
            await(() -> hasCell("已取消"), "取消状态");
            assertTrue(hasCell(remark + "\n取消原因：时间不合适"));
            int child = app.enabledCategories().stream().filter(c -> !c.isRoot()).findFirst().orElseThrow().getCategoryId();
            for (int i = 0; i < 21; ++i) {
                app.publishItem(com.campus.recycle.entity.ItemForm.builder().categoryId(child)
                        .title("分页验收" + i + "很长的物品描述".repeat(7)).build());
            }
            click("物品大厅");
            idle();
            edt(() -> frame.setSize(860, 570));
            searchFor("分页验收");
            click("紧凑列表");
            click("下一页");
            idle();
            assertEquals(1, edt(() -> find(frame, JTable.class, JTable::isShowing).getRowCount()).intValue());
            click("上一页");
            idle();
            assertEquals(20, edt(() -> find(frame, JTable.class, JTable::isShowing).getRowCount()).intValue());
            searchFor("这是一项空查询");
            assertFalse(edt(() -> button("下一页").isEnabled()));
            assertTrue(edt(() -> all(frame, JLabel.class).stream().anyMatch(
                    label -> label.isShowing() && "没有符合条件的记录".equals(label.getText()))));
            click("卡片视图");
            capture("18-缩放与空列表");
        } finally { close(); }
    }

    private void selectRowByStatus(String status) {
        edt(() -> {
            var table = find(frame, JTable.class, JTable::isShowing);
            for (int i = 0; i < table.getRowCount(); ++i) {
                if (status.equals(table.getValueAt(i, 5))) { table.setRowSelectionInterval(i, i); return; }
            }
            fail("没有找到状态 " + status);
        });
    }

    private void searchFor(String word) throws Exception {
        edt(() -> find(frame, JTextField.class, f -> f.isShowing() && f.getColumns() == 11).setText(word));
        click("查询");
        idle();
    }

    @Test
    void passwordChangeAndDisabledSessionReturnToLogin() throws Exception {
        open();
        try {
            login("student2", "123456");
            modal("修改密码", "修改密码", pane -> {
                List<JPasswordField> fields = all(pane, JPasswordField.class);
                assertEquals(2, fields.size());
                fields.get(0).setText("123456");
                fields.get(1).setText("校园测试19");
            }, JOptionPane.OK_OPTION);
            idle();
            logout();
            login("student2", "校园测试19");
            click("个人统计");
            await(() -> showingButton("导出 CSV") && edt(() -> button("导出 CSV").isEnabled()), "个人报表就绪");
            // 独立连接模拟其他管理员在窗口打开后停用账号。
            try (var connection = DBUtil.forPath(directory.resolve("ui.db")).getConnection();
                 var change = connection.prepareStatement("UPDATE sys_user SET status=1 WHERE username=?")) {
                change.setString(1, "student2");
                assertEquals(1, change.executeUpdate());
            }
            click("刷新信用");
            dismissError("账号状态已变更");
            await(() -> showingButton("登录"), "失效账号返回登录页");
            assertFalse(app.isLoggedIn());
            assertFalse(showingButton("导出 CSV"));
            assertEquals(0, edt(() -> find(frame, JPasswordField.class,
                    JPasswordField::isShowing).getPassword().length).intValue());
        } finally { close(); }
    }
}
