package com.campus.recycle.ui;

import com.campus.recycle.entity.*;
import java.util.List;
import java.util.Objects;
import javax.swing.*;

final class AdminPage {
    interface Navigation {
        void add(String name, JComponent page, Runnable refresh);
    }

    private final Desktop desktop;
    AdminPage(Desktop desktop) { this.desktop = desktop; }

    void populate(Navigation nav) {
        Users users = new Users(desktop);
        ItemsPage moderation = new ItemsPage(desktop, ItemsPage.Mode.MODERATE);
        Categories categories = new Categories(desktop);
        ReportPage report = new ReportPage(desktop, true);
        Logs logs = new Logs(desktop);
        nav.add("用户管理", users.panel, users::refresh);
        nav.add("违规物品处理", moderation.component(), moderation::open);
        nav.add("分类维护", categories.panel, categories::refresh);
        nav.add("平台统计", report, report::refresh);
        nav.add("操作日志", logs.panel, logs::refresh);
    }

    private record UserRow(int id, String username, String nickname, boolean admin, int credit, boolean enabled) {
        static UserRow from(User user) {
            return new UserRow(user.getUserId(), user.getUsername(), user.getNickname(),
                    user.isAdmin(), user.getCreditScore(), user.isEnabled());
        }
    }

    private static final class Users {
        private final Desktop desktop;
        private final JTextField keyword = new JTextField(16);
        private final Ui.Grid<UserRow> grid = new Ui.Grid<>(new String[]{"用户名", "昵称", "角色", "信用", "状态"},
                u -> new Object[]{u.username(), u.nickname(), u.admin() ? "管理员" : "学生", u.credit(), u.enabled() ? "启用" : "禁用"});
        private final Ui.Pager pager;
        private final JPanel panel;
        private String applied = "";

        Users(Desktop desktop) {
            this.desktop = desktop;
            pager = new Ui.Pager(desktop, this::load);
            keyword.putClientProperty("JTextField.placeholderText", "搜索用户名或昵称");
            keyword.addActionListener(e -> desktop.invoke(this::search));
            panel = Ui.page("用户管理", Ui.row(keyword, desktop.button("查询", this::search)), grid.scroll,
                    Ui.row(desktop.button("启用 / 禁用", this::toggle), pager.panel));
        }

        void refresh() { load(pager.current()); }
        private void search() { applied = keyword.getText().strip(); load(1); }

        private void load(int page) {
            String term = applied;
            desktop.run(() -> {
                PageResult<User> result = desktop.app().pageUsers(term, page, Ui.PAGE_SIZE);
                return new PageResult<>(result.getItems().stream().map(UserRow::from).toList(),
                        result.getTotal(), result.getPageNo(), result.getPageSize());
            }, result -> { grid.set(result.getItems()); pager.show(result); });
        }

        private void toggle() {
            UserRow user = grid.selected();
            if (user == null) { desktop.notice("请先选择一个账号。"); return; }
            if (user.admin()) throw new IllegalArgumentException("不能在此修改管理员账号状态。");
            String action = user.enabled() ? "禁用" : "启用";
            if (desktop.confirm("确认" + action + "「" + user.username() + "」？"))
                desktop.write(() -> desktop.app().toggleUserStatus(user.id(), !user.enabled()), this::refresh);
        }
    }

    private static final class Categories {
        private final Desktop desktop;
        private List<Category> categories = List.of();
        private final Ui.Grid<Category> grid = new Ui.Grid<>(new String[]{"编号", "名称", "父分类", "顺序", "状态"},
                c -> new Object[]{c.getCategoryId(), c.getName(), parentName(c), c.getSortNo(), c.isEnabled() ? "启用" : "停用"});
        private final JPanel panel;

        Categories(Desktop desktop) {
            this.desktop = desktop;
            panel = Ui.page("分类维护", Ui.row(desktop.button("刷新", this::refresh)), grid.scroll,
                    Ui.row(desktop.button("新增", () -> edit(null)), desktop.button("编辑", () -> {
                        Category c = selected(); if (c != null) edit(c);
                    }), desktop.button("启用 / 停用", this::toggle), desktop.button("删除", this::delete)));
        }

        void refresh() {
            desktop.run(desktop.app()::allCategories, result -> { categories = result; grid.set(result); });
        }

        private String parentName(Category entry) {
            if (entry.getParentId() == null) return "—";
            return categories.stream().filter(c -> c.getCategoryId() == entry.getParentId()).map(Category::getName)
                    .findFirst().orElse("#" + entry.getParentId());
        }

        private Category selected() {
            Category c = grid.selected();
            if (c == null) desktop.notice("请先选择分类。");
            return c;
        }

        private void edit(Category entry) {
            JTextField name = new JTextField(entry == null ? "" : entry.getName(), 19);
            JSpinner sort = new JSpinner(new SpinnerNumberModel(entry == null ? 0 : entry.getSortNo(), 0, 9999, 1));
            JComboBox<Ui.Choice<Integer>> parent = Ui.choices(new Ui.Choice<>("无（一级分类）", null));
            for (Category c : categories) {
                if (!c.isRoot() || (entry != null && c.getCategoryId() == entry.getCategoryId())) continue;
                parent.addItem(new Ui.Choice<>(c.getName(), c.getCategoryId()));
                if (entry != null && Objects.equals(c.getCategoryId(), entry.getParentId())) parent.setSelectedIndex(parent.getItemCount() - 1);
            }
            String label = desktop.validatedDialog(entry == null ? "新增分类" : "修改分类",
                    Ui.form("名称", name, "父分类", parent, "排序号（0–9999）", sort),
                    () -> Desktop.checkedText(name.getText(), true, 20, "分类名称"));
            if (label == null) return;
            Integer parentId = Ui.value(parent);
            int order = (int) sort.getValue();
            if (entry == null) desktop.run(() -> desktop.app().createCategory(label, parentId, order), ignored -> refresh());
            else desktop.write(() -> desktop.app().updateCategory(entry.getCategoryId(), label, parentId, order), this::refresh);
        }

        private void toggle() {
            Category c = selected();
            if (c == null) return;
            if (desktop.confirm("确认" + (c.isEnabled() ? "停用" : "启用") + "「" + c.getName() + "」？"))
                desktop.write(() -> desktop.app().setCategoryEnabled(c.getCategoryId(), !c.isEnabled()), this::refresh);
        }

        private void delete() {
            Category c = selected();
            if (c != null && desktop.confirm("删除「" + c.getName() + "」？被引用的分类不能删除。"))
                desktop.write(() -> desktop.app().deleteCategory(c.getCategoryId()), this::refresh);
        }
    }

    private static final class Logs {
        private final Desktop desktop;
        private final Ui.Grid<OperationLog> grid = new Ui.Grid<>(new String[]{"时间", "操作人", "动作", "详情"},
                x -> new Object[]{x.getCreatedAt(), x.getUsername(), x.getAction(), x.getDetail()});
        private final JSpinner limit = new JSpinner(new SpinnerNumberModel(50, 1, 1000, 1));
        private final JPanel panel;

        Logs(Desktop desktop) {
            this.desktop = desktop;
            JButton detail = desktop.button("查看详情", this::detail);
            grid.activate(() -> desktop.invoke(this::detail));
            panel = Ui.page("操作日志", Ui.row(new JLabel("最近记录条数"), limit, desktop.button("查询", this::refresh)),
                    grid.scroll, Ui.row(detail));
        }

        private void detail() {
            OperationLog log = grid.selected();
            if (log == null) return;
            JTextArea text = Ui.area("操作人  " + log.getUsername() + "\n动作  "
                    + Ui.actionName(log.getAction()) + "  (" + log.getAction() + ")\n时间  "
                    + log.getCreatedAt() + "\n\n" + log.getDetail(), 8);
            text.setEditable(false);
            JOptionPane.showMessageDialog(desktop, new JScrollPane(text), "操作详情", JOptionPane.PLAIN_MESSAGE);
        }

        void refresh() {
            int n = (int) limit.getValue();
            desktop.run(() -> desktop.app().recentLogs(n), grid::set);
        }
    }
}
