package com.campus.recycle.ui;

import com.campus.recycle.entity.*;
import com.campus.recycle.entity.enums.*;
import com.campus.recycle.exception.ValidationException;
import com.campus.recycle.strategy.*;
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
                    String.format(Locale.ROOT, "%.2f", i.getPrice()), Ui.trade(i.getTradeType()), Ui.itemStatus(i.getStatus())});
    private final JTextField keyword = new JTextField(11);
    private final JComboBox<Ui.Choice<Integer>> category = Ui.choices(new Ui.Choice<>("全部分类", null));
    private final JComboBox<Ui.Choice<TradeType>> trade = Ui.choices(new Ui.Choice<>("全部方式", null),
            new Ui.Choice<>("交换", TradeType.EXCHANGE), new Ui.Choice<>("售卖", TradeType.SALE));
    private final JComboBox<Ui.Choice<ItemStatus>> state = Ui.choices(new Ui.Choice<>("在架", ItemStatus.ON_SALE),
            new Ui.Choice<>("已流转", ItemStatus.FLOWED));
    private final JComboBox<Ui.Choice<SortStrategy>> sort = Ui.choices(new Ui.Choice<>("最新发布", new TimeDescStrategy()),
            new Ui.Choice<>("价格升序", new PriceAscStrategy()), new Ui.Choice<>("信用降序", new CreditDescStrategy()));
    private final JTextField min = new JTextField(5);
    private final JTextField max = new JTextField(5);
    private final Ui.Pager pager;
    private final JPanel panel;
    private Filters applied;

    ItemsPage(Desktop desktop, Mode mode) {
        this.desktop = desktop;
        this.mode = mode;
        category.setPrototypeDisplayValue(new Ui.Choice<>("十个汉字的分类名称", null));
        pager = new Ui.Pager(desktop, this::load);
        JButton details = desktop.button("查看详情", this::details);
        grid.activate(() -> desktop.invoke(this::details));
        JPanel actions = switch (mode) {
            case MARKET -> Ui.row(details, desktop.button("收藏 / 取消收藏", this::toggleFavorite),
                    desktop.button("发起意向", this::request));
            case OWN -> Ui.row(details, desktop.button("发布物品", () -> edit(null)),
                    desktop.button("编辑", () -> { Item item = selected(); if (item != null) edit(item); }),
                    desktop.button("下架", this::offline));
            case FAVORITES -> Ui.row(details, desktop.button("取消收藏", this::removeFavorite));
            case MODERATE -> Ui.row(details, desktop.button("违规下架", this::moderate));
        };
        actions.add(pager.panel);
        JPanel toolbar = null;
        if (mode == Mode.MARKET || mode == Mode.MODERATE) {
            toolbar = new JPanel();
            toolbar.setLayout(new BoxLayout(toolbar, BoxLayout.Y_AXIS));
            toolbar.add(Ui.row(new JLabel("关键词"), keyword, category, trade, state, sort,
                    desktop.button("查询", this::apply)));
            toolbar.add(Ui.row(new JLabel("价格 ¥"), min, new JLabel("至"), max));
            keyword.addActionListener(e -> desktop.invoke(this::apply));
        }
        panel = Ui.page(switch (mode) {
            case MARKET -> "物品大厅";
            case OWN -> "我的物品";
            case FAVORITES -> "我的收藏";
            case MODERATE -> "违规物品处理";
        }, toolbar, grid.scroll, actions);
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
            apply();
        });
    }

    private void apply() {
        Filters filters = new Filters(keyword.getText(), Ui.value(category), Ui.value(trade), Ui.value(state),
                Ui.value(sort), Ui.number(min), Ui.number(max));
        filters.query(1); // Validate before replacing the last applied filters.
        applied = filters;
        load(1);
    }

    private void load(int page) {
        Filters filters = applied;
        desktop.run(() -> switch (mode) {
            case OWN -> desktop.app().myItems(page, Ui.PAGE_SIZE);
            case FAVORITES -> favoriteItems(desktop.app().myFavorites(page, Ui.PAGE_SIZE));
            default -> desktop.app().searchItems(filters.query(page));
        }, result -> {
            if (page > 1 && page > result.getTotalPages()) load(Math.max(1, result.getTotalPages()));
            else {
                grid.set(result.getItems());
                pager.show(result);
            }
        });
    }

    static PageResult<Item> favoriteItems(PageResult<Favorite> favorites) {
        return new PageResult<>(favorites.getItems().stream().map(Favorite::getItem).toList(),
                favorites.getTotal(), favorites.getPageNo(), favorites.getPageSize());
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
        String summary = """
                %s | %s | ¥%.2f
                分类：%s
                发布人：%s（信用 %d）
                收藏：%s　　浏览量：%d
                标签：%s

                %s%s
                """.formatted(Ui.trade(item.getTradeType()), Ui.itemStatus(item.getStatus()), item.getPrice(),
                Objects.toString(item.getCategoryName(), "未分类"), item.getOwnerNickname(), item.getOwnerCredit(),
                detail.favorite() ? "已收藏" : "未收藏", item.getViewCount(), item.getTags(), item.getDescription(),
                detail.reason().isEmpty() ? "" : "\n\n下架原因：" + detail.reason());
        JTextArea text = Ui.area(summary, 12);
        text.setEditable(false);
        text.setCaretPosition(0);
        JOptionPane.showMessageDialog(desktop, new JScrollPane(text), item.getTitle(), JOptionPane.PLAIN_MESSAGE);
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
        }, desktop::notice);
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
        JPanel form = Ui.form("名称", title, "二级分类", options, "交易方式", type, "参考价 ¥", price,
                "标签（可选）", tags, "描述", new JScrollPane(description));
        submit(item, form, () -> {
            if (options.getSelectedIndex() <= 0) throw new IllegalArgumentException("请选择启用的二级分类。");
            Double amount = Ui.number(price);
            if (amount == null) throw new IllegalArgumentException("请填写参考价，免费交换可填 0。");
            return ItemForm.builder().title(title.getText().strip()).categoryId(Ui.value(options))
                    .tradeType(Ui.value(type)).price(amount).tags(tags.getText().strip())
                    .description(description.getText().strip()).build();
        });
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
