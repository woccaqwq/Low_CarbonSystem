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
        return Theme.label(title, 25, Theme.INK, true);
    }

    static JPanel row(Component... controls) {
        JPanel panel = Theme.clear(new FlowLayout(FlowLayout.LEADING, 6, 2));
        for (Component control : controls) panel.add(control);
        return panel;
    }

    static JPanel page(String title, Component toolbar, Component body, Component footer) {
        JPanel page = new JPanel(new BorderLayout(0, 12));
        page.setBorder(BorderFactory.createEmptyBorder(18, 22, 10, 22));
        JPanel top = Theme.clear(new BorderLayout(0, 12));
        top.add(heading(title), BorderLayout.NORTH);
        if (toolbar != null) top.add(toolbar, BorderLayout.CENTER);
        page.add(top, BorderLayout.NORTH);
        page.add(body, BorderLayout.CENTER);
        if (footer != null) page.add(footer, BorderLayout.SOUTH);
        return page;
    }

    static JPanel pair(Component left, Component right) {
        JPanel panel = Theme.clear(new BorderLayout(8, 0));
        panel.add(left, BorderLayout.CENTER);
        panel.add(right, BorderLayout.EAST);
        return panel;
    }

    static JPanel form(Object... fields) {
        JPanel panel = Theme.clear(new GridBagLayout());
        panel.setBorder(Theme.pad(8, 8, 8, 8));
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.gridx = 0;
        for (int i = 0; i < fields.length; i += 2) {
            JLabel label = Theme.label((String) fields[i], 13, Theme.INK, false);
            Component field = (Component) fields[i + 1];
            label.setLabelFor(field);
            c.gridy = i;
            c.insets = new Insets(6, 0, 4, 0);
            panel.add(label, c);
            c.gridy++;
            c.insets = new Insets(0, 0, 4, 0);
            panel.add(field, c);
        }
        Dimension pref = panel.getPreferredSize();
        panel.setPreferredSize(new Dimension(Math.max(344, pref.width), pref.height));
        return panel;
    }

    static JScrollPane scroll(Component content) {
        JScrollPane scroll = new JScrollPane(content);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        scroll.getViewport().setBackground(Theme.BG);
        return scroll;
    }

    /** 由视口宽度决定列数，不足一行时保留正常卡宽。 */
    static final class Feed extends JPanel implements Scrollable {
        private final int height;
        private final int maxColumns;
        Feed(int height, int maxColumns) {
            super(null);
            this.height = height;
            this.maxColumns = maxColumns;
        }
        private int columns() {
            return Math.max(1, Math.min(maxColumns, (getWidth() + 16) / 218));
        }
        private int rowHeight() {
            if (maxColumns == 1 || getParent() == null) return height;
            return Math.max(height, Math.min(320, (getParent().getHeight() - 18) / 2));
        }
        @Override public Dimension getPreferredSize() {
            int lines = (getComponentCount() + columns() - 1) / columns();
            return new Dimension(0, Math.max(0, lines * (rowHeight() + 16) - 16));
        }
        @Override public void doLayout() {
            int cols = columns();
            for (int i = 0; i < getComponentCount(); i++) {
                int x = i % cols, w = getWidth() + 16;
                getComponent(i).setBounds(x * w / cols, i / cols * (rowHeight() + 16),
                        (x+1)*w/cols - x*w/cols - 16, rowHeight());
            }
        }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 28; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return Math.max(28, r.height - 28); }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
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

    static String actionName(String code) {
        return switch (code) {
            case "USER_LOGIN" -> "用户登录";
            case "ADMIN_LOGIN" -> "管理员登录";
            case "USER_REGISTER" -> "用户注册";
            case "PASSWORD_CHANGE" -> "修改密码";
            case "ITEM_PUBLISH" -> "发布物品";
            case "ITEM_UPDATE" -> "编辑物品";
            case "ITEM_OFFLINE" -> "下架物品";
            case "FLOW_REQUEST" -> "发起意向";
            case "FLOW_CONFIRM" -> "确认成交";
            case "FLOW_CANCEL" -> "取消意向";
            case "REVIEW_SUBMIT" -> "提交评价";
            case "ADMIN_OFFLINE" -> "违规下架";
            case "ADMIN_TOGGLE_USER" -> "启用或禁用用户";
            case "CATEGORY_CREATE" -> "新增分类";
            case "CATEGORY_UPDATE" -> "编辑分类";
            case "CATEGORY_TOGGLE" -> "启用或停用分类";
            case "CATEGORY_DELETE" -> "删除分类";
            default -> code;
        };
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
                    if ("动作".equals(getColumnName(column))) return value;
                    if (getFontMetrics(getFont()).stringWidth(value) + 18 < getColumnModel().getColumn(column).getWidth()
                            && !value.contains("\n")) return null;
                    return "<html><div style='width:260px'>" + value.replace("&", "&amp;")
                            .replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>") + "</div></html>";
                }
            };
            table.setToolTipText("");
            var renderer = new javax.swing.table.DefaultTableCellRenderer() {
                @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean active,
                                                                         boolean focus, int r, int c) {
                    super.getTableCellRendererComponent(t, v, active, focus, r, c);
                    setBorder(Theme.pad(0, 9, 0, 7));
                    String name = t.getColumnName(c);
                    setForeground(Theme.INK);
                    if (v instanceof java.time.LocalDateTime date)
                        setText(date.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
                    if (name.equals("动作")) setText(actionName(String.valueOf(v)));
                    if (name.equals("状态")) setForeground(switch (String.valueOf(v)) {
                        case "启用", "在架", "已成交" -> new Color(0x377454);
                        case "停用", "禁用", "下架", "已取消" -> Theme.RED;
                        default -> Theme.BLUE;
                    });
                    if (name.startsWith("参考价")) setForeground(new Color(0xc15f28));
                    return this;
                }
            };
            renderer.putClientProperty("html.disable", true);
            table.setDefaultRenderer(Object.class, renderer);
            table.setRowHeight(45);
            table.setShowGrid(false);
            table.setShowHorizontalLines(true);
            table.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
            for (int i = 0; i < headers.length; i++) {
                int width = switch (headers[i]) {
                    case "物品", "详情", "内容" -> 210;
                    case "时间", "发起时间", "完成时间" -> 168;
                    case "分类", "用户名", "名称", "操作人", "动作" -> 125;
                    default -> 88;
                };
                table.getColumnModel().getColumn(i).setPreferredWidth(width);
            }
            table.setFillsViewportHeight(true);
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            scroll = new JScrollPane(table);
            scroll.getViewport().setBackground(Color.WHITE);
            scroll.putClientProperty("FlatLaf.style", "arc: 20");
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
            previous.setMargin(new Insets(4, 8, 4, 8));
            next.setMargin(new Insets(4, 8, 4, 8));
            previous.setEnabled(false);
            next.setEnabled(false);
            status.setForeground(Theme.MUTED);
            status.setFont(status.getFont().deriveFont(12f));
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
