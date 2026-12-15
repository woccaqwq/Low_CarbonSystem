package com.campus.recycle.ui;

import com.campus.recycle.entity.*;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.ErrorCode;
import java.awt.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;

final class ReportPage extends JPanel {
    private final Desktop desktop;
    private final boolean platform;
    private final JTextField from = new JTextField(10);
    private final JTextField to = new JTextField(10);
    private final JLabel inventory = new JLabel(), transactions = new JLabel(), credit = new JLabel(), carbon = new JLabel();
    private final JButton export;
    private final JLabel savings = new JLabel();
    private final Ui.Grid<CountRow> categories = new Ui.Grid<>(headers("分类"), CountRow::columns);
    private final Ui.Grid<CountRow> months = new Ui.Grid<>(headers("月份"), CountRow::columns);
    private final Ui.Grid<ActiveUserStat> ranking = new Ui.Grid<>(
            new String[]{"用户", "信用", "成交参与", "发布数", "活跃度"},
            u -> new Object[]{u.getNickname(), u.getCreditScore(), u.getDealCount(), u.getPublishedItemCount(), u.getActivityScore()});
    private final MonthChart chart = new MonthChart();
    private StatReport report;

    ReportPage(Desktop desktop, boolean platform) {
        super(new BorderLayout());
        this.desktop = desktop;
        this.platform = platform;
        JPanel metrics = new JPanel(new GridLayout(2, 2, 8, 4));
        metrics.setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));
        for (JLabel card : List.of(inventory, transactions, credit, carbon)) {
            card.setOpaque(true);
            card.setBackground(new Color(226, 241, 233));
            card.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
            metrics.add(card);
        }
        JPanel top = new JPanel(new BorderLayout());
        top.add(Ui.row(new JLabel("日期 yyyy-MM-dd"), from, new JLabel("至"), to,
                desktop.button("生成报表", this::refresh)), BorderLayout.NORTH);
        top.add(metrics, BorderLayout.CENTER);
        JTabbedPane tabs = new JTabbedPane();
        tabs.add("分类明细", categories.scroll);
        tabs.add("月度明细", months.scroll);
        tabs.add("月度成交图", new JScrollPane(chart));
        if (platform) {
            JPanel rank = new JPanel(new BorderLayout());
            rank.add(Ui.row(new JLabel("按报表日期排行，留空为累计。活跃度 = 2 × 成交参与 + 发布数")), BorderLayout.NORTH);
            rank.add(ranking.scroll);
            tabs.add("活跃用户", rank);
        }
        export = desktop.button("导出 CSV", this::export);
        export.setEnabled(false);
        var changed = new javax.swing.event.DocumentListener() {
            private void invalidateReport() { report = null; export.setEnabled(false); }
            public void insertUpdate(javax.swing.event.DocumentEvent e) { invalidateReport(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { invalidateReport(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { invalidateReport(); }
        };
        from.getDocument().addDocumentListener(changed);
        to.getDocument().addDocumentListener(changed);
        add(Ui.page(platform ? "平台统计" : "个人统计", top, tabs,
                Ui.row(savings, export)), BorderLayout.CENTER);
    }

    void refresh() {
        report = null;
        export.setEnabled(false);
        LocalDate start = parseDate(from.getText());
        LocalDate end = parseDate(to.getText());
        if (start != null && end != null && start.isAfter(end))
            throw new IllegalArgumentException("起始日期不能晚于结束日期。");
        desktop.run(() -> {
            if (platform) {
                requireCurrentAdmin();
                return new Data(desktop.app().platformReport(start, end), desktop.app().topActiveUsers(20, start, end));
            }
            return new Data(desktop.app().myReport(start, end), List.of());
        }, this::display);
    }

    private void requireCurrentAdmin() {
        desktop.app().refreshCurrentUser().filter(SessionUser::isAdmin)
                .orElseThrow(() -> new BusinessException(ErrorCode.PERMISSION_DENIED));
    }

    private void display(Data data) {
        report = data.report();
        StatOverview overview = report.getOverview();
        StatCounts counts = overview.getCounts();
        inventory.setText("在架 " + counts.getOnSaleItemCount() + "　已流转 " + counts.getFlowedItemCount());
        transactions.setText("待确认 " + counts.getPendingFlowCount() + "　成交 " + counts.getDealFlowCount());
        credit.setText(platform ? String.format(Locale.ROOT, "用户 %d　平均信用 %.1f", overview.getUserCount(), overview.getAverageCreditScore())
                : "我的信用 " + desktop.app().currentUser().orElseThrow().getCreditScore());
        carbon.setText(String.format(Locale.ROOT, "估算减排 %.2f kg CO₂", report.getCo2SavedKg()));
        savings.setText(report.getEstimatedSavings().map(amount -> "节约估算 ¥" + amount.toPlainString()
                + "（课程示例，口径待确认）").orElse("节约金额系数待小组确认，暂不估算。"));
        categories.set(report.getCategories().stream().map(c -> new CountRow(c.getCategoryName(), c.getCounts())).toList());
        months.set(report.getMonths().stream().map(m -> new CountRow(m.getMonth().toString(), m.getCounts())).toList());
        ranking.set(data.rank());
        chart.setMonths(report.getMonths());
        export.setEnabled(Objects.equals(report.getFrom(), parseDate(from.getText()))
                && Objects.equals(report.getTo(), parseDate(to.getText())));
    }

    private void export() {
        StatReport snapshot = report;
        if (snapshot == null) return;
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("选择导出位置");
        chooser.setFileFilter(new FileNameExtensionFilter("CSV 文件 (*.csv)", "csv"));
        chooser.setSelectedFile(new java.io.File(platform ? "平台统计.csv" : "个人统计.csv"));
        if (chooser.showSaveDialog(desktop) != JFileChooser.APPROVE_OPTION) return;
        Path file = chooser.getSelectedFile().toPath();
        Path target = file.toString().toLowerCase(Locale.ROOT).endsWith(".csv") ? file : Path.of(file + ".csv");
        desktop.run(() -> {
            if (Files.exists(target)) throw new IllegalArgumentException("文件已存在，请换一个文件名。");
            if (platform) requireCurrentAdmin();
            return desktop.app().exportReport(snapshot, target);
        }, result -> desktop.notice("已导出：" + result));
    }

    static LocalDate parseDate(String value) {
        if (value.isBlank()) return null;
        try { return LocalDate.parse(value.strip()); }
        catch (DateTimeParseException e) { throw new IllegalArgumentException("日期格式为 yyyy-MM-dd，例如 2026-12-06。"); }
    }

    private static String[] headers(String label) {
        return new String[]{label, "在架", "已下架", "已流转", "待确认", "已成交", "已取消"};
    }

    private record CountRow(String label, StatCounts count) {
        Object[] columns() {
            return new Object[]{label, count.getOnSaleItemCount(), count.getOffShelfItemCount(), count.getFlowedItemCount(),
                    count.getPendingFlowCount(), count.getDealFlowCount(), count.getCancelledFlowCount()};
        }
    }
    private record Data(StatReport report, List<ActiveUserStat> rank) {}

    private static final class MonthChart extends JPanel implements Scrollable {
        private List<MonthStat> months = List.of();

        MonthChart() { setBackground(Color.WHITE); }
        void setMonths(List<MonthStat> values) {
            months = values;
            revalidate();
            repaint();
        }

        @Override public Dimension getPreferredSize() { return new Dimension(440, Math.max(120, months.size() * 32 + 28)); }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle area, int orientation, int direction) { return 32; }
        @Override public int getScrollableBlockIncrement(Rectangle area, int orientation, int direction) { return Math.max(32, area.height - 32); }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }

        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            g.setColor(getForeground());
            if (months.isEmpty()) { g.drawString("该日期范围没有月度记录。", 15, 28); return; }
            long max = Math.max(1, months.stream().mapToLong(m -> m.getCounts().getDealFlowCount()).max().orElse(1));
            for (int i = 0; i < months.size(); i++) {
                MonthStat month = months.get(i);
                long count = month.getCounts().getDealFlowCount();
                int width = (int) Math.round((double) count / max * Math.max(1, getWidth() - 155));
                int y = 18 + i * 32;
                g.setColor(getForeground());
                g.drawString(month.getMonth().toString(), 16, y + 13);
                g.setColor(Ui.GREEN);
                g.fillRoundRect(88, y, width, 18, 4, 4);
                g.setColor(getForeground());
                g.drawString(Long.toString(count), 95 + width, y + 13);
            }
        }
    }
}
