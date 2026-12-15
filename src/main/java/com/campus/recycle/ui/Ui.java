package com.campus.recycle.ui;

import com.campus.recycle.entity.PageResult;
import com.campus.recycle.entity.enums.ItemStatus;
import com.campus.recycle.entity.enums.TradeType;
import java.awt.*;
import java.awt.event.*;
import java.util.List;
import java.util.function.*;
import javax.swing.*;
import javax.swing.table.AbstractTableModel;

final class Ui {
    static final int PAGE_SIZE = 20;
    static final Color GREEN = new Color(28, 91, 66);
    private Ui() {}

    record Choice<T>(String label, T value) {
        @Override public String toString() { return label; }
    }

    static <T> T value(JComboBox<Choice<T>> box) {
        return box.getItemAt(box.getSelectedIndex()).value();
    }

    @SafeVarargs static <T> JComboBox<Choice<T>> choices(Choice<T>... choices) {
        JComboBox<Choice<T>> box = new JComboBox<>();
        for (Choice<T> choice : choices) box.addItem(choice);
        return box;
    }

    static JLabel heading(String title) {
        JLabel label = new JLabel(title);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 21f));
        label.setForeground(GREEN);
        return label;
    }

    static JPanel row(Component... controls) {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 5));
        for (Component control : controls) panel.add(control);
        return panel;
    }

    static JPanel page(String title, Component toolbar, Component body, Component footer) {
        JPanel page = new JPanel(new BorderLayout(0, 8));
        page.setBorder(BorderFactory.createEmptyBorder(12, 14, 10, 14));
        JPanel top = new JPanel(new BorderLayout());
        top.add(heading(title), BorderLayout.NORTH);
        if (toolbar != null) top.add(toolbar, BorderLayout.CENTER);
        page.add(top, BorderLayout.NORTH);
        page.add(body, BorderLayout.CENTER);
        if (footer != null) page.add(footer, BorderLayout.SOUTH);
        return page;
    }

    static JPanel form(Object... fields) {
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.NORTHWEST;
        for (int i = 0; i < fields.length; i += 2) {
            c.gridy = i / 2; c.gridx = 0; c.weightx = 0; c.fill = GridBagConstraints.NONE;
            JLabel label = new JLabel((String) fields[i]);
            Component field = (Component) fields[i + 1];
            label.setLabelFor(field);
            panel.add(label, c);
            c.gridx = 1; c.weightx = 1; c.fill = GridBagConstraints.HORIZONTAL;
            panel.add(field, c);
        }
        return panel;
    }

    static JTextArea area(String value, int rows) {
        JTextArea field = new JTextArea(value, rows, 28);
        field.setLineWrap(true);
        field.setWrapStyleWord(true);
        return field;
    }

    static String trade(TradeType type) { return type == TradeType.SALE ? "售卖" : "交换"; }

    static String itemStatus(ItemStatus state) {
        return switch (state) {
            case ON_SALE -> "在架";
            case OFF_SHELF -> "下架";
            case FLOWED -> "已流转";
        };
    }

    static Double number(JTextField input) {
        String text = input.getText().strip();
        if (text.isEmpty()) return null;
        try {
            if (!text.matches("[0-9]+(?:\\.[0-9]{1,2})?")) {
                throw new IllegalArgumentException("请填写非负价格，最多保留两位小数。");
            }
            double value = Double.parseDouble(text);
            if (Double.isFinite(value) && value >= 0) return value;
        } catch (NumberFormatException ignored) {
            // Present one field validation message.
        }
        throw new IllegalArgumentException("价格须为非负数字。");
    }

    static final class Grid<T> {
        private List<T> rows = List.of();
        private final AbstractTableModel model;
        final JTable table;
        final JScrollPane scroll;

        Grid(String[] headers, Function<T, Object[]> values) {
            model = new AbstractTableModel() {
                @Override public int getRowCount() { return rows.size(); }
                @Override public int getColumnCount() { return headers.length; }
                @Override public String getColumnName(int c) { return headers[c]; }
                @Override public Object getValueAt(int r, int c) { return values.apply(rows.get(r))[c]; }
            };
            table = new JTable(model) {
                @Override public String getToolTipText(MouseEvent event) {
                    int row = rowAtPoint(event.getPoint()), column = columnAtPoint(event.getPoint());
                    if (row < 0 || column < 0) return null;
                    String value = java.util.Objects.toString(getValueAt(row, column), "");
                    if (getFontMetrics(getFont()).stringWidth(value) < getColumnModel().getColumn(column).getWidth()
                            && !value.contains("\n")) return null;
                    return "<html><div style='width:260px'>" + value.replace("&", "&amp;")
                            .replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>") + "</div></html>";
                }
            };
            table.setToolTipText("");
            var renderer = new javax.swing.table.DefaultTableCellRenderer();
            renderer.putClientProperty("html.disable", true);
            table.setDefaultRenderer(Object.class, renderer);
            table.setRowHeight(27);
            table.setFillsViewportHeight(true);
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            scroll = new JScrollPane(table);
        }

        void set(List<T> rows) {
            this.rows = List.copyOf(rows);
            model.fireTableDataChanged();
            if (!rows.isEmpty()) table.setRowSelectionInterval(0, 0);
        }

        T selected() {
            int index = table.getSelectedRow();
            return index < 0 ? null : rows.get(table.convertRowIndexToModel(index));
        }

        void activate(Runnable action) {
            table.addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) {
                    if (e.getClickCount() == 2 && table.rowAtPoint(e.getPoint()) >= 0) action.run();
                }
            });
        }
    }

    static final class Pager {
        private final JLabel status = new JLabel("等待加载");
        private final JButton previous;
        private final JButton next;
        private int page = 1;
        private int totalPages = 0;
        final JPanel panel;

        Pager(Desktop desktop, IntConsumer open) {
            previous = desktop.button("上一页", () -> open.accept(page - 1));
            next = desktop.button("下一页", () -> open.accept(page + 1));
            previous.setEnabled(false);
            next.setEnabled(false);
            panel = row(previous, status, next);
        }

        int current() { return page; }

        void show(PageResult<?> result) {
            page = result.getPageNo();
            totalPages = result.getTotalPages();
            status.setText(result.isEmpty() ? "没有符合条件的记录"
                    : "第 %d / %d 页 · 共 %d 条".formatted(page, totalPages, result.getTotal()));
            previous.setEnabled(page > 1);
            next.setEnabled(page < totalPages);
        }
    }
}
