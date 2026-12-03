import java.awt.*;
import java.io.File;
import java.net.URL;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;

public class Login{
    // These used to be .txt file names. They are kept as constants (now table
    // names) so DashboardView.java doesn't need to change how it refers to them.
    static final String APPOINTMENTS_FILE = "appointments";
    static final String CALENDAR_ACTIVITIES_FILE = "calendar_activities";
    static final String MARRIAGE_RECORDS_FILE = "marriage_records";
    static final Map<String, UserAccount> users = new HashMap<>();
    static String superAdminApprovalPassword = null;
    private static String registrationRecoveryQuestion = "";
    private static String registrationRecoveryAnswer = "";

    private final JFrame frame;
    private final CardLayout cardLayout;
    private final JPanel cardPanel;
    private DashboardView dashboardView;
    private JTextField usernameField;
    private JPasswordField passwordField;
    private JTextField signUpUsernameField;
    private JPasswordField signUpPasswordField;
    private JPasswordField adminCodeField;
    private JLabel loginErrorLabel;
    private JButton loginButton;
    private JButton createAccountButton;
    private JLabel brandingLogoLabel;

    public Login() {
        loadUsersFromFile();
        loadSuperAdminCodeFromFile();
        loadRegistrationRecoveryFromFile();

        frame = new JFrame("PaSPA - Record Management System");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(1920, 1080);
        frame.setLocationRelativeTo(null);
        frame.setMinimumSize(new Dimension(900, 650));

        cardLayout = new CardLayout();
        cardPanel = new JPanel(cardLayout);

        JPanel loginPanel = createLoginPanel();
        JPanel signUpPanel = createSignUpPanel();
        JPanel dashboardPanel = createDashboardPanel();

        cardPanel.add(loginPanel, "LOGIN");
        cardPanel.add(signUpPanel, "SIGNUP");
        cardPanel.add(dashboardPanel, "DASHBOARD");

        frame.add(cardPanel);
        frame.setVisible(true);
    }

    private void loadUsersFromFile() {
        ensureUserColumns();
        String sql = "SELECT email, password, role, employee_id, full_name, position, status, must_change_password FROM users";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                String email = rs.getString("email");
                UserAccount account = new UserAccount(email, rs.getString("password"), rs.getString("role"));
                account.employeeId = valueOrEmpty(rs.getString("employee_id"));
                account.fullName = valueOrEmpty(rs.getString("full_name"));
                account.position = valueOrEmpty(rs.getString("position"));
                String status = valueOrEmpty(rs.getString("status"));
                account.status = status.isBlank() ? "Active" : status;
                account.mustChangePassword = "1".equals(rs.getString("must_change_password"));
                users.put(email, account);
            }
        } catch (SQLException e) {
            showStyledMessageDialog(frame, "Unable to read saved users from the database.", "Database Error", JOptionPane.ERROR_MESSAGE);
            return;
        }
        // Accounts made before Staff Accounts existed get an Employee ID once (Super Admin first).
        java.util.List<UserAccount> missing = new java.util.ArrayList<>();
        for (UserAccount account : users.values()) {
            if (account.employeeId.isBlank()) missing.add(account);
        }
        missing.sort((a, b) -> {
            int rank = Boolean.compare(!"SUPER_ADMIN".equals(a.role), !"SUPER_ADMIN".equals(b.role));
            return rank != 0 ? rank : a.email.compareToIgnoreCase(b.email);
        });
        for (UserAccount account : missing) {
            account.employeeId = nextEmployeeId();
            saveUser(account);
        }
    }

    private static String valueOrEmpty(String value) {
        return value == null ? "" : value;
    }

    /** Adds the Staff Accounts columns to users (safe to run on every start). */
    static void ensureUserColumns() {
        String[] columns = {
            "employee_id VARCHAR(30)",
            "full_name VARCHAR(150)",
            "position VARCHAR(100)",
            "status VARCHAR(20) DEFAULT 'Active'",
            "must_change_password VARCHAR(1) DEFAULT '0'"
        };
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement()) {
            for (String column : columns) {
                stmt.executeUpdate("ALTER TABLE users ADD COLUMN IF NOT EXISTS " + column);
            }
        } catch (SQLException e) {
            showStyledMessageDialog(null, "Unable to update the users table for Staff Accounts.", "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    /** Saves every account (insert or update). Accounts are never deleted. */
    static void saveUsersToFile() {
        for (UserAccount account : users.values()) {
            if (!saveUser(account)) {
                return;
            }
        }
    }

    private static final String USER_UPSERT = "INSERT INTO users (email, password, role, employee_id, full_name, position, status, must_change_password) "
        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE password = VALUES(password), role = VALUES(role), "
        + "employee_id = VALUES(employee_id), full_name = VALUES(full_name), position = VALUES(position), "
        + "status = VALUES(status), must_change_password = VALUES(must_change_password)";

    /** Inserts or updates ONE account. */
    static boolean saveUser(UserAccount account) {
        return saveUser(account, account.displayName(), "Account Updated");
    }

    static boolean saveUser(UserAccount account, String actor, String action) {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(USER_UPSERT)) {
            bindUser(ps, account);
            ps.executeUpdate();
            AuditLogView.record(actor, action, "Staff Accounts", account.displayName(), account.employeeId,
                "Account details or password updated.");
            return true;
        } catch (SQLException e) {
            showStyledMessageDialog(null, "Unable to save the account to the database.", "Database Error", JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    private static void bindUser(PreparedStatement ps, UserAccount account) throws SQLException {
        ps.setString(1, account.email);
        ps.setString(2, account.password);
        ps.setString(3, account.role);
        ps.setString(4, account.employeeId);
        ps.setString(5, account.fullName);
        ps.setString(6, account.position);
        ps.setString(7, account.status);
        ps.setString(8, account.mustChangePassword ? "1" : "0");
    }

    /** Changes an account's username (the users key) and keeps its sign-in history, in one transaction. */
    static boolean renameUser(String oldUsername, UserAccount account) {
        try (Connection conn = DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement("UPDATE users SET email = ? WHERE email = ?")) {
                ps.setString(1, account.email);
                ps.setString(2, oldUsername);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement("UPDATE login_log SET email = ? WHERE email = ?")) {
                ps.setString(1, account.email);
                ps.setString(2, oldUsername);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(USER_UPSERT)) {
                bindUser(ps, account);
                ps.executeUpdate();
            }
            conn.commit();
            return true;
        } catch (SQLException e) {
            showStyledMessageDialog(null, "Unable to rename the account in the database.", "Database Error", JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    /** PDSPA-EMP-001, PDSPA-EMP-002, ... */
    static String nextEmployeeId() {
        int highest = 0;
        for (UserAccount account : users.values()) {
            String id = account.employeeId == null ? "" : account.employeeId.trim().toUpperCase(Locale.ROOT);
            if (id.startsWith("PDSPA-EMP-")) {
                try {
                    highest = Math.max(highest, Integer.parseInt(id.substring("PDSPA-EMP-".length())));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return String.format("PDSPA-EMP-%03d", highest + 1);
    }

    /** Most recent sign-in per username, from login_log. */
    static Map<String, LocalDateTime> lastLogins() {
        Map<String, LocalDateTime> result = new HashMap<>();
        String sql = "SELECT email, MAX(logged_at) FROM login_log GROUP BY email";
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                java.sql.Timestamp at = rs.getTimestamp(2);
                if (at != null) result.put(rs.getString(1), at.toLocalDateTime());
            }
        } catch (SQLException e) {
            // Last Login shows "—" when the log can't be read.
        }
        return result;
    }

    private void loadSuperAdminCodeFromFile() {
        String code = readSetting("super_admin_code");
        if (code != null && !code.trim().isEmpty()) {
            superAdminApprovalPassword = code.trim();
        }
    }

    private void saveSuperAdminCodeToFile() {
        writeSetting("super_admin_code", superAdminApprovalPassword);
    }

    private void loadRegistrationRecoveryFromFile() {
        String question = readSetting("recovery_question");
        String answer = readSetting("recovery_answer");
        if (question != null) {
            registrationRecoveryQuestion = question;
        }
        if (answer != null) {
            registrationRecoveryAnswer = answer;
        }
    }

    private void saveRegistrationRecoveryToFile() {
        writeSetting("recovery_question", registrationRecoveryQuestion);
        writeSetting("recovery_answer", registrationRecoveryAnswer);
    }

    /** Reads one row from app_settings, or null if it isn't set yet. */
    private String readSetting(String key) {
        String sql = "SELECT setting_value FROM app_settings WHERE setting_key = ?";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getString("setting_value");
                }
            }
        } catch (SQLException e) {
            showStyledMessageDialog(frame, "Unable to read \"" + key + "\" from the database.", "Database Error", JOptionPane.ERROR_MESSAGE);
        }
        return null;
    }

    /** Inserts or updates one row in app_settings. */
    private void writeSetting(String key, String value) {
        String sql = "INSERT INTO app_settings (setting_key, setting_value) VALUES (?, ?) "
            + "ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value)";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key);
            ps.setString(2, value);
            ps.executeUpdate();
        } catch (SQLException e) {
            showStyledMessageDialog(frame, "Unable to save \"" + key + "\" to the database.", "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void saveLoginLog(String email) {
        String sql = "INSERT INTO login_log (logged_at, email) VALUES (?, ?)";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, LocalDateTime.now());
            ps.setString(2, email);
            ps.executeUpdate();
        } catch (SQLException e) {
            showStyledMessageDialog(frame, "Unable to save the login log to the database.", "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private JPanel createPasswordInputPanel(JPasswordField passwordField) {
        JPanel passwordPanel = new JPanel(new BorderLayout(8, 0));
        passwordPanel.setOpaque(false);
        passwordPanel.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(226, 210, 165)));
        passwordPanel.setAlignmentX(Component.CENTER_ALIGNMENT);
        passwordPanel.setMaximumSize(new Dimension(320, 44));

        passwordField.setEchoChar('*');
        passwordField.setFont(UiKit.font(Font.PLAIN, 15));
        passwordField.setForeground(UiKit.TEXT);
        passwordField.setBorder(BorderFactory.createEmptyBorder(8, 2, 8, 2));
        passwordField.setOpaque(false);

        JCheckBox showPasswordCheckBox = new JCheckBox("Show");
        showPasswordCheckBox.setOpaque(false);
        showPasswordCheckBox.setFocusPainted(false);
        showPasswordCheckBox.setFont(UiKit.font(Font.PLAIN, 12));
        showPasswordCheckBox.setForeground(UiKit.FAINT);
        showPasswordCheckBox.addActionListener(e -> {
            passwordField.setEchoChar(showPasswordCheckBox.isSelected() ? '\0' : '*');
            passwordField.repaint();
        });

        passwordPanel.add(passwordField, BorderLayout.CENTER);
        passwordPanel.add(showPasswordCheckBox, BorderLayout.EAST);
        return passwordPanel;
    }

    private void clearLoginFields() {
        if (usernameField != null) {
            usernameField.setText("");
        }
        if (passwordField != null) {
            passwordField.setText("");
        }
        clearLoginError();
    }

    private void clearLoginError() {
        if (loginErrorLabel != null) {
            loginErrorLabel.setText(" ");
        }
    }

    private void clearSignUpFields() {
        if (signUpUsernameField != null) {
            signUpUsernameField.setText("");
        }
        if (signUpPasswordField != null) {
            signUpPasswordField.setText("");
        }
    }

    static JButton createChurchButton(String text, boolean primary) {
        JButton button = new JButton(text);
        button.setFont(new Font("SansSerif", Font.BOLD, 16));
        button.setFocusPainted(false);
        button.setOpaque(true);
        button.setContentAreaFilled(true);
        button.setCursor(new Cursor(Cursor.HAND_CURSOR));
        button.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(primary ? new Color(140, 102, 22) : new Color(178, 130, 38), 1),
            BorderFactory.createEmptyBorder(12, 20, 12, 20)
        ));
        if (primary) {
            button.setBackground(new Color(181, 137, 53));
            button.setForeground(Color.WHITE);
        } else {
            button.setBackground(new Color(255, 244, 206));
            button.setForeground(new Color(128, 94, 23));
        }
        return button;
    }

    private JLabel createChurchTitle(String title) {
        JLabel label = new JLabel(title);
        label.setFont(new Font("SansSerif", Font.BOLD, 30));
        label.setForeground(new Color(120, 90, 20));
        return label;
    }

    private JLabel createChurchSubtitle(String text) {
        JLabel label = new JLabel(text);
        label.setFont(new Font("SansSerif", Font.PLAIN, 15));
        label.setForeground(new Color(117, 98, 48));
        return label;
    }

    private ImageIcon loadLogoIcon(int width, int height) {
        // logo.png is very large, so it is loaded once and scaled smoothly (see UiKit).
        ImageIcon icon = UiKit.logoIcon(Math.min(width, height));
        if (icon != null) {
            return icon;
        }

        URL resource = getClass().getResource("/logo.png");
        if (resource != null) {
            return new ImageIcon(new ImageIcon(resource).getImage().getScaledInstance(width, height, Image.SCALE_SMOOTH));
        }

        return null;
    }

    private void refreshBrandingLogo() {
        ImageIcon icon = loadLogoIcon(150, 150);
        brandingLogoLabel.setIcon(icon);
        brandingLogoLabel.setText(icon == null ? "Logo" : "");
        brandingLogoLabel.repaint();
    }

    /** Orange-gold left half of the login card (rounded on the left side only). */
    private JPanel createBrandPanel() {
        JPanel panel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setPaint(new GradientPaint(0, 0, new Color(245, 163, 35), 0, getHeight(), new Color(253, 214, 140)));
                g2.fillRoundRect(0, 0, getWidth() + 20, getHeight() - 1, 20, 20);
                g2.dispose();
            }
        };
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        panel.setPreferredSize(new Dimension(400, 0));
        panel.setBorder(BorderFactory.createEmptyBorder(35, 20, 35, 20));

        JLabel logoLabel = brandingLogoLabel = new JLabel();
        ImageIcon logoIcon = loadLogoIcon(150, 150);
        if (logoIcon != null) {
            logoLabel.setIcon(logoIcon);
        } else {
            logoLabel.setText("Logo");
            logoLabel.setForeground(new Color(90, 60, 10));
            logoLabel.setHorizontalAlignment(SwingConstants.CENTER);
        }
        logoLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        Color brown = new Color(69, 43, 8);
        JLabel parroquia = UiKit.caps("Parroquia de", brown, 11);
        parroquia.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel churchName = UiKit.label("San Pedro Apostol", Font.BOLD, 24, new Color(50, 30, 5));
        churchName.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel churchTag = new JLabel("<html><div style='text-align:center'>PaSPA Record<br>Management System</div></html>");
        churchTag.setFont(UiKit.font(Font.BOLD, 13));
        churchTag.setForeground(brown);
        churchTag.setAlignmentX(Component.CENTER_ALIGNMENT);
        churchTag.setHorizontalAlignment(SwingConstants.CENTER);

        JLabel access = UiKit.caps("Staff & Admin Access", brown, 10);
        access.setAlignmentX(Component.CENTER_ALIGNMENT);

        panel.add(Box.createVerticalGlue());
        panel.add(logoLabel);
        panel.add(Box.createVerticalStrut(22));
        panel.add(parroquia);
        panel.add(Box.createVerticalStrut(6));
        panel.add(churchName);
        panel.add(Box.createVerticalStrut(10));
        panel.add(churchTag);
        panel.add(Box.createVerticalStrut(10));
        panel.add(access);
        panel.add(Box.createVerticalGlue());

        return panel;
    }

    /** Full-window background: blurred church photo if church.jpg exists, otherwise a warm gradient. */
    private JPanel createLoginBackground() {
        return new JPanel(new GridBagLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                java.awt.image.BufferedImage photo = UiKit.churchPhoto();
                if (photo != null) {
                    java.awt.image.BufferedImage blur = UiKit.blurred(photo);
                    UiKit.drawCover(g2, blur, blur.getWidth(), blur.getHeight(), 0, 0, getWidth(), getHeight());
                    g2.setColor(new Color(255, 255, 255, 70));
                    g2.fillRect(0, 0, getWidth(), getHeight());
                } else {
                    g2.setPaint(new GradientPaint(0, 0, new Color(250, 238, 204), getWidth(), getHeight(), new Color(214, 196, 160)));
                    g2.fillRect(0, 0, getWidth(), getHeight());
                }
                g2.dispose();
            }
        };
    }

    /** White rounded card holding the brand panel (left) and a form (right). */
    private JPanel createLoginCard(JPanel form) {
        UiKit.RoundedPanel card = new UiKit.RoundedPanel(new BorderLayout(), Color.WHITE, null, 20);
        card.setPreferredSize(new Dimension(860, 540));
        card.add(createBrandPanel(), BorderLayout.WEST);
        form.setOpaque(false);
        form.setBorder(BorderFactory.createEmptyBorder(40, 50, 30, 50));
        card.add(form, BorderLayout.CENTER);
        return card;
    }

    private static void styleLoginField(JTextField field) {
        field.setFont(UiKit.font(Font.PLAIN, 15));
        field.setForeground(UiKit.TEXT);
        field.setBorder(UiKit.underline());
        field.setOpaque(false);
        field.setAlignmentX(Component.CENTER_ALIGNMENT);
        field.setMaximumSize(new Dimension(320, 44));
    }

    private static JButton createLoginPillButton(String text) {
        UiKit.RoundButton button = new UiKit.RoundButton(text, UiKit.GOLD_BRIGHT, null, Color.WHITE, 40);
        Map<java.awt.font.TextAttribute, Object> attrs = new HashMap<>();
        attrs.put(java.awt.font.TextAttribute.TRACKING, 0.12);
        button.setFont(UiKit.font(Font.BOLD, 14).deriveFont(attrs));
        button.setAlignmentX(Component.CENTER_ALIGNMENT);
        button.setMaximumSize(new Dimension(320, 44));
        button.setPreferredSize(new Dimension(320, 44));
        return button;
    }

    private static JLabel centered(JLabel label) {
        label.setAlignmentX(Component.CENTER_ALIGNMENT);
        return label;
    }

    private static JLabel createStyledPopupLabel(String text, int width, int fontSize) {
        String safeText = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\n", "<br>");

        JLabel label = new JLabel("<html><div style='width: " + width + "px; font-size: " + fontSize + "pt; color: #4a3a19;'>" + safeText + "</div></html>");
        label.setForeground(new Color(74, 58, 25));
        return label;
    }

    static void stylePopupDialog(JDialog dialog) {
        dialog.setBackground(new Color(249, 244, 224));
        dialog.getContentPane().setBackground(new Color(249, 244, 224));
        dialog.setResizable(false);
        dialog.setLocationRelativeTo(null);
        dialog.getRootPane().setBorder(BorderFactory.createLineBorder(new Color(207, 177, 99), 2));
    }

    private static void stylePopupButtons(Container container) {
        if (container == null) {
            return;
        }

        for (Component component : container.getComponents()) {
            if (component instanceof JButton button) {
                button.setFocusPainted(false);
                button.setFont(new Font("SansSerif", Font.BOLD, 13));
                button.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(140, 102, 22), 1),
                    BorderFactory.createEmptyBorder(8, 16, 8, 16)
                ));
                button.setCursor(new Cursor(Cursor.HAND_CURSOR));
            } else if (component instanceof JComponent jComponent) {
                stylePopupButtons(jComponent);
            }
        }
    }

    static void showStyledMessageDialog(Component parent, String message, String title, int messageType) {
        JLabel messageLabel = createStyledPopupLabel(message, 360, 15);
        JOptionPane pane = new JOptionPane(messageLabel, messageType, JOptionPane.DEFAULT_OPTION);
        JDialog dialog = pane.createDialog(parent, title);
        stylePopupDialog(dialog);
        stylePopupButtons(dialog.getContentPane());
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }

    static String showStyledInputDialog(Component parent, String message, String title) {
        JTextField inputField = new JTextField();
        inputField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(206, 183, 110), 1),
            BorderFactory.createEmptyBorder(8, 10, 8, 10)
        ));

        JLabel promptLabel = createStyledPopupLabel(message, 360, 15);
        JOptionPane pane = new JOptionPane(new Object[] {promptLabel, inputField}, JOptionPane.PLAIN_MESSAGE, JOptionPane.OK_CANCEL_OPTION);
        JDialog dialog = pane.createDialog(parent, title);
        stylePopupDialog(dialog);
        stylePopupButtons(dialog.getContentPane());
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);

        Object selectedValue = pane.getValue();
        if (!(selectedValue instanceof Integer value) || value != JOptionPane.OK_OPTION) {
            return null;
        }
        return inputField.getText();
    }

    static int showStyledConfirmDialog(Component parent, String message, String title) {
        JDialog dialog = new JDialog((Frame) SwingUtilities.getWindowAncestor(parent), title, true);
        dialog.setLayout(new BorderLayout(16, 16));
        dialog.setSize(560, 270);
        stylePopupDialog(dialog);

        JPanel content = new JPanel(new BorderLayout(12, 12));
        content.setBackground(new Color(249, 244, 224));
        content.setBorder(BorderFactory.createEmptyBorder(24, 24, 8, 24));

        JLabel messageLabel = createStyledPopupLabel(message, 460, 15);
        messageLabel.setHorizontalAlignment(SwingConstants.CENTER);
        content.add(messageLabel, BorderLayout.CENTER);

        final int[] result = {JOptionPane.CLOSED_OPTION};
        JButton cancelButton = createChurchButton("Cancel", false);
        JButton yesButton = createChurchButton("Yes", true);
        cancelButton.addActionListener(e -> {
            result[0] = JOptionPane.NO_OPTION;
            dialog.dispose();
        });
        yesButton.addActionListener(e -> {
            result[0] = JOptionPane.YES_OPTION;
            dialog.dispose();
        });

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setBackground(new Color(249, 244, 224));
        buttons.setBorder(BorderFactory.createEmptyBorder(0, 18, 18, 18));
        buttons.add(cancelButton);
        buttons.add(yesButton);

        dialog.add(content, BorderLayout.CENTER);
        dialog.add(buttons, BorderLayout.SOUTH);
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
        return result[0];
    }

    private boolean confirmAction(String message) {
        return showStyledConfirmDialog(frame, message, "Confirm") == JOptionPane.YES_OPTION;
    }

    private static boolean isDifferentPassword(String currentPassword, String newPassword) {
        return currentPassword != null && newPassword != null && !currentPassword.equals(newPassword);
    }

    private JPanel createLoginPanel() {
        JPanel panel = createLoginBackground();

        JPanel form = new JPanel();
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));

        form.add(Box.createVerticalGlue());
        form.add(centered(UiKit.label("Welcome", Font.BOLD, 24, new Color(120, 88, 14))));
        form.add(Box.createVerticalStrut(6));
        form.add(centered(UiKit.caps("User Login", UiKit.GOLD_BRIGHT, 14)));
        form.add(Box.createVerticalStrut(28));

        usernameField = new UiKit.HintTextField("Username");
        styleLoginField(usernameField);
        form.add(usernameField);
        form.add(Box.createVerticalStrut(14));

        form.add(createPasswordInputPanel(passwordField = new UiKit.HintPasswordField("Password")));

        loginErrorLabel = new JLabel(" ");
        loginErrorLabel.setFont(UiKit.font(Font.BOLD, 12));
        loginErrorLabel.setForeground(UiKit.RED);
        form.add(Box.createVerticalStrut(8));
        form.add(centered(loginErrorLabel));
        form.add(Box.createVerticalStrut(10));

        DocumentListener clearLoginErrorOnEdit = new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                clearLoginError();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                clearLoginError();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                clearLoginError();
            }
        };
        usernameField.getDocument().addDocumentListener(clearLoginErrorOnEdit);
        passwordField.getDocument().addDocumentListener(clearLoginErrorOnEdit);

        loginButton = createLoginPillButton("LOGIN");
        form.add(loginButton);
        form.add(Box.createVerticalStrut(22));

        JLabel note = new JLabel("<html><div style='text-align:center; width:280px'>All sign-in attempts are recorded. "
            + "Contact the parish administrator for account access.</div></html>");
        note.setFont(UiKit.font(Font.PLAIN, 11));
        note.setForeground(UiKit.MUTED);
        form.add(centered(note));
        form.add(Box.createVerticalStrut(10));

        JButton signUpButton = UiKit.linkButton("Create an account");
        signUpButton.setAlignmentX(Component.CENTER_ALIGNMENT);
        form.add(signUpButton);
        form.add(Box.createVerticalGlue());

        panel.add(createLoginCard(form));

        loginButton.addActionListener(e -> {
            String username = usernameField.getText().trim();
            String password = new String(passwordField.getPassword());

            if (username.isBlank() || password.isBlank()) {
                showStyledMessageDialog(frame, "Please enter both username and password.", "Login Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            UserAccount account = users.get(username);
            if (account == null || !account.password.equals(password)) {
                AuditLogView.record(account == null ? "— (" + username + ")" : account.displayName(), "Failed Login", "Authentication", username, "",
                    "Failed sign-in attempt for username \"" + username + "\".");
                loginErrorLabel.setText("Incorrect username or password, try again.");
                return;
            }
            if (!account.isActive()) {
                AuditLogView.record(account.displayName(), "Failed Login", "Authentication", username, account.employeeId,
                    "Sign-in blocked because the account is inactive.");
                loginErrorLabel.setText("This account is deactivated. Contact the parish administrator.");
                return;
            }
            if (account.mustChangePassword && !chooseOwnPassword(account)) {
                return;
            }

            clearLoginError();
            saveLoginLog(username);
            AuditLogView.record(account.displayName(), "Login", "Authentication", "", account.employeeId, "Signed in to SARMS.");
            dashboardView.setUser(account);
            dashboardView.showDashboard();
            cardLayout.show(cardPanel, "DASHBOARD");
        });

        usernameField.addActionListener(e -> passwordField.requestFocusInWindow());
        passwordField.addActionListener(e -> loginButton.doClick());

        signUpButton.addActionListener(e -> {
            clearLoginFields();
            cardLayout.show(cardPanel, "SIGNUP");
        });

        return panel;
    }

    /**
     * First sign-in with a temporary password: the user must pick their own before continuing.
     * Returns false if they cancel.
     */
    private boolean chooseOwnPassword(UserAccount account) {
        JDialog dialog = new JDialog(frame, "Choose Your Password", true);
        dialog.setLayout(new BorderLayout(12, 12));
        stylePopupDialog(dialog);
        JPanel content = new JPanel(new GridBagLayout());
        content.setBackground(new Color(249, 244, 224));
        content.setBorder(BorderFactory.createEmptyBorder(18, 18, 8, 18));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 2;
        JLabel title = new JLabel("Choose your own password");
        title.setFont(UiKit.font(Font.BOLD, 18));
        title.setForeground(new Color(120, 90, 20));
        content.add(title, gbc);
        gbc.gridy++;
        content.add(new JLabel("<html><div style='width:340px'>You signed in with a temporary password. "
            + "Choose a new one (at least 6 characters) to continue.</div></html>"), gbc);
        JPasswordField first = new JPasswordField();
        JPasswordField second = new JPasswordField();
        String[] labels = {"New password:", "Repeat it:"};
        JPasswordField[] fields = {first, second};
        gbc.gridwidth = 1;
        for (int i = 0; i < 2; i++) {
            gbc.gridy++;
            gbc.gridx = 0;
            gbc.weightx = 0;
            content.add(new JLabel(labels[i]), gbc);
            gbc.gridx = 1;
            gbc.weightx = 1;
            fields[i].setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(206, 183, 110), 1),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
            content.add(fields[i], gbc);
        }
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.setBackground(new Color(249, 244, 224));
        JButton cancelButton = createChurchButton("Cancel", false);
        JButton saveButton = createChurchButton("Save and Continue", true);
        buttons.add(cancelButton);
        buttons.add(saveButton);
        final boolean[] done = {false};
        saveButton.addActionListener(e -> {
            String newPassword = new String(first.getPassword());
            if (newPassword.trim().length() < 6) {
                showStyledMessageDialog(dialog, "Use at least 6 characters.", "Choose Password", JOptionPane.ERROR_MESSAGE);
                return;
            }
            if (!newPassword.equals(new String(second.getPassword()))) {
                showStyledMessageDialog(dialog, "The two passwords don't match.", "Choose Password", JOptionPane.ERROR_MESSAGE);
                return;
            }
            if (newPassword.equals(account.password)) {
                showStyledMessageDialog(dialog, "Choose a password different from the temporary one.", "Choose Password", JOptionPane.ERROR_MESSAGE);
                return;
            }
            String previous = account.password;
            account.password = newPassword;
            account.mustChangePassword = false;
            if (!saveUser(account)) {
                account.password = previous;
                account.mustChangePassword = true;
                return;
            }
            done[0] = true;
            dialog.dispose();
        });
        cancelButton.addActionListener(e -> dialog.dispose());
        dialog.getRootPane().setDefaultButton(saveButton);
        dialog.add(content, BorderLayout.CENTER);
        dialog.add(buttons, BorderLayout.SOUTH);
        dialog.pack();
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
        return done[0];
    }

    private JPanel createSignUpPanel() {
        JPanel panel = createLoginBackground();

        JPanel form = new JPanel();
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));

        form.add(Box.createVerticalGlue());
        form.add(centered(UiKit.label("Create Account", Font.BOLD, 24, new Color(120, 88, 14))));
        form.add(Box.createVerticalStrut(6));
        form.add(centered(UiKit.caps("Requires registration password", UiKit.GOLD_BRIGHT, 11)));
        form.add(Box.createVerticalStrut(28));

        signUpUsernameField = new UiKit.HintTextField("Username");
        styleLoginField(signUpUsernameField);
        form.add(signUpUsernameField);
        form.add(Box.createVerticalStrut(14));

        signUpPasswordField = new UiKit.HintPasswordField("Password");
        form.add(createPasswordInputPanel(signUpPasswordField));
        form.add(Box.createVerticalStrut(26));

        createAccountButton = createLoginPillButton("CREATE ACCOUNT");
        form.add(createAccountButton);
        form.add(Box.createVerticalStrut(16));

        JButton backButton = UiKit.linkButton("← Back to login");
        backButton.setAlignmentX(Component.CENTER_ALIGNMENT);
        form.add(backButton);
        form.add(Box.createVerticalGlue());

        panel.add(createLoginCard(form));

        createAccountButton.addActionListener(e -> {
            String username = signUpUsernameField.getText().trim();
            String password = new String(signUpPasswordField.getPassword());

            if (username.isBlank() || password.isBlank()) {
                showStyledMessageDialog(frame, "Username and password cannot be empty.", "Sign Up Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            if (users.containsKey(username)) {
                showStyledMessageDialog(frame, "This username is already registered.", "Sign Up Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            if (superAdminApprovalPassword == null) {
                String adminCode = showStyledInputDialog(frame,
                    "Set the Admin registration password. This will also be your security password:",
                    "Set Registration Password");
                if (adminCode == null || adminCode.trim().isEmpty()) {
                    showStyledMessageDialog(frame, "You must set the admin registration password.", "Security Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }

                String reviewMessage = "Please review the account details before creating the Super Admin account:\n\n"
                    + "Username: " + username + "\n"
                    + "Password: " + password + "\n"
                    + "Registration Password: " + adminCode.trim() + "\n\n"
                    + "Are you sure?";

                if (!confirmAction(reviewMessage)) {
                    return;
                }

                UserAccount created = new UserAccount(username, password, "SUPER_ADMIN");
                created.fullName = username;
                created.employeeId = nextEmployeeId();
                users.put(username, created);
                saveUsersToFile();
                superAdminApprovalPassword = adminCode.trim();
                saveSuperAdminCodeToFile();
                showStyledMessageDialog(frame, "Super admin account created successfully.", "Success", JOptionPane.INFORMATION_MESSAGE);
            } else {
                String enteredCode = showStyledInputDialog(frame, "Enter the Super Admin registration password to approve this admin account:", "Approve Account");
                if (enteredCode == null || enteredCode.trim().isEmpty()) {
                    showStyledMessageDialog(frame, "Please enter the registration password.", "Sign Up Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }

                if (!superAdminApprovalPassword.equals(enteredCode.trim())) {
                    showStyledMessageDialog(frame, "Incorrect super admin code.", "Sign Up Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }

                String reviewMessage = "Please review the account details before creating the Admin account:\n\n"
                    + "Username: " + username + "\n"
                    + "Password: " + password + "\n"
                    + "Registration Password: " + enteredCode.trim() + "\n\n"
                    + "Are you sure?";

                if (!confirmAction(reviewMessage)) {
                    return;
                }

                UserAccount created = new UserAccount(username, password, "ADMIN");
                created.fullName = username;
                created.employeeId = nextEmployeeId();
                users.put(username, created);
                saveUsersToFile();
                showStyledMessageDialog(frame, "Admin account created successfully.", "Success", JOptionPane.INFORMATION_MESSAGE);
            }

            signUpUsernameField.setText("");
            signUpPasswordField.setText("");
            frame.getRootPane().setDefaultButton(loginButton);
            cardLayout.show(cardPanel, "LOGIN");
        });

        signUpUsernameField.addActionListener(e -> signUpPasswordField.requestFocusInWindow());
        signUpPasswordField.addActionListener(e -> createAccountButton.doClick());

        backButton.addActionListener(e -> {
            clearSignUpFields();
            cardLayout.show(cardPanel, "LOGIN");
        });

        return panel;
    }

    private void changeSuperAdminApprovalPassword() {
        JDialog dialog = new JDialog(frame, "Change Registration Password", true);
        dialog.setLayout(new BorderLayout(12, 12));
        dialog.setSize(500, 300);
        dialog.setLocationRelativeTo(frame);
        stylePopupDialog(dialog);

        JPanel content = new JPanel(new GridBagLayout());
        content.setBackground(new Color(249, 244, 224));
        content.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 8, 8, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JLabel title = new JLabel("Update Parish Registration Password");
        title.setFont(new Font("SansSerif", Font.BOLD, 20));
        title.setForeground(new Color(120, 90, 20));
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 2;
        content.add(title, gbc);

        JLabel helperText = new JLabel("<html><div style='width: 360px;'>Enter the current code first, then choose a new registration password for the parish admin approval process.</div></html>");
        helperText.setForeground(new Color(104, 84, 30));
        gbc.gridy = 1;
        gbc.gridwidth = 2;
        content.add(helperText, gbc);

        JLabel currentLabel = new JLabel("Current Password:");
        currentLabel.setForeground(new Color(120, 90, 20));
        gbc.gridy = 2;
        gbc.gridwidth = 1;
        content.add(currentLabel, gbc);

        JPasswordField currentField = new JPasswordField();
        currentField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(206, 183, 110), 1),
            BorderFactory.createEmptyBorder(8, 10, 8, 10)
        ));
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        content.add(currentField, gbc);

        JLabel newLabel = new JLabel("New Password:");
        newLabel.setForeground(new Color(120, 90, 20));
        gbc.gridx = 0;
        gbc.gridy = 3;
        gbc.weightx = 0;
        content.add(newLabel, gbc);

        JPasswordField newField = new JPasswordField();
        newField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(206, 183, 110), 1),
            BorderFactory.createEmptyBorder(8, 10, 8, 10)
        ));
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        content.add(newField, gbc);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.setBackground(new Color(249, 244, 224));
        JButton saveButton = createChurchButton("Save", true);
        JButton cancelButton = createChurchButton("Cancel", false);
        buttons.add(cancelButton);
        buttons.add(saveButton);

        saveButton.addActionListener(e -> {
            String currentCode = new String(currentField.getPassword()).trim();
            String newCode = new String(newField.getPassword()).trim();

            if (currentCode.isEmpty() || newCode.isEmpty()) {
                showStyledMessageDialog(dialog, "Current and new passwords cannot be empty.", "Security Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            if (!superAdminApprovalPassword.equals(currentCode)) {
                showStyledMessageDialog(dialog, "Incorrect current registration password.", "Security Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            if (!isDifferentPassword(currentCode, newCode)) {
                showStyledMessageDialog(dialog, "New registration password must be different from the current password.", "Security Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            String reviewMessage = "You are about to change the registration password.\n\n"
                + "Current password verified.\n"
                + "New registration password: " + newCode + "\n\n"
                + "Are you sure?";

            if (!confirmAction(reviewMessage)) {
                return;
            }

            superAdminApprovalPassword = newCode;
            saveSuperAdminCodeToFile();
            showStyledMessageDialog(dialog, "Super admin registration password updated.", "Success", JOptionPane.INFORMATION_MESSAGE);
            dialog.dispose();
        });

        cancelButton.addActionListener(e -> dialog.dispose());

        dialog.add(content, BorderLayout.CENTER);
        dialog.add(buttons, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }

    private void setupRegistrationRecoveryQuestion() {
        JDialog dialog = new JDialog(frame, "Recovery Setup", true);
        dialog.setLayout(new BorderLayout(12, 12));
        dialog.setSize(420, 220);
        dialog.setLocationRelativeTo(frame);
        stylePopupDialog(dialog);

        JPanel content = new JPanel(new GridBagLayout());
        content.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        dialog.getContentPane().setBackground(new Color(249, 244, 224));
        content.setBackground(new Color(249, 244, 224));

        JLabel questionLabel = new JLabel("Security Question:");
        questionLabel.setForeground(new Color(120, 90, 20));
        JTextField questionField = new JTextField(registrationRecoveryQuestion);
        questionField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(206, 183, 110), 1),
            BorderFactory.createEmptyBorder(6, 8, 6, 8)
        ));
        JLabel answerLabel = new JLabel("Answer:");
        answerLabel.setForeground(new Color(120, 90, 20));
        JTextField answerField = new JTextField(registrationRecoveryAnswer);
        answerField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(206, 183, 110), 1),
            BorderFactory.createEmptyBorder(6, 8, 6, 8)
        ));

        gbc.gridx = 0;
        gbc.gridy = 0;
        content.add(questionLabel, gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        content.add(questionField, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0;
        content.add(answerLabel, gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        content.add(answerField, gbc);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.setBackground(new Color(249, 244, 224));
        JButton saveButton = createChurchButton("Save", true);
        JButton cancelButton = createChurchButton("Cancel", false);
        buttons.add(cancelButton);
        buttons.add(saveButton);

        saveButton.addActionListener(e -> {
            String question = questionField.getText().trim();
            String answer = answerField.getText().trim();

            if (question.isEmpty() || answer.isEmpty()) {
                showStyledMessageDialog(dialog, "Question and answer cannot be empty.", "Recovery Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            registrationRecoveryQuestion = question;
            registrationRecoveryAnswer = answer;
            saveRegistrationRecoveryToFile();
            showStyledMessageDialog(dialog, "Recovery question saved successfully.", "Success", JOptionPane.INFORMATION_MESSAGE);
            dialog.dispose();
        });

        cancelButton.addActionListener(e -> dialog.dispose());

        dialog.add(content, BorderLayout.CENTER);
        dialog.add(buttons, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }

    private void handleForgetRegistrationPassword() {
        if (registrationRecoveryQuestion == null || registrationRecoveryQuestion.trim().isEmpty()
                || registrationRecoveryAnswer == null || registrationRecoveryAnswer.trim().isEmpty()) {
            showStyledMessageDialog(frame, "Please set a recovery question and answer first.", "Recovery Setup", JOptionPane.INFORMATION_MESSAGE);
            setupRegistrationRecoveryQuestion();
            return;
        }

        JDialog dialog = new JDialog(frame, "Forget Registration Password", true);
        dialog.setLayout(new BorderLayout(12, 12));
        dialog.setSize(520, 300);
        dialog.setLocationRelativeTo(frame);
        stylePopupDialog(dialog);

        JPanel content = new JPanel(new BorderLayout(10, 10));
        content.setBackground(new Color(249, 244, 224));
        content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JPanel topPanel = new JPanel(new BorderLayout());
        dialog.getContentPane().setBackground(new Color(249, 244, 224));
        topPanel.setBackground(new Color(249, 244, 224));

        JButton setupButton = createChurchButton("⋯", false);
        setupButton.setToolTipText("Set or update recovery question");
        setupButton.addActionListener(e -> {
            JDialog securityDialog = new JDialog(dialog, "Security Check", true);
            securityDialog.setLayout(new BorderLayout(12, 12));
            securityDialog.setSize(420, 230);
            securityDialog.setLocationRelativeTo(dialog);
            stylePopupDialog(securityDialog);

            JPanel securityContent = new JPanel(new GridBagLayout());
            securityContent.setBackground(new Color(249, 244, 224));
            securityContent.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));

            GridBagConstraints gbc = new GridBagConstraints();
            gbc.insets = new Insets(8, 8, 8, 8);
            gbc.fill = GridBagConstraints.HORIZONTAL;

            JLabel title = new JLabel("Verify Current Registration Password");
            title.setFont(new Font("SansSerif", Font.BOLD, 20));
            title.setForeground(new Color(120, 90, 20));
            gbc.gridx = 0;
            gbc.gridy = 0;
            gbc.gridwidth = 2;
            securityContent.add(title, gbc);

            JLabel hint = new JLabel("<html><div style='width: 280px;'>Only the current registration password can update the recovery question or answer.</div></html>");
            hint.setForeground(new Color(69, 79, 73));
            gbc.gridy = 1;
            securityContent.add(hint, gbc);

            JLabel passLabel = new JLabel("Current password:");
            passLabel.setForeground(new Color(120, 90, 20));
            gbc.gridy = 2;
            gbc.gridwidth = 1;
            securityContent.add(passLabel, gbc);

            JPasswordField securityField = new JPasswordField();
            securityField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(206, 183, 110), 1),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)
            ));
            gbc.gridx = 1;
            gbc.weightx = 1.0;
            securityContent.add(securityField, gbc);

            JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT));
            footer.setBackground(new Color(249, 244, 224));
            JButton approveButton = createChurchButton("Continue", true);
            JButton cancelButton = createChurchButton("Cancel", false);
            footer.add(cancelButton);
            footer.add(approveButton);

            approveButton.addActionListener(ev -> {
                String currentPassword = new String(securityField.getPassword()).trim();
                if (!superAdminApprovalPassword.equals(currentPassword)) {
                    showStyledMessageDialog(securityDialog,
                        "Incorrect current registration password.",
                        "Security Error",
                        JOptionPane.ERROR_MESSAGE);
                    return;
                }

                securityDialog.dispose();
                dialog.dispose();
                setupRegistrationRecoveryQuestion();
            });

            cancelButton.addActionListener(ev -> securityDialog.dispose());

            securityDialog.add(securityContent, BorderLayout.CENTER);
            securityDialog.add(footer, BorderLayout.SOUTH);
            securityDialog.setVisible(true);
        });
        JLabel topLabel = new JLabel("Recovery question and answer");
        topLabel.setForeground(new Color(120, 90, 20));
        topLabel.setFont(new Font("SansSerif", Font.BOLD, 17));
        topPanel.add(topLabel, BorderLayout.CENTER);
        topPanel.add(setupButton, BorderLayout.EAST);

        JPanel details = new JPanel(new GridLayout(2, 1, 10, 10));
        details.setBackground(new Color(249, 244, 224));
        JLabel questionDisplay = new JLabel("<html><div style='width: 380px;'>Question: " + registrationRecoveryQuestion + "</div></html>");
        questionDisplay.setForeground(new Color(120, 90, 20));
        JLabel answerDisplay = new JLabel("Answer: ********");
        answerDisplay.setForeground(new Color(120, 90, 20));
        details.add(questionDisplay);
        details.add(answerDisplay);

        JButton recoverButton = createChurchButton("Recover Password", true);
        recoverButton.addActionListener(e -> {
            String answer = showStyledInputDialog(dialog, "Answer this question:\n\n" + registrationRecoveryQuestion, "Answer Recovery Question");
            if (answer == null) {
                return;
            }

            if (!registrationRecoveryAnswer.equalsIgnoreCase(answer.trim())) {
                showStyledMessageDialog(dialog, "Incorrect recovery answer.", "Recovery Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            String newCode = showStyledInputDialog(dialog, "Enter a new Super Admin registration password:", "Reset Registration Password");
            if (newCode == null) {
                return;
            }

            String cleaned = newCode.trim();
            if (cleaned.isEmpty()) {
                showStyledMessageDialog(dialog, "The new registration password cannot be empty.", "Recovery Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            if (!isDifferentPassword(superAdminApprovalPassword, cleaned)) {
                showStyledMessageDialog(dialog, "New registration password must be different from the current password.", "Recovery Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            String reviewMessage = "You are resetting the registration password.\n\n"
                + "Recovery answer verified.\n"
                + "New registration password: " + cleaned + "\n\n"
                + "Are you sure?";

            if (!confirmAction(reviewMessage)) {
                return;
            }

            superAdminApprovalPassword = cleaned;
            saveSuperAdminCodeToFile();
            showStyledMessageDialog(dialog, "Registration password recovered successfully.", "Success", JOptionPane.INFORMATION_MESSAGE);
            dialog.dispose();
        });

        content.add(topPanel, BorderLayout.NORTH);
        content.add(details, BorderLayout.CENTER);
        content.add(recoverButton, BorderLayout.SOUTH);

        JButton closeButton = createChurchButton("Close", false);
        closeButton.addActionListener(e -> dialog.dispose());

        dialog.add(content, BorderLayout.CENTER);
        dialog.add(closeButton, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }

    private JPanel createDashboardPanel() {
        dashboardView = new DashboardView(
            () -> {
                if (showStyledConfirmDialog(frame, "Are you sure you want to log out of your account?", "Confirm Logout") != JOptionPane.YES_OPTION) {
                    return;
                }
                UserAccount signedOut = users.get(usernameField.getText().trim());
                AuditLogView.record(signedOut == null ? usernameField.getText().trim() : signedOut.displayName(), "Logout", "Authentication", "", "", "Signed out of SARMS.");
                usernameField.setText("");
                passwordField.setText("");
                clearLoginError();
                signUpUsernameField.setText("");
                signUpPasswordField.setText("");
                if (adminCodeField != null) {
                    adminCodeField.setText("");
                }
                cardLayout.show(cardPanel, "LOGIN");
            },
            this::changeSuperAdminApprovalPassword,
            this::handleForgetRegistrationPassword,
            this::refreshBrandingLogo
        );
        return dashboardView;
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(Login::new);
    }

    static class UserAccount {
        String email;              // the username (users.email column)
        String password;
        String role;               // SUPER_ADMIN / ADMIN / STAFF
        String employeeId = "";    // PDSPA-EMP-001
        String fullName = "";
        String position = "";
        String status = "Active";  // Active / Inactive (accounts are never deleted)
        boolean mustChangePassword;

        UserAccount(String email, String password, String role) {
            this.email = email;
            this.password = password;
            this.role = role;
        }

        String displayName() {
            return fullName == null || fullName.isBlank() ? email : fullName;
        }

        boolean isActive() {
            return !"Inactive".equalsIgnoreCase(status);
        }
    }

}
