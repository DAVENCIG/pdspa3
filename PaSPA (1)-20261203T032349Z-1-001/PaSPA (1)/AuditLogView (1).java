import java.awt.*;
import java.io.File;
import java.io.FileWriter;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;

/** Read-only audit history with filters and CSV export. */
final class AuditLogView {
    private AuditLogView() {}
    private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a");
    private static Runnable refreshCurrent = () -> {};

    static void refresh() { refreshCurrent.run(); }

    static void ensureTable() {
        try (Connection c = DatabaseManager.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS audit_log (id BIGINT AUTO_INCREMENT PRIMARY KEY, logged_at DATETIME NOT NULL, actor VARCHAR(150), action VARCHAR(80), module VARCHAR(80), client_name VARCHAR(200), record_id VARCHAR(100), details TEXT, INDEX idx_audit_at(logged_at), INDEX idx_audit_module(module))");
        } catch (SQLException e) {
            System.err.println("Unable to initialize audit log: " + e.getMessage());
        }
    }

    static void record(String actor, String action, String module, String client, String recordId, String details) {
        try (Connection c = DatabaseManager.getConnection(); PreparedStatement p = c.prepareStatement(
            "INSERT INTO audit_log(logged_at,actor,action,module,client_name,record_id,details) VALUES(NOW(),?,?,?,?,?,?)")) {
            p.setString(1, blank(actor)); p.setString(2, blank(action)); p.setString(3, blank(module));
            p.setString(4, blank(client)); p.setString(5, blank(recordId)); p.setString(6, blank(details)); p.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Unable to record audit event: " + e.getMessage());
        }
    }

    static JPanel create() {
        ensureTable();
        JPanel root = new JPanel(new BorderLayout(0, 14)); root.setOpaque(false);
        JPanel top = new JPanel(new BorderLayout(16, 0)); top.setOpaque(false);
        JPanel title = new JPanel(); title.setOpaque(false); title.setLayout(new BoxLayout(title, BoxLayout.Y_AXIS));
        title.add(UiKit.label("Activity Logs / Audit Logs", Font.BOLD, 24, UiKit.TEXT));
        title.add(Box.createVerticalStrut(4)); title.add(UiKit.label("Every action in SARMS is recorded automatically. Historical records are read-only.", Font.PLAIN, 13, UiKit.MUTED));
        JButton export = UiKit.outlineButton("Export CSV"); top.add(title, BorderLayout.WEST); top.add(export, BorderLayout.EAST); root.add(top, BorderLayout.NORTH);

        UiKit.RoundedPanel filterCard = UiKit.card(new BorderLayout());
        JPanel filters = new JPanel(new GridLayout(1, 7, 8, 0)); filters.setOpaque(false);
        JComboBox<String> account = new JComboBox<>(new String[] {"All accounts"});
        JComboBox<String> module = new JComboBox<>(new String[] {"All modules"});
        JComboBox<String> action = new JComboBox<>(new String[] {"All actions"});
        JTextField from = new UiKit.HintTextField("mm/dd/yyyy"), to = new UiKit.HintTextField("mm/dd/yyyy");
        JTextField client = new UiKit.HintTextField("Name or ID"), search = new UiKit.HintTextField("Search details");
        filters.add(labeled("Account", account)); filters.add(labeled("Module", module)); filters.add(labeled("Action type", action));
        filters.add(labeled("From", from)); filters.add(labeled("To", to)); filters.add(labeled("Client / Record", client)); filters.add(labeled("Search", search));
        JPanel filterRow = new JPanel(new BorderLayout(8, 0)); filterRow.setOpaque(false); filterRow.add(filters, BorderLayout.CENTER);
        JButton reset = UiKit.outlineButton("Reset"); filterRow.add(reset, BorderLayout.EAST); filterCard.add(filterRow, BorderLayout.CENTER);

        UiKit.RoundedPanel tableCard = UiKit.card(new BorderLayout(0, 12));
        JPanel tableHeading = new JPanel(new BorderLayout()); tableHeading.setOpaque(false);
        JLabel count = UiKit.label("0 entries", Font.BOLD, 16, UiKit.TEXT);
        JPanel tableNote = new JPanel(); tableNote.setOpaque(false); tableNote.setLayout(new BoxLayout(tableNote, BoxLayout.Y_AXIS));
        tableNote.add(count); tableNote.add(Box.createVerticalStrut(4)); tableNote.add(UiKit.label("Read-only · export only", Font.PLAIN, 12, UiKit.MUTED));
        tableHeading.add(tableNote, BorderLayout.WEST); tableCard.add(tableHeading, BorderLayout.NORTH);
        String[] columns = {"Date & Time", "Staff / Admin", "Action", "Module", "Client / Record", "Details"};
        DefaultTableModel model = new DefaultTableModel(columns, 0) { @Override public boolean isCellEditable(int r, int c) { return false; } };
        JTable table = new JTable(model); table.setRowHeight(48); table.setFont(UiKit.font(Font.PLAIN, 13)); table.setForeground(UiKit.TEXT); table.setGridColor(UiKit.BORDER); table.setShowVerticalLines(false); table.setFillsViewportHeight(true);
        table.getTableHeader().setFont(UiKit.font(Font.BOLD, 12)); table.getTableHeader().setBackground(new Color(255, 249, 225)); table.getTableHeader().setForeground(UiKit.TEXT); table.getTableHeader().setPreferredSize(new Dimension(1, 38));
        table.getColumnModel().getColumn(4).setCellRenderer(new javax.swing.table.DefaultTableCellRenderer() {
            @Override public void setValue(Object value) {
                String text = value == null ? "" : value.toString();
                setText("<html>" + UiKit.esc(text).replace("\n", "<br><span style='color:#5C5446'>") + (text.contains("\n") ? "</span>" : "") + "</html>");
            }
        });
        table.getColumnModel().getColumn(2).setCellRenderer(new javax.swing.table.DefaultTableCellRenderer() {
            @Override public void setValue(Object value) {
                String text=value==null?"":value.toString(); setText("<html><b>"+UiKit.esc(text)+"</b></html>");
                String lower=text.toLowerCase(); setForeground(lower.contains("failed")||lower.contains("void")||lower.contains("reject")||lower.contains("deactivat")?new Color(185,28,28):UiKit.GOLD_TEXT);
            }
        });
        table.getColumnModel().getColumn(0).setPreferredWidth(155); table.getColumnModel().getColumn(1).setPreferredWidth(145); table.getColumnModel().getColumn(2).setPreferredWidth(130); table.getColumnModel().getColumn(3).setPreferredWidth(130); table.getColumnModel().getColumn(4).setPreferredWidth(210); table.getColumnModel().getColumn(5).setPreferredWidth(420);
        JScrollPane tableScroll = UiKit.plainScroll(table); tableCard.add(tableScroll, BorderLayout.CENTER);
        JPanel body = new JPanel(new BorderLayout(0, 12)); body.setOpaque(false); body.add(filterCard, BorderLayout.NORTH); body.add(tableCard, BorderLayout.CENTER); root.add(body, BorderLayout.CENTER);

        List<Entry> entries = readEntries();
        fillFilters(entries, account, module, action);
        Runnable render = () -> {
            model.setRowCount(0); int shown = 0;
            LocalDate start = parseDate(from.getText()), end = parseDate(to.getText());
            String wantedUser = selected(account, "All accounts"), wantedModule = selected(module, "All modules"), wantedAction = selected(action, "All actions");
            String clientQuery = client.getText().trim().toLowerCase(), words = search.getText().trim().toLowerCase();
            for (Entry entry : entries) {
                if (!wantedUser.isEmpty() && !wantedUser.equals(entry.actor)) continue;
                if (!wantedModule.isEmpty() && !wantedModule.equals(entry.module)) continue;
                if (!wantedAction.isEmpty() && !wantedAction.equals(entry.action)) continue;
                if (start != null && entry.at.toLocalDate().isBefore(start)) continue;
                if (end != null && entry.at.toLocalDate().isAfter(end)) continue;
                String identity = (entry.client + " " + entry.recordId).toLowerCase();
                if (!clientQuery.isEmpty() && !identity.contains(clientQuery)) continue;
                String all = (entry.action + " " + entry.module + " " + entry.details + " " + identity).toLowerCase();
                if (!words.isEmpty() && !all.contains(words)) continue;
                model.addRow(new Object[] {entry.at.format(DISPLAY_TIME), entry.actor.isBlank() ? "—" : entry.actor,
                    entry.action, entry.module, identityCell(entry), entry.details}); shown++;
            }
            count.setText(shown + (shown == 1 ? " entry" : " entries"));
        };
        account.addActionListener(e -> render.run()); module.addActionListener(e -> render.run()); action.addActionListener(e -> render.run());
        DocumentListener change = new DocumentListener() { public void insertUpdate(DocumentEvent e){render.run();} public void removeUpdate(DocumentEvent e){render.run();} public void changedUpdate(DocumentEvent e){render.run();} };
        for (JTextField field : new JTextField[] {from,to,client,search}) field.getDocument().addDocumentListener(change);
        reset.addActionListener(e -> { account.setSelectedIndex(0); module.setSelectedIndex(0); action.setSelectedIndex(0); from.setText(""); to.setText(""); client.setText(""); search.setText(""); });
        export.addActionListener(e -> exportCsv(root, model));
        refreshCurrent = () -> {
            String oldUser=selected(account,"All accounts"), oldModule=selected(module,"All modules"), oldAction=selected(action,"All actions");
            entries.clear(); entries.addAll(readEntries()); fillFilters(entries, account, module, action);
            account.setSelectedItem(oldUser.isBlank()?"All accounts":oldUser); module.setSelectedItem(oldModule.isBlank()?"All modules":oldModule); action.setSelectedItem(oldAction.isBlank()?"All actions":oldAction);
            render.run();
        };
        render.run();
        return root;
    }

    private static List<Entry> readEntries() {
        List<Entry> result = new ArrayList<>();
        try (Connection c = DatabaseManager.getConnection(); Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT logged_at,actor,action,module,client_name,record_id,details FROM audit_log ORDER BY id DESC LIMIT 1000")) {
            while (r.next()) { java.sql.Timestamp at = r.getTimestamp(1); if (at == null) continue; result.add(new Entry(at.toLocalDateTime(), safe(r.getString(2)), safe(r.getString(3)), safe(r.getString(4)), safe(r.getString(5)), safe(r.getString(6)), safe(r.getString(7)))); }
        } catch (SQLException e) { System.err.println("Unable to read audit log: " + e.getMessage()); }
        return result;
    }

    private static void fillFilters(List<Entry> rows, JComboBox<String> users, JComboBox<String> modules, JComboBox<String> actions) {
        users.removeAllItems(); modules.removeAllItems(); actions.removeAllItems();
        users.addItem("All accounts"); modules.addItem("All modules"); actions.addItem("All actions");
        java.util.TreeSet<String> distinctUsers = new java.util.TreeSet<>(), distinctModules = new java.util.TreeSet<>(), distinctActions = new java.util.TreeSet<>();
        for (Entry e : rows) { if (!e.actor.isBlank()) distinctUsers.add(e.actor); if (!e.module.isBlank()) distinctModules.add(e.module); if (!e.action.isBlank()) distinctActions.add(e.action); }
        distinctUsers.forEach(users::addItem); distinctModules.forEach(modules::addItem); distinctActions.forEach(actions::addItem);
    }

    private static JPanel labeled(String label, JComponent field) {
        JPanel p = new JPanel(new BorderLayout(0, 6)); p.setOpaque(false); p.add(UiKit.label(label, Font.BOLD, 12, UiKit.TEXT), BorderLayout.NORTH);
        field.setFont(UiKit.font(Font.PLAIN, 13)); field.setBorder(BorderFactory.createCompoundBorder(UiKit.inputBorder(), BorderFactory.createEmptyBorder(6, 8, 6, 8))); p.add(field, BorderLayout.CENTER); return p;
    }

    private static String identityCell(Entry e) {
        String value = e.client.isBlank() ? "—" : e.client;
        return e.recordId.isBlank() ? value : value + "\n" + e.recordId;
    }

    private static LocalDate parseDate(String text) {
        if (text == null || text.isBlank()) return null;
        try { return LocalDate.parse(text.trim(), DateTimeFormatter.ofPattern("M/d/uuuu")); } catch (Exception ignored) { return null; }
    }

    private static String selected(JComboBox<String> box, String all) { Object v = box.getSelectedItem(); return v == null || all.equals(v) ? "" : v.toString(); }
    private static String safe(String v) { return v == null ? "" : v; }
    private static String blank(String v) { return v == null ? "" : v; }

    private static void exportCsv(Component owner, DefaultTableModel model) {
        if (model.getRowCount() == 0) { JOptionPane.showMessageDialog(owner, "There are no entries to export.", "Export CSV", JOptionPane.INFORMATION_MESSAGE); return; }
        JFileChooser chooser = new JFileChooser(); chooser.setDialogTitle("Export Activity Logs"); chooser.setSelectedFile(new File("paspa_activity_logs.csv"));
        if (chooser.showSaveDialog(owner) != JFileChooser.APPROVE_OPTION) return;
        File file = chooser.getSelectedFile(); if (!file.getName().toLowerCase().endsWith(".csv")) file = new File(file.getParentFile(), file.getName()+".csv");
        try (FileWriter writer = new FileWriter(file)) {
            for (int c=0;c<model.getColumnCount();c++) { if(c>0)writer.write(","); writer.write(csv(model.getColumnName(c))); } writer.write("\n");
            for(int r=0;r<model.getRowCount();r++){for(int c=0;c<model.getColumnCount();c++){if(c>0)writer.write(",");writer.write(csv(String.valueOf(model.getValueAt(r,c))));}writer.write("\n");}
            JOptionPane.showMessageDialog(owner,"Activity logs exported.","Export CSV",JOptionPane.INFORMATION_MESSAGE);
        } catch(Exception e){JOptionPane.showMessageDialog(owner,"Could not export activity logs: "+e.getMessage(),"Export CSV",JOptionPane.ERROR_MESSAGE);}
    }

    private static String csv(String value) { return "\"" + value.replace("\"","\"\"") + "\""; }

    private static final class Entry {
        final LocalDateTime at; final String actor, action, module, client, recordId, details;
        Entry(LocalDateTime at,String actor,String action,String module,String client,String recordId,String details){this.at=at;this.actor=actor;this.action=action;this.module=module;this.client=client;this.recordId=recordId;this.details=details;}
    }
}
