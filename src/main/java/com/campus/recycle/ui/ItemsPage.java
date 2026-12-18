package com.campus.recycle.ui;

import com.campus.recycle.entity.*;
import com.campus.recycle.entity.enums.*;
import com.campus.recycle.exception.ValidationException;
import com.campus.recycle.strategy.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;
import javax.swing.*;

final class ItemsPage {
    enum Mode { MARKET, OWN, FAVORITES, MODERATE }
    private final Desktop desktop;
    private final Mode mode;
    private final Ui.Grid<Item> grid = new Ui.Grid<>(
            new String[]{"物品", "分类", "发布人", "参考价 ¥", "交易方式", "状态"},
            i -> new Object[]{i.getTitle(), i.getCategoryName(), i.getOwnerNickname(),
                    i.getTradeType() == TradeType.EXCHANGE && i.getPrice() == 0 ? "—" : String.format(Locale.ROOT, "%.2f", i.getPrice()), Ui.trade(i.getTradeType()), Ui.itemStatus(i.getStatus())});
    private final JTextField keyword = new JTextField(11);
    private final JComboBox<Ui.Choice<Integer>> category = Ui.choices(new Ui.Choice<>("全部分类", null));
    private final JComboBox<Ui.Choice<TradeType>> trade = Ui.choices(new Ui.Choice<>("全部方式", null),
            new Ui.Choice<>("交换", TradeType.EXCHANGE), new Ui.Choice<>("售卖", TradeType.SALE));
    private final JComboBox<Ui.Choice<ItemStatus>> state = Ui.choices(new Ui.Choice<>("在架", ItemStatus.ON_SALE),
            new Ui.Choice<>("已流转", ItemStatus.FLOWED));
    private final JComboBox<Ui.Choice<SortStrategy>> sort = Ui.choices(new Ui.Choice<>("最新发布", new TimeDescStrategy()),
            new Ui.Choice<>("价格升序", new PriceAscStrategy()), new Ui.Choice<>("信用降序", new CreditDescStrategy()));
    private final JTextField min = new JTextField(4);
    private final JTextField max = new JTextField(4);
    private final Ui.Pager pager;
    private final JPanel panel;
    private Filters applied;
    private final Ui.Feed cards = new Ui.Feed(220, 4);
    private final JScrollPane gallery = Ui.scroll(cards);
    private final JPanel body = new JPanel(new BorderLayout());
    private final JPanel shortcuts = Ui.row();
    private final JPanel actions;
    private final JButton cardButton, listButton;
    private boolean compact;

    ItemsPage(Desktop desktop, Mode mode) {
        this.desktop = desktop;
        this.mode = mode;
        category.setPrototypeDisplayValue(new Ui.Choice<>("二级分类名称", null));
        pager = new Ui.Pager(desktop, this::load);
        JButton details = desktop.button("查看详情", this::details);
        grid.activate(() -> desktop.invoke(this::details));
        actions = switch (mode) {
            case MARKET -> Ui.row(details, desktop.button("收藏 / 取消收藏", this::toggleFavorite),
                    desktop.button("发起意向", this::request));
            case OWN -> Ui.row(details, desktop.button("编辑", () -> {
                Item item = selected(); if (item != null) edit(item);
            }), desktop.button("下架", this::offline));
            case FAVORITES -> Ui.row(details, desktop.button("取消收藏", this::removeFavorite));
            case MODERATE -> Ui.row(details, desktop.button("违规下架", this::moderate));
        };
        for (Component action : actions.getComponents()) {
            if (action instanceof JButton b) b.setMargin(new Insets(6, 7, 6, 7));
        }
        panel = new JPanel(new BorderLayout(0, 12));
        panel.setBorder(Theme.pad(20, 24, 6, 24));
        String title = switch (mode) {
            case MARKET -> "物品大厅";
            case OWN -> "我的物品";
            case FAVORITES -> "我的收藏";
            case MODERATE -> "违规物品处理";
        };
        JPanel header = new JPanel(new BorderLayout(0, 10));
        JPanel buttons = Ui.row();
        cardButton = viewButton("卡片视图", "LayoutGrid", false);
        listButton = viewButton("紧凑列表", "List", true);
        JPanel toggles = Ui.row(cardButton, listButton);
        if (mode == Mode.OWN || mode == Mode.MARKET) {
            JButton publish = desktop.button("发布物品", () -> edit(null));
            Theme.symbol(publish, "Plus");
            buttons.add(publish);
        }
        if (mode == Mode.OWN || mode == Mode.FAVORITES) buttons.add(toggles);
        header.add(Ui.pair(Ui.heading(title), buttons), BorderLayout.NORTH);
        if (mode == Mode.MARKET || mode == Mode.MODERATE) {
            JPanel tools = new JPanel(new BorderLayout(0, 8));
            keyword.putClientProperty("JTextField.placeholderText", "搜索物品名称、标签或描述");
            keyword.putClientProperty("JTextField.leadingIcon", Theme.icon("Search", 17));
            keyword.addActionListener(e -> desktop.invoke(this::apply));
            min.putClientProperty("JTextField.placeholderText", "最低");
            max.putClientProperty("JTextField.placeholderText", "最高");
            JPanel filters = Ui.row(category, trade, state, new JLabel("¥"), min, new JLabel("至"), max);
            filters.setVisible(mode == Mode.MODERATE);
            JButton filter = desktop.button("筛选", () -> {
                filters.setVisible(!filters.isVisible());
                panel.revalidate();
            });
            Theme.symbol(filter, "SlidersHorizontal");
            JPanel right = Ui.row(desktop.button("查询", this::apply), filter, sort);
            if (mode == Mode.MARKET) right.add(toggles);
            tools.add(Ui.pair(keyword, right), BorderLayout.NORTH);
            tools.add(filters, BorderLayout.CENTER);
            if (mode == Mode.MARKET) tools.add(shortcuts, BorderLayout.SOUTH);
            header.add(tools);
            sort.addActionListener(e -> desktop.invoke(this::apply));
        }
        panel.add(header, BorderLayout.NORTH);
        panel.add(body);
        panel.add(Ui.pair(actions, pager.panel), BorderLayout.SOUTH);
        view(mode == Mode.MODERATE);
    }

    private JButton viewButton(String label, String icon, boolean list) {
        JButton b = desktop.button("", () -> view(list));
        b.setName(label);
        b.setToolTipText(label);
        b.getAccessibleContext().setAccessibleName(label);
        Theme.symbol(b, icon);
        b.setMargin(new Insets(6, 9, 6, 9));
        return b;
    }

    private void view(boolean list) {
        compact = list;
        cardButton.setForeground(list ? Theme.MUTED : Theme.BLUE);
        cardButton.setBackground(list ? Color.WHITE : Theme.LAVENDER);
        listButton.setForeground(list ? Theme.BLUE : Theme.MUTED);
        listButton.setBackground(list ? Theme.LAVENDER : Color.WHITE);
        body.removeAll();
        if (list) body.add(grid.scroll);
        else if (cards.getComponentCount() > 0) body.add(gallery);
        else {
            JPanel empty = new JPanel(new GridBagLayout());
            JPanel prompt = new JPanel(new BorderLayout(0, 14));
            prompt.add(Theme.art("帆布包", 120), BorderLayout.NORTH);
            JLabel hint = Theme.label(mode == Mode.FAVORITES ? "还没有收藏物品" :
                    mode == Mode.OWN ? "还没有发布物品" : "没有符合条件的物品", 16, Theme.MUTED, false);
            hint.setHorizontalAlignment(SwingConstants.CENTER);
            prompt.add(hint, BorderLayout.CENTER);
            if (mode == Mode.MARKET) {
                prompt.add(Theme.primary(desktop.button("清除筛选", this::reset)), BorderLayout.SOUTH);
            }
            empty.add(prompt);
            body.add(empty);
        }
        actions.setVisible(list);
        body.revalidate();
        body.repaint();
    }

    private void reset() {
        keyword.setText("");
        min.setText("");
        max.setText("");
        category.setSelectedIndex(0);
        trade.setSelectedIndex(0);
        state.setSelectedIndex(0);
        apply();
    }

    private void rebuildShortcuts(List<Category> options) {
        shortcuts.removeAll();
        shortcut("全部", 0);
        for (int i = 0; i < options.size() && shortcuts.getComponentCount() < 5; i++) {
            Category c = options.get(i);
            if (c.isRoot()) shortcut(c.getName(), i + 1);
        }
    }

    private void shortcut(String name, int index) {
        JButton b = desktop.button(name, () -> {
            category.setSelectedIndex(index);
            apply();
        });
        b.putClientProperty("html.disable", true);
        b.putClientProperty("JButton.buttonType", "roundRect");
        b.setMargin(new Insets(3, 10, 3, 10));
        b.setToolTipText(name);
        String icon = switch (name) {
            case "教材书籍" -> "BookOpen";
            case "数码配件" -> "Headphones";
            case "文体用品" -> "Volleyball";
            case "生活物资" -> "LampDesk";
            case "考研资料" -> "NotebookPen";
            default -> null;
        };
        if (icon != null) b.setIcon(Theme.icon(icon, 15));
        b.setFont(b.getFont().deriveFont(13f));
        b.setPreferredSize(new Dimension(Math.min(114, b.getPreferredSize().width + 10), 33));
        b.putClientProperty("index", index);
        shortcuts.add(b);
    }

    JPanel component() { return panel; }
    void focusSearch() { keyword.requestFocusInWindow(); keyword.selectAll(); }

    void open() {
        if (mode != Mode.MARKET && mode != Mode.MODERATE) {
            load(pager.current());
            return;
        }
        Integer currentCategory = Ui.value(category);
        desktop.run(desktop.app()::enabledCategories, options -> {
            category.removeAllItems();
            category.addItem(new Ui.Choice<>("全部分类", null));
            for (Category c : options) {
                category.addItem(new Ui.Choice<>(c.getName(), c.getCategoryId()));
                if (Objects.equals(currentCategory, c.getCategoryId())) category.setSelectedIndex(category.getItemCount() - 1);
            }
            if (mode == Mode.MARKET) rebuildShortcuts(options);
            apply();
        });
    }

    private void apply() {
        Filters filters = new Filters(keyword.getText(), Ui.value(category), Ui.value(trade), Ui.value(state),
                Ui.value(sort), Ui.number(min), Ui.number(max));
        filters.query(1); // Validate before replacing the last applied filters.
        for (Component c : shortcuts.getComponents()) {
            JButton b = (JButton)c;
            boolean on = Objects.equals(b.getClientProperty("index"), category.getSelectedIndex());
            b.setForeground(on ? Color.WHITE : Theme.INK);
            b.setBackground(on ? Theme.INK : Color.WHITE);
        }
        applied = filters;
        load(1);
    }

    private void load(int page) { load(page, null); }

    private void load(int page, String notice) {
        Filters filters = applied;
        desktop.run(() -> {
            PageResult<Item> result = switch (mode) {
                case OWN -> desktop.app().myItems(page, Ui.PAGE_SIZE);
                case FAVORITES -> favoriteItems(desktop.app().myFavorites(page, Ui.PAGE_SIZE));
                default -> desktop.app().searchItems(filters.query(page));
            };
            Set<Integer> favorites = new HashSet<>();
            if (mode == Mode.MARKET) {
                for (Item item : result.getItems())
                    if (desktop.app().isFavorite(item.getItemId())) favorites.add(item.getItemId());
            }
            return new Results(result, favorites);
        }, data -> {
            PageResult<Item> result = data.page();
            if (page > 1 && page > result.getTotalPages()) load(Math.max(1, result.getTotalPages()));
            else {
                grid.set(result.getItems());
                pager.show(result);
                if (notice != null) desktop.notice(notice);
                if (mode != Mode.MODERATE) {
                    cards.removeAll();
                    for (Item item : result.getItems()) cards.add(card(item, cards.getComponentCount(), data.favorites().contains(item.getItemId())));
                    gallery.getViewport().setViewPosition(new Point());
                    view(compact);
                }
            }
        });
    }

    static PageResult<Item> favoriteItems(PageResult<Favorite> favorites) {
        return new PageResult<>(favorites.getItems().stream().map(Favorite::getItem).toList(),
                favorites.getTotal(), favorites.getPageNo(), favorites.getPageSize());
    }

    private record Results(PageResult<Item> page, Set<Integer> favorites) {}

    private JPanel card(Item item, int row, boolean favorite) {
        JPanel card = Theme.surface(new BorderLayout());
        JPanel image = Theme.art(item.getTitle() + item.getCategoryName(), 136);
        Runnable show = () -> { grid.table.setRowSelectionInterval(row, row); details(); };
        MouseAdapter open = new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) desktop.invoke(show);
            }
        };
        image.addMouseListener(open);
        image.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        card.add(image, BorderLayout.CENTER);
        JPanel head = Theme.clear(new FlowLayout(FlowLayout.TRAILING, 8, 7));
        head.addMouseListener(open);
        if (mode == Mode.OWN) {
            JLabel badge = Theme.label(Ui.itemStatus(item.getStatus()), 12, Theme.BLUE, true);
            badge.setOpaque(true);
            badge.setBorder(Theme.pad(3, 7, 3, 7));
            badge.setBackground(new Color(0xf6f6ff));
            head.add(badge);
        } else {
            JButton heart = desktop.button("", () -> {
                grid.table.setRowSelectionInterval(row, row);
                if (mode == Mode.FAVORITES) removeFavorite(); else toggleFavorite();
            });
            Theme.symbol(heart, "Heart");
            heart.setName("收藏");
            heart.setMargin(new Insets(4, 6, 4, 6));
            heart.putClientProperty("JButton.buttonType", "roundRect");
            mark(heart, mode == Mode.FAVORITES || favorite);
            head.add(heart);
        }
        image.add(head, BorderLayout.NORTH);
        JPanel content = Theme.clear(new GridLayout(3, 1, 0, 1));
        content.setBorder(Theme.pad(6, 13, 8, 13));
        JButton title = Theme.link(desktop.button("", show), Theme.INK);
        title.putClientProperty("html.disable", true);
        title.setText(item.getTitle());
        title.setToolTipText("查看详情 · " + item.getTitle());
        title.setFont(title.getFont().deriveFont(Font.BOLD, 15f));
        title.setHorizontalAlignment(SwingConstants.LEFT);
        title.setMargin(new Insets(0, 0, 0, 0));
        content.add(title);
        boolean sale = item.getTradeType() == TradeType.SALE;
        String amount = sale ? "¥" + java.math.BigDecimal.valueOf(item.getPrice()).stripTrailingZeros().toPlainString() : "交换";
        JLabel price = Theme.label(amount, 18, sale ? new Color(0xce632b) : Theme.BLUE, true);
        if (!sale) price.setIcon(Theme.icon("ArrowLeftRight", 17));
        JLabel group = Theme.label(Objects.toString(item.getCategoryName(), "未分类"), 12, Theme.MUTED, false);
        group.setHorizontalAlignment(SwingConstants.RIGHT);
        JPanel line = Theme.clear(new BorderLayout(6, 0));
        line.add(price, BorderLayout.WEST);
        line.add(group);
        content.add(line);
        String time = item.getCreatedAt() == null ? "" : item.getCreatedAt()
                .format(java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm"));
        JLabel date = Theme.label(time, 12, Theme.MUTED, false);
        if (mode == Mode.OWN) {
            JPanel edit = Theme.clear(new GridLayout(1, 0, 2, 0));
            if (item.getStatus() != ItemStatus.FLOWED)
                edit.add(Theme.link(desktop.button("编辑", () -> edit(item)), Theme.BLUE));
            if (item.getStatus() == ItemStatus.ON_SALE) edit.add(Theme.link(desktop.button("下架", () -> {
                grid.table.setRowSelectionInterval(row, row);
                offline();
            }), Theme.RED));
            content.add(Ui.pair(date, edit));
        } else {
            JLabel author = Theme.label(item.getOwnerNickname(), 13, Theme.MUTED, false);
            JPanel byline = Theme.clear(new BorderLayout(6, 0));
            byline.add(Theme.avatar(item.getOwnerNickname()), BorderLayout.WEST);
            byline.add(author);
            content.add(Ui.pair(byline, item.getStatus() == ItemStatus.ON_SALE ? date :
                    Theme.label(Ui.itemStatus(item.getStatus()), 12, Theme.BLUE, true)));
        }
        content.setPreferredSize(new Dimension(160, 108));
        card.add(content, BorderLayout.SOUTH);
        return card;
    }

    private static void mark(JButton button, boolean favorite) {
        button.setToolTipText(favorite ? "取消收藏" : "收藏");
        button.getAccessibleContext().setAccessibleName(button.getToolTipText());
        button.setForeground(favorite ? new Color(0xde683b) : Theme.MUTED);
        button.setBackground(favorite ? new Color(0xffefe2) : Color.WHITE);
    }

    private Item selected() {
        Item item = grid.selected();
        if (item == null) desktop.notice("请先选择一件物品。");
        return item;
    }

    private void details() {
        Item item = selected();
        if (item == null) return;
        desktop.run(() -> desktop.app().itemDetail(item.getItemId()).map(detail -> new Detail(detail,
                mode == Mode.OWN ? desktop.app().myOfflineReason(item.getItemId()).orElse("") : "",
                desktop.app().isFavorite(item.getItemId()))), result -> result.ifPresentOrElse(this::showDetail,
                () -> desktop.notice("该物品已不存在。")));
    }

    private void showDetail(Detail detail) {
        Item item = detail.item();
        boolean exchange = item.getTradeType() == TradeType.EXCHANGE;
        String price = exchange && item.getPrice() == 0 ? "交换"
                : (exchange ? "交换 · 参考价 " : "") + String.format(Locale.ROOT, "¥%.2f", item.getPrice());
        JPanel preview = Theme.clear(new BorderLayout(0, 12));
        preview.setPreferredSize(new Dimension(432, 420));
        preview.add(Theme.art(item.getTitle() + item.getCategoryName(), 156), BorderLayout.NORTH);
        JPanel info = Theme.clear(new BorderLayout(0, 8));
        JPanel headline = Theme.clear(new BorderLayout(0, 6));
        headline.add(Ui.pair(Theme.label(item.getTitle(), 18, Theme.INK, true),
                Theme.label(price, 17, exchange ? Theme.BLUE : new Color(0xce632b), true)), BorderLayout.NORTH);
        String meta = "%s    %s    %s    浏览 %d 次    %s".formatted(Ui.trade(item.getTradeType()),
                Ui.itemStatus(item.getStatus()), Objects.toString(item.getCategoryName(), "未分类"),
                item.getViewCount(), detail.favorite() ? "已收藏" : "未收藏");
        headline.add(Theme.label(meta, 13, Theme.MUTED, false));
        info.add(headline, BorderLayout.NORTH);
        String description = (detail.reason().isEmpty() ? "" : "下架原因：" + detail.reason() + "\n")
                + (item.getTags().isBlank() ? "" : "标签：" + item.getTags() + "\n")
                + (item.getDescription().isBlank() ? "暂无物品描述" : item.getDescription());
        JTextArea text = Ui.area(description, 4);
        text.setEditable(false);
        text.setBackground(Color.WHITE);
        text.setCaretPosition(0);
        info.add(Ui.scroll(text));
        preview.add(info);
        JPanel owner = Ui.pair(Theme.label("发布人    " + item.getOwnerNickname(), 14, Theme.INK, true),
                Theme.label("信用 " + item.getOwnerCredit(), 13, Theme.MUTED, false));
        owner.setOpaque(true);
        owner.setBackground(Theme.BG);
        owner.setBorder(Theme.pad(12, 14, 12, 14));
        preview.add(owner, BorderLayout.SOUTH);
        boolean intent = mode == Mode.MARKET && item.getStatus() == ItemStatus.ON_SALE
                && item.getOwnerId() != desktop.app().currentUser().orElseThrow().getUserId();
        String favorite = detail.favorite() ? "取消收藏" : "收藏";
        String[] options = intent ? new String[]{"发起意向", favorite, "关闭"}
                : mode == Mode.MARKET ? new String[]{favorite, "关闭"} : new String[]{"关闭"};
        int choice = JOptionPane.showOptionDialog(desktop, preview, item.getTitle(), JOptionPane.DEFAULT_OPTION,
                JOptionPane.PLAIN_MESSAGE, null, options, options[0]);
        if (choice == 0 && intent) request();
        else if (mode == Mode.MARKET && choice == (intent ? 1 : 0)) toggleFavorite();
    }

    private void toggleFavorite() {
        Item item = selected();
        if (item == null) return;
        desktop.run(() -> {
            if (desktop.app().isFavorite(item.getItemId())) {
                desktop.app().unfavorite(item.getItemId());
                return "已取消收藏。";
            }
            desktop.app().favorite(item.getItemId());
            return "已添加到我的收藏。";
        }, message -> {
            load(pager.current(), message);
        });
    }

    private void removeFavorite() {
        Item item = selected();
        if (item != null) desktop.write(() -> desktop.app().unfavorite(item.getItemId()), () -> load(pager.current()));
    }

    private void request() {
        Item item = selected();
        if (item == null) return;
        if (item.getOwnerId() == desktop.app().currentUser().orElseThrow().getUserId()
                || item.getStatus() != ItemStatus.ON_SALE)
            throw new IllegalArgumentException("只能对他人发布的在架物品发起意向。");
        String message = desktop.prompt("发起意向 · " + item.getTitle(), "留言（选填）", false, 200);
        if (message != null) desktop.run(() -> desktop.app().requestFlow(item.getItemId(), message),
                id -> desktop.notice("意向 #" + id + " 已发送，可在「流转与评价」查看。"));
    }

    private void offline() {
        Item item = selected();
        if (item != null && item.getStatus() == ItemStatus.ON_SALE
                && desktop.confirm("将「" + item.getTitle() + "」下架？"))
            desktop.write(() -> desktop.app().offlineItem(item.getItemId()), () -> load(pager.current()));
        else if (item != null && item.getStatus() != ItemStatus.ON_SALE) desktop.notice("只能下架在架物品。");
    }

    private void moderate() {
        Item item = selected();
        if (item == null) return;
        if (item.getStatus() != ItemStatus.ON_SALE) throw new IllegalArgumentException("请选择在架物品。");
        String reason = desktop.prompt("违规下架 · " + item.getTitle(), "下架原因", true, 200);
        if (reason != null && desktop.confirm("确认违规下架？发布人可看到填写的原因。"))
            desktop.write(() -> desktop.app().offlineIllegalItem(item.getItemId(), reason), () -> load(pager.current()));
    }

    private void edit(Item item) {
        if (item != null && item.getStatus() == ItemStatus.FLOWED)
            throw new IllegalArgumentException("已流转的物品不能编辑。");
        desktop.run(desktop.app()::enabledCategories, categories -> desktop.invoke(() -> edit(item, categories)));
    }

    private void edit(Item item, List<Category> categories) {
        JTextField title = new JTextField(item == null ? "" : item.getTitle(), 24);
        JTextField price = new JTextField(item == null ? "0" : Double.toString(item.getPrice()), 12);
        JTextField tags = new JTextField(item == null ? "" : item.getTags(), 24);
        JTextArea description = Ui.area(item == null ? "" : item.getDescription(), 5);
        JComboBox<Ui.Choice<Integer>> options = Ui.choices(new Ui.Choice<>("请选择分类", null));
        for (Category c : categories) {
            if (c.isRoot()) continue;
            options.addItem(new Ui.Choice<>(c.getName(), c.getCategoryId()));
            if (item != null && Objects.equals(item.getCategoryId(), c.getCategoryId()))
                options.setSelectedIndex(options.getItemCount() - 1);
        }
        if (item != null && options.getSelectedIndex() == 0) {
            String original = Objects.toString(item.getCategoryName(), "未分类");
            options.addItem(new Ui.Choice<>(original + "（仅保留原分类）", item.getCategoryId()));
            options.setSelectedIndex(options.getItemCount() - 1);
        }
        JComboBox<Ui.Choice<TradeType>> type = Ui.choices(new Ui.Choice<>("交换", TradeType.EXCHANGE),
                new Ui.Choice<>("售卖", TradeType.SALE));
        if (item != null && item.getTradeType() == TradeType.SALE) type.setSelectedIndex(1);
        tags.setColumns(13);
        options.setPrototypeDisplayValue(new Ui.Choice<>("选择物品的二级分类", null));
        JPanel middle = Theme.clear(new GridLayout(2, 2, 14, 8));
        middle.add(field("二级分类", options));
        middle.add(field("交易方式", type));
        middle.add(field("参考价 ¥", price));
        middle.add(field("标签（可选）", tags));
        JPanel form = Theme.clear(new BorderLayout(0, 12));
        form.setBorder(Theme.pad(10, 10, 10, 10));
        form.add(field("物品名称", title), BorderLayout.NORTH);
        form.add(middle);
        form.add(field("物品描述", new JScrollPane(description)), BorderLayout.SOUTH);
        submit(item, form, () -> {
            if (options.getSelectedIndex() <= 0) throw new IllegalArgumentException("请选择启用的二级分类。");
            Double amount = Ui.number(price);
            if (amount == null) throw new IllegalArgumentException("请填写参考价，免费交换可填 0。");
            return ItemForm.builder().title(title.getText().strip()).categoryId(Ui.value(options))
                    .tradeType(Ui.value(type)).price(amount).tags(tags.getText().strip())
                    .description(description.getText().strip()).build();
        });
    }

    private static JPanel field(String label, JComponent value) {
        JPanel p = Theme.clear(new BorderLayout(0, 5));
        p.add(Theme.label(label, 13, Theme.INK, false), BorderLayout.NORTH);
        p.add(value);
        return p;
    }

    private void submit(Item item, JPanel form, Supplier<ItemForm> read) {
        ItemForm input = desktop.validatedDialog(item == null ? "发布物品" : "编辑物品", form, read);
        if (input == null) return;
        desktop.run(() -> {
            if (item == null) return desktop.app().publishItem(input);
            desktop.app().updateItem(item.getItemId(), input);
            return item.getItemId();
        }, id -> load(item == null ? 1 : pager.current()), error -> {
            desktop.showFailure(error);
            if (error instanceof ValidationException && desktop.app().isLoggedIn()) submit(item, form, read);
        });
    }

    private record Detail(Item item, String reason, boolean favorite) {}
    private record Filters(String keyword, Integer category, TradeType trade, ItemStatus state, SortStrategy sort,
                           Double min, Double max) {
        ItemQuery query(int page) {
            return ItemQuery.builder().keyword(keyword).categoryId(category).tradeType(trade).status(state)
                    .sort(sort).minPrice(min).maxPrice(max).pageNo(page).pageSize(Ui.PAGE_SIZE).build();
        }
    }
}
