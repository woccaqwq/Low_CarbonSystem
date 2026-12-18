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
    private final Metric inventory = new Metric("在架物品", "Package", Theme.BLUE),
            transactions = new Metric("成交数量", "ArrowLeftRight", Theme.ORANGE),
            carbon = new Metric("估算减排", "Leaf", Theme.GREEN);
    private final Metric credit;
    private final JButton export;
    private final JLabel savings = new JLabel();
    private final Ui.Grid<CountRow> categories = new Ui.Grid<>(headers("分类"), CountRow::columns);
    private final Ui.Grid<CountRow> months = new Ui.Grid<>(headers("月份"), CountRow::columns);
    private final Ui.Grid<ActiveUserStat> ranking = new Ui.Grid<>(
            new String[]{"用户", "信用", "成交参与", "发布数", "活跃度"},
            u -> new Object[]{u.getNickname(), u.getCreditScore(), u.getDealCount(), u.getPublishedItemCount(), u.getActivityScore()});
    private final MonthChart chart = new MonthChart(false), recent = new MonthChart(true);
    private final Distribution distribution = new Distribution();
    private StatReport report;

    ReportPage(Desktop desktop, boolean platform) {
        super(new BorderLayout());
        this.desktop = desktop;
        this.platform = platform;
        credit = new Metric(platform ? "注册用户" : "我的信用", platform ? "Users" : "BadgeCheck", new Color(0x9684cf));
        JPanel metrics = new JPanel(new GridLayout(1, 4, 12, 0));
        for (Metric card : List.of(inventory, transactions, credit, carbon)) metrics.add(card);
        JPanel top = new JPanel(new BorderLayout(0, 12));
        export = desktop.button("导出 CSV", this::export);
        Theme.symbol(export, "Download");
        from.setColumns(8);
        to.setColumns(8);
        for (JTextField date : List.of(from, to)) {
            date.putClientProperty("JTextField.placeholderText", "yyyy-MM-dd");
            date.addActionListener(e -> desktop.invoke(this::refresh));
        }
        top.add(Ui.pair(Ui.row(from, new JLabel("至"), to, desktop.button("生成报表", this::refresh)), export), BorderLayout.NORTH);
        top.add(metrics, BorderLayout.CENTER);
        JTabbedPane tabs = new JTabbedPane();
        JPanel overview = new JPanel(new GridLayout(1, 2, 14, 0));
        overview.setBorder(Theme.pad(10, 0, 0, 0));
        overview.add(recent);
        overview.add(distribution);
        tabs.add("概览", overview);
        tabs.add("分类明细", categories.scroll);
        tabs.add("月度明细", months.scroll);
        tabs.add("月度成交图", Ui.scroll(chart));
        if (platform) {
            JPanel rank = new JPanel(new BorderLayout());
            rank.add(Ui.row(new JLabel("按报表日期排行，留空为累计。活跃度 = 2 × 成交参与 + 发布数")), BorderLayout.NORTH);
            rank.add(ranking.scroll);
            tabs.add("活跃用户", rank);
        }
        savings.setForeground(Theme.MUTED);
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
                Ui.row(savings)), BorderLayout.CENTER);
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
        inventory.set(counts.getOnSaleItemCount(), "已流转 " + counts.getFlowedItemCount() + " 件");
        transactions.set(counts.getDealFlowCount(), "待确认 " + counts.getPendingFlowCount() + " 笔");
        if (platform) credit.set(overview.getUserCount(),
                String.format(Locale.ROOT, "平均信用 %.1f", overview.getAverageCreditScore()));
        else credit.set(desktop.app().currentUser().orElseThrow().getCreditScore(), "当前信用分");
        carbon.set(String.format(Locale.ROOT, "%.2f", report.getCo2SavedKg()), "单位 kg CO2");
        savings.setText(report.getEstimatedSavings().map(amount -> "节约估算 ¥" + amount.toPlainString()
                + "（课程示例，口径待确认）").orElse("节约金额系数待小组确认，暂不估算。"));
        categories.set(report.getCategories().stream().map(c -> new CountRow(c.getCategoryName(), c.getCounts())).toList());
        months.set(report.getMonths().stream().map(m -> new CountRow(m.getMonth().toString(), m.getCounts())).toList());
        ranking.set(data.rank());
        chart.setMonths(report.getMonths());
        recent.setMonths(report.getMonths());
        distribution.set(report.getCategories());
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

    private static final class Metric extends JPanel {
        private final JLabel amount = Theme.label("—", 25, Theme.INK, true);
        private final JLabel description = Theme.label(" ", 12, Theme.MUTED, false);

        Metric(String label, String key, Color color) {
            super(new BorderLayout());
            JPanel panel = Theme.surface(new BorderLayout(0, 3));
            panel.setBorder(Theme.pad(12, 14, 12, 14));
            JLabel icon = new JLabel(Theme.icon(key, 21));
            icon.setForeground(color);
            panel.add(Ui.pair(Theme.label(label, 14, Theme.MUTED, false), icon), BorderLayout.NORTH);
            panel.add(amount);
            panel.add(description, BorderLayout.SOUTH);
            add(panel);
        }

        void set(Object number, String summary) {
            amount.setText(number.toString());
            amount.setToolTipText(number.toString());
            description.setText(summary);
        }
    }

    private abstract static class Chart extends JPanel {
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(Color.WHITE);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 26, 26);
                g.setColor(Theme.INK);
                g.setFont(getFont().deriveFont(Font.BOLD, 16f));
                plot(g, getWidth(), getHeight());
            } finally { g.dispose(); }
        }

        abstract void plot(Graphics2D g, int w, int h);

        void center(Graphics2D g, String text, int x, int y) {
            g.drawString(text, x-g.getFontMetrics().stringWidth(text)/2, y);
        }
    }

    private static final class MonthChart extends Chart implements Scrollable {
        private List<MonthStat> months = List.of();
        private final boolean preview;
        MonthChart(boolean preview) { this.preview = preview; }
        void setMonths(List<MonthStat> values) {
            months = values;
            revalidate();
            repaint();
        }

        @Override public Dimension getPreferredSize() { return new Dimension(44 + 72 * months.size(), 150); }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 72; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return Math.max(72, r.width - 72); }
        @Override public boolean getScrollableTracksViewportWidth() { return getParent().getWidth() > getPreferredSize().width; }
        @Override public boolean getScrollableTracksViewportHeight() { return true; }

        @Override void plot(Graphics2D g, int w, int h) {
            int start = preview ? Math.max(0, months.size() - 6) : 0;
            List<MonthStat> visible = months.subList(start, months.size());
            g.drawString("月度成交趋势", 18, 30);
            g.setFont(getFont().deriveFont(12f));
            g.setColor(Theme.MUTED);
            if (visible.isEmpty()) { center(g, "暂无月度记录", w/2, h/2); return; }
            if (preview) g.drawString(visible.get(0).getMonth() + " 至 " + visible.get(visible.size()-1).getMonth(), w-145, 30);
            long max = Math.max(1, visible.stream().mapToLong(m -> m.getCounts().getDealFlowCount()).max().orElse(1));
            int base = h - 38, range = Math.max(10, base-67);
            for (int j = 0; j <= 4; j++) {
                g.setColor(Theme.LINE);
                int y = base-range*j/4;
                g.drawLine(16, y, w-16, y);
            }
            for (int i = 0; i < visible.size(); i++) {
                MonthStat month = visible.get(i);
                long count = month.getCounts().getDealFlowCount();
                int height = (int)Math.round((double)count / max * range);
                int x = 16 + (2*i+1)*(w-32)/(visible.size()*2);
                int width = Math.min(44, (w-32)/visible.size()/2);
                g.setColor(i == visible.size()-1 ? Theme.BLUE : new Color(0xaeb8f5));
                g.fillRoundRect(x-width/2, base-height, width, height, 8, 8);
                g.setColor(Theme.INK);
                center(g, Long.toString(count), x, base-height-7);
                g.setColor(Theme.MUTED);
                center(g, preview ? month.getMonth().getMonthValue()+"月" : month.getMonth().toString(), x, base+21);
            }
        }
    }

    private static final class Distribution extends Chart {
        private static final Color[] PALETTE = {Theme.BLUE, Theme.ORANGE, Theme.GREEN, new Color(0xa096d7), new Color(0xecc06e)};
        private final String[] names = new String[5];
        private final long[] values = new long[5];
        private long total;

        void set(List<CategoryStat> categories) {
            java.util.Arrays.fill(values, 0);
            total = 0;
            List<CategoryStat> sorted = categories.stream().filter(c -> c.getCounts().getDealFlowCount() > 0)
                    .sorted(java.util.Comparator.comparingLong((CategoryStat c) -> c.getCounts().getDealFlowCount()).reversed())
                    .toList();
            for (int i = 0; i < sorted.size(); i++) {
                int slot = Math.min(i, 4);
                CategoryStat c = sorted.get(i);
                names[slot] = i >= 4 && sorted.size() > 5 ? "其他" : c.getCategoryName();
                values[slot] += c.getCounts().getDealFlowCount();
                total += c.getCounts().getDealFlowCount();
            }
            repaint();
        }

        @Override void plot(Graphics2D g, int w, int h) {
            g.drawString("分类成交分布", 18, 30);
            int d = Math.max(50, Math.min(202, Math.min(w/2-24, h-62)));
            int x = w/4, y = h/2 + 15;
            g.setColor(Theme.LINE);
            g.fillOval(x-d/2, y-d/2, d, d);
            g.setFont(getFont().deriveFont(13f));
            long cumulative = 0;
            int angle = 0;
            int step = Math.min(34, (h-44)/5);
            if (total == 0) centerEmpty(g, w, y);
            int length = 0;
            while (length < 5 && values[length] != 0) length++;
            for (int i = 0; i < 5 && values[i] > 0; i++) {
                cumulative += values[i];
                int end = (int)Math.round(360.0*cumulative/total);
                g.setColor(PALETTE[i]);
                g.fillArc(x-d/2, y-d/2, d, d, 90-angle, angle-end);
                angle = end;
                int baseline = y + (2*i-length+1)*step/2 + 6;
                g.fillRoundRect(w/2, baseline-10, 10, 10, 3, 3);
                g.setColor(Theme.INK);
                String name = names[i];
                if (g.getFontMetrics().stringWidth(name) > w/2-68)
                    name = name.substring(0, Math.min(name.length(), Math.max(2, (w/2-86)/13))) + "…";
                g.drawString(name, w/2+17, baseline);
                center(g, Long.toString(values[i]), w-25, baseline);
            }
            g.setColor(Color.WHITE);
            g.fillOval(x-d*36/100, y-d*36/100, d*72/100, d*72/100);
            g.setColor(Theme.INK);
            g.setFont(getFont().deriveFont(Font.BOLD, 22f));
            center(g, Long.toString(total), x, y+7);
        }

        private void centerEmpty(Graphics2D g, int w, int y) {
            g.setColor(Theme.MUTED);
            center(g, "暂无成交", w*3/4, y+5);
        }
    }
}
