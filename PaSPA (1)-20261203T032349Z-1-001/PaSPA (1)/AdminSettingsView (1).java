import java.awt.*;
import java.io.File;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/** Admin-only service and parish configuration screens. */
final class AdminSettingsView {
    private static final String[] CATEGORIES = {"— none —", "Wedding Mass", "Funeral Mass", "Fiesta Mass", "Holy Mass", "Barangay Mass"};
    private static final String[] DURATIONS = {"15 minutes", "30 minutes", "45 minutes", "60 minutes", "90 minutes", "120 minutes"};
    private final java.util.function.Supplier<String> currentUser;
    private final Runnable afterSettingsSaved;
    private final List<Service> services = new ArrayList<>();
    private JPanel serviceRows;
    private Service selected;
    private JTextField serviceName, fee;
    private JTextArea description;
    private UiKit.ToggleSwitch printing, active, schedulable, appointment;
    private JComboBox<String> duration, category;
    private JPanel serviceEditor;
    private JLabel serviceStatus;
    private JLabel serviceTitle;
    private JLabel backupLabel;
    private volatile boolean automaticBackupRunning;

    AdminSettingsView(java.util.function.Supplier<String> currentUser, Runnable afterSettingsSaved) {
        this.currentUser = currentUser;
        this.afterSettingsSaved = afterSettingsSaved;
        ensureTables();
        javax.swing.Timer automaticBackups = new javax.swing.Timer(60_000, e -> checkAutomaticBackup());
        automaticBackups.start();
    }

    JPanel serviceConfiguration() {
        JPanel root = page("Service Configuration", "Fees, printing and scheduling rules for each parish service.");
        JPanel content = new JPanel(new GridBagLayout());
        content.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = 0; c.fill = GridBagConstraints.BOTH; c.weighty = 1; c.insets = new Insets(0, 0, 0, 14);
        c.gridx = 0; c.weightx = .21; content.add(buildServiceList(), c);
        c.gridx = 1; c.weightx = .79; c.insets = new Insets(0, 0, 0, 0); content.add(buildServiceEditor(), c);
        root.add(content, BorderLayout.CENTER);
        reloadServices();
        return root;
    }

    private JPanel buildServiceList() {
        UiKit.RoundedPanel card = UiKit.card(new BorderLayout());
        serviceRows = new JPanel(); serviceRows.setOpaque(false); serviceRows.setLayout(new BoxLayout(serviceRows, BoxLayout.Y_AXIS));
        JScrollPane scroll = new JScrollPane(serviceRows);
        scroll.setBorder(BorderFactory.createEmptyBorder()); scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getViewport().setBackground(Color.WHITE); scroll.setOpaque(false);
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildServiceEditor() {
        serviceEditor = new JPanel(new BorderLayout(0, 12)); serviceEditor.setOpaque(false);
        UiKit.RoundedPanel card = UiKit.card(new BorderLayout(0, 12));
        JPanel heading = new JPanel(new BorderLayout(12, 0)); heading.setOpaque(false);
        JPanel title = new JPanel(); title.setOpaque(false); title.setLayout(new BoxLayout(title, BoxLayout.Y_AXIS));
        serviceTitle = UiKit.label("Select a service", Font.BOLD, 16, UiKit.TEXT);
        title.add(serviceTitle); title.add(Box.createVerticalStrut(4)); title.add(UiKit.label("Changes apply to new requests", Font.PLAIN, 12, UiKit.MUTED));
        heading.add(title, BorderLayout.WEST);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); buttons.setOpaque(false);
        JButton discard = UiKit.outlineButton("Discard"); JButton save = UiKit.primaryButton("Save");
        discard.addActionListener(e -> selectService(selected)); save.addActionListener(e -> saveService());
        buttons.add(discard); buttons.add(save); heading.add(buttons, BorderLayout.EAST);
        serviceStatus = UiKit.label(" ", Font.PLAIN, 12, UiKit.MUTED); buttons.add(serviceStatus);
        card.add(heading, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout()); form.setOpaque(false);
        serviceName = new JTextField(); fee = new JTextField(); description = new JTextArea(3, 20); description.setLineWrap(true); description.setWrapStyleWord(true);
        printing = new UiKit.ToggleSwitch(true); active = new UiKit.ToggleSwitch(true);
        schedulable = new UiKit.ToggleSwitch(true); appointment = new UiKit.ToggleSwitch(true);
        duration = new JComboBox<>(DURATIONS); category = new JComboBox<>(CATEGORIES);
        JPanel basic = new JPanel(new GridLayout(1, 2, 12, 0)); basic.setOpaque(false);
        basic.add(labeled("Service name", serviceName)); basic.add(labeled("Base fee (₱)  * required", fee));
        GridBagConstraints g = new GridBagConstraints(); g.gridx = 0; g.gridy = 0; g.gridwidth = 2; g.weightx = 1; g.fill = GridBagConstraints.HORIZONTAL; g.insets = new Insets(4, 0, 10, 0);
        form.add(basic, g);
        g.gridy++; form.add(labeled("Description", description), g);
        JPanel flags = new JPanel(new GridLayout(2, 2, 18, 12)); flags.setOpaque(false);
        flags.add(toggle(printing, "Requires Printing", "Uses an approved certificate template")); flags.add(toggle(active, "Active", "Inactive services cannot be requested"));
        flags.add(toggle(schedulable, "Is Schedulable", "Appears on the Calendar once approved")); flags.add(toggle(appointment, "Requires Appointment", "Client must request a preferred schedule"));
        g.gridy++; g.insets = new Insets(12, 0, 12, 0); form.add(flags, g);
        JPanel lower = new JPanel(new GridLayout(1, 2, 12, 0)); lower.setOpaque(false);
        lower.add(labeled("Default Duration", duration)); lower.add(labeled("Calendar Category", category));
        g.gridy++; g.insets = new Insets(0, 0, 0, 0); form.add(lower, g);
        card.add(form, BorderLayout.CENTER);
        serviceEditor.add(card, BorderLayout.CENTER);
        return serviceEditor;
    }

    private JPanel toggle(UiKit.ToggleSwitch check, String title, String help) {
        JPanel p = new JPanel(); p.setOpaque(false); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.add(UiKit.toggleWithState(check, title)); p.add(Box.createVerticalStrut(4)); p.add(UiKit.label(help, Font.PLAIN, 11, UiKit.MUTED)); return p;
    }

    private void reloadServices() {
        services.clear();
        try (Connection conn = DatabaseManager.getConnection(); Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT service_key, service_name, base_fee, description, requires_printing, active, schedulable, requires_appointment, duration_minutes, calendar_category FROM service_configs ORDER BY sort_order")) {
            while (rs.next()) services.add(new Service(rs.getString(1), rs.getString(2), rs.getDouble(3), rs.getString(4), rs.getBoolean(5), rs.getBoolean(6), rs.getBoolean(7), rs.getBoolean(8), rs.getInt(9), rs.getString(10)));
        } catch (SQLException e) { showError("Could not load service settings: " + e.getMessage()); }
        serviceRows.removeAll();
        for (Service s : services) {
            boolean isSelected = selected != null && selected.key.equals(s.key);
            JButton row = new JButton("<html><div style='width:205px'><b>" + UiKit.esc(s.name) + "</b> <span style='color:" + (s.active ? "#166534" : "#6B7280") + "'>● " + (s.active ? "Active" : "Inactive") + "</span><br><span style='color:#5C5446'>₱" + String.format("%.2f", s.fee) + " · " + s.duration + " min · " + UiKit.esc(s.category.isBlank() ? "document service" : s.category) + "</span></div></html>");
            row.setHorizontalAlignment(SwingConstants.LEFT); row.setFocusPainted(false); row.setContentAreaFilled(true); row.setBackground(isSelected ? new Color(255, 251, 231) : Color.WHITE);
            row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, isSelected ? 3 : 0, 1, 0, isSelected ? UiKit.GOLD_BRIGHT : UiKit.BORDER), BorderFactory.createEmptyBorder(10, 12, 10, 8)));
            row.putClientProperty("serviceKey", s.key); row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 70));
            row.addActionListener(e -> selectService(s)); serviceRows.add(row);
        }
        serviceRows.revalidate(); serviceRows.repaint();
        if (!services.isEmpty()) selectService(selected == null ? services.get(0) : findService(selected.key));
    }

    private Service findService(String key) { for (Service s : services) if (s.key.equals(key)) return s; return services.isEmpty() ? null : services.get(0); }

    private void selectService(Service s) {
        if (s == null) return; selected = s;
        for (Component component : serviceRows.getComponents()) {
            if (component instanceof JButton) {
                JButton row = (JButton) component;
                boolean chosen = s.key.equals(row.getClientProperty("serviceKey"));
                row.setBackground(chosen ? new Color(255, 251, 231) : Color.WHITE);
                row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, chosen ? 3 : 0, 1, 0, chosen ? UiKit.GOLD_BRIGHT : UiKit.BORDER), BorderFactory.createEmptyBorder(10, 12, 10, 8)));
            }
        }
        serviceTitle.setText(s.name);
        serviceName.setText(s.name); fee.setText(String.format("%.2f", s.fee)); description.setText(s.description);
        printing.setSelected(s.printing); active.setSelected(s.active); schedulable.setSelected(s.schedulable); appointment.setSelected(s.appointment);
        duration.setSelectedItem(Math.max(15, s.duration) + " minutes"); category.setSelectedItem(s.category.isBlank() ? CATEGORIES[0] : s.category);
        serviceStatus.setText(" ");
    }

    private void saveService() {
        if (selected == null) return;
        String name = serviceName.getText().trim(); double amount;
        try { amount = Double.parseDouble(fee.getText().trim()); if (amount < 0) throw new NumberFormatException(); }
        catch (NumberFormatException e) { showError("Enter a valid non-negative base fee."); fee.requestFocusInWindow(); return; }
        if (name.isBlank()) { showError("Service name is required."); serviceName.requestFocusInWindow(); return; }
        int mins = Integer.parseInt(((String) duration.getSelectedItem()).split(" ")[0]);
        String cat = (String) category.getSelectedItem(); if (CATEGORIES[0].equals(cat)) cat = "";
        String sql = "UPDATE service_configs SET service_name=?, base_fee=?, description=?, requires_printing=?, active=?, schedulable=?, requires_appointment=?, duration_minutes=?, calendar_category=? WHERE service_key=?";
        try (Connection conn = DatabaseManager.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name); ps.setDouble(2, amount); ps.setString(3, description.getText().trim()); ps.setBoolean(4, printing.isSelected()); ps.setBoolean(5, active.isSelected()); ps.setBoolean(6, schedulable.isSelected()); ps.setBoolean(7, appointment.isSelected()); ps.setInt(8, mins); ps.setString(9, cat); ps.setString(10, selected.key); ps.executeUpdate();
            AuditLogView.record(currentUser.get(), "Service Updated", "Service Configuration", name, selected.key, "Base fee set to ₱" + String.format("%.2f", amount) + ".");
            serviceStatus.setText("Saved"); reloadServices();
        } catch (SQLException e) { showError("Could not save service settings: " + e.getMessage()); }
    }

    JPanel systemSettings() {
        JPanel root = page("System Settings", "Parish profile, office hours, branding and data backup. Service fees and rules are in Service Configuration.");
        JPanel main = new JPanel(new GridBagLayout()); main.setOpaque(false);
        SectionCard leftCard = section("Parish Profile", new GridLayout(0, 1, 0, 8)); JPanel left = leftCard.content;
        JTextField parish = new JTextField(), diocese = new JTextField(), phone = new JTextField(), email = new JTextField(), facebook = new JTextField();
        JTextArea address = new JTextArea(3, 20); address.setLineWrap(true); address.setWrapStyleWord(true);
        left.add(labeled("Parish name", parish)); left.add(labeled("Diocese", diocese)); left.add(labeled("Address", address));
        JPanel contacts = new JPanel(new GridLayout(1, 2, 12, 0)); contacts.setOpaque(false); contacts.add(labeled("Phone", phone)); contacts.add(labeled("Email", email)); left.add(contacts); left.add(labeled("Facebook page", facebook));
        JPanel right = new JPanel(); right.setOpaque(false); right.setLayout(new BoxLayout(right, BoxLayout.Y_AXIS));
        SectionCard hoursCard = section("Office Hours", new GridLayout(0, 1, 0, 8)); JPanel hours = hoursCard.content;
        hours.add(UiKit.label("Use Closed Office Day on the Calendar for exceptions", Font.PLAIN, 12, UiKit.MUTED));
        JTextField weekday = new JTextField(), saturday = new JTextField(), sunday = new JTextField();
        hours.add(labeled("Monday – Friday", weekday)); JPanel weekend = new JPanel(new GridLayout(1, 2, 12, 0)); weekend.setOpaque(false); weekend.add(labeled("Saturday", saturday)); weekend.add(labeled("Sunday", sunday)); hours.add(weekend);
        SectionCard brandingCard = section("Branding & Certificate Header", new GridLayout(0, 1, 0, 8)); JPanel branding = brandingCard.content;
        JLabel logoPreview = new JLabel(); logoPreview.setPreferredSize(new Dimension(58, 58)); logoPreview.setHorizontalAlignment(SwingConstants.CENTER);
        logoPreview.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(UiKit.BORDER), BorderFactory.createEmptyBorder(3,3,3,3)));
        JLabel logoLabel = UiKit.label("Parish seal", Font.BOLD, 13, UiKit.TEXT); JButton replace = UiKit.outlineButton("Replace logo"); final String[] logoPath = {""};
        JPanel logoText = new JPanel(); logoText.setOpaque(false); logoText.setLayout(new BoxLayout(logoText, BoxLayout.Y_AXIS)); logoText.add(logoLabel); logoText.add(Box.createVerticalStrut(4)); logoText.add(UiKit.label("Used on the sidebar, login and certificate header. PNG, square.", Font.PLAIN, 11, UiKit.MUTED)); logoText.add(Box.createVerticalStrut(6)); logoText.add(replace);
        JPanel logoRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 2)); logoRow.setOpaque(false); logoRow.add(logoPreview); logoRow.add(logoText); branding.add(logoRow);
        JTextField signatory = new JTextField(), signatoryTitle = new JTextField(); JPanel sigs = new JPanel(new GridLayout(1, 2, 12, 0)); sigs.setOpaque(false); sigs.add(labeled("Certificate signatory", signatory)); sigs.add(labeled("Signatory title", signatoryTitle)); branding.add(sigs);
        JTextArea footer = new JTextArea(2, 20); footer.setLineWrap(true); footer.setWrapStyleWord(true); branding.add(labeled("Certificate footer note", footer));
        SectionCard backupsCard = section("Backup & Restore", new FlowLayout(FlowLayout.LEFT, 8, 4)); JPanel backups = backupsCard.content; JLabel lastBackup = backupLabel = UiKit.label("Last automatic backup: —", Font.PLAIN, 13, UiKit.TEXT); backups.add(lastBackup);
        backups.add(UiKit.label("Nightly at 2:00 AM while PaSPA is open.", Font.PLAIN, 12, UiKit.MUTED));
        JButton backup = UiKit.outlineButton("Create Backup Now"), restore = UiKit.dangerButton("Restore from Backup"); backups.add(backup); backups.add(restore);
        right.add(hoursCard); right.add(Box.createVerticalStrut(14)); right.add(brandingCard); right.add(Box.createVerticalStrut(14)); right.add(backupsCard);
        GridBagConstraints c = new GridBagConstraints(); c.gridx = 0; c.gridy = 0; c.weightx = .48; c.weighty = 1; c.fill = GridBagConstraints.HORIZONTAL; c.anchor = GridBagConstraints.NORTH; c.insets = new Insets(0,0,0,14); main.add(leftCard,c);
        c.gridx=1; c.weightx=.52; c.insets=new Insets(0,0,0,0); main.add(right,c);
        root.add(UiKit.plainScroll(main), BorderLayout.CENTER);
        JButton discard=UiKit.outlineButton("Discard"), save=UiKit.primaryButton("Save Settings"); JPanel actions=new JPanel(new FlowLayout(FlowLayout.RIGHT,8,0)); actions.setOpaque(false); actions.add(discard); actions.add(save);
        Component heading=root.getComponent(0); root.remove(heading); JPanel top=new JPanel(new BorderLayout(12,0)); top.setOpaque(false); top.add(heading,BorderLayout.CENTER); top.add(actions,BorderLayout.EAST); root.add(top,BorderLayout.NORTH);
        Runnable load=()->{loadFields(parish,diocese,address,phone,email,facebook,weekday,saturday,sunday,signatory,signatoryTitle,footer,logoPath,lastBackup);logoLabel.setText("Parish seal");setLogoPreview(logoPreview,logoPath[0]);}; load.run();
        discard.addActionListener(e->load.run());
        save.addActionListener(e->saveSettings(parish,diocese,address,phone,email,facebook,weekday,saturday,sunday,signatory,signatoryTitle,footer,logoPath));
        replace.addActionListener(e->{JFileChooser chooser=new JFileChooser(); chooser.setDialogTitle("Choose parish seal"); chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("PNG or JPEG images", "png", "jpg", "jpeg")); if(chooser.showOpenDialog(root)==JFileChooser.APPROVE_OPTION) { File image=chooser.getSelectedFile(); try { if(javax.imageio.ImageIO.read(image)==null)throw new Exception("The selected file is not a valid image."); logoPath[0]=image.getAbsolutePath(); logoLabel.setText("Logo selected: "+image.getName());setLogoPreview(logoPreview,logoPath[0]); } catch(Exception ex){showError("Could not use the selected logo: "+ex.getMessage());} }});
        backup.addActionListener(e->createBackup()); restore.addActionListener(e->requestRestore(root));
        return root;
    }

    private void loadFields(JTextField parish,JTextField diocese,JTextArea address,JTextField phone,JTextField email,JTextField facebook,JTextField weekday,JTextField saturday,JTextField sunday,JTextField signatory,JTextField signatoryTitle,JTextArea footer,String[] logoPath,JLabel lastBackup) {
        parish.setText(setting("parish_name","Parroquia de San Pedro Apostol")); diocese.setText(setting("parish_diocese","Diocese of Daet")); address.setText(setting("parish_address","Anacleto Guinto Street, Brgy. 3, Vinzons, Camarines Norte 4603"));
        phone.setText(setting("parish_phone","(054) 731-0142 · 0917 812 4410")); email.setText(setting("parish_email","pdspa.vinzons@gmail.com")); facebook.setText(setting("parish_facebook","facebook.com/PdSPAVinzons"));
        weekday.setText(setting("office_weekday","8:00 AM – 12:00 NN, 1:00 PM – 5:00 PM")); saturday.setText(setting("office_saturday","8:00 AM – 12:00 NN")); sunday.setText(setting("office_sunday","Closed (Masses only)"));
        signatory.setText(setting("certificate_signatory","Rev. Fr. Rene B. Tabios")); signatoryTitle.setText(setting("certificate_signatory_title","Parish Priest")); footer.setText(setting("certificate_footer_note","N.B. Any mark or alteration of any kind invalidates this certificate.")); logoPath[0]=setting("parish_logo_path","");
        String last=setting("last_automatic_backup",setting("last_manual_backup","")); lastBackup.setText("Last automatic backup: "+(last.isBlank()?"—":last));
    }

    private void saveSettings(JTextField parish,JTextField diocese,JTextArea address,JTextField phone,JTextField email,JTextField facebook,JTextField weekday,JTextField saturday,JTextField sunday,JTextField signatory,JTextField signatoryTitle,JTextArea footer,String[] logoPath) {
        if(parish.getText().trim().isEmpty()){showError("Parish name is required.");return;}
        try(Connection conn=DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            String[][] values={{"parish_name",parish.getText().trim()},{"parish_diocese",diocese.getText().trim()},{"parish_address",address.getText().trim()},{"parish_phone",phone.getText().trim()},{"parish_email",email.getText().trim()},{"parish_facebook",facebook.getText().trim()},{"office_weekday",weekday.getText().trim()},{"office_saturday",saturday.getText().trim()},{"office_sunday",sunday.getText().trim()},{"certificate_signatory",signatory.getText().trim()},{"certificate_signatory_title",signatoryTitle.getText().trim()},{"certificate_footer_note",footer.getText().trim()},{"parish_logo_path",logoPath[0]}};
            try(PreparedStatement ps=conn.prepareStatement("INSERT INTO app_settings(setting_key,setting_value) VALUES(?,?) ON DUPLICATE KEY UPDATE setting_value=VALUES(setting_value)")){for(String[] v:values){ps.setString(1,v[0]);ps.setString(2,v[1]);ps.addBatch();}ps.executeBatch();}
            conn.commit(); AuditLogView.record(currentUser.get(), "Settings Updated", "System Settings", parish.getText().trim(), "", "Parish profile, office hours or certificate branding updated.");
            UiKit.refreshLogoCache(); afterSettingsSaved.run();
            JOptionPane.showMessageDialog(null,"Settings saved.","System Settings",JOptionPane.INFORMATION_MESSAGE);
        }catch(SQLException e){showError("Could not save settings: "+e.getMessage());}
    }

    private void createBackup() {
        try {
            File file=writeBackup();
            String when=LocalDateTime.now().format(DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a")); writeSetting("last_manual_backup",when);
            AuditLogView.record(currentUser.get(), "Backup", "System Settings", "", file.getName(), "Manual database backup created.");
            JOptionPane.showMessageDialog(null,"Backup created: "+file.getAbsolutePath(),"Backup",JOptionPane.INFORMATION_MESSAGE);
        } catch(Exception e){showError("Could not create backup: "+e.getMessage());}
    }

    private File writeBackup() throws Exception {
        String stamp=LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
        File folder=new File(System.getProperty("user.home"),"PaSPA Backups"); Files.createDirectories(folder.toPath());
        File file=new File(folder,"paspa_backup_"+stamp+".sql");
        List<String> base=findClient("mysqldump"); if(base==null) throw new Exception("mysqldump was not found. Install or add the XAMPP MySQL client to PATH.");
        List<String> command=new ArrayList<>(base); command.addAll(List.of("--host=localhost","--port=3306","--user=root","--default-character-set=utf8mb4","--add-drop-table","paspa_db"));
        Process process=new ProcessBuilder(command).redirectOutput(file).start(); String error=new String(process.getErrorStream().readAllBytes());
        if(process.waitFor()!=0) throw new Exception(error.isBlank()?"The database backup command failed.":error.trim());
        return file;
    }

    private void checkAutomaticBackup() {
        LocalDateTime now=LocalDateTime.now(); if(now.getHour()<2 || automaticBackupRunning) return;
        String today=now.toLocalDate().toString(); if(today.equals(setting("last_automatic_backup_date",""))) return;
        automaticBackupRunning=true;
        Thread worker=new Thread(()->{
            try { File file=writeBackup(); String when=LocalDateTime.now().format(DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a"));
                writeSetting("last_automatic_backup",when); writeSetting("last_automatic_backup_date",today);
                AuditLogView.record("System", "Automatic Backup", "System Settings", "", file.getName(), "Nightly database backup created.");
                SwingUtilities.invokeLater(()->{if(backupLabel!=null)backupLabel.setText("Last automatic backup: "+when);});
            } catch(Exception e){System.err.println("Automatic PaSPA backup failed: "+e.getMessage());} finally {automaticBackupRunning=false;}
        },"paspa-automatic-backup"); worker.setDaemon(true); worker.start();
    }

    private void requestRestore(Component owner) {
        JFileChooser chooser=new JFileChooser(new File(System.getProperty("user.home"),"PaSPA Backups")); chooser.setDialogTitle("Select a PaSPA SQL backup");
        if(chooser.showOpenDialog(owner)!=JFileChooser.APPROVE_OPTION)return; File file=chooser.getSelectedFile();
        if(!file.getName().toLowerCase().endsWith(".sql")){showError("Choose a .sql backup file.");return;}
        JTextArea reason=new JTextArea(4,32); reason.setLineWrap(true); reason.setWrapStyleWord(true);
        JPanel form=new JPanel(new BorderLayout(0,8)); form.add(new JLabel("Restoring replaces current records with the selected backup. The Activity Log is preserved."),BorderLayout.NORTH); form.add(new JScrollPane(reason),BorderLayout.CENTER);
        int choice=JOptionPane.showConfirmDialog(owner,form,"Restore from Backup — reason required",JOptionPane.OK_CANCEL_OPTION,JOptionPane.WARNING_MESSAGE);
        if(choice!=JOptionPane.OK_OPTION)return; if(reason.getText().trim().isEmpty()){showError("Reason for restore is required.");return;}
        try(Connection conn=DatabaseManager.getConnection();PreparedStatement ps=conn.prepareStatement("INSERT INTO backup_requests(backup_file,reason,requested_by,requested_at) VALUES(?,?,?,NOW())")){
            ps.setString(1,file.getAbsolutePath());ps.setString(2,reason.getText().trim());ps.setString(3,currentUser.get());ps.executeUpdate();
            AuditLogView.record(currentUser.get(), "Restore", "System Settings", "", file.getName(), "Restore request recorded. Reason: " + reason.getText().trim());
            JOptionPane.showMessageDialog(owner,"Restore request recorded.","Restore from Backup",JOptionPane.INFORMATION_MESSAGE);
        }catch(SQLException e){showError("Could not record restore request: "+e.getMessage());}
    }

    private static List<String> findClient(String executable) {
        String os=System.getProperty("os.name").toLowerCase(); List<String> candidates=new ArrayList<>(); candidates.add(executable);
        if(os.contains("win")) candidates.add("C:\\xampp\\mysql\\bin\\"+executable+".exe");
        if(os.contains("mac")) candidates.add("/Applications/XAMPP/xamppfiles/bin/"+executable);
        for(String candidate:candidates){try{Process p=new ProcessBuilder(candidate,"--version").redirectErrorStream(true).start();if(p.waitFor()==0)return List.of(candidate);}catch(Exception ignored){}}
        return null;
    }

    private static JPanel page(String title,String subtitle){JPanel p=new JPanel(new BorderLayout(0,14));p.setOpaque(false);JPanel h=new JPanel();h.setOpaque(false);h.setLayout(new BoxLayout(h,BoxLayout.Y_AXIS));h.add(UiKit.label(title,Font.BOLD,24,UiKit.TEXT));h.add(Box.createVerticalStrut(4));h.add(UiKit.label(subtitle,Font.PLAIN,13,UiKit.MUTED));p.add(h,BorderLayout.NORTH);return p;}
    private static SectionCard section(String title,LayoutManager layout){return new SectionCard(title,layout);}
    private static JPanel labeled(String title,JComponent input){JPanel p=new JPanel(new BorderLayout(0,6));p.setOpaque(false);p.add(UiKit.label(title,Font.BOLD,12,UiKit.TEXT),BorderLayout.NORTH);input.setFont(UiKit.font(Font.PLAIN,14));input.setBorder(BorderFactory.createCompoundBorder(UiKit.inputBorder(),BorderFactory.createEmptyBorder(7,10,7,10)));p.add(input,BorderLayout.CENTER);return p;}
    private static void setLogoPreview(JLabel target,String customPath){try{java.awt.image.BufferedImage image=null;if(customPath!=null&&!customPath.isBlank()&&new File(customPath).isFile())image=javax.imageio.ImageIO.read(new File(customPath));if(image==null)image=UiKit.logo();target.setIcon(image==null?null:new ImageIcon(UiKit.scaleToFit(image,50,50)));}catch(Exception ignored){target.setIcon(null);}}
    private static void showError(String text){JOptionPane.showMessageDialog(null,text,"Settings",JOptionPane.ERROR_MESSAGE);}
    static String setting(String key,String fallback){try(Connection c=DatabaseManager.getConnection();PreparedStatement ps=c.prepareStatement("SELECT setting_value FROM app_settings WHERE setting_key=?")){ps.setString(1,key);try(ResultSet rs=ps.executeQuery()){if(rs.next()&&rs.getString(1)!=null)return rs.getString(1);}}catch(SQLException ignored){}return fallback;}
    static String[] activeRequestServices(){List<String> names=new ArrayList<>();try(Connection c=DatabaseManager.getConnection();Statement st=c.createStatement();ResultSet rs=st.executeQuery("SELECT service_name FROM service_configs WHERE active=1 ORDER BY sort_order")){while(rs.next()){String n=rs.getString(1);if("Baptism".equalsIgnoreCase(n))n="Baptismal";else if("Marriage".equalsIgnoreCase(n))n="Matrimony";else if("Death Certificate".equalsIgnoreCase(n))n="Burial/Death";names.add(n);}}catch(SQLException ignored){}return names.isEmpty()?new String[]{"Baptismal","Confirmation","First Holy Communion","Matrimony","Burial/Death","No Record","Good Standing/Membership"}:names.toArray(new String[0]);}
    static String feeForService(String service){try(Connection c=DatabaseManager.getConnection();PreparedStatement ps=c.prepareStatement("SELECT base_fee FROM service_configs WHERE LOWER(service_name)=LOWER(?) OR (service_name='Baptism' AND ?='Baptismal') OR (service_name='Marriage' AND ?='Matrimony') OR (service_name='Death Certificate' AND ?='Burial/Death') LIMIT 1")){ps.setString(1,service);ps.setString(2,service);ps.setString(3,service);ps.setString(4,service);try(ResultSet rs=ps.executeQuery()){if(rs.next())return "₱"+String.format("%,.2f",rs.getDouble(1));}}catch(SQLException ignored){}return "the configured fee";}
    static boolean isSchedulable(String service){try(Connection c=DatabaseManager.getConnection();PreparedStatement ps=c.prepareStatement("SELECT schedulable FROM service_configs WHERE LOWER(service_name)=LOWER(?) OR (service_name='Baptism' AND ?='Baptismal') OR (service_name='Marriage' AND ?='Matrimony') OR (service_name='Death Certificate' AND ?='Burial/Death') LIMIT 1")){ps.setString(1,service);ps.setString(2,service);ps.setString(3,service);ps.setString(4,service);try(ResultSet rs=ps.executeQuery()){return !rs.next()||rs.getBoolean(1);}}catch(SQLException ignored){return true;}}
    static boolean requiresAppointment(String service){return readServiceFlag(service,"requires_appointment",false);}
    static boolean requiresPrinting(String service){return readServiceFlag(service,"requires_printing",true);}
    static String configuredCategory(String service){try(Connection c=DatabaseManager.getConnection();PreparedStatement ps=c.prepareStatement("SELECT calendar_category FROM service_configs WHERE LOWER(service_name)=LOWER(?) OR (service_name='Baptism' AND ?='Baptismal') OR (service_name='Marriage' AND ?='Matrimony') OR (service_name='Death Certificate' AND ?='Burial/Death') LIMIT 1")){for(int i=1;i<=4;i++)ps.setString(i,service);try(ResultSet rs=ps.executeQuery()){return rs.next()?safe(rs.getString(1)):"";}}catch(SQLException ignored){return "";}}
    private static boolean readServiceFlag(String service,String column,boolean fallback){if(!"requires_printing".equals(column)&&!"requires_appointment".equals(column))return fallback;try(Connection c=DatabaseManager.getConnection();PreparedStatement ps=c.prepareStatement("SELECT "+column+" FROM service_configs WHERE LOWER(service_name)=LOWER(?) OR (service_name='Baptism' AND ?='Baptismal') OR (service_name='Marriage' AND ?='Matrimony') OR (service_name='Death Certificate' AND ?='Burial/Death') LIMIT 1")){for(int i=1;i<=4;i++)ps.setString(i,service);try(ResultSet rs=ps.executeQuery()){return rs.next()?rs.getBoolean(1):fallback;}}catch(SQLException ignored){return fallback;}}
    private static String safe(String value){return value==null?"":value;}
    private static void writeSetting(String key,String value)throws SQLException{try(Connection c=DatabaseManager.getConnection();PreparedStatement ps=c.prepareStatement("INSERT INTO app_settings(setting_key,setting_value) VALUES(?,?) ON DUPLICATE KEY UPDATE setting_value=VALUES(setting_value)")){ps.setString(1,key);ps.setString(2,value);ps.executeUpdate();}}

    private static void ensureTables(){
        String table="CREATE TABLE IF NOT EXISTS service_configs(service_key VARCHAR(60) PRIMARY KEY,service_name VARCHAR(120) NOT NULL,base_fee DECIMAL(10,2) NOT NULL DEFAULT 0,description TEXT,requires_printing TINYINT(1) DEFAULT 0,active TINYINT(1) DEFAULT 1,schedulable TINYINT(1) DEFAULT 0,requires_appointment TINYINT(1) DEFAULT 0,duration_minutes INT DEFAULT 15,calendar_category VARCHAR(60),sort_order INT DEFAULT 0)";
        String[][] seed={{"Baptism","Baptism","300","Infant/child baptism and Baptismal Certificate","1","1","1","1","60","Holy Mass"},{"Confirmation","Confirmation","150","Confirmation document service","1","1","0","0","15",""},{"First Holy Communion","First Holy Communion","100","First Holy Communion document service","1","1","0","0","15",""},{"Marriage","Marriage","3500","Marriage and Wedding Mass","1","1","1","1","90","Wedding Mass"},{"Funeral Mass","Funeral Mass","1000","Funeral Mass","0","1","1","1","60","Funeral Mass"},{"Death Certificate","Death Certificate","150","Parish Death Certificate from the Register of Dead","1","1","0","0","15",""},{"No Record","No Record","100","No Record certification","0","1","0","0","15",""},{"Good Standing Membership","Good Standing/Membership","100","Good Standing certification — awaiting parish-approved layout","0","1","0","0","15",""}};
        try(Connection c=DatabaseManager.getConnection();Statement st=c.createStatement()){st.executeUpdate(table);st.executeUpdate("CREATE TABLE IF NOT EXISTS backup_requests(id INT AUTO_INCREMENT PRIMARY KEY,backup_file VARCHAR(1000) NOT NULL,reason TEXT NOT NULL,requested_by VARCHAR(150),requested_at DATETIME NOT NULL)");
            try(PreparedStatement ps=c.prepareStatement("INSERT IGNORE INTO service_configs(service_key,service_name,base_fee,description,requires_printing,active,schedulable,requires_appointment,duration_minutes,calendar_category,sort_order) VALUES(?,?,?,?,?,?,?,?,?,?,?)")){for(int i=0;i<seed.length;i++){String[] a=seed[i];ps.setString(1,a[0]);ps.setString(2,a[1]);ps.setDouble(3,Double.parseDouble(a[2]));ps.setString(4,a[3]);ps.setInt(5,Integer.parseInt(a[4]));ps.setInt(6,Integer.parseInt(a[5]));ps.setInt(7,Integer.parseInt(a[6]));ps.setInt(8,Integer.parseInt(a[7]));ps.setInt(9,Integer.parseInt(a[8]));ps.setString(10,a[9]);ps.setInt(11,i);ps.addBatch();}ps.executeBatch();}
        }catch(SQLException e){showError("Could not initialize administration settings: "+e.getMessage());}
    }

    private static final class Service {final String key;String name;double fee;String description;boolean printing,active,schedulable,appointment;int duration;String category;Service(String k,String n,double f,String d,boolean p,boolean a,boolean s,boolean ap,int du,String ca){key=k;name=n;fee=f;description=d==null?"":d;printing=p;active=a;schedulable=s;appointment=ap;duration=du;category=ca==null?"":ca;}}
    private static final class SectionCard extends UiKit.RoundedPanel {
        final JPanel content;
        SectionCard(String title, LayoutManager layout) {
            super(new BorderLayout(0, 12), Color.WHITE, UiKit.BORDER, 14);
            setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
            JLabel heading = UiKit.label(title, Font.BOLD, 16, UiKit.TEXT);
            heading.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,1,0,UiKit.BORDER), BorderFactory.createEmptyBorder(0,0,12,0)));
            add(heading, BorderLayout.NORTH);
            content = new JPanel(layout); content.setOpaque(false); add(content, BorderLayout.CENTER);
        }
    }
}
