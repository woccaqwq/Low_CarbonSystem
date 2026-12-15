package com.campus.recycle.ui;

import com.campus.recycle.entity.FlowRecord;
import com.campus.recycle.entity.Review;
import com.campus.recycle.entity.enums.FlowStatus;
import com.campus.recycle.service.support.Limits;
import java.awt.BorderLayout;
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

    FlowPage(Desktop desktop, int userId) {
        super(new BorderLayout());
        this.desktop = desktop;
        this.userId = userId;
        settle = desktop.button("确认成交", this::settle);
        cancel = desktop.button("取消意向", this::cancel);
        review = desktop.button("评价对方", this::review);
        records.table.getSelectionModel().addListSelectionListener(e -> updateActions());
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("流转记录", Ui.page("我的流转记录", Ui.row(state, direction, desktop.button("查询", this::refresh)),
                records.scroll, Ui.row(settle, cancel, review, count)));
        tabs.addTab("收到的评价", Ui.page("收到的评价", Ui.row(desktop.button("刷新", this::refresh)), reviews.scroll, null));
        add(tabs);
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
            count.setText(data.flows().isEmpty() ? "暂无流转记录" : "共 " + data.flows().size() + " 条");
            updateActions();
        });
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
        String text = desktop.validatedDialog("评价 · " + flow.getItemTitle(),
                Ui.form("星级", stars, "内容（不超过 200 字）", new JScrollPane(comment)),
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
