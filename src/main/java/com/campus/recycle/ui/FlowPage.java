package com.campus.recycle.ui;

import com.campus.recycle.entity.FlowRecord;
import com.campus.recycle.entity.Review;
import com.campus.recycle.entity.enums.FlowStatus;
import com.campus.recycle.service.support.Limits;
import java.awt.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import javax.swing.*;

final class FlowPage extends JPanel {
    private final Desktop desktop;
    private final int userId;
    private final JComboBox<Ui.Choice<FlowStatus>> state = Ui.choices(new Ui.Choice<>("全部状态", null),
            new Ui.Choice<>("待确认", FlowStatus.PENDING), new Ui.Choice<>("已成交", FlowStatus.DEAL),
            new Ui.Choice<>("已取消", FlowStatus.CANCELLED));
    private final JComboBox<Ui.Choice<Integer>> direction = Ui.choices(new Ui.Choice<>("全部方向", 0),
            new Ui.Choice<>("我发起的", 1), new Ui.Choice<>("我收到的", 2));
    private final Ui.Grid<FlowRecord> records = new Ui.Grid<>(
            new String[]{"编号", "物品", "发布者", "意向方", "方式", "状态", "留言 / 原因", "发起时间", "完成时间"},
            f -> new Object[]{f.getFlowId(), f.getItemTitle(), f.getSellerNickname(), f.getBuyerNickname(),
                    Ui.trade(f.getFlowType()), f.getStatus().getLabel(), f.getRemark(), f.getCreatedAt(), f.getFinishedAt()});
    private final Ui.Grid<Review> reviews = new Ui.Grid<>(new String[]{"物品", "评价人", "星级", "内容", "时间"},
            r -> new Object[]{r.getItemTitle(), r.getFromNickname(), r.getScore(), r.getContent(), r.getCreatedAt()});
    private final JLabel count = new JLabel();
    private final JButton settle, cancel, review;
    private final Ui.Feed orders = new Ui.Feed(157, 1), feedback = new Ui.Feed(135, 1);
    private final JPanel orderPanel = new JPanel(new BorderLayout(0, 8)), reviewPanel = new JPanel(new BorderLayout());
    private final JButton toggle;
    private boolean compact;

    FlowPage(Desktop desktop, int userId) {
        super(new BorderLayout());
        this.desktop = desktop;
        this.userId = userId;
        settle = desktop.button("确认成交", this::settle);
        cancel = desktop.button("取消意向", this::cancel);
        review = desktop.button("评价对方", this::review);
        records.table.getSelectionModel().addListSelectionListener(e -> updateActions());
        toggle = desktop.button("紧凑列表", () -> {
            compact = !compact;
            showMode();
        });
        JTabbedPane tabs = new JTabbedPane();
        JPanel flows = new JPanel(new BorderLayout(0, 10));
        flows.add(Ui.row(state, direction, desktop.button("查询", this::refresh), count), BorderLayout.NORTH);
        flows.add(orderPanel);
        JPanel received = new JPanel(new BorderLayout(0, 10));
        received.add(Ui.row(desktop.button("刷新", this::refresh)), BorderLayout.NORTH);
        received.add(reviewPanel);
        tabs.addTab("流转记录", flows);
        tabs.addTab("收到的评价", received);
        setBorder(Theme.pad(18, 24, 8, 24));
        add(Ui.pair(Ui.heading("流转与评价"), toggle), BorderLayout.NORTH);
        add(tabs);
        showMode();
        updateActions();
    }

    void refresh() {
        FlowStatus chosen = Ui.value(state);
        int way = Ui.value(direction);
        desktop.run(() -> new Data(desktop.app().myFlows(chosen).stream()
                .filter(f -> way == 0 || (way == 1 ? f.getBuyerId() == userId : f.getSellerId() == userId))
                .toList(), desktop.app().receivedReviews()), data -> {
            records.set(data.flows());
            reviews.set(data.reviews());
            orders.removeAll();
            feedback.removeAll();
            for (FlowRecord f : data.flows()) orders.add(order(f, orders.getComponentCount()));
            for (Review r : data.reviews()) feedback.add(feedback(r));
            showMode();
            count.setText(data.flows().isEmpty() ? "暂无流转记录" : "共 " + data.flows().size() + " 条");
            updateActions();
        });
    }

    private void showMode() {
        toggle.setText(compact ? "卡片视图" : "紧凑列表");
        Theme.symbol(toggle, compact ? "LayoutGrid" : "List");
        orderPanel.removeAll();
        reviewPanel.removeAll();
        if (compact) {
            orderPanel.add(records.scroll);
            orderPanel.add(Ui.row(settle, cancel, review), BorderLayout.SOUTH);
            reviewPanel.add(reviews.scroll);
        } else {
            orderPanel.add(feed(orders, "暂无流转记录"));
            reviewPanel.add(feed(feedback, "尚未收到评价"));
        }
        revalidate();
        repaint();
    }

    private Component feed(Ui.Feed list, String empty) {
        if (list.getComponentCount() > 0) return Ui.scroll(list);
        JLabel hint = Theme.label(empty, 15, Theme.MUTED, false);
        hint.setHorizontalAlignment(SwingConstants.CENTER);
        return hint;
    }

    private static String time(LocalDateTime stamp) {
        return stamp == null ? "" : stamp.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
    }

    private JButton action(int row, String text, Runnable task) {
        return desktop.button(text, () -> {
            records.table.setRowSelectionInterval(row, row);
            task.run();
        });
    }

    private static JPanel surface() {
        JPanel card = Theme.surface(new BorderLayout(16, 8));
        card.setBorder(Theme.pad(14, 18, 14, 18));
        return card;
    }

    private static JScrollPane message(String text) {
        JTextArea note = Ui.area(text, 2);
        note.setFont(UIManager.getFont("Label.font").deriveFont(13f));
        note.setForeground(Theme.MUTED);
        note.setEditable(false);
        note.setBackground(Color.WHITE);
        note.setCaretPosition(0);
        JScrollPane area = Ui.scroll(note);
        area.getViewport().setBackground(Color.WHITE);
        return area;
    }

    private JPanel order(FlowRecord f, int index) {
        JPanel card = surface();
        boolean seller = f.getSellerId() == userId;
        String label = "流转 #" + f.getFlowId() + (seller ? "    我收到的" : "    我发起的") + "    " + time(f.getCreatedAt());
        if (f.getFinishedAt() != null) label += "    完成于 " + time(f.getFinishedAt());
        Color color = switch (f.getStatus()) {
            case PENDING -> new Color(0xa25618);
            case DEAL -> new Color(0x397356);
            case CANCELLED -> Theme.MUTED;
        };
        card.add(Ui.pair(Theme.label(label, 13, Theme.MUTED, false),
                Theme.label(f.getStatus().getLabel(), 14, color, true)), BorderLayout.NORTH);
        card.add(Theme.art(f.getItemTitle(), 86), BorderLayout.WEST);
        JPanel info = Theme.clear(new BorderLayout(0, 4));
        String peer = seller ? "意向方  " + f.getBuyerNickname() : "发布人  " + f.getSellerNickname();
        info.add(Theme.label(f.getItemTitle(), 16, Theme.INK, true), BorderLayout.NORTH);
        JPanel notes = Theme.clear(new BorderLayout(0, 4));
        notes.add(Theme.label(Ui.trade(f.getFlowType()) + "   ·   " + peer, 13, Theme.INK, false), BorderLayout.NORTH);
        notes.add(message(f.getRemark()));
        info.add(notes);
        card.add(info);
        JPanel actions = Theme.clear(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.insets = new Insets(2, 0, 2, 0);
        if (f.getStatus() == FlowStatus.PENDING) {
            if (seller) actions.add(action(index, "确认成交", this::settle), c);
            actions.add(action(index, "取消意向", this::cancel), c);
        } else if (f.getStatus() == FlowStatus.DEAL) {
            actions.add(action(index, "评价对方", this::review), c);
        }
        card.add(actions, BorderLayout.EAST);
        return card;
    }

    private JPanel feedback(Review review) {
        JPanel card = surface();
        JPanel stars = Ui.row(Theme.label(review.getFromNickname(), 15, Theme.INK, true));
        for (int i = 0; i < review.getScore(); i++) {
            JLabel star = new JLabel(Theme.icon("Star", 17));
            star.setForeground(Theme.ORANGE);
            stars.add(star);
        }
        card.add(stars, BorderLayout.NORTH);
        card.add(message(review.getContent()));
        card.add(Theme.label(review.getItemTitle() + "    ·    " + time(review.getCreatedAt()),
                13, Theme.MUTED, false), BorderLayout.SOUTH);
        card.add(Theme.art(review.getItemTitle(), 68), BorderLayout.EAST);
        return card;
    }

    private void updateActions() {
        FlowRecord f = records.selected();
        boolean pending = f != null && f.getStatus() == FlowStatus.PENDING;
        settle.setEnabled(pending && f.getSellerId() == userId);
        cancel.setEnabled(pending);
        review.setEnabled(f != null && f.getStatus() == FlowStatus.DEAL);
    }

    private void settle() {
        FlowRecord f = records.selected();
        if (f != null && desktop.confirm("确认「" + f.getItemTitle() + "」已成交？其他待确认意向将取消。"))
            desktop.write(() -> desktop.app().confirmDeal(f.getFlowId()), this::refreshCredit);
    }

    private void cancel() {
        FlowRecord f = records.selected();
        if (f == null) return;
        String reason = desktop.prompt("取消意向", "取消原因（必填）", true, Limits.TEXT_MAX_CODE_POINTS);
        if (reason != null && desktop.confirm("确认取消该意向？"))
            desktop.write(() -> desktop.app().cancelFlow(f.getFlowId(), reason), this::refresh);
    }

    private void review() {
        FlowRecord f = records.selected();
        if (f == null) return;
        desktop.run(() -> desktop.app().canReview(f.getFlowId()), allowed -> {
            if (!allowed) { desktop.notice("此笔流转已评价或超过评价期限。"); return; }
            desktop.invoke(() -> review(f));
        });
    }

    private void review(FlowRecord flow) {
        JSpinner stars = new JSpinner(new SpinnerNumberModel(5, 1, 5, 1));
        JTextArea comment = Ui.area("", 4);
        JLabel rating = Theme.label("★★★★★", 19, new Color(0xd87e3f), false);
        rating.setFont(new Font(Font.DIALOG, Font.PLAIN, 19));
        stars.addChangeListener(e -> rating.setText("★".repeat((int) stars.getValue())));
        String text = desktop.validatedDialog("评价 · " + flow.getItemTitle(),
                Ui.form("星级", Ui.row(stars, rating), "内容（不超过 200 字）", new JScrollPane(comment)),
                () -> Desktop.checkedText(comment.getText(), false, 200, "评价"));
        if (text == null) return;
        int score = (Integer) stars.getValue();
        desktop.write(() -> desktop.app().submitReview(flow.getFlowId(), score, text), this::refreshCredit);
    }

    private void refreshCredit() {
        desktop.run(desktop.app()::refreshCurrentUser, refreshed -> {
            refreshed.ifPresent(desktop::setIdentity);
            refresh();
        });
    }

    private record Data(List<FlowRecord> flows, List<Review> reviews) {}
}
