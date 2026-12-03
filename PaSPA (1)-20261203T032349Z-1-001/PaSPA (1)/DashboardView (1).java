import java.awt.*;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;
    class DashboardView extends JPanel {
        private final Runnable onLogout;
        private final Runnable onChangeRegistrationPassword;
        private final Runnable onForgetRegistrationPassword;
        private final Runnable onRefreshBranding;
        private final JLabel userRoleLabel = new JLabel();
        private final JLabel userEmailLabel = new JLabel();
        private final JLabel pageTitleLabel = new JLabel("Dashboard");
        private final CardLayout moduleLayout = new CardLayout();
        private final JPanel moduleContainer = new JPanel(moduleLayout);
        private final JPopupMenu settingsPopup = new JPopupMenu();
        private JMenuItem changeRegistrationPasswordItem;
        private boolean isSuperAdminLoggedIn;
        private JButton dashboardNavButton;
        private JButton accountsNavButton;
        private final java.util.List<String> tasks = new java.util.ArrayList<>();
        private final java.util.List<String> completedTaskHistory = new java.util.ArrayList<>();
        private final java.util.List<JPanel> appointmentRows = new java.util.ArrayList<>();
        private final java.util.List<String[]> appointmentRecords = new java.util.ArrayList<>();
        private final java.util.List<String[]> bookEntryRecords = new java.util.ArrayList<>();
        private final java.util.List<String[]> cemeteryRecords = new java.util.ArrayList<>();
        private final java.util.List<String[]> calendarActivities = new java.util.ArrayList<>();
        private final JPanel todoListContainer = new JPanel();
        private final JPanel completedTaskHistoryContainer = new JPanel();
        private final JPanel appointmentsListPanel = new JPanel();
        private final JPanel completedAppointmentsListPanel = new JPanel();
        private final JPanel cancelledAppointmentsListPanel = new JPanel();
        private JPanel dashboardMetricsPanel;
        private JPanel dashboardRequestsChartContainer;
        private JPanel recentActivityTimeline;
        private JPanel reportsCardsPanel;
        private JPanel reportsServiceChartPanel;
        private JPanel reportsStatusChartPanel;
        private DefaultTableModel reportsTableModel;
        private final JTextField appointmentSearchField = new UiKit.HintTextField("Search ID, name, service or OR No.");
        private final JComboBox<String> sacramentFilterCombo = new JComboBox<>(new String[] {"All Types", "Baptism", "Confirmation", "Marriage", "Burial", "Other"});
        private JComboBox<String> newRequestServiceCombo;
        private final JLabel appointmentCountLabel = new JLabel("Showing 0 of 0");
        private JTabbedPane appointmentsTabs;
        private YearMonth displayedCalendarMonth = YearMonth.now();
        private LocalDate selectedCalendarDate;
        private String[] appointmentBeingScheduled;
        private JPanel calendarGrid;
        private JLabel calendarMonthLabel;
        private JLabel calendarSelectionLabel;
        private JComboBox<String> calendarTimeCombo;
        private JButton saveScheduleButton;
        private JTextField calendarDateFieldTarget;
        private JPanel calendarSchedulePanel;

        // SARMS redesign: role, sidebar and dashboard state
        private String currentRole = "";
        private String currentUsername = "";
        private String currentDisplayName = "";
        private final java.util.Map<String, NavButton> navButtons = new java.util.LinkedHashMap<>();
        private final java.util.List<JComponent> adminOnlyComponents = new java.util.ArrayList<>();
        private final java.util.List<JComponent> superAdminOnlyComponents = new java.util.ArrayList<>();
        private final JLabel requestsCountBadge = UiKit.countBadge();
        private final JLabel breadcrumbLabel = new JLabel();
        private final JPanel roleTagsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        private NavButton settingsNavButton;
        private UiKit.ScrollBody dashboardBody;
        private JLabel sidebarLogoLabel;

        // Requests page. Appointment record layout (index -> column):
        //  0 reference_id, 1 full_name (client), 2 sacrament_type (service), 3 detail_4 (subject),
        //  4 scheduled_date (approved date), 5 status, 6 detail_7 (purpose), 7 contact_number,
        //  8 detail_9 (email), 9 notes, 10 created_at, 11 detail_12 (OR No.),
        //  12..16 the columns below, added for the SARMS request flow.
        private static final int REC_PREFERRED = 12;
        private static final int REC_APPROVED_TIME = 13;
        private static final int REC_RECEIPT_DATE = 14;
        private static final int REC_VERIFIED_BY = 15;
        private static final int REC_REASON = 16;
        private static final int REC_LEN = 17;
        private static final String APPOINTMENT_COLUMNS = "reference_id, full_name, sacrament_type, detail_4, scheduled_date, "
            + "status, detail_7, contact_number, detail_9, notes, created_at, detail_12, "
            + "preferred_schedule, approved_time, receipt_date, verified_by, status_reason";
        private static final String[] REQUEST_STATUSES = {"All", "Pending", "Verified", "Scheduled", "Rejected", "Completed", "Cancelled"};
        private static final double[] REQUEST_COLUMNS = {1.1, 1.5, 1.7, 0.9, 1.2, 1.3, 1.0, 1.0, 0.5};
        private final CardLayout requestsCards = new CardLayout();
        private final JPanel requestsCardPanel = new JPanel(requestsCards);
        private JPanel requestsRowsPanel;
        private JPanel requestsFilterBar;
        private String requestsStatusFilter = "All";
        private UiKit.ScrollBody requestDetailBody;
        private String openRequestRef;

        DashboardView(Runnable onLogout, Runnable onChangeRegistrationPassword, Runnable onForgetRegistrationPassword, Runnable onRefreshBranding) {
            this.onLogout = onLogout;
            this.onChangeRegistrationPassword = onChangeRegistrationPassword;
            this.onForgetRegistrationPassword = onForgetRegistrationPassword;
            this.onRefreshBranding = onRefreshBranding;

            setLayout(new BorderLayout());
            setBackground(UiKit.BG);

            JPanel sidebar = createSidebar();
            add(sidebar, BorderLayout.WEST);

            JPanel mainArea = new JPanel(new BorderLayout());
            mainArea.setBackground(UiKit.BG);

            // Top bar: "SARMS > Page" on the left, today's date on the right.
            JPanel topBar = new JPanel(new BorderLayout());
            topBar.setBackground(UiKit.BG);
            topBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiKit.BORDER),
                BorderFactory.createEmptyBorder(14, 26, 14, 26)
            ));
            breadcrumbLabel.setFont(UiKit.font(Font.PLAIN, 13));
            breadcrumbLabel.setForeground(UiKit.MUTED);
            topBar.add(breadcrumbLabel, BorderLayout.WEST);
            JLabel dateLabel = UiKit.label(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.ENGLISH)),
                Font.PLAIN, 13, UiKit.TEXT);
            JPanel topRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
            topRight.setOpaque(false);
            topRight.add(dateLabel);
            UiKit.RoundButton publicWebsite = UiKit.outlineButton("Public website");
            publicWebsite.setFont(UiKit.font(Font.BOLD, 12));
            publicWebsite.addActionListener(e -> openParishWebsite());
            topRight.add(publicWebsite);
            JButton accountOptions = UiKit.linkButton("Account options");
            accountOptions.addActionListener(e -> settingsPopup.show(accountOptions, 0, accountOptions.getHeight()));
            topRight.add(accountOptions);
            UiKit.RoundButton helpButton = UiKit.outlineButton("?  How to use this page");
            helpButton.setFont(UiKit.font(Font.PLAIN, 12));
            helpButton.setForeground(UiKit.TEXT);
            helpButton.setBorder(BorderFactory.createEmptyBorder(5, 12, 5, 12));
            helpButton.addActionListener(e -> showPageHelp());
            topRight.add(helpButton);
            topBar.add(topRight, BorderLayout.EAST);
            mainArea.add(topBar, BorderLayout.NORTH);

            JPanel body = new JPanel(new BorderLayout());
            body.setBackground(UiKit.BG);
            body.setBorder(BorderFactory.createEmptyBorder(18, 26, 18, 26));
            pageTitleLabel.setFont(UiKit.font(Font.BOLD, 24));
            pageTitleLabel.setForeground(UiKit.TEXT);
            pageTitleLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
            body.add(pageTitleLabel, BorderLayout.NORTH);

            moduleContainer.setOpaque(false);
            moduleContainer.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
            AdminSettingsView adminSettings = new AdminSettingsView(() -> currentDisplayName, () -> { refreshParishLogo(); onRefreshBranding.run(); });
            moduleContainer.add(buildDashboardModule(), "DASHBOARD");
            moduleContainer.add(buildAppointmentsModule(), "APPOINTMENTS");
            moduleContainer.add(buildCertificatesModule(), "CERTIFICATES");
            moduleContainer.add(buildBookEntriesModule(), "BOOK_ENTRIES");
            moduleContainer.add(buildFuneralModule(), "FUNERAL");
            moduleContainer.add(buildCalendarModule(), "CALENDAR");
            moduleContainer.add(buildReportsModule(), "REPORTS");
            moduleContainer.add(buildAccountsModule(), "ACCOUNTS");
            moduleContainer.add(buildCertIssuanceModule(), "CERT_ISSUANCE");
            moduleContainer.add(adminSettings.serviceConfiguration(), "SERVICE_CONFIG");
            moduleContainer.add(adminSettings.systemSettings(), "SYSTEM_SETTINGS");
            moduleContainer.add(AuditLogView.create(), "ACTIVITY_LOGS");
            body.add(moduleContainer, BorderLayout.CENTER);
            mainArea.add(body, BorderLayout.CENTER);
            add(mainArea, BorderLayout.CENTER);

            buildSettingsMenu();
            switchModule("DASHBOARD");

            // Check the database every 3 seconds so rows added in XAMPP/phpMyAdmin show up automatically.
            new javax.swing.Timer(3000, e -> reloadAppointmentsIfChanged()).start();
        }

        private void buildSettingsMenu() {
            changeRegistrationPasswordItem = new JMenuItem("Change Registration Password");
            changeRegistrationPasswordItem.addActionListener(e -> {
                if (!isSuperAdminLoggedIn) {
                    Login.showStyledMessageDialog(this, "Only the Super Admin can change the registration password.", "Access Restricted", JOptionPane.WARNING_MESSAGE);
                    return;
                }
                onChangeRegistrationPassword.run();
            });
            changeRegistrationPasswordItem.setVisible(false);
            settingsPopup.add(changeRegistrationPasswordItem);

            JMenuItem forgetPasswordItem = new JMenuItem("Forget Password");
            forgetPasswordItem.addActionListener(e -> onForgetRegistrationPassword.run());
            settingsPopup.add(forgetPasswordItem);

            settingsPopup.addSeparator();
            JMenuItem logoutItem = new JMenuItem("Logout");
            logoutItem.addActionListener(e -> onLogout.run());
            settingsPopup.add(logoutItem);
        }

        /** Sidebar item: rounded gold fill when selected, light hover otherwise. */
        private static class NavButton extends JButton {
            private boolean selected;

            NavButton(String text) {
                super(text);
                setLayout(new BorderLayout());
                setHorizontalAlignment(SwingConstants.LEFT);
                setFont(UiKit.font(Font.PLAIN, 14));
                setForeground(UiKit.TEXT);
                setFocusPainted(false);
                setContentAreaFilled(false);
                setBorderPainted(false);
                setOpaque(false);
                setRolloverEnabled(true);
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                setBorder(BorderFactory.createEmptyBorder(9, 14, 9, 10));
                setAlignmentX(Component.LEFT_ALIGNMENT);
                setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
                setPreferredSize(new Dimension(220, 38));
            }

            void setSelectedItem(boolean value) {
                selected = value;
                setForeground(value ? Color.WHITE : UiKit.TEXT);
                setFont(UiKit.font(value ? Font.BOLD : Font.PLAIN, 14));
                repaint();
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                if (selected) {
                    g2.setColor(UiKit.GOLD);
                    g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
                } else if (getModel().isRollover()) {
                    g2.setColor(UiKit.TILE_HOVER);
                    g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
                }
                g2.dispose();
                super.paintComponent(g);
            }
        }

        private NavButton addNavItem(JPanel navPanel, String text, String moduleKey) {
            NavButton button = new NavButton(text);
            if (moduleKey != null) {
                button.setIcon(UiKit.navIcon(moduleKey, false));
                button.setIconTextGap(12);
                navButtons.put(moduleKey, button);
                if ("APPOINTMENTS".equals(moduleKey)) {
                    button.addActionListener(e -> showRequestsList(null));
                } else {
                    button.addActionListener(e -> switchModule(moduleKey));
                }
            }
            navPanel.add(button);
            navPanel.add(Box.createVerticalStrut(2));
            return button;
        }

        private JLabel addNavSection(JPanel navPanel, String title) {
            JLabel label = UiKit.caps(title, UiKit.GOLD_TEXT, 10);
            label.setBorder(BorderFactory.createEmptyBorder(16, 10, 6, 0));
            label.setAlignmentX(Component.LEFT_ALIGNMENT);
            navPanel.add(label);
            return label;
        }

        private JPanel createSidebar() {
            JPanel sidebar = new JPanel(new BorderLayout());
            sidebar.setBackground(Color.WHITE);
            sidebar.setPreferredSize(new Dimension(250, 0));
            sidebar.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, UiKit.BORDER));

            // Brand: small logo + "San Pedro Apostol / PARISH RECORDS · SARMS"
            JPanel brand = new JPanel(new BorderLayout(10, 0));
            brand.setOpaque(false);
            brand.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiKit.BORDER),
                BorderFactory.createEmptyBorder(14, 16, 14, 12)
            ));
            JLabel logo = sidebarLogoLabel = new JLabel();
            ImageIcon logoIcon = UiKit.logoIcon(34);
            if (logoIcon != null) {
                logo.setIcon(logoIcon);
            }
            brand.add(logo, BorderLayout.WEST);
            JPanel brandText = new JPanel();
            brandText.setOpaque(false);
            brandText.setLayout(new BoxLayout(brandText, BoxLayout.Y_AXIS));
            brandText.add(UiKit.label("San Pedro Apostol", Font.BOLD, 15, UiKit.GOLD));
            brandText.add(Box.createVerticalStrut(2));
            brandText.add(UiKit.caps("Parish Records · SARMS", UiKit.MUTED, 9));
            brand.add(brandText, BorderLayout.CENTER);

            JPanel navPanel = new JPanel();
            navPanel.setLayout(new BoxLayout(navPanel, BoxLayout.Y_AXIS));
            navPanel.setOpaque(false);
            navPanel.setBorder(BorderFactory.createEmptyBorder(0, 10, 10, 10));

            addNavSection(navPanel, "Operations");
            dashboardNavButton = addNavItem(navPanel, "Dashboard", "DASHBOARD");
            NavButton requestsButton = addNavItem(navPanel, "Requests", "APPOINTMENTS");
            requestsButton.add(requestsCountBadge, BorderLayout.EAST);
            addNavItem(navPanel, "Calendar", "CALENDAR");
            addNavItem(navPanel, "Book Entity", "BOOK_ENTRIES");
            addNavItem(navPanel, "Certificates", "CERTIFICATES");
            addNavItem(navPanel, "Certificate Issuance", "CERT_ISSUANCE");
            addNavItem(navPanel, "Reports", "REPORTS");

            // Hidden for Staff (see setUser).
            adminOnlyComponents.add(addNavSection(navPanel, "Administration"));
            accountsNavButton = addNavItem(navPanel, "Staff Accounts", "ACCOUNTS");
            adminOnlyComponents.add(accountsNavButton);
            adminOnlyComponents.add(addNavItem(navPanel, "Service Configuration", "SERVICE_CONFIG"));
            settingsNavButton = addNavItem(navPanel, "System Settings", null);
            settingsNavButton.setIcon(UiKit.navIcon("SETTINGS", false));
            settingsNavButton.setIconTextGap(12);
            settingsNavButton.addActionListener(e -> switchModule("SYSTEM_SETTINGS"));
            adminOnlyComponents.add(settingsNavButton);

            // Only the designated Super Admin sees this section (see setUser).
            superAdminOnlyComponents.add(addNavSection(navPanel, "Superadmin"));
            superAdminOnlyComponents.add(addNavItem(navPanel, "Activity Logs / Audit Logs", "ACTIVITY_LOGS"));

            JPanel navHolder = new JPanel(new BorderLayout());
            navHolder.setOpaque(false);
            navHolder.add(navPanel, BorderLayout.NORTH);
            JScrollPane navScroll = new JScrollPane(navHolder);
            navScroll.setBorder(BorderFactory.createEmptyBorder());
            navScroll.getViewport().setBackground(Color.WHITE);
            navScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);

            // Footer: "Signed in as", name, @username, role tags, Sign out.
            JPanel footer = new JPanel();
            footer.setLayout(new BoxLayout(footer, BoxLayout.Y_AXIS));
            footer.setBackground(UiKit.SIDEBAR_FOOTER);
            footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UiKit.BORDER),
                BorderFactory.createEmptyBorder(12, 14, 14, 14)
            ));
            JLabel signedInAs = UiKit.label("Signed in as", Font.PLAIN, 12, UiKit.MUTED);
            userRoleLabel.setFont(UiKit.font(Font.BOLD, 14));
            userRoleLabel.setForeground(UiKit.TEXT);
            userEmailLabel.setFont(UiKit.font(Font.PLAIN, 12));
            userEmailLabel.setForeground(UiKit.MUTED);
            roleTagsPanel.setOpaque(false);
            roleTagsPanel.setBorder(BorderFactory.createEmptyBorder(6, -4, 10, 0));
            for (JComponent c : new JComponent[] {signedInAs, userRoleLabel, userEmailLabel, roleTagsPanel}) {
                c.setAlignmentX(Component.LEFT_ALIGNMENT);
                footer.add(c);
                footer.add(Box.createVerticalStrut(2));
            }
            roleTagsPanel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));

            UiKit.RoundButton signOut = new UiKit.RoundButton("⇥  Sign out", Color.WHITE, new Color(214, 196, 150), UiKit.TEXT, 10);
            signOut.setFont(UiKit.font(Font.PLAIN, 13));
            signOut.setAlignmentX(Component.LEFT_ALIGNMENT);
            signOut.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
            signOut.addActionListener(e -> onLogout.run());
            footer.add(signOut);

            sidebar.add(brand, BorderLayout.NORTH);
            sidebar.add(navScroll, BorderLayout.CENTER);
            sidebar.add(footer, BorderLayout.SOUTH);
            return sidebar;
        }

        private void refreshParishLogo() {
            if (sidebarLogoLabel != null) sidebarLogoLabel.setIcon(UiKit.logoIcon(34));
            CertificatePage.invalidateImages();
            repaint();
        }

        private String pageTitleFor(String key) {
            switch (key) {
                case "APPOINTMENTS": return "Requests";
                case "CERTIFICATES": return "Certificates";
                case "BOOK_ENTRIES": return "Book Entity";
                case "FUNERAL": return "Funeral / Campo Santo";
                case "CALENDAR": return "Calendar";
                case "REPORTS": return "Reports";
                case "ACCOUNTS": return "Staff Accounts";
                case "CERT_ISSUANCE": return "Certificate Issuance";
                case "SERVICE_CONFIG": return "Service Configuration";
                case "SYSTEM_SETTINGS": return "System Settings";
                case "ACTIVITY_LOGS": return "Activity Logs / Audit Logs";
                default: return "Dashboard";
            }
        }

        private void openParishWebsite() {
            String address = AdminSettingsView.setting("parish_facebook", "facebook.com/PdSPAVinzons").trim();
            if (!address.startsWith("http://") && !address.startsWith("https://")) address = "https://" + address;
            try { Desktop.getDesktop().browse(new java.net.URI(address)); }
            catch (Exception ex) { Login.showStyledMessageDialog(this, "Could not open the parish website: " + ex.getMessage(), "Public Website", JOptionPane.ERROR_MESSAGE); }
        }

        private String currentModuleKey = "DASHBOARD";

        private void showPageHelp() {
            String text;
            switch (currentModuleKey) {
                case "APPOINTMENTS":
                    text = "Every request from parishioners is in one list. Use the status chips or search to find one, then Open it.\n\n"
                        + "Pending → Verify (record the OR No. once paid) → Approve Schedule (pick a date on the Calendar) → Mark Completed.\n"
                        + "Reject and Cancel always ask for a reason.";
                    break;
                case "CALENDAR":
                    text = "Approved appointments come from Requests and can't be edited here; click one to open its request.\n\n"
                        + "Use + Add Activity for masses, parish activities, holidays and closed office days. Click an activity to edit, cancel or delete it.\n\n"
                        + "Blocking activities and Closed Office Days stop a request from being approved at that time.\n"
                        + "Use the category chips to filter, and Show cancelled to see cancelled activities.";
                    break;
                case "CERTIFICATES":
                    text = "Requests with a recorded OR and a printable certificate are listed here.\n\n"
                        + "Preview shows the certificate filled from the request and its Book Entity entry. Print & Issue gives it the next "
                        + "certificate number once it is saved as PDF or printed. Reprinting keeps the number and asks for a reason.";
                    break;
                case "ACCOUNTS":
                    text = "Everyone who can sign in to SARMS. Accounts are never deleted; Deactivate removes access and Activate restores it.\n\n"
                        + "+ Create Account makes a Staff or Admin account and shows a one-time temporary password to hand over privately. "
                        + "The user chooses their own password the first time they sign in.\n"
                        + "Reset Password opens the registration-password options (Change Registration Password is for the Super Admin).\n"
                        + "Admins can't edit, reset or deactivate the Super Admin account.";
                    break;
                case "CERT_ISSUANCE":
                    text = "Every certificate ever issued, newest at the bottom. Records are never deleted.\n\n"
                        + "Details shows who issued it and the last reprint. Reprint asks for a reason; Void (Admin and Super Admin only) "
                        + "marks it Voided so the request can be issued a new number.\n"
                        + "Export CSV saves the rows currently shown.";
                    break;
                case "SERVICE_CONFIG":
                    text = "Choose a parish service to edit its name, fee, description, printing requirement, availability, scheduling rules, duration, and calendar category. Changes apply to new requests.";
                    break;
                case "SYSTEM_SETTINGS":
                    text = "Update the parish profile, office hours, certificate branding, and database backup settings. Restore actions are recorded with a reason.";
                    break;
                case "DASHBOARD":
                    text = "A summary of today: requests waiting for you, upcoming activities for the next 3 weeks and shortcuts to common tasks.";
                    break;
                default:
                    text = "Use the sidebar to move between pages. Your role decides which pages you can see.";
            }
            Login.showStyledMessageDialog(this, text, "How to use: " + pageTitleFor(currentModuleKey), JOptionPane.INFORMATION_MESSAGE);
        }

        private void switchModule(String key) {
            if (("ACCOUNTS".equals(key) || "SERVICE_CONFIG".equals(key) || "SYSTEM_SETTINGS".equals(key)) && "STAFF".equals(currentRole)) {
                key = "DASHBOARD"; // Staff never reach administration pages.
            }
            if ("ACTIVITY_LOGS".equals(key) && !"SUPER_ADMIN".equals(currentRole)) {
                key = "DASHBOARD"; // Activity logs are for the designated Super Admin only.
            }
            if ("DASHBOARD".equals(key)) {
                refreshDashboardData();
            }
            if ("REPORTS".equals(key)) {
                refreshReportsData();
            }
            if ("ACTIVITY_LOGS".equals(key)) {
                AuditLogView.refresh();
            }
            if ("APPOINTMENTS".equals(key) && newRequestServiceCombo != null) {
                String selectedService = (String) newRequestServiceCombo.getSelectedItem();
                newRequestServiceCombo.setModel(new DefaultComboBoxModel<>(AdminSettingsView.activeRequestServices()));
                if (selectedService != null) newRequestServiceCombo.setSelectedItem(selectedService);
            }
            moduleLayout.show(moduleContainer, key);
            currentModuleKey = key;
            String title = pageTitleFor(key);
            pageTitleLabel.setText(title);
            pageTitleLabel.setVisible(!"DASHBOARD".equals(key) && !"APPOINTMENTS".equals(key) && !"CALENDAR".equals(key)
                && !"BOOK_ENTRIES".equals(key) && !"CERTIFICATES".equals(key) && !"CERT_ISSUANCE".equals(key)
                && !"ACCOUNTS".equals(key) && !"SERVICE_CONFIG".equals(key) && !"SYSTEM_SETTINGS".equals(key) && !"ACTIVITY_LOGS".equals(key));
            breadcrumbLabel.setText("<html>SARMS &nbsp;&rsaquo;&nbsp; <b><font color='#1C1917'>" + UiKit.esc(title) + "</font></b></html>");
            for (java.util.Map.Entry<String, NavButton> entry : navButtons.entrySet()) {
                entry.getValue().setSelectedItem(entry.getKey().equals(key));
            }
        }

        /** Placeholder card for pages that come in a later step. */
        private JPanel buildComingSoonModule(String title, String description) {
            JPanel root = new JPanel(new BorderLayout());
            root.setOpaque(false);
            JPanel body = new JPanel();
            body.setOpaque(false);
            body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
            JLabel heading = UiKit.label("Coming soon", Font.BOLD, 15, UiKit.TEXT);
            JLabel text = new JLabel("<html><div style='width:520px'>" + UiKit.esc(description) + "</div></html>");
            text.setFont(UiKit.font(Font.PLAIN, 13));
            text.setForeground(UiKit.MUTED);
            body.add(heading);
            body.add(Box.createVerticalStrut(6));
            body.add(text);
            UiKit.RoundedPanel card = UiKit.card(new BorderLayout());
            card.add(body, BorderLayout.CENTER);
            root.add(card, BorderLayout.NORTH);
            return root;
        }

        void showDashboard() {
            switchModule("DASHBOARD");
        }

        private static JPanel createMetricCard(String title, String value, String detail, Color accent) {
            JPanel card = new JPanel();
            card.setLayout(new BorderLayout());
            card.setBackground(new Color(255, 255, 255));
            card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(226, 232, 240), 1),
                BorderFactory.createEmptyBorder(16, 18, 16, 18)
            ));

            JLabel titleLabel = new JLabel(title);
            titleLabel.setForeground(new Color(75, 85, 99));
            titleLabel.setFont(new Font("SansSerif", Font.PLAIN, 13));

            JLabel valueLabel = new JLabel(value);
            valueLabel.setForeground(new Color(17, 24, 39));
            valueLabel.setFont(new Font("SansSerif", Font.BOLD, 28));

            JLabel detailLabel = new JLabel(detail);
            detailLabel.setForeground(accent.darker());
            detailLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));

            JPanel top = new JPanel(new BorderLayout());
            top.setOpaque(false);
            top.add(titleLabel, BorderLayout.NORTH);
            top.add(valueLabel, BorderLayout.CENTER);
            card.add(top, BorderLayout.CENTER);
            card.add(detailLabel, BorderLayout.SOUTH);
            card.setToolTipText(title + ": " + detail);
            return card;
        }

        private static JLabel createStatusBadge(String text, String type) {
            Color bg;
            Color fg;
            switch (type) {
                case "success": bg = new Color(220, 252, 231); fg = new Color(22, 101, 52); break;
                case "warning": bg = new Color(254, 243, 199); fg = new Color(120, 53, 15); break;
                case "info": bg = new Color(219, 234, 254); fg = new Color(30, 64, 175); break;
                case "danger": bg = new Color(254, 226, 226); fg = new Color(153, 27, 27); break;
                default: bg = new Color(243, 244, 246); fg = new Color(31, 41, 55); break;
            }
            JLabel badge = new JLabel(text);
            badge.setOpaque(true);
            badge.setBackground(bg);
            badge.setForeground(fg);
            badge.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
            badge.setFont(new Font("SansSerif", Font.BOLD, 11));
            return badge;
        }

        private static JPanel createActionButton(String text, Color bg, Color fg) {
            JButton button = new JButton(text);
            button.setFocusPainted(false);
            button.setBackground(bg);
            button.setForeground(fg);
            button.setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 10));
            button.setFont(new Font("SansSerif", Font.BOLD, 11));
            return new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 0)) {{
                setOpaque(false);
                add(button);
            }};
        }

        private static class ValueBar extends JPanel {
            private final int value;
            private final int maxValue;
            private final Color color;

            private ValueBar(int value, int maxValue, Color color) {
                this.value = value;
                this.maxValue = maxValue;
                this.color = color;
                setOpaque(false);
                setPreferredSize(new Dimension(180, 18));
            }

            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                int width = getWidth();
                int height = getHeight();
                int barWidth = maxValue > 0 ? (int) Math.round((value * 1.0 * width) / maxValue) : 0;
                g2.setColor(new Color(243, 244, 246));
                for (int tick = 0; tick <= maxValue; tick++) {
                    int y = (int) Math.round((tick / (double) maxValue) * height);
                    g2.drawLine(0, y, width, y);
                }
                g2.setColor(color);
                g2.fillRoundRect(0, 4, barWidth, height - 8, 10, 10);
                g2.dispose();
            }
        }

        private JPanel createValueBarChart(String title, String[] labels, int[] values, Color[] colors) {
            JPanel panel = new JPanel(new BorderLayout(10, 10));
            panel.setBackground(new Color(255, 255, 255));
            panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(226, 232, 240), 1),
                BorderFactory.createEmptyBorder(16, 16, 16, 16)
            ));

            JLabel titleLabel = new JLabel(title);
            titleLabel.setFont(new Font("SansSerif", Font.BOLD, 16));
            titleLabel.setForeground(new Color(31, 41, 55));
            panel.add(titleLabel, BorderLayout.NORTH);

            int maxValue = 0;
            for (int value : values) {
                maxValue = Math.max(maxValue, value);
            }
            maxValue = Math.max(maxValue, 1);

            int totalValue = 0;
            for (int value : values) {
                totalValue += value;
            }

            JPanel chartPanel = new JPanel(new BorderLayout());
            chartPanel.setOpaque(false);

            JPanel rows = new JPanel();
            rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
            rows.setOpaque(false);
            for (int i = 0; i < labels.length; i++) {
                JPanel row = new JPanel(new BorderLayout(10, 0));
                row.setOpaque(false);
                JLabel label = new JLabel(labels[i]);
                label.setFont(new Font("SansSerif", Font.PLAIN, 12));
                label.setForeground(new Color(55, 65, 81));
                label.setPreferredSize(new Dimension(140, 18));
                label.setMinimumSize(new Dimension(140, 18));
                label.setMaximumSize(new Dimension(140, 18));

                ValueBar bar = new ValueBar(values[i], maxValue, colors[i]);
                double percentage = totalValue > 0 ? (values[i] * 100.0) / totalValue : 0.0;
                bar.setToolTipText(String.format(Locale.ROOT, "%s: %.1f%% (%d requests)", labels[i], percentage, values[i]));
                JPanel barHolder = new JPanel(new BorderLayout());
                barHolder.setOpaque(false);
                barHolder.add(bar, BorderLayout.CENTER);

                row.add(label, BorderLayout.WEST);
                row.add(barHolder, BorderLayout.CENTER);
                rows.add(row);
                rows.add(Box.createVerticalStrut(8));
            }

            JScrollPane chartScrollPane = new JScrollPane(rows,
                ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            chartScrollPane.setBorder(BorderFactory.createEmptyBorder());
            chartScrollPane.getViewport().setOpaque(false);
            chartScrollPane.setOpaque(false);
            chartScrollPane.getVerticalScrollBar().setUnitIncrement(18);
            chartPanel.add(chartScrollPane, BorderLayout.CENTER);
            panel.add(chartPanel, BorderLayout.CENTER);
            return panel;
        }

        private JPanel createRequestsChartPanel() {
            String[] labels = {
                "Baptismal",
                "Confirmation",
                "First Holy Communion",
                "Matrimony",
                "Burial/Death",
                "No Record",
                "Good Standing/Membership"
            };
            int[] counts = new int[labels.length];
            for (String[] record : appointmentRecords) {
                String sacrament = record.length > 2 ? record[2] : "";
                for (int i = 0; i < labels.length; i++) {
                    if (matchesChartServiceType(sacrament, labels[i])) {
                        counts[i]++;
                        break;
                    }
                }
            }
            Color[] colors = {
                new Color(59, 130, 246),
                new Color(34, 197, 94),
                new Color(245, 158, 11),
                new Color(239, 68, 68),
                new Color(139, 92, 246),
                new Color(20, 184, 166),
                new Color(100, 116, 139)
            };
            Integer[] order = new Integer[labels.length];
            for (int i = 0; i < order.length; i++) order[i] = i;
            java.util.Arrays.sort(order, (first, second) -> {
                int countComparison = Integer.compare(counts[second], counts[first]);
                return countComparison != 0 ? countComparison : Integer.compare(first, second);
            });

            String[] sortedLabels = new String[labels.length];
            int[] sortedCounts = new int[counts.length];
            Color[] sortedColors = new Color[colors.length];
            for (int i = 0; i < order.length; i++) {
                int index = order[i];
                sortedLabels[i] = labels[index];
                sortedCounts[i] = counts[index];
                sortedColors[i] = colors[index];
            }
            return createValueBarChart("Requests by Sacrament Type", sortedLabels, sortedCounts, sortedColors);
        }

        private boolean matchesChartServiceType(String value, String serviceType) {
            if (value == null) return false;
            if ("Baptismal".equals(serviceType)) return value.equalsIgnoreCase("Baptismal") || value.equalsIgnoreCase("Baptism");
            if ("Matrimony".equals(serviceType)) return value.equalsIgnoreCase("Matrimony") || value.equalsIgnoreCase("Marriage");
            if ("Burial/Death".equals(serviceType)) return value.equalsIgnoreCase("Burial/Death") || value.equalsIgnoreCase("Burial");
            return value.equalsIgnoreCase(serviceType);
        }

        private int countAppointmentsWithStatus(String status) {
            int count = 0;
            for (String[] record : appointmentRecords) {
                if (record.length > 5 && status.equalsIgnoreCase(record[5])) count++;
            }
            return count;
        }

        private void refreshDashboardData() {
            int pending = countAppointmentsWithStatus("Pending");
            requestsCountBadge.setText(pending > 0 ? String.valueOf(pending) : "");
            requestsCountBadge.repaint();
            if (dashboardBody == null) return;

            boolean isStaff = "STAFF".equals(currentRole);
            boolean isSuperAdmin = "SUPER_ADMIN".equals(currentRole);
            java.util.List<String[]> upcoming = collectUpcomingActivities(21);
            int activitiesToday = 0;
            for (String[] item : upcoming) {
                if (LocalDate.now().toString().equals(item[0])) activitiesToday++;
            }

            dashboardBody.removeAll();
            JPanel top = new JPanel(new BorderLayout(0, 16));
            top.setOpaque(false);
            top.add(createDashboardBanner(pending, activitiesToday), BorderLayout.NORTH);

            JPanel stats = new JPanel(new GridLayout(1, 4, 14, 0));
            stats.setOpaque(false);
            stats.add(createStatCard("Pending Requests", pending, "Awaiting verification", new Color(120, 86, 30)));
            stats.add(createStatCard("Verified Requests", countAppointmentsWithStatus("Verified"), "OR recorded \u00B7 awaiting schedule", new Color(37, 99, 235)));
            stats.add(createStatCard("Scheduled Requests", countAppointmentsWithStatus("Scheduled"), "Final schedule approved", new Color(21, 128, 61)));
            stats.add(createStatCard("Upcoming Activities", upcoming.size(), "Next 3 weeks", new Color(202, 160, 60)));
            top.add(stats, BorderLayout.CENTER);
            dashboardBody.add(top, BorderLayout.NORTH);

            // Two columns: left (activities, chart) and right (shortcuts, role panels).
            JPanel columns = new JPanel(new GridBagLayout());
            columns.setOpaque(false);
            GridBagConstraints c = new GridBagConstraints();
            c.gridy = 0;
            c.anchor = GridBagConstraints.NORTH;
            c.fill = GridBagConstraints.HORIZONTAL;
            c.gridx = 0;
            c.weightx = 0.56;
            c.insets = new Insets(0, 0, 0, 16);
            columns.add(stackVertically(
                createUpcomingActivitiesCard(upcoming),
                UiKit.titledCard("Requests by Service", "All requests on file", null, createServiceBarChart())
            ), c);
            c.gridx = 1;
            c.weightx = 0.44;
            c.insets = new Insets(0, 0, 0, 0);
            if (isStaff) {
                columns.add(stackVertically(createShortcutsCard(pending), createNeedsAttentionCard()), c);
            } else {
                columns.add(stackVertically(createShortcutsCard(pending), createAdministrationCard(isSuperAdmin), createStaffActivityCard()), c);
            }
            dashboardBody.add(columns, BorderLayout.CENTER);
            dashboardBody.revalidate();
            dashboardBody.repaint();
        }

        private JPanel stackVertically(JComponent... items) {
            JPanel stack = new JPanel(new GridBagLayout());
            stack.setOpaque(false);
            GridBagConstraints c = new GridBagConstraints();
            c.gridx = 0;
            c.weightx = 1;
            c.fill = GridBagConstraints.HORIZONTAL;
            for (int i = 0; i < items.length; i++) {
                c.gridy = i;
                c.insets = new Insets(0, 0, i == items.length - 1 ? 0 : 16, 0);
                stack.add(items[i], c);
            }
            return stack;
        }

        private JPanel createDashboardBanner(int pending, int activitiesToday) {
            JPanel banner = new JPanel(new BorderLayout()) {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    int w = getWidth();
                    int h = getHeight();
                    java.awt.geom.RoundRectangle2D shape = new java.awt.geom.RoundRectangle2D.Float(0, 0, w - 1, h - 1, 16, 16);
                    g2.setPaint(new GradientPaint(0, 0, new Color(255, 248, 228), w, 0, new Color(250, 236, 200)));
                    g2.fill(shape);
                    java.awt.image.BufferedImage photo = UiKit.churchPhoto();
                    if (photo != null) {
                        g2.setClip(shape);
                        int px = (int) (w * 0.42);
                        UiKit.drawCover(g2, photo, photo.getWidth(), photo.getHeight(), px, 0, w - px, h);
                        // Fade the photo into the cream on its left edge.
                        g2.setPaint(new GradientPaint(px, 0, new Color(255, 248, 228, 255), px + (w - px) * 0.45f, 0, new Color(255, 248, 228, 0)));
                        g2.fillRect(px, 0, w - px, h);
                        g2.setClip(null);
                    }
                    g2.setColor(UiKit.BORDER);
                    g2.draw(shape);
                    g2.dispose();
                }
            };
            banner.setOpaque(false);
            banner.setBorder(BorderFactory.createEmptyBorder(22, 28, 22, 28));
            banner.setPreferredSize(new Dimension(100, 150));

            JPanel text = new JPanel();
            text.setOpaque(false);
            text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
            JLabel parish = UiKit.caps("Parroquia de San Pedro Apostol · Vinzons", UiKit.GOLD_TEXT, 11);
            int hour = LocalDateTime.now().getHour();
            String greeting = hour < 12 ? "Good morning" : hour < 18 ? "Good afternoon" : "Good evening";
            JLabel hello = new JLabel("<html>" + greeting + ", <font color='#8A6512'>" + UiKit.esc(currentUsername) + "</font></html>");
            hello.setFont(UiKit.font(Font.BOLD, 34));
            hello.setForeground(UiKit.TEXT);
            JLabel summary = new JLabel("<html>You have <b>" + pending + " pending request" + (pending == 1 ? "" : "s")
                + "</b> and <b>" + activitiesToday + " activit" + (activitiesToday == 1 ? "y" : "ies") + "</b> today.</html>");
            summary.setFont(UiKit.font(Font.PLAIN, 14));
            summary.setForeground(UiKit.TEXT);
            text.add(parish);
            text.add(Box.createVerticalStrut(6));
            text.add(hello);
            text.add(Box.createVerticalStrut(6));
            text.add(summary);
            banner.add(text, BorderLayout.WEST);
            return banner;
        }

        private JPanel createStatCard(String title, int value, String detail, Color accent) {
            UiKit.RoundedPanel card = new UiKit.RoundedPanel(new BorderLayout(0, 4), Color.WHITE, UiKit.BORDER, 12);
            card.setTopAccent(accent);
            card.setBorder(BorderFactory.createEmptyBorder(16, 16, 14, 16));
            card.add(UiKit.caps(title, UiKit.TEXT, 10), BorderLayout.NORTH);
            card.add(UiKit.label(String.valueOf(value), Font.BOLD, 26, UiKit.TEXT), BorderLayout.CENTER);
            card.add(UiKit.label(detail, Font.PLAIN, 12, UiKit.MUTED), BorderLayout.SOUTH);
            return card;
        }

        /**
         * Scheduled appointments plus calendar activities from today up to `days` ahead.
         * Each entry: {isoDate, title, kind}.
         */
        private java.util.List<String[]> collectUpcomingActivities(int days) {
            LocalDate today = LocalDate.now();
            LocalDate last = today.plusDays(days);
            java.util.List<String[]> items = new java.util.ArrayList<>();
            for (String[] record : appointmentRecords) {
                if (record.length <= 5 || !"Scheduled".equalsIgnoreCase(record[5])) continue;
                LocalDate date = parseAppointmentDate(record[4]);
                if (date != null && !date.isBefore(today) && !date.isAfter(last)) {
                    items.add(new String[] {date.toString(), record[2] + " — " + record[1], "Appointment"});
                }
            }
            for (String[] activity : calendarActivities) {
                if (isCancelledActivity(activity)) continue;
                LocalDate date = parseAppointmentDate(activity[0]);
                if (date != null && !date.isBefore(today) && !date.isAfter(last)) {
                    String title = activityLabel(activity);
                    items.add(new String[] {date.toString(), title, activity[1] == null ? "Activity" : activity[1]});
                }
            }
            items.sort((a, b) -> a[0].compareTo(b[0]));
            return items;
        }

        private JPanel createListRow(JComponent left, JComponent center, JComponent right, boolean firstRow) {
            JPanel row = new JPanel(new BorderLayout(12, 0));
            row.setOpaque(false);
            row.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(firstRow ? 0 : 1, 0, 0, 0, new Color(241, 234, 214)),
                BorderFactory.createEmptyBorder(9, 0, 9, 0)
            ));
            if (left != null) row.add(left, BorderLayout.WEST);
            row.add(center, BorderLayout.CENTER);
            if (right != null) {
                JPanel holder = new JPanel(new GridBagLayout());
                holder.setOpaque(false);
                holder.add(right);
                row.add(holder, BorderLayout.EAST);
            }
            return row;
        }

        private JPanel twoLine(String title, String subtitle) {
            JPanel text = new JPanel();
            text.setOpaque(false);
            text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
            text.add(UiKit.label(title, Font.BOLD, 13, UiKit.TEXT));
            text.add(Box.createVerticalStrut(2));
            text.add(UiKit.label(subtitle, Font.PLAIN, 12, UiKit.MUTED));
            return text;
        }

        private JPanel createUpcomingActivitiesCard(java.util.List<String[]> upcoming) {
            JPanel list = new JPanel();
            list.setOpaque(false);
            list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
            if (upcoming.isEmpty()) {
                JLabel empty = UiKit.label("Nothing scheduled in the next three weeks.", Font.PLAIN, 13, UiKit.MUTED);
                empty.setHorizontalAlignment(SwingConstants.CENTER);
                empty.setBorder(BorderFactory.createEmptyBorder(14, 0, 14, 0));
                JPanel holder = new JPanel(new BorderLayout());
                holder.setOpaque(false);
                holder.add(empty, BorderLayout.CENTER);
                list.add(holder);
            } else {
                int shown = 0;
                for (String[] item : upcoming) {
                    if (shown == 6) break;
                    LocalDate date = LocalDate.parse(item[0]);
                    JLabel chip = new JLabel("<html><div style='text-align:center'><b>"
                        + date.format(DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)).toUpperCase()
                        + "</b><br><font size='+1'><b>" + date.getDayOfMonth() + "</b></font></div></html>", SwingConstants.CENTER);
                    chip.setFont(UiKit.font(Font.PLAIN, 10));
                    chip.setForeground(UiKit.GOLD);
                    chip.setPreferredSize(new Dimension(44, 38));
                    String when = date.equals(LocalDate.now()) ? "Today" : date.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH));
                    JLabel kind = UiKit.pill(item[2], new Color(254, 243, 199), new Color(120, 80, 10), false);
                    JPanel row = createListRow(chip, twoLine(item[1], when), kind, shown == 0);
                    row.setAlignmentX(Component.LEFT_ALIGNMENT);
                    list.add(row);
                    shown++;
                }
            }
            UiKit.RoundButton open = UiKit.outlineButton("Open Calendar");
            open.addActionListener(e -> switchModule("CALENDAR"));
            return UiKit.titledCard("Upcoming Activities", "Approved appointments and parish activities · next 3 weeks", open, list);
        }

        private JComponent createServiceBarChart() {
            String[] keys = {"Baptismal", "Confirmation", "First Holy Communion", "Matrimony", "Burial/Death", "No Record", "Good Standing/Membership"};
            String[] labels = {"Baptism", "Confirmation", "Communion", "Marriage", "Burial", "No Record", "Good Standing"};
            int[] counts = new int[keys.length];
            for (String[] record : appointmentRecords) {
                String sacrament = record.length > 2 ? record[2] : "";
                for (int i = 0; i < keys.length; i++) {
                    if (matchesChartServiceType(sacrament, keys[i])) {
                        counts[i]++;
                        break;
                    }
                }
            }
            Color[] colors = {
                new Color(37, 99, 235), new Color(124, 58, 237), new Color(180, 83, 9), new Color(190, 24, 93),
                new Color(51, 65, 85), new Color(220, 38, 38), new Color(22, 163, 74)
            };
            return new UiKit.BarChart(labels, counts, colors);
        }

        private JPanel createShortcutsCard(int pending) {
            JPanel grid = new JPanel(new GridLayout(2, 2, 10, 10));
            grid.setOpaque(false);
            grid.add(UiKit.linkTile("Review Pending Requests", pending + " awaiting verification", () -> showRequestsList("Pending")));
            grid.add(UiKit.linkTile("Open Calendar", "Activities & approved schedules", () -> switchModule("CALENDAR")));
            grid.add(UiKit.linkTile("Encode Book Entity", "Digital index of parish registers", () -> switchModule("BOOK_ENTRIES")));
            grid.add(UiKit.linkTile("View Certificates", "Preview and print certificates", () -> switchModule("CERTIFICATES")));
            return UiKit.titledCard("Shortcuts", null, null, grid);
        }

        private JPanel createAdministrationCard(boolean isSuperAdmin) {
            JPanel grid = new JPanel(new GridLayout(2, 2, 10, 10));
            grid.setOpaque(false);
            int accounts = Login.users.size();
            grid.add(UiKit.linkTile("Staff Accounts", accounts + " account" + (accounts == 1 ? "" : "s"), () -> switchModule("ACCOUNTS")));
            grid.add(UiKit.linkTile("Reports", "Generate, preview, export", () -> switchModule("REPORTS")));
            grid.add(UiKit.linkTile("Calendar", "Calendar administration", () -> switchModule("CALENDAR")));
            UiKit.RoundedPanel[] settingsTile = new UiKit.RoundedPanel[1];
            settingsTile[0] = UiKit.linkTile("System Settings", "Registration password, recovery",
                () -> settingsPopup.show(settingsTile[0], 0, settingsTile[0].getHeight()));
            grid.add(settingsTile[0]);
            return UiKit.titledCard("Administration",
                isSuperAdmin ? "Signed in as designated Superadmin" : "Signed in as Admin", null, grid);
        }

        /** Per-account sign-in counts for the last 7 days, read from login_log. */
        private java.util.Map<String, Object[]> loadRecentSignIns() {
            java.util.Map<String, Object[]> result = new java.util.HashMap<>();
            String sql = "SELECT email, SUM(logged_at >= ?) AS recent, MAX(logged_at) AS last_login FROM login_log GROUP BY email";
            try (Connection conn = DatabaseManager.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, LocalDateTime.now().minusDays(7));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        // Read as LocalDateTime so the time shows exactly as it was saved (no timezone shift).
                        result.put(rs.getString("email"), new Object[] {rs.getInt("recent"), rs.getObject("last_login", LocalDateTime.class)});
                    }
                }
            } catch (SQLException ignored) {
                // The summary is informational; leave it empty if the log can't be read.
            }
            return result;
        }

        private static String roleDisplayName(String role) {
            if ("SUPER_ADMIN".equals(role)) return "Superadmin";
            if ("STAFF".equals(role)) return "Staff";
            return "Admin";
        }

        private JPanel createStaffActivityCard() {
            java.util.Map<String, Object[]> signIns = loadRecentSignIns();
            java.util.List<Login.UserAccount> accounts = new java.util.ArrayList<>(Login.users.values());
            accounts.sort((a, b) -> {
                int rank = Integer.compare(roleRank(a.role), roleRank(b.role));
                return rank != 0 ? rank : a.email.compareToIgnoreCase(b.email);
            });
            JPanel list = new JPanel();
            list.setOpaque(false);
            list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
            DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a", Locale.ENGLISH);
            boolean first = true;
            for (Login.UserAccount account : accounts) {
                Object[] stats = signIns.get(account.email);
                int recent = stats == null ? 0 : (Integer) stats[0];
                String last = stats == null || stats[1] == null ? "—"
                    : ((LocalDateTime) stats[1]).format(fmt);
                JPanel row = createListRow(null,
                    twoLine(account.email, roleDisplayName(account.role) + " · last sign-in " + last),
                    UiKit.label(String.valueOf(recent), Font.BOLD, 16, UiKit.TEXT), first);
                row.setAlignmentX(Component.LEFT_ALIGNMENT);
                list.add(row);
                first = false;
            }
            return UiKit.titledCard("Staff Activity Summary", "Sign-ins · last 7 days", null, list);
        }

        private static int roleRank(String role) {
            if ("SUPER_ADMIN".equals(role)) return 0;
            if ("ADMIN".equals(role)) return 1;
            return 2;
        }

        private JPanel createNeedsAttentionCard() {
            JPanel list = new JPanel();
            list.setOpaque(false);
            list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
            int shown = 0;
            for (String[] record : appointmentRecords) {
                if (record.length <= 5) continue;
                String status = record[5];
                if (!"Pending".equalsIgnoreCase(status) && !"Verified".equalsIgnoreCase(status)) continue;
                JPanel row = createListRow(null, twoLine(record[1], record[0] + " · " + record[2]), UiKit.statusPill(status), shown == 0);
                row.setAlignmentX(Component.LEFT_ALIGNMENT);
                list.add(row);
                if (++shown == 8) break;
            }
            if (shown == 0) {
                list.add(UiKit.label("Nothing needs attention right now.", Font.PLAIN, 13, UiKit.MUTED));
            }
            JButton all = UiKit.linkButton("All requests →");
            all.addActionListener(e -> showRequestsList("All"));
            return UiKit.titledCard("Needs Attention", null, all, list);
        }

        private JPanel buildDashboardModule() {
            JPanel root = new JPanel(new BorderLayout());
            root.setBackground(UiKit.BG);
            dashboardBody = new UiKit.ScrollBody(new BorderLayout(0, 16));
            dashboardBody.setBorder(BorderFactory.createEmptyBorder(0, 0, 16, 4));
            root.add(UiKit.plainScroll(dashboardBody), BorderLayout.CENTER);
            refreshDashboardData();
            return root;
        }

        private JPanel createTodoPanel() {
            JPanel panel = new JPanel();
            panel.setLayout(new BorderLayout(10, 10));
            panel.setBackground(new Color(255, 255, 255));
            panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(226, 232, 240), 1),
                BorderFactory.createEmptyBorder(16, 16, 16, 16)
            ));

            JLabel title = new JLabel("Quick To-Dos");
            title.setFont(new Font("SansSerif", Font.BOLD, 16));
            title.setForeground(new Color(31, 41, 55));

            JButton historyButton = new JButton("History");
            historyButton.setFocusPainted(false);
            historyButton.setBorder(BorderFactory.createEmptyBorder());
            historyButton.setBackground(new Color(255, 255, 255));
            historyButton.setForeground(new Color(234, 179, 8));
            historyButton.setFont(new Font("SansSerif", Font.PLAIN, 12));
            historyButton.setActionCommand("TASKS");

            JPopupMenu historyPopup = new JPopupMenu();
            JMenuItem backToTodoItem = new JMenuItem("Go back to To-Do List");
            JMenuItem restoreSelectedItem = new JMenuItem("Restore selected");
            JMenuItem deleteSelectedItem = new JMenuItem("Delete selected");
            backToTodoItem.addActionListener(e -> {
                historyButton.setActionCommand("RETURN");
                historyButton.doClick();
            });
            restoreSelectedItem.addActionListener(e -> restoreSelectedHistoryTasks());
            deleteSelectedItem.addActionListener(e -> deleteSelectedHistoryTasks());
            historyPopup.add(backToTodoItem);
            historyPopup.add(restoreSelectedItem);
            historyPopup.add(deleteSelectedItem);

            historyButton.addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseEntered(java.awt.event.MouseEvent e) {
                    if ("HISTORY".equals(historyButton.getActionCommand())) {
                        historyPopup.show(historyButton, 0, historyButton.getHeight());
                    }
                }
            });

            JButton clearDoneButton = new JButton("Clear done");
            clearDoneButton.setFocusPainted(false);
            clearDoneButton.setBorder(BorderFactory.createEmptyBorder());
            clearDoneButton.setBackground(new Color(255, 255, 255));
            clearDoneButton.setForeground(new Color(234, 179, 8));
            clearDoneButton.setFont(new Font("SansSerif", Font.PLAIN, 12));
            clearDoneButton.addActionListener(e -> {
                if ("HISTORY".equals(historyButton.getActionCommand())) {
                    historyPopup.show(historyButton, 0, historyButton.getHeight());
                    return;
                }
                java.util.Iterator<String> iterator = tasks.iterator();
                while (iterator.hasNext()) {
                    String task = iterator.next();
                    if (task.startsWith("DONE:")) {
                        completedTaskHistory.add(task.replace("DONE:", "").trim());
                        iterator.remove();
                    }
                }
                renderTodos();
                renderCompletedTaskHistory();
            });

            JButton restoreButton = new JButton("Restore selected");
            restoreButton.setFocusPainted(false);
            restoreButton.setBorder(BorderFactory.createEmptyBorder());
            restoreButton.setBackground(new Color(255, 255, 255));
            restoreButton.setForeground(new Color(234, 179, 8));
            restoreButton.setFont(new Font("SansSerif", Font.PLAIN, 12));
            restoreButton.setVisible(false);
            restoreButton.addActionListener(e -> restoreSelectedHistoryTasks());

            JPanel titleRow = new JPanel(new BorderLayout());
            titleRow.setOpaque(false);
            titleRow.add(title, BorderLayout.WEST);
            JPanel titleActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
            titleActions.setOpaque(false);
            titleActions.add(historyButton);
            titleActions.add(restoreButton);
            titleActions.add(clearDoneButton);
            titleRow.add(titleActions, BorderLayout.EAST);

            JPanel inputRow = new JPanel(new BorderLayout(8, 0));
            inputRow.setOpaque(false);
            JTextField todoInput = new JTextField();
            todoInput.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(203, 213, 225), 1),
                BorderFactory.createEmptyBorder(8, 8, 8, 8)
            ));
            JButton addButton = Login.createChurchButton("Add", true);
            addButton.setFont(new Font("SansSerif", Font.BOLD, 12));
            addButton.addActionListener(e -> {
                String text = todoInput.getText().trim();
                if (!text.isEmpty()) {
                    tasks.add(text);
                    todoInput.setText("");
                    renderTodos();
                }
            });
            todoInput.addActionListener(e -> addButton.doClick());
            inputRow.add(todoInput, BorderLayout.CENTER);
            inputRow.add(addButton, BorderLayout.EAST);

            todoListContainer.setLayout(new BoxLayout(todoListContainer, BoxLayout.Y_AXIS));
            todoListContainer.setOpaque(false);
            completedTaskHistoryContainer.setLayout(new BoxLayout(completedTaskHistoryContainer, BoxLayout.Y_AXIS));
            completedTaskHistoryContainer.setOpaque(false);
            tasks.clear();
            renderTodos();
            renderCompletedTaskHistory();

            CardLayout todoContentLayout = new CardLayout();
            JPanel todoContent = new JPanel(todoContentLayout);
            todoContent.setOpaque(false);
            todoContent.add(todoListContainer, "TASKS");
            todoContent.add(completedTaskHistoryContainer, "HISTORY");

            historyButton.addActionListener(e -> {
                boolean showingHistory = "HISTORY".equals(historyButton.getActionCommand());
                if (showingHistory) {
                    return;
                }
                boolean returningToTasks = "RETURN".equals(historyButton.getActionCommand());
                if (returningToTasks) {
                    todoContentLayout.show(todoContent, "TASKS");
                    inputRow.setVisible(true);
                    title.setText("Quick To-Dos");
                    historyButton.setText("History");
                    historyButton.setActionCommand("TASKS");
                    clearDoneButton.setVisible(true);
                    panel.revalidate();
                    panel.repaint();
                    return;
                }
                todoContentLayout.show(todoContent, "HISTORY");
                inputRow.setVisible(false);
                title.setText("To-Do List History");
                historyButton.setText("...");
                historyButton.setActionCommand("HISTORY");
                clearDoneButton.setVisible(false);
                restoreButton.setVisible(false);
                panel.revalidate();
                panel.repaint();
            });

            panel.add(titleRow, BorderLayout.NORTH);
            panel.add(todoContent, BorderLayout.CENTER);
            panel.add(inputRow, BorderLayout.SOUTH);
            return panel;
        }

        private void renderCompletedTaskHistory() {
            completedTaskHistoryContainer.removeAll();
            if (completedTaskHistory.isEmpty()) {
                JLabel emptyLabel = new JLabel("No completed tasks have been cleared yet.");
                emptyLabel.setForeground(new Color(107, 114, 128));
                completedTaskHistoryContainer.add(emptyLabel);
            } else {
                for (String task : completedTaskHistory) {
                    JCheckBox historyItem = new JCheckBox(task);
                    historyItem.setOpaque(false);
                    historyItem.setForeground(new Color(31, 41, 55));
                    historyItem.setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));
                    historyItem.putClientProperty("historyTask", task);
                    completedTaskHistoryContainer.add(historyItem);
                }
            }
            completedTaskHistoryContainer.revalidate();
            completedTaskHistoryContainer.repaint();
        }

        private void deleteSelectedHistoryTasks() {
            java.util.List<String> selectedTasks = new java.util.ArrayList<>();
            for (Component component : completedTaskHistoryContainer.getComponents()) {
                if (component instanceof JCheckBox checkBox && checkBox.isSelected()) {
                    selectedTasks.add((String) checkBox.getClientProperty("historyTask"));
                }
            }

            if (selectedTasks.isEmpty()) {
                Login.showStyledMessageDialog(this, "Select at least one history item to delete.", "To-Do History", JOptionPane.INFORMATION_MESSAGE);
                return;
            }

            StringBuilder confirmationMessage = new StringBuilder("The selected completed tasks will be permanently deleted from history:\n\n");
            for (String task : selectedTasks) {
                confirmationMessage.append("- ").append(task).append("\n");
            }
            confirmationMessage.append("\nDo you want to proceed?");

            if (Login.showStyledConfirmDialog(this, confirmationMessage.toString(), "Confirm History Deletion") != JOptionPane.YES_OPTION) {
                return;
            }

            completedTaskHistory.removeAll(selectedTasks);
            renderCompletedTaskHistory();
        }

        private void restoreSelectedHistoryTasks() {
            java.util.List<String> selectedTasks = new java.util.ArrayList<>();
            for (Component component : completedTaskHistoryContainer.getComponents()) {
                if (component instanceof JCheckBox checkBox && checkBox.isSelected()) {
                    selectedTasks.add((String) checkBox.getClientProperty("historyTask"));
                }
            }

            if (selectedTasks.isEmpty()) {
                Login.showStyledMessageDialog(this, "Select at least one history item to restore.", "To-Do History", JOptionPane.INFORMATION_MESSAGE);
                return;
            }

            tasks.addAll(selectedTasks);
            completedTaskHistory.removeAll(selectedTasks);
            renderTodos();
            renderCompletedTaskHistory();
        }

        private void renderTodos() {
            todoListContainer.removeAll();
            for (String task : tasks) {
                JCheckBox checkBox = new JCheckBox(task.replace("DONE:", ""));
                checkBox.setSelected(task.startsWith("DONE:"));
                checkBox.setOpaque(false);
                checkBox.setForeground(new Color(31, 41, 55));
                if (checkBox.isSelected()) {
                    checkBox.setText("<html><s>" + task.replace("DONE:", "") + "</s></html>");
                }
                checkBox.addActionListener(e -> {
                    if (checkBox.isSelected()) {
                        int i = tasks.indexOf(task);
                        if (i >= 0) {
                            tasks.set(i, "DONE:" + task.replace("DONE:", ""));
                        }
                    } else {
                        int i = tasks.indexOf(task);
                        if (i >= 0) {
                            tasks.set(i, task.replace("DONE:", ""));
                        }
                    }
                    renderTodos();
                });
                todoListContainer.add(checkBox);
                todoListContainer.add(Box.createVerticalStrut(6));
            }
            todoListContainer.revalidate();
            todoListContainer.repaint();
        }

        private JPanel createMassIntentionsPanel() {
            JPanel panel = new JPanel();
            panel.setLayout(new BorderLayout(10, 10));
            panel.setBackground(new Color(255, 255, 255));
            panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(226, 232, 240), 1),
                BorderFactory.createEmptyBorder(16, 16, 16, 16)
            ));

            JLabel title = new JLabel("Mass Intentions");
            title.setFont(new Font("SansSerif", Font.BOLD, 16));
            title.setForeground(new Color(31, 41, 55));
            panel.add(title, BorderLayout.NORTH);

            JPanel list = new JPanel();
            list.setOpaque(false);
            list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));

            String[][] items = {
                {"AUG 18", "For the health of the Santos family", "$20", "Pending"},
                {"AUG 19", "For the souls of the departed", "$30", "Confirmed"},
                {"AUG 22", "For the parish youth group", "$25", "Scheduled"}
            };

            for (String[] item : items) {
                JPanel row = new JPanel(new BorderLayout(10, 10));
                row.setOpaque(false);
                row.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(229, 231, 235)),
                    BorderFactory.createEmptyBorder(8, 0, 8, 0)
                ));

                JLabel dateBadge = new JLabel(item[0]);
                dateBadge.setOpaque(true);
                dateBadge.setBackground(new Color(254, 243, 199));
                dateBadge.setForeground(new Color(120, 53, 15));
                dateBadge.setHorizontalAlignment(SwingConstants.CENTER);
                dateBadge.setFont(new Font("SansSerif", Font.BOLD, 11));
                dateBadge.setPreferredSize(new Dimension(56, 34));

                JPanel details = new JPanel();
                details.setOpaque(false);
                details.setLayout(new BoxLayout(details, BoxLayout.Y_AXIS));
                JLabel summary = new JLabel(item[1]);
                summary.setFont(new Font("SansSerif", Font.PLAIN, 13));
                summary.setForeground(new Color(31, 41, 55));
                JLabel stipend = new JLabel("Stipend: " + item[2]);
                stipend.setFont(new Font("SansSerif", Font.PLAIN, 12));
                stipend.setForeground(new Color(75, 85, 99));
                details.add(summary);
                details.add(stipend);

                JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
                actions.setOpaque(false);
                JButton view = new JButton("View");
                view.setFocusPainted(false);
                view.setFont(new Font("SansSerif", Font.PLAIN, 11));
                view.addActionListener(e -> showDetailsModal("Mass Intention", "REF-2026-102", "Maria Santos", "0917-212-3345", "Mass Intention", "AUG 18, 2026", item[2], "Fr. Eduardo R.", "For the health of the Santos family", item[3]));
                JButton done = new JButton("Done");
                done.setFocusPainted(false);
                done.setFont(new Font("SansSerif", Font.PLAIN, 11));
                JButton confirm = new JButton("Confirm");
                confirm.setFocusPainted(false);
                confirm.setFont(new Font("SansSerif", Font.PLAIN, 11));
                actions.add(view);
                actions.add(done);
                actions.add(confirm);

                JPanel right = new JPanel(new BorderLayout(6, 6));
                right.setOpaque(false);
                right.add(createStatusBadge(item[3], item[3].equals("Confirmed") ? "success" : item[3].equals("Pending") ? "warning" : "info"), BorderLayout.NORTH);
                right.add(actions, BorderLayout.SOUTH);

                row.add(dateBadge, BorderLayout.WEST);
                row.add(details, BorderLayout.CENTER);
                row.add(right, BorderLayout.EAST);
                list.add(row);
                list.add(Box.createVerticalStrut(4));
            }
            panel.add(list, BorderLayout.CENTER);
            return panel;
        }

        private JPanel createRecentActivityPanel() {
            JPanel panel = new JPanel();
            panel.setLayout(new BorderLayout(10, 10));
            panel.setBackground(new Color(255, 255, 255));
            panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(226, 232, 240), 1),
                BorderFactory.createEmptyBorder(16, 16, 16, 16)
            ));

            JLabel title = new JLabel("Recent Activity");
            title.setFont(new Font("SansSerif", Font.BOLD, 16));
            title.setForeground(new Color(31, 41, 55));
            panel.add(title, BorderLayout.NORTH);

            JPanel timeline = new JPanel();
            timeline.setLayout(new BoxLayout(timeline, BoxLayout.Y_AXIS));
            timeline.setOpaque(false);
            recentActivityTimeline = timeline;
            renderRecentActivity();
            panel.add(timeline, BorderLayout.CENTER);
            return panel;
        }

        private void renderRecentActivity() {
            if (recentActivityTimeline == null) {
                return;
            }
            recentActivityTimeline.removeAll();
            int displayedActivities = 0;
            for (String[] record : appointmentRecords) {
                if (record.length <= 5 || displayedActivities == 5) {
                    break;
                }
                String[] activity = {record[1], record[2], record[5]};
                JPanel row = new JPanel(new BorderLayout(12, 0));
                row.setOpaque(false);
                row.setBorder(BorderFactory.createEmptyBorder(8, 0, 8, 0));
                JLabel dot = new JLabel("●");
                dot.setForeground(new Color(234, 179, 8));
                JLabel text = new JLabel(activity[0] + " • " + activity[1]);
                text.setFont(new Font("SansSerif", Font.PLAIN, 13));
                text.setForeground(new Color(31, 41, 55));
                row.add(dot, BorderLayout.WEST);
                row.add(text, BorderLayout.CENTER);
                row.add(createStatusBadge(activity[2], activity[2].equals("Completed") ? "success" : activity[2].equals("Pending") ? "warning" : "info"), BorderLayout.EAST);
                recentActivityTimeline.add(row);
                displayedActivities++;
            }
            if (displayedActivities == 0) {
                JLabel emptyLabel = new JLabel("No appointments yet.");
                emptyLabel.setForeground(new Color(107, 114, 128));
                recentActivityTimeline.add(emptyLabel);
            }
            recentActivityTimeline.revalidate();
            recentActivityTimeline.repaint();
        }

        private JPanel buildAppointmentsModule() {
            ensureAppointmentColumns();
            requestsCardPanel.setOpaque(false);
            requestsCardPanel.add(buildRequestsListView(), "LIST");
            requestDetailBody = new UiKit.ScrollBody(new BorderLayout(0, 16));
            requestDetailBody.setBorder(BorderFactory.createEmptyBorder(0, 0, 16, 4));
            requestsCardPanel.add(UiKit.plainScroll(requestDetailBody), "DETAIL");
            requestsCardPanel.add(buildNewRequestView(), "NEW");
            requestsCardPanel.add(buildSubPage("Marriage Record — Form 97 Draft", buildMarriageRecordIntake()), "MARRIAGE");
            seedAppointmentRows();
            return requestsCardPanel;
        }

        /** Shows the Requests list (optionally pre-filtered by status). */
        private void showRequestsList(String statusFilter) {
            if (statusFilter != null) {
                requestsStatusFilter = statusFilter;
            }
            openRequestRef = null;
            renderRequestsTable();
            requestsCards.show(requestsCardPanel, "LIST");
            switchModule("APPOINTMENTS");
        }

        private void openRequestDetail(String reference) {
            openRequestRef = reference;
            renderRequestDetail();
            requestsCards.show(requestsCardPanel, "DETAIL");
            switchModule("APPOINTMENTS");
        }

        private JPanel buildSubPage(String title, JComponent content) {
            JPanel root = new JPanel(new BorderLayout(0, 12));
            root.setOpaque(false);
            JPanel head = new JPanel();
            head.setOpaque(false);
            head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
            JButton back = UiKit.linkButton("← Back to Requests");
            back.addActionListener(e -> showRequestsList(null));
            JPanel backRow = wrapLeft(back);
            backRow.setAlignmentX(Component.LEFT_ALIGNMENT);
            JLabel titleLabel = UiKit.label(title, Font.BOLD, 24, UiKit.TEXT);
            titleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
            head.add(backRow);
            head.add(Box.createVerticalStrut(8));
            head.add(titleLabel);
            root.add(head, BorderLayout.NORTH);
            UiKit.RoundedPanel card = UiKit.card(new BorderLayout());
            card.add(content, BorderLayout.CENTER);
            root.add(card, BorderLayout.CENTER);
            return root;
        }

        private JPanel buildRequestsListView() {
            JPanel root = new JPanel(new BorderLayout(0, 14));
            root.setOpaque(false);

            JPanel header = new JPanel(new BorderLayout(16, 0));
            header.setOpaque(false);
            JPanel titles = new JPanel();
            titles.setOpaque(false);
            titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
            titles.add(UiKit.label("Requests", Font.BOLD, 26, UiKit.TEXT));
            titles.add(Box.createVerticalStrut(4));
            titles.add(UiKit.label("All service requests from parishioners · one queue for every status", Font.PLAIN, 13, UiKit.MUTED));
            header.add(titles, BorderLayout.WEST);

            JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            tools.setOpaque(false);
            appointmentSearchField.setFont(UiKit.font(Font.PLAIN, 13));
            appointmentSearchField.setBorder(UiKit.inputBorder());
            appointmentSearchField.setPreferredSize(new Dimension(280, 38));
            appointmentSearchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                public void insertUpdate(javax.swing.event.DocumentEvent e) { applyAppointmentFilters(); }
                public void removeUpdate(javax.swing.event.DocumentEvent e) { applyAppointmentFilters(); }
                public void changedUpdate(javax.swing.event.DocumentEvent e) { applyAppointmentFilters(); }
            });
            UiKit.RoundButton marriageDraft = UiKit.outlineButton("Form 97 Draft");
            marriageDraft.addActionListener(e -> requestsCards.show(requestsCardPanel, "MARRIAGE"));
            UiKit.RoundButton newRequest = UiKit.primaryButton("+ New Request");
            newRequest.addActionListener(e -> requestsCards.show(requestsCardPanel, "NEW"));
            tools.add(appointmentSearchField);
            tools.add(marriageDraft);
            tools.add(newRequest);
            header.add(tools, BorderLayout.EAST);

            requestsFilterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
            requestsFilterBar.setOpaque(false);
            JPanel north = new JPanel(new BorderLayout(0, 14));
            north.setOpaque(false);
            north.add(header, BorderLayout.NORTH);
            north.add(requestsFilterBar, BorderLayout.SOUTH);
            root.add(north, BorderLayout.NORTH);

            // Table card: cream header row + scrolling rows.
            UiKit.RoundedPanel table = new UiKit.RoundedPanel(new BorderLayout(), Color.WHITE, UiKit.BORDER, 12);
            JPanel headRow = new JPanel(new UiKit.ColumnsLayout(12, REQUEST_COLUMNS)) {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(new Color(253, 247, 228));
                    g2.fillRoundRect(1, 1, getWidth() - 2, getHeight() + 12, 12, 12);
                    g2.setColor(UiKit.BORDER);
                    g2.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
                    g2.dispose();
                }
            };
            headRow.setOpaque(false);
            headRow.setBorder(BorderFactory.createEmptyBorder(11, 16, 11, 16));
            for (String h : new String[] {"ID", "Client", "Service", "Submitted", "Preferred Schedule", "Approved Schedule", "OR No.", "Status", ""}) {
                headRow.add(UiKit.label(h, Font.BOLD, 12, UiKit.TEXT));
            }
            table.add(headRow, BorderLayout.NORTH);

            requestsRowsPanel = new JPanel();
            requestsRowsPanel.setLayout(new BoxLayout(requestsRowsPanel, BoxLayout.Y_AXIS));
            requestsRowsPanel.setOpaque(false);
            UiKit.ScrollBody rowsBody = new UiKit.ScrollBody(new BorderLayout());
            rowsBody.setOpaque(false);
            rowsBody.add(requestsRowsPanel, BorderLayout.NORTH);
            JScrollPane rowsScroll = UiKit.plainScroll(rowsBody);
            rowsScroll.setOpaque(false);
            rowsScroll.getViewport().setOpaque(false);
            table.add(rowsScroll, BorderLayout.CENTER);
            root.add(table, BorderLayout.CENTER);
            return root;
        }

        private static String displayService(String service) {
            if (service == null) return "";
            if (service.equalsIgnoreCase("Baptismal")) return "Baptism";
            if (service.equalsIgnoreCase("Matrimony")) return "Marriage";
            return service;
        }

        private static String rec(String[] record, int index) {
            return record != null && index < record.length && record[index] != null ? record[index] : "";
        }

        /** "2026-10-20 14:05" -> "Oct 20, 2026". Leaves anything else as typed. */
        private static String formatSubmitted(String createdAt) {
            if (createdAt == null || createdAt.isBlank() || "N/A".equals(createdAt)) return "—";
            try {
                return LocalDate.parse(createdAt.trim().split(" ")[0]).format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH));
            } catch (DateTimeParseException e) {
                return createdAt;
            }
        }

        /** "2026-10-24" + "8:30 AM" -> "Oct 24, 2026 · 8:30 AM". Accepts "2026-10-24 8:30 AM" in one string too. */
        private static String formatSchedule(String date, String time) {
            if (date == null || date.isBlank()) return "—";
            String[] parts = date.trim().split(" ", 2);
            String extra = time != null && !time.isBlank() ? time.trim() : (parts.length > 1 ? parts[1].trim() : "");
            String day;
            try {
                day = LocalDate.parse(parts[0]).format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH));
            } catch (DateTimeParseException e) {
                return date.trim();
            }
            return extra.isEmpty() ? day : day + " · " + extra;
        }

        private boolean matchesRequestSearch(String[] r, String keyword) {
            if (keyword.isEmpty()) return true;
            String text = String.join(" ", rec(r, 0), rec(r, 1), rec(r, 3), rec(r, 2), displayService(rec(r, 2)), rec(r, 11), rec(r, 5))
                .toLowerCase(Locale.ROOT);
            return text.contains(keyword);
        }

        private void renderRequestsTable() {
            if (requestsRowsPanel == null) return;
            String keyword = appointmentSearchField.getText().trim().toLowerCase(Locale.ROOT);

            // Filter pills with live counts.
            requestsFilterBar.removeAll();
            for (String status : REQUEST_STATUSES) {
                int count = "All".equals(status) ? appointmentRecords.size() : countAppointmentsWithStatus(status);
                UiKit.FilterPill pill = new UiKit.FilterPill(status, count);
                pill.setChosen(status.equals(requestsStatusFilter));
                pill.addActionListener(e -> {
                    requestsStatusFilter = status;
                    renderRequestsTable();
                });
                requestsFilterBar.add(pill);
            }
            requestsFilterBar.revalidate();
            requestsFilterBar.repaint();

            // Newest submissions first.
            java.util.List<String[]> rows = new java.util.ArrayList<>(appointmentRecords);
            rows.sort((a, b) -> rec(b, 10).compareTo(rec(a, 10)));

            requestsRowsPanel.removeAll();
            int shown = 0;
            for (String[] r : rows) {
                if (!"All".equals(requestsStatusFilter) && !requestsStatusFilter.equalsIgnoreCase(rec(r, 5))) continue;
                if (!matchesRequestSearch(r, keyword)) continue;
                requestsRowsPanel.add(createRequestRow(r, shown == 0));
                shown++;
            }
            if (shown == 0) {
                JLabel empty = UiKit.label(appointmentRecords.isEmpty() ? "No requests yet. Use “+ New Request” to add one."
                    : "No requests match this filter.", Font.PLAIN, 13, UiKit.MUTED);
                empty.setBorder(BorderFactory.createEmptyBorder(24, 18, 24, 18));
                empty.setAlignmentX(Component.LEFT_ALIGNMENT);
                requestsRowsPanel.add(empty);
            }
            requestsRowsPanel.revalidate();
            requestsRowsPanel.repaint();
        }

        private JPanel createRequestRow(String[] r, boolean first) {
            JPanel row = new JPanel(new UiKit.ColumnsLayout(12, REQUEST_COLUMNS));
            row.setBackground(Color.WHITE);
            row.setOpaque(false);
            row.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(first ? 0 : 1, 0, 0, 0, new Color(241, 234, 214)),
                BorderFactory.createEmptyBorder(12, 16, 12, 16)
            ));
            row.setAlignmentX(Component.LEFT_ALIGNMENT);

            row.add(UiKit.label(rec(r, 0), Font.PLAIN, 12, UiKit.TEXT));
            JPanel client = new JPanel();
            client.setOpaque(false);
            client.setLayout(new BoxLayout(client, BoxLayout.Y_AXIS));
            client.add(UiKit.label(rec(r, 1), Font.BOLD, 13, UiKit.TEXT));
            if (!rec(r, 3).isBlank()) {
                client.add(Box.createVerticalStrut(2));
                client.add(UiKit.label("for " + rec(r, 3), Font.PLAIN, 11, UiKit.MUTED));
            }
            row.add(client);
            row.add(wrapLeft(UiKit.servicePill(displayService(rec(r, 2)))));
            row.add(UiKit.label(formatSubmitted(rec(r, 10)), Font.PLAIN, 12, UiKit.TEXT));
            row.add(twoLineCell(formatSchedule(rec(r, REC_PREFERRED), null), " · "));
            row.add(twoLineCell(formatSchedule(rec(r, 4), rec(r, REC_APPROVED_TIME)), " · "));
            row.add(twoLineCell(rec(r, 11).isBlank() ? "—" : rec(r, 11), "-"));
            row.add(wrapLeft(UiKit.statusPill(rec(r, 5))));
            JButton open = UiKit.linkButton("Open →");
            String reference = rec(r, 0);
            open.addActionListener(e -> openRequestDetail(reference));
            row.add(open);

            row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            row.addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseEntered(java.awt.event.MouseEvent e) {
                    row.setOpaque(true);
                    row.setBackground(UiKit.TILE);
                    row.repaint();
                }

                @Override
                public void mouseExited(java.awt.event.MouseEvent e) {
                    if (!row.contains(e.getPoint())) {
                        row.setOpaque(false);
                        row.repaint();
                    }
                }

                @Override
                public void mouseClicked(java.awt.event.MouseEvent e) {
                    openRequestDetail(reference);
                }
            });
            return row;
        }

        /** Splits "Oct 24, 2026 · 8:30 AM" (or "OR-2026-004818") at the last separator onto two lines. */
        private static JLabel twoLineCell(String text, String separator) {
            int cut = text.lastIndexOf(separator);
            String html = text;
            if (cut > 0 && text.length() > 12) {
                boolean keepSeparator = "-".equals(separator);
                String first = text.substring(0, keepSeparator ? cut + 1 : cut);
                String second = text.substring(cut + separator.length()).trim();
                html = "<html>" + UiKit.esc(first) + "<br>" + UiKit.esc(second) + "</html>";
            }
            JLabel label = new JLabel(html);
            label.setFont(UiKit.font(Font.PLAIN, 12));
            label.setForeground(UiKit.TEXT);
            return label;
        }

        private static JPanel wrapLeft(JComponent component) {
            JPanel holder = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            holder.setOpaque(false);
            holder.add(component);
            return holder;
        }

        private String[] findRequest(String reference) {
            if (reference == null) return null;
            for (String[] r : appointmentRecords) {
                if (reference.equals(rec(r, 0))) return r;
            }
            return null;
        }

        private JPanel keyValueGrid(String[][] rows) {
            JPanel grid = new JPanel(new GridBagLayout());
            grid.setOpaque(false);
            GridBagConstraints c = new GridBagConstraints();
            c.anchor = GridBagConstraints.NORTHWEST;
            c.insets = new Insets(5, 0, 5, 12);
            for (int i = 0; i < rows.length; i++) {
                c.gridy = i;
                c.gridx = 0;
                c.weightx = 0;
                JLabel key = UiKit.label(rows[i][0], Font.PLAIN, 12, UiKit.MUTED);
                key.setPreferredSize(new Dimension(140, key.getPreferredSize().height));
                grid.add(key, c);
                c.gridx = 1;
                c.weightx = 1;
                c.fill = GridBagConstraints.HORIZONTAL;
                String value = rows[i][1] == null || rows[i][1].isBlank() ? "—" : rows[i][1];
                JLabel val = new JLabel("<html>" + UiKit.esc(value) + "</html>");
                val.setFont(UiKit.font(Font.PLAIN, 13));
                val.setForeground(UiKit.TEXT);
                grid.add(val, c);
                c.fill = GridBagConstraints.NONE;
            }
            return grid;
        }

        private void renderRequestDetail() {
            if (requestDetailBody == null) return;
            String[] r = findRequest(openRequestRef);
            requestDetailBody.removeAll();
            if (r == null) {
                // The request was deleted (e.g. in XAMPP) while it was open.
                openRequestRef = null;
                requestsCards.show(requestsCardPanel, "LIST");
                return;
            }
            String status = rec(r, 5);

            JPanel head = new JPanel(new BorderLayout(0, 8));
            head.setOpaque(false);
            JButton back = UiKit.linkButton("← Back to Requests");
            back.addActionListener(e -> showRequestsList(null));
            head.add(wrapLeft(back), BorderLayout.NORTH);
            JPanel titleRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            titleRow.setOpaque(false);
            titleRow.add(UiKit.label(displayService(rec(r, 2)) + " · " + rec(r, 1), Font.BOLD, 24, UiKit.TEXT));
            titleRow.add(Box.createHorizontalStrut(12));
            titleRow.add(UiKit.statusPill(status));
            JPanel titles = new JPanel(new BorderLayout(0, 4));
            titles.setOpaque(false);
            titles.add(titleRow, BorderLayout.NORTH);
            titles.add(UiKit.label(rec(r, 0) + " · submitted " + formatSubmitted(rec(r, 10)), Font.PLAIN, 13, UiKit.MUTED), BorderLayout.CENTER);
            head.add(titles, BorderLayout.CENTER);
            if (!"Rejected".equalsIgnoreCase(status) && !"Cancelled".equalsIgnoreCase(status)) {
                String[] linkedEntry = findBookEntryForRequest(rec(r, 0));
                UiKit.RoundButton bookButton = UiKit.outlineButton(linkedEntry == null ? "Encode Book Entity" : "Book Entity · " + linkedEntry[BK_ID]);
                bookButton.setFont(UiKit.font(Font.PLAIN, 12));
                bookButton.addActionListener(e -> {
                    if (linkedEntry == null) showBookEntryForm(null, rec(r, 0));
                    else showBookEntryDrawer(linkedEntry);
                });
                JPanel headActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
                headActions.setOpaque(false);
                headActions.add(bookButton);
                if (certificateTypeFor(rec(r, 2)) != null && isCertificateEligible(r)) {
                    UiKit.RoundButton certButton = UiKit.outlineButton("Certificates");
                    certButton.setFont(UiKit.font(Font.PLAIN, 12));
                    certButton.addActionListener(e -> showCertificatePreview(r));
                    headActions.add(certButton);
                }
                head.add(headActions, BorderLayout.EAST);
            }
            requestDetailBody.add(head, BorderLayout.NORTH);

            JPanel requestInfo = UiKit.titledCard("Request Information", null, null, keyValueGrid(new String[][] {
                {"Request ID", rec(r, 0)},
                {"Service", displayService(rec(r, 2))},
                {"Subject / Recipient", rec(r, 3)},
                {"Purpose", rec(r, 6)},
                {"Submitted", formatSubmitted(rec(r, 10))},
                {"Notes / Remarks", rec(r, 9)},
                {"Reason", rec(r, REC_REASON)}
            }));
            JPanel clientInfo = UiKit.titledCard("Client Information", null, null, keyValueGrid(new String[][] {
                {"Client", rec(r, 1)},
                {"Contact", rec(r, 7)},
                {"Email", rec(r, 8)}
            }));
            JPanel schedule = new JPanel(new GridLayout(1, 2, 12, 0));
            schedule.setOpaque(false);
            schedule.add(scheduleTile("Preferred by client", formatSchedule(rec(r, REC_PREFERRED), null)));
            schedule.add(scheduleTile("Approved by parish", "Scheduled".equalsIgnoreCase(status) || "Completed".equalsIgnoreCase(status)
                ? formatSchedule(rec(r, 4), rec(r, REC_APPROVED_TIME)) : "Not yet approved"));
            JPanel scheduleCard = UiKit.titledCard("Schedule", null, null, schedule);

            JLabel orNote = UiKit.label("Payment is made at the parish office. Record the OR issued by the cashier.", Font.PLAIN, 11, UiKit.MUTED);
            JPanel orBody = new JPanel(new BorderLayout(0, 8));
            orBody.setOpaque(false);
            orBody.add(keyValueGrid(new String[][] {
                {"OR No.", rec(r, 11)},
                {"Receipt Date", formatSchedule(rec(r, REC_RECEIPT_DATE), null)},
                {"Verified by", rec(r, REC_VERIFIED_BY)}
            }), BorderLayout.CENTER);
            orBody.add(orNote, BorderLayout.SOUTH);
            JPanel receipt = UiKit.titledCard("Official Receipt", null, null, orBody);
            JPanel actions = UiKit.titledCard("Actions", null, null, createRequestActions(r));

            JPanel columns = new JPanel(new GridBagLayout());
            columns.setOpaque(false);
            GridBagConstraints c = new GridBagConstraints();
            c.anchor = GridBagConstraints.NORTH;
            c.fill = GridBagConstraints.HORIZONTAL;
            c.gridy = 0;
            c.gridx = 0;
            c.weightx = 0.6;
            c.insets = new Insets(0, 0, 0, 16);
            columns.add(stackVertically(requestInfo, clientInfo, scheduleCard), c);
            c.gridx = 1;
            c.weightx = 0.4;
            c.insets = new Insets(0, 0, 0, 0);
            JPanel certificatesIssued = createCertificatesIssuedCard(r);
            columns.add(certificatesIssued == null ? stackVertically(receipt, actions) : stackVertically(receipt, actions, certificatesIssued), c);
            requestDetailBody.add(columns, BorderLayout.CENTER);
            requestDetailBody.revalidate();
            requestDetailBody.repaint();
        }

        private JPanel scheduleTile(String label, String value) {
            UiKit.RoundedPanel tile = new UiKit.RoundedPanel(new BorderLayout(0, 4), UiKit.TILE, UiKit.BORDER, 8);
            tile.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
            tile.add(UiKit.label(label, Font.PLAIN, 11, UiKit.MUTED), BorderLayout.NORTH);
            tile.add(UiKit.label(value, Font.BOLD, 13, UiKit.TEXT), BorderLayout.CENTER);
            return tile;
        }

        /** Buttons offered for the request's current status (Pending -> Verified -> Scheduled -> Completed). */
        private JPanel createRequestActions(String[] r) {
            JPanel box = new JPanel(new GridLayout(0, 1, 0, 8));
            box.setOpaque(false);
            String status = rec(r, 5);
            boolean closed = "Completed".equalsIgnoreCase(status) || "Cancelled".equalsIgnoreCase(status) || "Rejected".equalsIgnoreCase(status);
            if ("Pending".equalsIgnoreCase(status)) {
                box.add(actionButton(UiKit.primaryButton("Verify (record OR)"), () -> verifyRequest(r)));
            } else if ("Verified".equalsIgnoreCase(status)) {
                box.add(actionButton(UiKit.primaryButton("Approve Schedule"), () -> scheduleAppointment(r)));
            } else if ("Scheduled".equalsIgnoreCase(status)) {
                box.add(actionButton(UiKit.primaryButton("Mark Completed"), () -> completeAppointment(r)));
                box.add(actionButton(UiKit.outlineButton("Reschedule"), () -> scheduleAppointment(r)));
            }
            if ("Pending".equalsIgnoreCase(status) || "Verified".equalsIgnoreCase(status)) {
                box.add(actionButton(UiKit.dangerButton("Reject"), () -> rejectRequest(r)));
            }
            if (!closed) {
                box.add(actionButton(UiKit.outlineButton("Cancel Request"), () -> cancelAppointment(r)));
            }
            if (closed) {
                box.add(UiKit.label("This request is " + status.toLowerCase(Locale.ROOT) + ". No further actions.", Font.PLAIN, 13, UiKit.MUTED));
                if (!"STAFF".equals(currentRole)) {
                    JButton delete = UiKit.linkButton("Delete request permanently");
                    delete.setForeground(UiKit.RED);
                    delete.setHorizontalAlignment(SwingConstants.LEFT);
                    delete.addActionListener(e -> deleteAppointment(r));
                    box.add(delete);
                }
            }
            return box;
        }

        private JButton actionButton(JButton button, Runnable action) {
            button.setPreferredSize(new Dimension(200, 38));
            button.addActionListener(e -> action.run());
            return button;
        }

        /**
         * Small styled form dialog. Returns the entered values, or null if cancelled.
         * A field label ending in "*" is required.
         */
        private String[] promptForm(String title, String message, String confirmText, boolean danger, String[] labels, String[] defaults) {
            JDialog dialog = new JDialog((Frame) SwingUtilities.getWindowAncestor(this), title, true);
            dialog.setLayout(new BorderLayout());
            JPanel content = new JPanel(new GridBagLayout());
            content.setBackground(Color.WHITE);
            content.setBorder(BorderFactory.createEmptyBorder(18, 20, 10, 20));
            GridBagConstraints c = new GridBagConstraints();
            c.gridx = 0;
            c.weightx = 1;
            c.fill = GridBagConstraints.HORIZONTAL;
            c.insets = new Insets(0, 0, 10, 0);
            c.gridy = 0;
            content.add(UiKit.label(title, Font.BOLD, 17, UiKit.TEXT), c);
            if (message != null) {
                c.gridy++;
                JLabel msg = new JLabel("<html><div style='width:360px'>" + UiKit.esc(message) + "</div></html>");
                msg.setFont(UiKit.font(Font.PLAIN, 13));
                msg.setForeground(UiKit.MUTED);
                content.add(msg, c);
            }
            JTextField[] fields = new JTextField[labels.length];
            for (int i = 0; i < labels.length; i++) {
                c.gridy++;
                c.insets = new Insets(4, 0, 2, 0);
                String label = labels[i].endsWith("*")
                    ? "<html>" + UiKit.esc(labels[i].substring(0, labels[i].length() - 1)) + " <font color='#DC2626'>*</font></html>"
                    : labels[i];
                content.add(UiKit.label(label, Font.BOLD, 12, UiKit.TEXT), c);
                c.gridy++;
                c.insets = new Insets(0, 0, 8, 0);
                fields[i] = new JTextField(defaults != null && i < defaults.length && defaults[i] != null ? defaults[i] : "");
                fields[i].setFont(UiKit.font(Font.PLAIN, 13));
                fields[i].setBorder(UiKit.inputBorder());
                fields[i].setPreferredSize(new Dimension(380, 36));
                content.add(fields[i], c);
            }
            JLabel error = UiKit.label(" ", Font.PLAIN, 12, UiKit.RED);
            c.gridy++;
            content.add(error, c);

            final String[][] result = {null};
            JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            buttons.setBackground(Color.WHITE);
            buttons.setBorder(BorderFactory.createEmptyBorder(0, 20, 16, 20));
            UiKit.RoundButton cancel = UiKit.outlineButton("Cancel");
            UiKit.RoundButton ok = danger ? UiKit.dangerButton(confirmText) : UiKit.primaryButton(confirmText);
            cancel.addActionListener(e -> dialog.dispose());
            ok.addActionListener(e -> {
                String[] values = new String[fields.length];
                for (int i = 0; i < fields.length; i++) {
                    values[i] = fields[i].getText().trim();
                    if (labels[i].endsWith("*") && values[i].isEmpty()) {
                        error.setText(labels[i].substring(0, labels[i].length() - 1) + " is required.");
                        fields[i].requestFocusInWindow();
                        return;
                    }
                }
                result[0] = values;
                dialog.dispose();
            });
            buttons.add(cancel);
            buttons.add(ok);
            dialog.add(content, BorderLayout.CENTER);
            dialog.add(buttons, BorderLayout.SOUTH);
            dialog.getRootPane().setDefaultButton(ok);
            dialog.pack();
            dialog.setResizable(false);
            dialog.setLocationRelativeTo(this);
            dialog.setVisible(true);
            return result[0];
        }

        private void verifyRequest(String[] r) {
            String[] values = promptForm("Verify " + rec(r, 0),
                "Confirm the requirements are complete and the configured fee (" + AdminSettingsView.feeForService(displayService(rec(r, 2))) + ") was paid at the parish office.",
                "Verify Request", false,
                new String[] {"OR No.*", "Receipt Date (YYYY-MM-DD)*", "Remarks"},
                new String[] {rec(r, 11), LocalDate.now().toString(), ""});
            if (values == null) return;
            if (parseAppointmentDate(values[1]) == null) {
                Login.showStyledMessageDialog(this, "Enter the receipt date as YYYY-MM-DD, e.g. " + LocalDate.now() + ".", "Verify Request", JOptionPane.WARNING_MESSAGE);
                return;
            }
            r[11] = values[0];
            r[REC_RECEIPT_DATE] = values[1];
            r[REC_VERIFIED_BY] = currentUsername;
            r[5] = "Verified";
            if (!values[2].isEmpty()) r[9] = values[2];
            saveAppointmentsToFile();
            renderAppointmentRows();
            Login.showStyledMessageDialog(this, rec(r, 0) + " verified.", "Requests", JOptionPane.INFORMATION_MESSAGE);
        }

        private void rejectRequest(String[] r) {
            String[] values = promptForm("Reject " + rec(r, 0),
                "Reject the " + displayService(rec(r, 2)) + " request of " + rec(r, 1) + "? The client will be informed of the reason.",
                "Reject Request", true, new String[] {"Rejection reason*"}, null);
            if (values == null) return;
            r[5] = "Rejected";
            r[REC_REASON] = values[0];
            saveAppointmentsToFile();
            renderAppointmentRows();
            Login.showStyledMessageDialog(this, rec(r, 0) + " marked Rejected.", "Requests", JOptionPane.INFORMATION_MESSAGE);
        }

        /** Makes sure the columns used by the request flow exist (safe to run every start). */
        private void ensureAppointmentColumns() {
            String[] columns = {
                "preferred_schedule VARCHAR(40)",
                "approved_time VARCHAR(20)",
                "receipt_date VARCHAR(20)",
                "verified_by VARCHAR(150)",
                "status_reason VARCHAR(255)"
            };
            try (Connection conn = DatabaseManager.getConnection();
                 Statement stmt = conn.createStatement()) {
                for (String column : columns) {
                    stmt.executeUpdate("ALTER TABLE " + Login.APPOINTMENTS_FILE + " ADD COLUMN IF NOT EXISTS " + column);
                }
            } catch (SQLException e) {
                Login.showStyledMessageDialog(this, "Unable to update the appointments table for the new request fields.", "Database Error", JOptionPane.ERROR_MESSAGE);
            }
        }

        private java.util.List<String[]> queryAppointments() throws SQLException {
            java.util.List<String[]> records = new java.util.ArrayList<>();
            String sql = "SELECT " + APPOINTMENT_COLUMNS + " FROM " + Login.APPOINTMENTS_FILE + " ORDER BY sort_order";
            try (Connection conn = DatabaseManager.getConnection();
                 Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery(sql)) {
                while (rs.next()) {
                    String[] record = new String[REC_LEN];
                    for (int i = 0; i < REC_LEN; i++) {
                        String value = rs.getString(i + 1);
                        record[i] = value == null ? "" : value;
                    }
                    if (record[10].isBlank()) {
                        record[10] = "N/A";
                    }
                    records.add(record);
                }
            }
            return records;
        }

        private JPanel buildNewRequestView() {
            JPanel newRequest = new JPanel(new GridBagLayout());
            newRequest.setOpaque(false);
            GridBagConstraints c = new GridBagConstraints();
            c.insets = new Insets(8, 8, 8, 8);
            c.fill = GridBagConstraints.HORIZONTAL;
            String[] fieldLabels = {"Parishioner Name*", "Contact Number*", "Email Address", "Service Type*", "Subject Name*", "Preferred Schedule", "OR No.", "Purpose of Request*", "Additional Notes"};
            JTextField[] textFields = new JTextField[fieldLabels.length];
            JComboBox<String> serviceTypeCombo = new JComboBox<>(AdminSettingsView.activeRequestServices());
            newRequestServiceCombo = serviceTypeCombo;
            JTextArea notesArea = new JTextArea(3, 30);
            notesArea.setLineWrap(true);
            notesArea.setWrapStyleWord(true);
            JLabel[] scheduleLabel = {null}; JPanel[] scheduleRow = {null};
            for (int i = 0; i < fieldLabels.length; i++) {
                c.gridx = 0; c.gridy = i; c.weightx = 0.2;
                JLabel lbl = new JLabel(fieldLabels[i]);
                if (i == 5) scheduleLabel[0] = lbl;
                lbl.setFont(UiKit.font(Font.BOLD, 13));
                lbl.setForeground(UiKit.TEXT);
                newRequest.add(lbl, c);
                c.gridx = 1; c.weightx = 0.8;
                if (i == 3) {
                    newRequest.add(serviceTypeCombo, c);
                } else if (i == 8) {
                    newRequest.add(new JScrollPane(notesArea), c);
                } else {
                    JTextField field = new JTextField();
                    field.setPreferredSize(new Dimension(300, 36));
                    field.setBorder(UiKit.inputBorder());
                    textFields[i] = field;
                    if (i == 1) {
                        restrictToDigits(field);
                        newRequest.add(field, c);
                    } else if (i == 5) {
                        field.setEditable(false);
                        field.setToolTipText("Choose a date from the calendar.");
                        JPanel datePicker = new JPanel(new BorderLayout(8, 0));
                        datePicker.setOpaque(false);
                        UiKit.RoundButton chooseDateButton = UiKit.outlineButton("Pick date");
                        chooseDateButton.addActionListener(e -> openCalendarForNewRequest(field));
                        datePicker.add(field, BorderLayout.CENTER);
                        datePicker.add(chooseDateButton, BorderLayout.EAST);
                        scheduleRow[0] = datePicker;
                        newRequest.add(datePicker, c);
                    } else {
                        newRequest.add(field, c);
                    }
                }
            }
            Runnable updateScheduleField = () -> {
                boolean required = AdminSettingsView.requiresAppointment(String.valueOf(serviceTypeCombo.getSelectedItem()));
                scheduleLabel[0].setText(required ? "Preferred Schedule*" : "Preferred Schedule");
                scheduleLabel[0].setVisible(required); scheduleRow[0].setVisible(required);
                if (!required) textFields[5].setText("");
                newRequest.revalidate(); newRequest.repaint();
            };
            serviceTypeCombo.addActionListener(e -> updateScheduleField.run()); updateScheduleField.run();
            JPanel formButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
            formButtons.setOpaque(false);
            UiKit.RoundButton clearButton = UiKit.outlineButton("Clear");
            UiKit.RoundButton submitButton = UiKit.primaryButton("Submit Request");
            clearButton.addActionListener(e -> {
                for (JTextField field : textFields) {
                    if (field != null) field.setText("");
                }
                serviceTypeCombo.setSelectedIndex(0);
                notesArea.setText("");
            });
            submitButton.addActionListener(e -> {
                String parishioner = textFields[0] != null ? textFields[0].getText().trim() : "";
                String contact = textFields[1] != null ? textFields[1].getText().trim() : "";
                String serviceType = (String) serviceTypeCombo.getSelectedItem();
                String subjectName = textFields[4] != null ? textFields[4].getText().trim() : "";
                String purpose = textFields[7] != null ? textFields[7].getText().trim() : "";
                if (parishioner.isEmpty() || contact.isEmpty() || serviceType == null || serviceType.isBlank() || subjectName.isEmpty() || purpose.isEmpty()) {
                    Login.showStyledMessageDialog(this, "Please complete all required fields: Parishioner Name, Contact Number, Service Type, Subject Name, and Purpose of Request.", "Validation Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                if (AdminSettingsView.requiresAppointment(serviceType) && (textFields[5] == null || textFields[5].getText().trim().isEmpty())) {
                    Login.showStyledMessageDialog(this, "Pick a preferred schedule for this service.", "Validation Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                String preferred = textFields[5] != null ? textFields[5].getText().trim() : "";
                String email = textFields[2] != null ? textFields[2].getText().trim() : "";
                String orNumber = textFields[6] != null ? textFields[6].getText().trim() : "";
                String notes = notesArea.getText().trim();
                String createdAt = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
                // Every new request starts as Pending; the parish approves the actual schedule later.
                String[] newRecord = new String[REC_LEN];
                java.util.Arrays.fill(newRecord, "");
                String[] base = {"", parishioner, serviceType, subjectName, "", "Pending", purpose, contact, email, notes, createdAt, orNumber};
                System.arraycopy(base, 0, newRecord, 0, base.length);
                newRecord[REC_PREFERRED] = preferred;
                if (!saveNewAppointment(newRecord)) {
                    return;
                }
                appointmentRecords.add(0, newRecord);
                renderAppointmentRows();
                for (JTextField field : textFields) {
                    if (field != null) field.setText("");
                }
                serviceTypeCombo.setSelectedIndex(0);
                notesArea.setText("");
                Login.showStyledMessageDialog(this, "Request " + newRecord[0] + " submitted.", "Request Saved", JOptionPane.INFORMATION_MESSAGE);
                showRequestsList("All");
            });
            formButtons.add(clearButton);
            formButtons.add(submitButton);
            c.gridx = 0; c.gridy = fieldLabels.length; c.gridwidth = 2; c.weightx = 1.0; c.fill = GridBagConstraints.HORIZONTAL;
            newRequest.add(formButtons, c);

            JPanel holder = new JPanel(new BorderLayout());
            holder.setOpaque(false);
            holder.add(newRequest, BorderLayout.NORTH);
            return buildSubPage("New Request", holder);
        }

        private JPanel buildMarriageRecordIntake() {
            JPanel root = new JPanel(new BorderLayout(12, 12));
            root.setBackground(Color.WHITE);
            root.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));

            JLabel heading = new JLabel("Marriage Record Intake — Form 97 Draft");
            heading.setFont(new Font("SansSerif", Font.BOLD, 18));
            JLabel note = new JLabel("Draft layout for workflow testing. The final field order and wording can be replaced with your official Form 97.");
            note.setForeground(new Color(75, 85, 99));
            JPanel header = new JPanel();
            header.setOpaque(false);
            header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
            header.add(heading);
            header.add(Box.createVerticalStrut(4));
            header.add(note);
            root.add(header, BorderLayout.NORTH);

            java.util.List<JTextField> fields = new java.util.ArrayList<>();
            JTabbedPane sections = new JTabbedPane();
            String[][] formSections = {
                {"1. Groom", "Full Name", "Date and Place of Birth", "Residence and Citizenship"},
                {"2. Bride", "Full Name", "Date and Place of Birth", "Residence and Citizenship"},
                {"3. Parents / Guardians", "Groom's Parents", "Bride's Parents", "Addresses"},
                {"4. Consent / Advice", "Consent Given By", "Advice or Authorization", "Supporting Document No."},
                {"5. Marriage License", "License Number", "Date Issued", "Issuing Civil Registrar"},
                {"6. Banns / Dispensation", "Banns Dates", "Dispensation Details", "Authority / Reference"},
                {"7. Ceremony", "Date and Time", "Place of Marriage", "Officiating Minister"},
                {"8. Witnesses", "Witness 1 Name and Address", "Witness 2 Name and Address", "Additional Witnesses"},
                {"9. Registry / Remarks", "Registry Book / Page", "Certificate Number", "Remarks"}
            };
            for (String[] section : formSections) {
                JPanel panel = new JPanel(new GridBagLayout());
                panel.setBackground(Color.WHITE);
                GridBagConstraints c = new GridBagConstraints();
                c.insets = new Insets(10, 10, 10, 10);
                c.anchor = GridBagConstraints.WEST;
                c.fill = GridBagConstraints.HORIZONTAL;
                for (int i = 1; i < section.length; i++) {
                    c.gridx = 0; c.gridy = i - 1; c.weightx = 0.28;
                    panel.add(new JLabel(section[i] + ":"), c);
                    JTextField field = new JTextField();
                    field.setPreferredSize(new Dimension(420, 34));
                    fields.add(field);
                    c.gridx = 1; c.weightx = 0.72;
                    panel.add(field, c);
                }
                sections.addTab(section[0], panel);
            }

            JTextArea groomAffidavit = createMarriageAffidavitArea("I certify that the information given above is true and correct to the best of my knowledge.");
            JTextArea brideAffidavit = createMarriageAffidavitArea("I certify that the information given above is true and correct to the best of my knowledge.");
            sections.addTab("Affidavit — Groom", new JScrollPane(groomAffidavit));
            sections.addTab("Affidavit — Bride", new JScrollPane(brideAffidavit));
            root.add(sections, BorderLayout.CENTER);

            JButton clear = new JButton("Clear Draft");
            clear.addActionListener(e -> {
                for (JTextField field : fields) field.setText("");
                groomAffidavit.setText("");
                brideAffidavit.setText("");
            });
            JButton save = Login.createChurchButton("Save Draft", true);
            save.addActionListener(e -> saveMarriageRecordDraft(fields, groomAffidavit.getText(), brideAffidavit.getText()));
            JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
            actions.setOpaque(false);
            actions.add(clear);
            actions.add(save);
            root.add(actions, BorderLayout.SOUTH);
            return root;
        }

        private JTextArea createMarriageAffidavitArea(String text) {
            JTextArea area = new JTextArea(text, 12, 48);
            area.setLineWrap(true);
            area.setWrapStyleWord(true);
            area.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
            return area;
        }

        private void saveMarriageRecordDraft(java.util.List<JTextField> fields, String groomAffidavit, String brideAffidavit) {
            if (fields.get(0).getText().trim().isEmpty() || fields.get(3).getText().trim().isEmpty()) {
                Login.showStyledMessageDialog(this, "Enter at least the groom's and bride's names before saving.", "Marriage Record", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String savedAt = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
            java.util.List<String> fieldValues = new java.util.ArrayList<>();
            for (JTextField field : fields) fieldValues.add(field.getText().trim());
            String fieldsData = String.join("|", fieldValues);

            String sql = "INSERT INTO " + Login.MARRIAGE_RECORDS_FILE
                + " (saved_at, fields_data, groom_affidavit, bride_affidavit) VALUES (?, ?, ?, ?)";
            try (Connection conn = DatabaseManager.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, savedAt);
                ps.setString(2, fieldsData);
                ps.setString(3, groomAffidavit.trim());
                ps.setString(4, brideAffidavit.trim());
                ps.executeUpdate();
                Login.showStyledMessageDialog(this, "Marriage record draft saved successfully.", "Marriage Record", JOptionPane.INFORMATION_MESSAGE);
            } catch (SQLException e) {
                Login.showStyledMessageDialog(this, "Unable to save the marriage record draft to the database.", "Database Error", JOptionPane.ERROR_MESSAGE);
            }
        }

        private void restrictToDigits(JTextField field) {
            ((AbstractDocument) field.getDocument()).setDocumentFilter(new DocumentFilter() {
                @Override
                public void insertString(FilterBypass fb, int offset, String text, AttributeSet attributes) throws BadLocationException {
                    if (text != null) {
                        fb.insertString(offset, text.replaceAll("\\D", ""), attributes);
                    }
                }

                @Override
                public void replace(FilterBypass fb, int offset, int length, String text, AttributeSet attributes) throws BadLocationException {
                    fb.replace(offset, length, text == null ? "" : text.replaceAll("\\D", ""), attributes);
                }
            });
        }

        private void openCalendarForNewRequest(JTextField dateField) {
            calendarDateFieldTarget = dateField;
            appointmentBeingScheduled = null;
            calendarSchedulePanel.setVisible(false);
            LocalDate currentDate = parseAppointmentDate(dateField.getText());
            selectedCalendarDate = currentDate == null || currentDate.isBefore(LocalDate.now()) ? LocalDate.now() : currentDate;
            displayedCalendarMonth = YearMonth.from(selectedCalendarDate);
            switchModule("CALENDAR");
            refreshCalendar();
        }

        private void renderAppointmentRows() {
            renderRequestsTable();
            renderCertificatesTable();
            if (openRequestRef != null) {
                renderRequestDetail();
            }
            refreshDashboardData();
        }

        private JPanel createStatusAppointmentsTab(JPanel listPanel) {
            JPanel tab = new JPanel(new BorderLayout());
            tab.setBackground(Color.WHITE);
            listPanel.setLayout(new BoxLayout(listPanel, BoxLayout.Y_AXIS));
            listPanel.setBackground(Color.WHITE);
            listPanel.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
            JScrollPane scrollPane = new JScrollPane(listPanel,
                ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            scrollPane.setBorder(BorderFactory.createEmptyBorder());
            scrollPane.getVerticalScrollBar().setUnitIncrement(24);
            tab.add(scrollPane, BorderLayout.CENTER);
            return tab;
        }

        private void renderStatusAppointmentRows(JPanel listPanel, String status) {
            listPanel.removeAll();
            for (String[] record : appointmentRecords) {
                if (status.equalsIgnoreCase(record[5])) {
                    listPanel.add(createAppointmentRow(record));
                }
            }
            listPanel.revalidate();
            listPanel.repaint();
        }

        private JPanel createAppointmentRow(String[] record) {
            JPanel cell = new JPanel(new GridLayout(1, 7, 12, 0));
            cell.setOpaque(false);
            cell.setPreferredSize(new Dimension(0, 96));
            cell.setMaximumSize(new Dimension(Integer.MAX_VALUE, 96));
            cell.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(229, 231, 235)),
                BorderFactory.createEmptyBorder(10, 0, 10, 0)
            ));
            cell.putClientProperty("recordData", record);
            cell.add(new JLabel(record[0]));
            cell.add(new JLabel(record[1]));
            cell.add(new JLabel(record[3]));
            cell.add(new JLabel(record[2]));
            cell.add(new JLabel(record[4].isEmpty() ? "N/A" : record[4]));
            cell.add(createStatusBadge(record[5], record[5].equals("Completed") ? "success" : record[5].equals("Pending") ? "warning" : record[5].equals("Cancelled") ? "danger" : "info"));
            JPanel actions = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 0));
            actions.setOpaque(false);
            JButton viewButton = new JButton("View");
            viewButton.setFocusPainted(false);
            viewButton.addActionListener(e -> showDetailsModal("Appointment Summary", record[0], record[1], record[7], record[8], record[2], record[4], record[6], record[9], record[5], record.length > 10 ? record[10] : "N/A", record.length > 11 ? record[11] : ""));
            actions.add(viewButton);
            boolean isClosed = "Completed".equalsIgnoreCase(record[5]) || "Cancelled".equalsIgnoreCase(record[5]);
            if (isClosed) {
                JButton deleteButton = new JButton("Delete");
                deleteButton.setFocusPainted(false);
                deleteButton.addActionListener(e -> deleteAppointment(record));
                actions.add(deleteButton);
            } else {
                boolean isScheduled = "Scheduled".equalsIgnoreCase(record[5]);
                JButton scheduleButton = new JButton(isScheduled ? "Reschedule" : "Schedule");
                scheduleButton.setFocusPainted(false);
                scheduleButton.addActionListener(e -> scheduleAppointment(record));
                JButton completeButton = new JButton("Complete");
                completeButton.setFocusPainted(false);
                completeButton.addActionListener(e -> completeAppointment(record));
                JButton cancelButton = new JButton("Cancel");
                cancelButton.setFocusPainted(false);
                cancelButton.addActionListener(e -> cancelAppointment(record));
                actions.add(scheduleButton);
                actions.add(completeButton);
                actions.add(cancelButton);
            }
            cell.add(actions);
            return cell;
        }

        private void deleteAppointment(String[] record) {
            if (Login.showStyledConfirmDialog(this, "Permanently delete request " + record[0] + " for " + record[1] + "?\nThis cannot be undone.", "Delete Request") != JOptionPane.YES_OPTION) {
                return;
            }
            String sql = "DELETE FROM " + Login.APPOINTMENTS_FILE + " WHERE reference_id=?";
            try (Connection conn = DatabaseManager.getConnection();
                 PreparedStatement statement = conn.prepareStatement(sql)) {
                statement.setString(1, record[0]);
                if (statement.executeUpdate() != 1) {
                    Login.showStyledMessageDialog(this, "The request was not found in the database. Refresh the list and try again.", "Requests", JOptionPane.WARNING_MESSAGE);
                    return;
                }
                appointmentRecords.remove(record);
                AuditLogView.record(currentDisplayName, "Request Deleted", "Requests", record[1], record[0], displayService(record[2]) + " request removed.");
                showRequestsList(null);
                renderAppointmentRows();
                Login.showStyledMessageDialog(this, "Request deleted.", "Requests", JOptionPane.INFORMATION_MESSAGE);
            } catch (SQLException e) {
                Login.showStyledMessageDialog(this, "Unable to delete the request from the database.", "Database Error", JOptionPane.ERROR_MESSAGE);
            }
        }

        private void cancelAppointment(String[] record) {
            if ("Completed".equalsIgnoreCase(record[5]) || "Cancelled".equalsIgnoreCase(record[5])) {
                return;
            }
            String[] values = promptForm("Cancel " + record[0],
                "Cancel this request? It stays on file with status Cancelled and its schedule is released.",
                "Cancel Request", true, new String[] {"Cancellation reason*"}, null);
            if (values == null) {
                return;
            }
            record[5] = "Cancelled";
            record[REC_REASON] = values[0];
            saveAppointmentsToFile();
            renderAppointmentRows();
            Login.showStyledMessageDialog(this, record[0] + " marked Cancelled.", "Requests", JOptionPane.INFORMATION_MESSAGE);
        }

        private void scheduleAppointment(String[] record) {
            String status = record[5];
            if ("Completed".equalsIgnoreCase(status) || "Cancelled".equalsIgnoreCase(status) || "Rejected".equalsIgnoreCase(status)) {
                Login.showStyledMessageDialog(this, "Completed, cancelled or rejected requests cannot be scheduled.", "Requests", JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (!AdminSettingsView.isSchedulable(displayService(rec(record, 2)))) {
                Login.showStyledMessageDialog(this, "This service is not configured for calendar scheduling.", "Requests", JOptionPane.WARNING_MESSAGE);
                return;
            }
            appointmentBeingScheduled = record;
            calendarSchedulePanel.setVisible(true);
            selectedCalendarDate = parseAppointmentDate(record[4]);
            if (selectedCalendarDate == null) {
                selectedCalendarDate = LocalDate.now();
            }
            displayedCalendarMonth = YearMonth.from(selectedCalendarDate);
            switchModule("CALENDAR");
            refreshCalendar();
        }

        private LocalDate parseAppointmentDate(String value) {
            if (value == null || value.isBlank()) {
                return null;
            }
            try {
                return LocalDate.parse(value);
            } catch (DateTimeParseException ignored) {
                return null;
            }
        }

        private void completeAppointment(String[] record) {
            String status = record[5];
            if ("Completed".equalsIgnoreCase(status)) {
                Login.showStyledMessageDialog(this, "This appointment is already completed.", "Appointments", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            if ("Cancelled".equalsIgnoreCase(status)) {
                Login.showStyledMessageDialog(this, "Cancelled appointments cannot be marked as completed.", "Appointments", JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (Login.showStyledConfirmDialog(this, "Mark request " + record[0] + " for " + record[1] + " as completed?", "Complete Request") != JOptionPane.YES_OPTION) {
                return;
            }

            record[5] = "Completed";
            saveAppointmentsToFile();
            renderAppointmentRows();
            Login.showStyledMessageDialog(this, record[0] + " marked as completed.", "Requests", JOptionPane.INFORMATION_MESSAGE);
        }

        private void applyAppointmentFilters() {
            renderRequestsTable();
        }

        private int filterAppointmentPanel(JPanel panel, String keyword, String selectedSacrament) {
            int visible = 0;
            for (Component component : panel.getComponents()) {
                if (!(component instanceof JPanel)) {
                    continue;
                }
                JPanel row = (JPanel) component;
                String[] record = (String[]) row.getClientProperty("recordData");
                boolean match = record != null;
                if (match) {
                    String rowText = String.join(" ", record[0], record[1], record[3], record[2], record[5]).toLowerCase(Locale.ROOT);
                    if (!keyword.isEmpty() && !rowText.contains(keyword)) {
                        match = false;
                    }
                    if (!matchesSacramentFilter(selectedSacrament, record[2])) {
                        match = false;
                    }
                }
                row.setVisible(match);
                if (match) {
                    visible++;
                }
            }
            panel.revalidate();
            panel.repaint();
            return visible;
        }

        private boolean matchesSacramentFilter(String selectedSacrament, String recordSacrament) {
            if ("All Types".equals(selectedSacrament)) {
                return true;
            }
            if (recordSacrament == null) {
                return false;
            }
            if ("Baptism".equals(selectedSacrament)) {
                return recordSacrament.equalsIgnoreCase("Baptism") || recordSacrament.equalsIgnoreCase("Baptismal");
            }
            if ("Marriage".equals(selectedSacrament)) {
                return recordSacrament.equalsIgnoreCase("Marriage") || recordSacrament.equalsIgnoreCase("Matrimony");
            }
            if ("Burial".equals(selectedSacrament)) {
                return recordSacrament.equalsIgnoreCase("Burial") || recordSacrament.equalsIgnoreCase("Burial/Death");
            }
            return selectedSacrament.equalsIgnoreCase(recordSacrament);
        }

        private int appointmentStatusRank(String status) {
            if ("Pending".equalsIgnoreCase(status)) {
                return 0;
            }
            if ("Scheduled".equalsIgnoreCase(status)) {
                return 1;
            }
            if ("Completed".equalsIgnoreCase(status)) {
                return 2;
            }
            if ("Cancelled".equalsIgnoreCase(status)) {
                return 3;
            }
            return 4;
        }

        private void seedAppointmentRows() {
            appointmentRecords.clear();
            try {
                appointmentRecords.addAll(queryAppointments());
            } catch (SQLException e) {
                Login.showStyledMessageDialog(this, "Unable to read saved appointments from the database.", "Database Error", JOptionPane.ERROR_MESSAGE);
            }
            renderAppointmentRows();
        }

        private void reloadAppointmentsIfChanged() {
            // Don't swap records while the user is mid-action (scheduling or a dialog is open).
            if (appointmentBeingScheduled != null) {
                return;
            }
            for (Window w : Window.getWindows()) {
                if (w instanceof Dialog && w.isShowing()) {
                    return;
                }
            }
            java.util.List<String[]> latest;
            try {
                latest = queryAppointments();
            } catch (SQLException e) {
                return; // stay quiet on a failed background check; try again next tick
            }
            boolean same = latest.size() == appointmentRecords.size();
            for (int i = 0; same && i < latest.size(); i++) {
                same = java.util.Arrays.equals(latest.get(i), appointmentRecords.get(i));
            }
            if (!same) {
                appointmentRecords.clear();
                appointmentRecords.addAll(latest);
                renderAppointmentRows();
                refreshCalendar();
            }

            // Same for certificates.
            try {
                java.util.List<String[]> latestCerts = queryCertificates();
                boolean sameCerts = latestCerts.size() == certificateRecords.size();
                for (int i = 0; sameCerts && i < latestCerts.size(); i++) {
                    sameCerts = java.util.Arrays.equals(latestCerts.get(i), certificateRecords.get(i));
                }
                if (!sameCerts) {
                    certificateRecords.clear();
                    certificateRecords.addAll(latestCerts);
                    afterCertificateChange();
                }
            } catch (SQLException ignored) {
                // try again next tick
            }

            // Same for book entries added or changed in XAMPP.
            try {
                java.util.List<String[]> latestEntries = queryBookEntries();
                boolean sameEntries = latestEntries.size() == bookEntryRecords.size();
                for (int i = 0; sameEntries && i < latestEntries.size(); i++) {
                    sameEntries = java.util.Arrays.equals(latestEntries.get(i), bookEntryRecords.get(i));
                }
                if (!sameEntries) {
                    bookEntryRecords.clear();
                    bookEntryRecords.addAll(latestEntries);
                    renderBookEntriesTable();
                    if (openRequestRef != null) renderRequestDetail();
                }
            } catch (SQLException ignored) {
                // try again next tick
            }

            // Same for calendar activities added or changed in XAMPP.
            try {
                java.util.List<String[]> latestActivities = queryCalendarActivities();
                boolean sameActivities = latestActivities.size() == calendarActivities.size();
                for (int i = 0; sameActivities && i < latestActivities.size(); i++) {
                    sameActivities = java.util.Arrays.equals(latestActivities.get(i), calendarActivities.get(i));
                }
                if (!sameActivities) {
                    calendarActivities.clear();
                    calendarActivities.addAll(latestActivities);
                    refreshCalendar();
                    refreshDashboardData();
                }
            } catch (SQLException ignored) {
                // try again next tick
            }
        }

        private boolean saveNewAppointment(String[] record) {
            String insert = "INSERT INTO " + Login.APPOINTMENTS_FILE
                + " (" + APPOINTMENT_COLUMNS + ", sort_order) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
            try (Connection conn = DatabaseManager.getConnection()) {
                conn.setAutoCommit(false);
                boolean lockHeld = false;
                try {
                    try (Statement statement = conn.createStatement();
                         ResultSet result = statement.executeQuery("SELECT GET_LOCK('paspa_online_request_id', 10)")) {
                        if (!result.next() || result.getInt(1) != 1) {
                            throw new SQLException("Could not acquire the request ID lock.");
                        }
                        lockHeld = true;
                    }

                    record[0] = generateNextReferenceId(conn);
                    String[] values = java.util.Arrays.copyOf(record, REC_LEN);
                    if (values[10] == null || values[10].isBlank()) values[10] = "N/A";
                    for (int i = 0; i < values.length; i++) {
                        if (values[i] == null) values[i] = "";
                    }
                    int sortOrder;
                    // Negative positions keep new rows first without reindexing requests written by another client.
                    try (Statement statement = conn.createStatement();
                         ResultSet result = statement.executeQuery(
                             "SELECT LEAST(COALESCE(MIN(sort_order), 0), 0) - 1 FROM " + Login.APPOINTMENTS_FILE)) {
                        result.next();
                        sortOrder = result.getInt(1);
                    }
                    try (PreparedStatement statement = conn.prepareStatement(insert)) {
                        for (int i = 0; i < values.length; i++) statement.setString(i + 1, values[i]);
                        statement.setInt(REC_LEN + 1, sortOrder);
                        statement.executeUpdate();
                    }
                    conn.commit();
                    releaseRequestIdLock(conn);
                    lockHeld = false;
                    AuditLogView.record(currentDisplayName, "Request Created", "Requests", record[1], record[0], displayService(record[2]) + " request submitted.");
                    return true;
                } catch (SQLException e) {
                    try {
                        conn.rollback();
                    } catch (SQLException rollbackError) {
                        e.addSuppressed(rollbackError);
                    }
                    Login.showStyledMessageDialog(this, "Unable to save the request to the database.", "Database Error", JOptionPane.ERROR_MESSAGE);
                    return false;
                } finally {
                    if (lockHeld) releaseRequestIdLock(conn);
                }
            } catch (SQLException e) {
                Login.showStyledMessageDialog(this, "Unable to connect to the database.", "Database Error", JOptionPane.ERROR_MESSAGE);
                return false;
            }
        }

        private void releaseRequestIdLock(Connection conn) {
            try (Statement statement = conn.createStatement()) {
                statement.executeQuery("SELECT RELEASE_LOCK('paspa_online_request_id')");
            } catch (SQLException e) {
                System.err.println("Unable to release the request ID lock: " + e.getMessage());
            }
        }

        private void saveAppointmentsToFile() {
            String insert = "INSERT INTO " + Login.APPOINTMENTS_FILE
                + " (" + APPOINTMENT_COLUMNS + ", sort_order) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
            String update = "UPDATE " + Login.APPOINTMENTS_FILE
                + " SET full_name=?, sacrament_type=?, detail_4=?, scheduled_date=?, status=?, detail_7=?, "
                + "contact_number=?, detail_9=?, notes=?, created_at=?, detail_12=?, preferred_schedule=?, "
                + "approved_time=?, receipt_date=?, verified_by=?, status_reason=? WHERE reference_id=?";
            try (Connection conn = DatabaseManager.getConnection()) {
                conn.setAutoCommit(false);
                java.util.Map<String, String[]> before = new java.util.LinkedHashMap<>();
                try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery("SELECT " + APPOINTMENT_COLUMNS + " FROM " + Login.APPOINTMENTS_FILE)) {
                    while (rs.next()) {
                        String[] old = new String[REC_LEN];
                        for (int i = 0; i < REC_LEN; i++) { String value = rs.getString(i + 1); old[i] = value == null ? "" : value; }
                        before.put(old[0], old);
                    }
                }

                int nextSortOrder;
                try (Statement sortOrderQuery = conn.createStatement();
                     ResultSet sortOrder = sortOrderQuery.executeQuery(
                         "SELECT LEAST(COALESCE(MIN(sort_order), 0), 0) - 1 FROM " + Login.APPOINTMENTS_FILE)) {
                    sortOrder.next();
                    nextSortOrder = sortOrder.getInt(1);
                }
                try (PreparedStatement insertRow = conn.prepareStatement(insert);
                     PreparedStatement updateRow = conn.prepareStatement(update)) {
                    for (String[] record : appointmentRecords) {
                        String[] values = java.util.Arrays.copyOf(record, REC_LEN);
                        if (values[10] == null || values[10].isBlank()) values[10] = "N/A";
                        for (int i = 0; i < values.length; i++) {
                            if (values[i] == null) values[i] = "";
                        }
                        String[] old = before.get(values[0]);
                        if (old == null) {
                            for (int i = 0; i < values.length; i++) insertRow.setString(i + 1, values[i]);
                            insertRow.setInt(REC_LEN + 1, nextSortOrder--);
                            insertRow.addBatch();
                        } else if (!java.util.Arrays.equals(old, values)) {
                            for (int i = 1; i < values.length; i++) updateRow.setString(i, values[i]);
                            updateRow.setString(REC_LEN, values[0]);
                            updateRow.addBatch();
                        }
                    }
                    insertRow.executeBatch();
                    updateRow.executeBatch();
                }
                conn.commit();
                for (String[] record : appointmentRecords) {
                    String[] old = before.get(record[0]);
                    if (old == null) {
                        AuditLogView.record(currentDisplayName, "Request Created", "Requests", record[1], record[0], displayService(record[2]) + " request submitted.");
                    } else if (!java.util.Arrays.equals(old, record)) {
                        String action = !old[5].equals(record[5]) ? "Request " + record[5] : "Request Updated";
                        AuditLogView.record(currentDisplayName, action, "Requests", record[1], record[0], displayService(record[2]) + " request updated from " + old[5] + " to " + record[5] + ".");
                    }
                }
            } catch (SQLException e) {
                Login.showStyledMessageDialog(this, "Unable to save appointments to the database.", "Database Error", JOptionPane.ERROR_MESSAGE);
            }
        }

        private String generateNextReferenceId(Connection conn) throws SQLException {
            // New IDs look like SARMS-2026-001. Older REF-001 IDs still count toward the number.
            int highest = 0;
            try (Statement statement = conn.createStatement();
                 ResultSet result = statement.executeQuery("SELECT reference_id FROM " + Login.APPOINTMENTS_FILE)) {
                while (result.next()) {
                    String ref = result.getString(1);
                    if (ref == null) continue;
                    String digits = ref.startsWith("REF-") ? ref.substring(4)
                        : ref.startsWith("SARMS-") ? ref.substring(ref.lastIndexOf('-') + 1) : null;
                    if (digits != null) {
                        try {
                            highest = Math.max(highest, Integer.parseInt(digits));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }
            return String.format("SARMS-%d-%03d", LocalDate.now().getYear(), highest + 1);
        }

        private void showDetailsModal(String title, String ref, String parishioner, String contact, String email, String sacrament, String date, String purpose, String notes, String status) {
            showDetailsModal(title, ref, parishioner, contact, email, sacrament, date, purpose, notes, status, "N/A");
        }

        private void showDetailsModal(String title, String ref, String parishioner, String contact, String email, String sacrament, String date, String purpose, String notes, String status, String createdAt) {
            showDetailsModal(title, ref, parishioner, contact, email, sacrament, date, purpose, notes, status, createdAt, "");
        }

        private void showDetailsModal(String title, String ref, String parishioner, String contact, String email, String sacrament, String date, String purpose, String notes, String status, String createdAt, String orNumber) {
            JDialog dialog = new JDialog((Frame) SwingUtilities.getWindowAncestor(this), title, true);
            dialog.setSize(580, 520);
            dialog.setLocationRelativeTo(this);
            dialog.setLayout(new BorderLayout());
            dialog.getContentPane().setBackground(UiKit.BG);
            dialog.getRootPane().setBorder(BorderFactory.createLineBorder(new Color(226, 232, 240), 1));

            JPanel panel = new JPanel(new GridBagLayout());
            panel.setBackground(new Color(255, 255, 255));
            panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(226, 232, 240), 1),
                BorderFactory.createEmptyBorder(18, 20, 18, 20)
            ));
            GridBagConstraints constraints = new GridBagConstraints();
            constraints.insets = new Insets(7, 8, 7, 8);
            constraints.fill = GridBagConstraints.HORIZONTAL;
            constraints.anchor = GridBagConstraints.NORTHWEST;
            constraints.weightx = 1.0;
            int row = 0;
            row = addSummaryRow(panel, constraints, row, "Reference Number", ref);
            row = addSummaryRow(panel, constraints, row, "Parishioner", parishioner);
            row = addSummaryRow(panel, constraints, row, "Contact", contact);
            row = addSummaryRow(panel, constraints, row, "Email", email);
            row = addSummaryRow(panel, constraints, row, "Sacrament", sacrament);
            row = addSummaryRow(panel, constraints, row, "Date", date);
            row = addSummaryRow(panel, constraints, row, "OR No.", orNumber);
            row = addSummaryRow(panel, constraints, row, "Date Created", createdAt);
            row = addSummaryRow(panel, constraints, row, "Purpose", purpose);
            row = addSummaryRow(panel, constraints, row, "Notes", notes);

            JLabel statusLabel = createStatusBadge(status, "Completed".equalsIgnoreCase(status) ? "success"
                : "Pending".equalsIgnoreCase(status) ? "warning"
                : "Cancelled".equalsIgnoreCase(status) ? "danger" : "info");
            constraints.gridx = 0;
            constraints.gridy = row;
            constraints.weightx = 0;
            panel.add(createSummaryLabel("Status"), constraints);
            constraints.gridx = 1;
            constraints.weightx = 1.0;
            panel.add(statusLabel, constraints);

            JPanel content = new JPanel(new BorderLayout(0, 14));
            content.setBackground(UiKit.BG);
            content.setBorder(BorderFactory.createEmptyBorder(16, 16, 0, 16));
            content.add(panel, BorderLayout.CENTER);

            JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 12));
            footer.setBackground(UiKit.BG);
            JButton close = Login.createChurchButton("Close", false);
            close.setFont(new Font("SansSerif", Font.BOLD, 13));
            close.addActionListener(e -> dialog.dispose());
            footer.add(close);
            dialog.add(content, BorderLayout.CENTER);
            dialog.add(footer, BorderLayout.SOUTH);
            dialog.setVisible(true);
        }

        private JLabel createSummaryLabel(String text) {
            JLabel label = new JLabel(text);
            label.setFont(new Font("SansSerif", Font.BOLD, 13));
            label.setForeground(new Color(75, 85, 99));
            return label;
        }

        private int addSummaryRow(JPanel panel, GridBagConstraints constraints, int row, String labelText, String valueText) {
            constraints.gridx = 0;
            constraints.gridy = row;
            constraints.weightx = 0;
            panel.add(createSummaryLabel(labelText), constraints);

            JLabel value = new JLabel(valueText == null || valueText.isBlank() ? "N/A" : valueText);
            value.setFont(new Font("SansSerif", Font.PLAIN, 13));
            value.setForeground(new Color(31, 41, 55));
            value.setToolTipText(value.getText());
            constraints.gridx = 1;
            constraints.weightx = 1.0;
            panel.add(value, constraints);
            return row + 1;
        }

        // ---- Certificates: preview, print & issue ----
        // certificates table: one row per certificate number. certificate_log: every issue / reprint.
        private static final int CERT_NO = 0;
        private static final int CERT_REQUEST = 1;
        private static final int CERT_TYPE = 2;      // Baptism / Confirmation / Marriage / Death Certificate
        private static final int CERT_SUBJECT = 3;
        private static final int CERT_BY = 4;
        private static final int CERT_AT = 5;        // YYYY-MM-DD HH:mm
        private static final int CERT_STATUS = 6;    // Issued / Voided
        private static final int CERT_REPRINTS = 7;
        private static final int CERT_ISSUANCE_ID = 8;   // CI-0001
        private static final int CERT_LEN = 9;
        private static final String CERT_COLUMNS = "cert_no, request_ref, cert_type, subject, issued_by, issued_at, status, reprints, issuance_id";
        private static final String[] CERT_TYPES = {"Baptism", "Confirmation", "Marriage", "Death Certificate"};
        private static final double[] CERT_COLUMN_WEIGHTS = {1.0, 1.0, 1.0, 1.35, 1.0, 0.95, 1.8, 1.15};

        private final java.util.List<String[]> certificateRecords = new java.util.ArrayList<>();
        private JPanel certRowsPanel;
        private UiKit.HintTextField certSearchField;
        private JComboBox<String> certTypeFilter;

        /** Certificate type for a request's service, or null if no printable template exists yet. */
        private static String certificateTypeFor(String service) {
            if (!AdminSettingsView.requiresPrinting(service)) return null;
            String s = service == null ? "" : service.toLowerCase(Locale.ROOT);
            if (s.contains("bapt")) return "Baptism";
            if (s.contains("confirm")) return "Confirmation";
            if (s.contains("matri") || s.contains("marri")) return "Marriage";
            if (s.contains("burial") || s.contains("death") || s.contains("funeral")) return "Death Certificate";
            return null;
        }

        private static String certificateCode(String type) {
            switch (type) {
                case "Baptism": return "BAP";
                case "Confirmation": return "CON";
                case "Marriage": return "MAR";
                default: return "DTH";
            }
        }

        /** OR recorded and not closed by rejection/cancellation. */
        private static boolean isCertificateEligible(String[] r) {
            String status = rec(r, 5);
            return "Verified".equalsIgnoreCase(status) || "Scheduled".equalsIgnoreCase(status) || "Completed".equalsIgnoreCase(status);
        }

        private String[] activeCertificateFor(String reference) {
            String[] found = null;
            for (String[] c : certificateRecords) {
                if (c[CERT_REQUEST].equals(reference) && "Issued".equalsIgnoreCase(c[CERT_STATUS])) found = c;
            }
            return found;
        }

        private java.util.List<String[]> certificatesFor(String reference) {
            java.util.List<String[]> list = new java.util.ArrayList<>();
            for (String[] c : certificateRecords) {
                if (c[CERT_REQUEST].equals(reference)) list.add(c);
            }
            return list;
        }

        private JPanel buildCertificatesModule() {
            JPanel root = new JPanel(new BorderLayout(0, 14));
            root.setOpaque(false);

            JPanel header = new JPanel(new BorderLayout(16, 0));
            header.setOpaque(false);
            JPanel titles = new JPanel();
            titles.setOpaque(false);
            titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
            titles.add(UiKit.label("Certificates", Font.BOLD, 26, UiKit.TEXT));
            titles.add(Box.createVerticalStrut(4));
            titles.add(UiKit.label("Preview, then print and issue. Every print is recorded in Certificate Issuance.", Font.PLAIN, 13, UiKit.MUTED));
            JPanel titlesHolder = new JPanel(new BorderLayout());
            titlesHolder.setOpaque(false);
            titlesHolder.add(titles, BorderLayout.SOUTH);
            header.add(titlesHolder, BorderLayout.CENTER);

            JPanel tools = new JPanel(new GridLayout(2, 1, 0, 10));
            tools.setOpaque(false);
            certSearchField = new UiKit.HintTextField("Search request, client or OR No.");
            certSearchField.setFont(UiKit.font(Font.PLAIN, 13));
            certSearchField.setBorder(UiKit.inputBorder());
            certSearchField.setPreferredSize(new Dimension(300, 38));
            certSearchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                public void insertUpdate(javax.swing.event.DocumentEvent e) { renderCertificatesTable(); }
                public void removeUpdate(javax.swing.event.DocumentEvent e) { renderCertificatesTable(); }
                public void changedUpdate(javax.swing.event.DocumentEvent e) { renderCertificatesTable(); }
            });
            String[] typeOptions = new String[CERT_TYPES.length + 1];
            typeOptions[0] = "All types";
            System.arraycopy(CERT_TYPES, 0, typeOptions, 1, CERT_TYPES.length);
            certTypeFilter = styledInput(new JComboBox<>(typeOptions));
            certTypeFilter.addActionListener(e -> renderCertificatesTable());
            tools.add(certSearchField);
            tools.add(certTypeFilter);
            header.add(tools, BorderLayout.EAST);

            UiKit.RoundedPanel notice = new UiKit.RoundedPanel(new BorderLayout(), new Color(255, 251, 235), new Color(214, 180, 100), 10) {
                @Override
                protected void paintComponent(Graphics g) {
                    super.paintComponent(g);
                    g.setColor(UiKit.GOLD);
                    g.fillRect(0, 0, 3, getHeight());
                }
            };
            notice.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
            // JTextArea wraps to whatever width the page has.
            JTextArea noticeText = new JTextArea("ⓘ  Printable templates: Baptism, Confirmation, Marriage and Death Certificate. "
                + "First Holy Communion, No Record and Good Standing/Membership remain available as services; "
                + "their templates are awaiting parish-approved layouts.");
            noticeText.setLineWrap(true);
            noticeText.setWrapStyleWord(true);
            noticeText.setEditable(false);
            noticeText.setFocusable(false);
            noticeText.setOpaque(false);
            noticeText.setBorder(null);
            noticeText.setFont(UiKit.font(Font.PLAIN, 13));
            noticeText.setForeground(UiKit.TEXT);
            notice.add(noticeText, BorderLayout.CENTER);

            JPanel north = new JPanel(new BorderLayout(0, 14));
            north.setOpaque(false);
            north.add(header, BorderLayout.NORTH);
            north.add(notice, BorderLayout.SOUTH);
            root.add(north, BorderLayout.NORTH);

            UiKit.RoundedPanel table = new UiKit.RoundedPanel(new BorderLayout(), Color.WHITE, UiKit.BORDER, 12);
            JPanel headRow = new JPanel(new UiKit.ColumnsLayout(12, CERT_COLUMN_WEIGHTS)) {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(new Color(253, 247, 228));
                    g2.fillRoundRect(1, 1, getWidth() - 2, getHeight() + 12, 12, 12);
                    g2.setColor(UiKit.BORDER);
                    g2.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
                    g2.dispose();
                }
            };
            headRow.setOpaque(false);
            headRow.setBorder(BorderFactory.createEmptyBorder(11, 16, 11, 16));
            for (String h : new String[] {"Request", "Client", "Type", "Subject", "OR No.", "Request Status", "Certificate", ""}) {
                headRow.add(UiKit.label(h, Font.BOLD, 12, UiKit.TEXT));
            }
            table.add(headRow, BorderLayout.NORTH);
            certRowsPanel = new JPanel();
            certRowsPanel.setLayout(new BoxLayout(certRowsPanel, BoxLayout.Y_AXIS));
            certRowsPanel.setOpaque(false);
            UiKit.ScrollBody rowsBody = new UiKit.ScrollBody(new BorderLayout());
            rowsBody.setOpaque(false);
            rowsBody.add(certRowsPanel, BorderLayout.NORTH);
            JScrollPane rowsScroll = UiKit.plainScroll(rowsBody);
            rowsScroll.setOpaque(false);
            rowsScroll.getViewport().setOpaque(false);
            table.add(rowsScroll, BorderLayout.CENTER);
            root.add(table, BorderLayout.CENTER);

            ensureCertificateTables();
            loadCertificates();
            renderCertificatesTable();
            return root;
        }

        private void renderCertificatesTable() {
            renderIssuanceTable();
            if (certRowsPanel == null) return;
            String keyword = certSearchField.getText().trim().toLowerCase(Locale.ROOT);
            String type = (String) certTypeFilter.getSelectedItem();
            java.util.List<String[]> rows = new java.util.ArrayList<>();
            for (String[] r : appointmentRecords) {
                String certType = certificateTypeFor(rec(r, 2));
                if (certType == null || !isCertificateEligible(r)) continue;
                if (!"All types".equals(type) && !type.equals(certType)) continue;
                if (!keyword.isEmpty()) {
                    String[] cert = activeCertificateFor(rec(r, 0));
                    String text = String.join(" ", rec(r, 0), rec(r, 1), rec(r, 3), rec(r, 11), certType, cert == null ? "" : cert[CERT_NO])
                        .toLowerCase(Locale.ROOT);
                    if (!text.contains(keyword)) continue;
                }
                rows.add(r);
            }
            rows.sort((a, b) -> rec(a, 0).compareTo(rec(b, 0)));
            certRowsPanel.removeAll();
            for (int i = 0; i < rows.size(); i++) {
                certRowsPanel.add(createCertificateRow(rows.get(i), i == 0));
            }
            if (rows.isEmpty()) {
                JLabel empty = UiKit.label("No requests ready for a certificate. A request appears here once its OR is recorded (Verified).",
                    Font.PLAIN, 13, UiKit.MUTED);
                empty.setBorder(BorderFactory.createEmptyBorder(24, 18, 24, 18));
                empty.setAlignmentX(Component.LEFT_ALIGNMENT);
                certRowsPanel.add(empty);
            }
            certRowsPanel.revalidate();
            certRowsPanel.repaint();
        }

        private static JLabel certificateTypePill(String type) {
            if ("Death Certificate".equals(type)) {
                JLabel pill = UiKit.pill(type, new Color(241, 245, 249), new Color(30, 41, 59), false);
                pill.setFont(UiKit.font(Font.PLAIN, 11));
                return pill;
            }
            return UiKit.servicePill(type);
        }

        private JPanel createCertificateRow(String[] r, boolean first) {
            String type = certificateTypeFor(rec(r, 2));
            JPanel row = new JPanel(new UiKit.ColumnsLayout(12, CERT_COLUMN_WEIGHTS));
            row.setBackground(UiKit.TILE);
            row.setOpaque(false);
            row.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(first ? 0 : 1, 0, 0, 0, new Color(241, 234, 214)),
                BorderFactory.createEmptyBorder(15, 16, 15, 16)));
            row.setAlignmentX(Component.LEFT_ALIGNMENT);
            row.add(UiKit.label(rec(r, 0), Font.PLAIN, 12, UiKit.TEXT));
            row.add(wrappingLabel(rec(r, 1), Font.BOLD, 13, 18));
            row.add(wrapLeft(certificateTypePill(type)));
            row.add(wrappingLabel(rec(r, 3).isBlank() ? rec(r, 1) : rec(r, 3), Font.PLAIN, 13, 18));
            row.add(rec(r, 11).isBlank() ? UiKit.label("—", Font.PLAIN, 12, UiKit.TEXT) : twoLineCell(rec(r, 11), "-"));
            row.add(wrapLeft(UiKit.statusPill(rec(r, 5))));
            String[] cert = activeCertificateFor(rec(r, 0));
            if (cert == null) {
                row.add(UiKit.label("Not issued", Font.PLAIN, 13, UiKit.MUTED));
            } else {
                int reprints = parseIntOr(cert[CERT_REPRINTS], 0);
                row.add(new JLabel("<html><b>" + UiKit.esc(cert[CERT_NO]) + "</b>"
                    + (reprints > 0 ? "<br>" + reprints + " reprint(s)" : "") + "</html>") {{
                        setFont(UiKit.font(Font.PLAIN, 12));
                        setForeground(UiKit.TEXT);
                    }});
            }
            JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 3, 0));
            actions.setOpaque(false);
            JButton preview = UiKit.linkButton("Preview");
            preview.addActionListener(e -> showCertificatePreview(r));
            actions.add(preview);
            if ("Marriage".equals(type)) {
                actions.add(UiKit.label("·", Font.BOLD, 12, UiKit.MUTED));
                JButton form97 = UiKit.linkButton("Form 97");
                form97.addActionListener(e -> {
                    switchModule("APPOINTMENTS");
                    requestsCards.show(requestsCardPanel, "MARRIAGE");
                });
                actions.add(form97);
            }
            row.add(actions);
            row.addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseEntered(java.awt.event.MouseEvent ev) {
                    row.setOpaque(true);
                    row.repaint();
                }

                @Override
                public void mouseExited(java.awt.event.MouseEvent ev) {
                    if (!row.contains(ev.getPoint())) {
                        row.setOpaque(false);
                        row.repaint();
                    }
                }
            });
            return row;
        }

        private static int parseIntOr(String value, int fallback) {
            try {
                return Integer.parseInt(value.trim());
            } catch (RuntimeException e) {
                return fallback;
            }
        }

        // ---- Certificate Issuance: permanent record of every certificate (never deleted) ----

        private static final double[] ISSUANCE_COLUMN_WEIGHTS = {1.15, 1.0, 1.05, 1.3, 0.95, 1.15, 1.0, 0.75, 0.7};
        private JPanel issuanceRowsPanel;
        private UiKit.HintTextField issuanceSearchField;
        private JComboBox<String> issuanceStatusFilter;

        private JPanel buildCertIssuanceModule() {
            JPanel root = new JPanel(new BorderLayout(0, 18));
            root.setOpaque(false);

            JPanel header = new JPanel(new BorderLayout(16, 0));
            header.setOpaque(false);
            JPanel titles = new JPanel();
            titles.setOpaque(false);
            titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
            titles.add(UiKit.label("Certificate Issuance", Font.BOLD, 26, UiKit.TEXT));
            titles.add(Box.createVerticalStrut(4));
            titles.add(UiKit.label("Permanent record of every certificate issued. Records are never deleted.", Font.PLAIN, 13, UiKit.MUTED));
            JPanel titlesHolder = new JPanel(new BorderLayout());
            titlesHolder.setOpaque(false);
            titlesHolder.add(titles, BorderLayout.CENTER);
            titlesHolder.setBorder(BorderFactory.createEmptyBorder(60, 0, 0, 0));
            header.add(titlesHolder, BorderLayout.CENTER);

            JPanel tools = new JPanel();
            tools.setOpaque(false);
            tools.setLayout(new BoxLayout(tools, BoxLayout.Y_AXIS));
            issuanceSearchField = new UiKit.HintTextField("Search Cert No., client, request…");
            issuanceSearchField.setFont(UiKit.font(Font.PLAIN, 13));
            issuanceSearchField.setBorder(UiKit.inputBorder());
            issuanceSearchField.setPreferredSize(new Dimension(240, 40));
            issuanceSearchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                public void insertUpdate(javax.swing.event.DocumentEvent e) { renderIssuanceTable(); }
                public void removeUpdate(javax.swing.event.DocumentEvent e) { renderIssuanceTable(); }
                public void changedUpdate(javax.swing.event.DocumentEvent e) { renderIssuanceTable(); }
            });
            issuanceStatusFilter = styledInput(new JComboBox<>(new String[] {"All", "Issued", "Voided"}));
            issuanceStatusFilter.setPreferredSize(new Dimension(460, 40));
            issuanceStatusFilter.addActionListener(e -> renderIssuanceTable());
            UiKit.RoundButton export = UiKit.outlineButton("Export CSV");
            export.setFont(UiKit.font(Font.BOLD, 12));
            export.addActionListener(e -> exportIssuanceCsv());
            for (JComponent part : new JComponent[] {issuanceSearchField, issuanceStatusFilter, export}) {
                JPanel line = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
                line.setOpaque(false);
                line.add(part);
                line.setAlignmentX(Component.LEFT_ALIGNMENT);
                tools.add(line);
                tools.add(Box.createVerticalStrut(10));
            }
            header.add(tools, BorderLayout.EAST);
            root.add(header, BorderLayout.NORTH);

            UiKit.RoundedPanel table = new UiKit.RoundedPanel(new BorderLayout(), Color.WHITE, UiKit.BORDER, 12);
            JPanel headRow = new JPanel(new UiKit.ColumnsLayout(12, ISSUANCE_COLUMN_WEIGHTS)) {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(new Color(253, 247, 228));
                    g2.fillRoundRect(1, 1, getWidth() - 2, getHeight() + 12, 12, 12);
                    g2.setColor(UiKit.BORDER);
                    g2.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
                    g2.dispose();
                }
            };
            headRow.setOpaque(false);
            headRow.setBorder(BorderFactory.createEmptyBorder(13, 16, 13, 16));
            for (String h : new String[] {"Cert No.", "Client", "Request ID", "Type", "Issued By", "Date / Time", "Status", "Reprints", ""}) {
                headRow.add(UiKit.label(h, Font.BOLD, 13, UiKit.TEXT));
            }
            table.add(headRow, BorderLayout.NORTH);
            issuanceRowsPanel = new JPanel();
            issuanceRowsPanel.setLayout(new BoxLayout(issuanceRowsPanel, BoxLayout.Y_AXIS));
            issuanceRowsPanel.setOpaque(false);
            UiKit.ScrollBody rowsBody = new UiKit.ScrollBody(new BorderLayout());
            rowsBody.setOpaque(false);
            rowsBody.add(issuanceRowsPanel, BorderLayout.NORTH);
            JScrollPane rowsScroll = UiKit.plainScroll(rowsBody);
            rowsScroll.setOpaque(false);
            rowsScroll.getViewport().setOpaque(false);
            table.add(rowsScroll, BorderLayout.CENTER);
            root.add(table, BorderLayout.CENTER);

            renderIssuanceTable();
            return root;
        }

        /** Certificates matching the page's search and status filter, oldest first. */
        private java.util.List<String[]> filteredIssuances() {
            java.util.List<String[]> rows = new java.util.ArrayList<>();
            if (issuanceSearchField == null) return rows;
            String keyword = issuanceSearchField.getText().trim().toLowerCase(Locale.ROOT);
            String status = (String) issuanceStatusFilter.getSelectedItem();
            for (String[] c : certificateRecords) {
                if (!"All".equals(status) && !status.equalsIgnoreCase(c[CERT_STATUS])) continue;
                if (!keyword.isEmpty()) {
                    String text = String.join(" ", c[CERT_NO], c[CERT_ISSUANCE_ID], certificateClient(c), c[CERT_SUBJECT],
                        c[CERT_REQUEST], c[CERT_TYPE], c[CERT_BY]).toLowerCase(Locale.ROOT);
                    if (!text.contains(keyword)) continue;
                }
                rows.add(c);
            }
            rows.sort((a, b) -> (a[CERT_AT] + a[CERT_NO]).compareTo(b[CERT_AT] + b[CERT_NO]));
            return rows;
        }

        private void renderIssuanceTable() {
            if (issuanceRowsPanel == null) return;
            java.util.List<String[]> rows = filteredIssuances();
            issuanceRowsPanel.removeAll();
            for (int i = 0; i < rows.size(); i++) {
                issuanceRowsPanel.add(createIssuanceRow(rows.get(i), i == 0));
            }
            if (rows.isEmpty()) {
                JLabel empty = UiKit.label(certificateRecords.isEmpty()
                    ? "No certificates issued yet. Issue one from Certificates (Preview → Print & Issue)."
                    : "No certificates match the search.", Font.PLAIN, 13, UiKit.MUTED);
                empty.setBorder(BorderFactory.createEmptyBorder(24, 18, 24, 18));
                empty.setAlignmentX(Component.LEFT_ALIGNMENT);
                issuanceRowsPanel.add(empty);
            }
            issuanceRowsPanel.revalidate();
            issuanceRowsPanel.repaint();
        }

        /** The request's client (who asked for it), falling back to the certificate's subject. */
        private String certificateClient(String[] c) {
            String[] r = findRequest(c[CERT_REQUEST]);
            return r != null && !rec(r, 1).isBlank() ? rec(r, 1) : c[CERT_SUBJECT];
        }

        /** "2026-10-05 10:12" -> "Oct 5, 2026 · 10:12 AM". */
        private static String issuedAtLabel(String value) {
            try {
                LocalDateTime t = LocalDateTime.parse(value.trim(), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
                return t.format(DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a", Locale.ENGLISH));
            } catch (RuntimeException e) {
                return value == null || value.isBlank() ? "—" : value;
            }
        }

        private JPanel createIssuanceRow(String[] c, boolean first) {
            JPanel row = new JPanel(new UiKit.ColumnsLayout(12, ISSUANCE_COLUMN_WEIGHTS));
            row.setBackground(UiKit.TILE);
            row.setOpaque(false);
            row.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(first ? 0 : 1, 0, 0, 0, new Color(241, 234, 214)),
                BorderFactory.createEmptyBorder(14, 16, 14, 16)));
            row.setAlignmentX(Component.LEFT_ALIGNMENT);
            // "PdSPA-BAP-" / "2026-0139"
            String no = c[CERT_NO];
            int second = no.indexOf('-', no.indexOf('-') + 1);
            JLabel number = new JLabel(second > 0
                ? "<html>" + UiKit.esc(no.substring(0, second + 1)) + "<br>" + UiKit.esc(no.substring(second + 1)) + "</html>" : no);
            number.setForeground(UiKit.TEXT);
            number.setFont(UiKit.font(Font.BOLD, 13));
            row.add(number);
            row.add(wrappingLabel(certificateClient(c), Font.PLAIN, 13, 14));
            JLabel request = twoLineCell(c[CERT_REQUEST], "-");
            request.setFont(UiKit.font(Font.PLAIN, 13));
            row.add(request);
            row.add(wrapLeft(certificateTypePill(c[CERT_TYPE])));
            row.add(wrappingLabel(c[CERT_BY], Font.PLAIN, 13, 14));
            JLabel when = twoLineCell(issuedAtLabel(c[CERT_AT]), " · ");
            when.setText(when.getText().replace("<br>", " ·<br>"));
            when.setFont(UiKit.font(Font.PLAIN, 13));
            row.add(when);
            row.add(wrapLeft(UiKit.statusPill(c[CERT_STATUS])));
            JLabel reprints = UiKit.label(String.valueOf(parseIntOr(c[CERT_REPRINTS], 0)), Font.PLAIN, 14, UiKit.TEXT);
            reprints.setHorizontalAlignment(SwingConstants.CENTER);
            row.add(reprints);
            JButton details = UiKit.linkButton("Details");
            details.addActionListener(e -> showSideDrawer(close -> buildIssuanceDrawer(c, close)));
            row.add(wrapLeft(details));
            row.addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseEntered(java.awt.event.MouseEvent ev) {
                    row.setOpaque(true);
                    row.repaint();
                }

                @Override
                public void mouseExited(java.awt.event.MouseEvent ev) {
                    if (!row.contains(ev.getPoint())) {
                        row.setOpaque(false);
                        row.repaint();
                    }
                }
            });
            return row;
        }

        JPanel buildIssuanceDrawer(String[] c, Runnable close) {
            JPanel drawer = new JPanel(new BorderLayout());
            drawer.setBackground(Color.WHITE);
            drawer.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, UiKit.BORDER));

            JPanel head = new JPanel(new BorderLayout(12, 0));
            head.setOpaque(false);
            head.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiKit.BORDER),
                BorderFactory.createEmptyBorder(18, 22, 16, 18)));
            JPanel titles = new JPanel();
            titles.setOpaque(false);
            titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
            titles.add(UiKit.label(c[CERT_NO], Font.BOLD, 20, UiKit.TEXT));
            titles.add(Box.createVerticalStrut(4));
            titles.add(UiKit.label(c[CERT_TYPE] + " · " + certificateClient(c), Font.PLAIN, 12, UiKit.GOLD_TEXT));
            head.add(titles, BorderLayout.CENTER);
            UiKit.RoundButton closeButton = UiKit.outlineButton("✕  Close");
            closeButton.setForeground(UiKit.TEXT);
            closeButton.setFont(UiKit.font(Font.PLAIN, 12));
            closeButton.addActionListener(ev -> close.run());
            JPanel closeHolder = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
            closeHolder.setOpaque(false);
            closeHolder.add(closeButton);
            head.add(closeHolder, BorderLayout.EAST);
            drawer.add(head, BorderLayout.NORTH);

            String[] book = findBookEntryForRequest(c[CERT_REQUEST]);
            String[] lastReprint = lastCertificateLog(c[CERT_NO], "Reprinted");
            String[] voided = "Voided".equalsIgnoreCase(c[CERT_STATUS]) ? lastCertificateLog(c[CERT_NO], "Voided") : null;
            java.util.List<Object[]> items = new java.util.ArrayList<>(java.util.List.of(
                new Object[] {"Issuance ID", c[CERT_ISSUANCE_ID].isBlank() ? "—" : c[CERT_ISSUANCE_ID]},
                new Object[] {"Certificate No.", c[CERT_NO]},
                new Object[] {"Type", c[CERT_TYPE]},
                new Object[] {"Client", certificateClient(c)},
                new Object[] {"Request ID", c[CERT_REQUEST]},
                new Object[] {"Book Entity", book == null ? "—" : book[BK_ID]},
                new Object[] {"Issued By", c[CERT_BY]},
                new Object[] {"Issued At", issuedAtLabel(c[CERT_AT])},
                new Object[] {"Status", UiKit.statusPill(c[CERT_STATUS])},
                new Object[] {"Reprint Count", String.valueOf(parseIntOr(c[CERT_REPRINTS], 0))}));
            if (lastReprint != null) {
                items.add(new Object[] {"Last Reprint", issuedAtLabel(lastReprint[1])});
                items.add(new Object[] {"Last Reprint By", lastReprint[0]});
                items.add(new Object[] {"Last Reprint Reason", lastReprint[2].isBlank() ? "—" : lastReprint[2]});
            }
            if (voided != null) {
                items.add(new Object[] {"Voided At", issuedAtLabel(voided[1])});
                items.add(new Object[] {"Voided By", voided[0]});
                items.add(new Object[] {"Void Reason", voided[2].isBlank() ? "—" : voided[2]});
            }

            JPanel rows = new JPanel(new GridBagLayout());
            rows.setBackground(Color.WHITE);
            rows.setBorder(BorderFactory.createEmptyBorder(10, 22, 16, 22));
            GridBagConstraints g = new GridBagConstraints();
            g.fill = GridBagConstraints.HORIZONTAL;
            g.weightx = 1;
            g.gridx = 0;
            g.gridy = 0;
            for (Object[] item : items) {
                rows.add(drawerRow((String) item[0], item[1]), g);
                g.gridy++;
            }
            g.weighty = 1;
            JPanel filler = new JPanel();
            filler.setOpaque(false);
            rows.add(filler, g);
            UiKit.ScrollBody body = new UiKit.ScrollBody(new BorderLayout());
            body.setBackground(Color.WHITE);
            body.add(rows, BorderLayout.NORTH);
            JScrollPane scroll = UiKit.plainScroll(body);
            scroll.getViewport().setBackground(Color.WHITE);
            drawer.add(scroll, BorderLayout.CENTER);

            JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            footer.setBackground(new Color(253, 250, 238));
            footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UiKit.BORDER),
                BorderFactory.createEmptyBorder(12, 18, 12, 18)));
            if (findRequest(c[CERT_REQUEST]) != null) {
                UiKit.RoundButton openRequest = UiKit.outlineButton("Open Request");
                openRequest.addActionListener(ev -> {
                    close.run();
                    openRequestDetail(c[CERT_REQUEST]);
                });
                footer.add(openRequest);
            }
            if ("Issued".equalsIgnoreCase(c[CERT_STATUS])) {
                UiKit.RoundButton reprint = UiKit.primaryButton("Reprint");
                reprint.addActionListener(ev -> {
                    if (reprintCertificate(SwingUtilities.getWindowAncestor(this), c, null)) close.run();
                });
                footer.add(reprint);
                if (!"STAFF".equals(currentRole)) {
                    UiKit.RoundButton voidButton = UiKit.dangerButton("Void");
                    voidButton.addActionListener(ev -> {
                        if (voidCertificate(SwingUtilities.getWindowAncestor(this), c)) close.run();
                    });
                    footer.add(voidButton);
                }
            }
            drawer.add(footer, BorderLayout.SOUTH);
            return drawer;
        }

        /**
         * Reprint flow shared by the Preview and the Issuance drawer: reason, print screen, then record it.
         * page may be null, in which case it is rebuilt from the request.
         */
        private boolean reprintCertificate(Window owner, String[] cert, CertificatePage page) {
            if (page == null) {
                String[] r = findRequest(cert[CERT_REQUEST]);
                if (r == null) {
                    Login.showStyledMessageDialog(this, "Request " + cert[CERT_REQUEST] + " no longer exists, so the certificate can't be rebuilt.",
                        "Reprint", JOptionPane.INFORMATION_MESSAGE);
                    return false;
                }
                page = buildCertificatePage(r, cert[CERT_NO]);
            }
            String reason = askReprintReason(owner, cert[CERT_NO]);
            if (reason == null) return false;
            if (!showPrintScreen(owner, page, cert[CERT_NO])) return false;
            String previousCount = cert[CERT_REPRINTS];
            cert[CERT_REPRINTS] = String.valueOf(parseIntOr(previousCount, 0) + 1);
            if (!saveCertificate(cert, "Reprinted", reason)) {
                cert[CERT_REPRINTS] = previousCount;
                return false;
            }
            afterCertificateChange();
            showToast(cert[CERT_NO] + " reprinted.");
            return true;
        }

        /** Voids a certificate (Admin / Super Admin). The record stays; the request can then be issued a new number. */
        private boolean voidCertificate(Window owner, String[] cert) {
            String reason = askReason(owner, "Void Certificate",
                "Void <b>" + UiKit.esc(cert[CERT_NO]) + "</b>? The record is kept and marked Voided; the request can then be issued a new certificate.",
                "Reason for voiding", "Void", true);
            if (reason == null) return false;
            String previous = cert[CERT_STATUS];
            cert[CERT_STATUS] = "Voided";
            if (!saveCertificate(cert, "Voided", reason)) {
                cert[CERT_STATUS] = previous;
                return false;
            }
            afterCertificateChange();
            showToast(cert[CERT_NO] + " voided.");
            return true;
        }

        /** Most recent certificate_log line for an action: {done_by, done_at, reason}, or null. */
        private String[] lastCertificateLog(String certNo, String action) {
            String sql = "SELECT done_by, done_at, reason FROM certificate_log WHERE cert_no = ? AND action = ? ORDER BY id DESC LIMIT 1";
            try (Connection conn = DatabaseManager.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, certNo);
                ps.setString(2, action);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return new String[] {
                            rs.getString(1) == null ? "" : rs.getString(1),
                            rs.getString(2) == null ? "" : rs.getString(2),
                            rs.getString(3) == null ? "" : rs.getString(3)};
                    }
                }
            } catch (SQLException e) {
                // shown as "—" when the log can't be read
            }
            return null;
        }

        /** CI-0001, CI-0002, ... one per certificate issued. */
        private String generateIssuanceId() {
            int highest = 0;
            for (String[] c : certificateRecords) {
                if (c[CERT_ISSUANCE_ID].startsWith("CI-")) highest = Math.max(highest, parseIntOr(c[CERT_ISSUANCE_ID].substring(3), 0));
            }
            return String.format("CI-%04d", highest + 1);
        }

        private static String csv(String value) {
            String v = value == null ? "" : value;
            return v.contains(",") || v.contains("\"") || v.contains("\n") ? "\"" + v.replace("\"", "\"\"") + "\"" : v;
        }

        /** Saves the rows currently shown (search and status filter applied) as a CSV file. */
        private void exportIssuanceCsv() {
            java.util.List<String[]> rows = filteredIssuances();
            if (rows.isEmpty()) {
                Login.showStyledMessageDialog(this, "There are no certificates to export.", "Export CSV", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            Window owner = SwingUtilities.getWindowAncestor(this);
            FileDialog chooser = owner instanceof Frame ? new FileDialog((Frame) owner, "Export Certificate Issuance", FileDialog.SAVE)
                : new FileDialog((Frame) null, "Export Certificate Issuance", FileDialog.SAVE);
            java.io.File downloads = new java.io.File(System.getProperty("user.home"), "Downloads");
            if (downloads.isDirectory()) chooser.setDirectory(downloads.getAbsolutePath());
            chooser.setFile("certificate-issuance-" + LocalDate.now() + ".csv");
            chooser.setVisible(true);
            if (chooser.getFile() == null) return;
            String name = chooser.getFile().toLowerCase(Locale.ROOT).endsWith(".csv") ? chooser.getFile() : chooser.getFile() + ".csv";
            java.io.File file = new java.io.File(chooser.getDirectory(), name);
            StringBuilder out = new StringBuilder("Issuance ID,Cert No.,Client,Subject,Request ID,Type,Issued By,Issued At,Status,Reprints\n");
            for (String[] c : rows) {
                out.append(String.join(",", csv(c[CERT_ISSUANCE_ID]), csv(c[CERT_NO]), csv(certificateClient(c)), csv(c[CERT_SUBJECT]),
                    csv(c[CERT_REQUEST]), csv(c[CERT_TYPE]), csv(c[CERT_BY]), csv(c[CERT_AT]), csv(c[CERT_STATUS]),
                    csv(String.valueOf(parseIntOr(c[CERT_REPRINTS], 0))))).append('\n');
            }
            try {
                // BOM so Excel opens the file as UTF-8 (names with ñ etc.)
                java.nio.file.Files.writeString(file.toPath(), "﻿" + out, java.nio.charset.StandardCharsets.UTF_8);
                showToast("Exported " + rows.size() + " record(s) to " + file.getName() + ".");
            } catch (java.io.IOException ex) {
                Login.showStyledMessageDialog(this, "Could not save the file: " + ex.getMessage(), "Export CSV", JOptionPane.ERROR_MESSAGE);
            }
        }

        // ---- The certificate page itself ----

        /**
         * Letter-size certificate drawn in points (612 x 792), used for both the preview and printing.
         * Each layout is traced from a photo of the parish's printed form (Baptism.jpg, Confirmation.jpg,
         * Death.jpg, Marriage.jpg): positions are written in that photo's pixels and scaled onto the page.
         * Lines SARMS has no data for print blank, to be filled in by hand.
         */
        private static class CertificatePage extends JComponent {
            static final int W = 612;
            static final int H = 792;
            private static java.awt.image.BufferedImage logoCache;
            private static java.awt.image.BufferedImage sealCache;
            private static boolean imagesLoaded;

            final String type;
            final String name;
            final java.util.Map<String, String> v;
            final String number;

            // Photo-pixel -> page-point mapping for the form being drawn.
            private double s;
            private double ox;
            private double oy;
            private double fx0;
            private double fy0;
            private Graphics2D g2;
            private double clampRight = Double.MAX_VALUE;   // keeps fill-in lines inside the frame

            CertificatePage(String type, String name, java.util.Map<String, String> values, String number) {
                this.type = type;
                this.name = name;
                this.v = values;
                this.number = number;
                setPreferredSize(new Dimension(W, H));
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                paintPage(g2);
                g2.dispose();
            }

            private static synchronized void loadImages() {
                if (imagesLoaded) return;
                imagesLoaded = true;
                java.awt.image.BufferedImage logo = UiKit.logo();
                if (logo != null) logoCache = UiKit.scaleToFit(logo, 480, 480);
                // Optional: the Diocese of Daet coat of arms shown top-right on the Baptism form.
                java.awt.image.BufferedImage seal = UiKit.loadImage("diocese_seal.png", "diocese_seal.jpg", "diocese.png");
                if (seal != null) sealCache = UiKit.scaleToFit(seal, 480, 480);
            }

            private static synchronized void invalidateImages() {
                imagesLoaded = false; logoCache = null; sealCache = null;
            }

            void paintPage(Graphics2D g) {
                loadImages();
                g2 = g;
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g2.setColor(Color.WHITE);
                g2.fillRect(0, 0, W, H);
                switch (type) {
                    case "Confirmation": paintConfirmation(); break;
                    case "Marriage": paintMarriage(); break;
                    case "Death Certificate": paintDeath(); break;
                    default: paintBaptism();
                }
            }

            // ---- mapping and drawing helpers (all coordinates in photo pixels) ----

            private void frame(double x0, double y0, double x1, double y1) {
                fx0 = x0;
                fy0 = y0;
                s = Math.min(540 / (x1 - x0), 720 / (y1 - y0));
                ox = (W - (x1 - x0) * s) / 2;
                oy = (H - (y1 - y0) * s) / 2;
            }

            private double X(double px) { return ox + (px - fx0) * s; }
            private double Y(double py) { return oy + (py - fy0) * s; }

            private static Font serif(int style, float size) { return new Font("Serif", style, 1).deriveFont(size); }
            private static Font sans(int style, float size) { return new Font("SansSerif", style, 1).deriveFont(size); }

            /** Text whose left edge is at px and whose visual middle is at py. */
            private double text(String t, double px, double py, Font f) {
                g2.setFont(f);
                g2.setColor(new Color(25, 25, 25));
                g2.drawString(t, (float) X(px), (float) (Y(py) + f.getSize2D() * 0.35));
                return X(px) + g2.getFontMetrics().getStringBounds(t, g2).getWidth();
            }

            /** Text centred on cx and scaled so it spans widthPx photo pixels, like the printed heading. */
            private void fitted(String t, double cx, double py, Font base, double widthPx) {
                Font probe = base.deriveFont(100f);
                g2.setFont(probe);
                double w100 = g2.getFontMetrics().getStringBounds(t, g2).getWidth();
                Font f = base.deriveFont((float) (100 * widthPx * s / w100));
                g2.setFont(f);
                g2.setColor(new Color(20, 20, 20));
                double w = g2.getFontMetrics().getStringBounds(t, g2).getWidth();
                g2.drawString(t, (float) (X(cx) - w / 2), (float) (Y(py) + f.getSize2D() * 0.35));
            }

            private void centered(String t, double cx, double py, Font f) {
                g2.setFont(f);
                g2.setColor(new Color(25, 25, 25));
                double w = g2.getFontMetrics().getStringBounds(t, g2).getWidth();
                g2.drawString(t, (float) (X(cx) - w / 2), (float) (Y(py) + f.getSize2D() * 0.35));
            }

            /** A fill-in line from x1 to x2 at photo height py, with the value typed on it (if any). */
            private void blank(double x1, double x2, double py, String value) {
                blankPt(X(x1), X(Math.min(x2, clampRight)), Y(py), value);
            }

            private void blankPt(double a, double b, double y, String value) {
                g2.setColor(new Color(50, 50, 50));
                g2.setStroke(new BasicStroke(0.6f));
                g2.draw(new java.awt.geom.Line2D.Double(a, y, b, y));
                if (value == null || value.isBlank()) return;
                float size = 10f;
                Font f = sans(Font.BOLD, size);
                g2.setFont(f);
                double room = b - a - 4;
                while (g2.getFontMetrics().getStringBounds(value, g2).getWidth() > room && size > 6.5f) {
                    size -= 0.5f;
                    f = sans(Font.BOLD, size);
                    g2.setFont(f);
                }
                String shown = value;
                while (g2.getFontMetrics().getStringBounds(shown, g2).getWidth() > room && shown.length() > 2) {
                    shown = shown.substring(0, shown.length() - 1);
                }
                double w = g2.getFontMetrics().getStringBounds(shown, g2).getWidth();
                g2.setColor(Color.BLACK);
                g2.drawString(shown, (float) (a + (b - a - w) / 2), (float) (y - 2.2));
            }

            private void rule(double x1, double x2, double py, float width) {
                g2.setColor(new Color(40, 40, 40));
                g2.setStroke(new BasicStroke(width));
                g2.draw(new java.awt.geom.Line2D.Double(X(x1), Y(py), X(x2), Y(py)));
            }

            private void image(java.awt.image.BufferedImage img, double x1, double y1, double x2, double y2) {
                if (img == null) return;
                double bw = (x2 - x1) * s;
                double bh = (y2 - y1) * s;
                double r = Math.min(bw / img.getWidth(), bh / img.getHeight());
                double w = img.getWidth() * r;
                double h = img.getHeight() * r;
                g2.drawImage(img, (int) Math.round(X(x1) + (bw - w) / 2), (int) Math.round(Y(y1) + (bh - h) / 2),
                    (int) Math.round(w), (int) Math.round(h), null);
            }

            private void border(Color color, double x0, double y0, double x1, double y1, float outer, float inner, double gapPx) {
                g2.setColor(color);
                g2.setStroke(new BasicStroke(outer));
                g2.draw(new java.awt.geom.Rectangle2D.Double(X(x0), Y(y0), (x1 - x0) * s, (y1 - y0) * s));
                if (inner > 0) {
                    double g = gapPx * s;
                    g2.setStroke(new BasicStroke(inner));
                    g2.draw(new java.awt.geom.Rectangle2D.Double(X(x0) + g, Y(y0) + g, (x1 - x0) * s - 2 * g, (y1 - y0) * s - 2 * g));
                }
            }

            /** The issuer and certificate number, kept small at the foot so they don't disturb the form. */
            private void footer(double byX, double byLineX2, double byY, double nbY, Font labelFont, Font nbFont, double numberRightPx, double numberPy) {
                text("by:", byX, byY, labelFont);
                g2.setFont(labelFont);
                double start = X(byX) + g2.getFontMetrics().stringWidth("by:") + 3;
                blankPt(start, X(byLineX2), Y(byY) + 3, v.get("by"));
                text(AdminSettingsView.setting("certificate_footer_note", "N.B. Any mark or alteration of any kind invalidates this certificate."), byX, nbY, nbFont);
                Font nf = sans(Font.PLAIN, 6.5f);
                g2.setFont(nf);
                g2.setColor(new Color(110, 110, 110));
                String n = number == null ? "Certificate No. (assigned when issued)" : "Certificate No. " + number;
                double w = g2.getFontMetrics().getStringBounds(n, g2).getWidth();
                g2.drawString(n, (float) (X(numberRightPx) - w), (float) Y(numberPy));
            }

            private String signatoryLabel() {
                return AdminSettingsView.setting("certificate_signatory", "Rev. Fr. Rene B. Tabios")
                    + " · " + AdminSettingsView.setting("certificate_signatory_title", "Parish Priest");
            }

            /**
             * One line of running text from px to rightPx. Runs: plain text, "**bold text", "{w:value}" fill-in
             * line w photo pixels wide, or "{*:value}" a fill-in that takes the remaining width.
             * With justify, leftover space is spread between the runs like the printed paragraph.
             */
            private void runs(double px, double rightPx, double py, Font plain, Font bold, boolean justify, String... items) {
                double[] widths = new double[items.length];
                double[] gaps = new double[items.length];
                double total = 0;
                int star = -1;
                double space = g2.getFontMetrics(plain).stringWidth(" ");
                for (int i = 0; i < items.length; i++) {
                    String it = items[i];
                    if (it.startsWith("{")) {
                        String w = it.substring(1, it.indexOf(':'));
                        if (w.equals("*")) star = i; else widths[i] = Double.parseDouble(w) * s;
                    } else if (it.startsWith("**")) {
                        widths[i] = g2.getFontMetrics(bold).getStringBounds(it.substring(2), g2).getWidth();
                    } else {
                        widths[i] = g2.getFontMetrics(plain).getStringBounds(it, g2).getWidth();
                    }
                    boolean punct = !it.startsWith("{") && (it.startsWith(",") || it.startsWith("."));
                    gaps[i] = i == 0 ? 0 : (punct ? 0 : space);
                    total += widths[i] + gaps[i];
                }
                double avail = X(rightPx) - X(px);
                double extra = 0;
                if (star >= 0) {
                    widths[star] = Math.max(20, avail - total);
                } else if (justify) {
                    int stretchable = 0;
                    for (int i = 1; i < items.length; i++) if (gaps[i] > 0) stretchable++;
                    if (stretchable > 0) extra = Math.max(0, (avail - total) / stretchable);
                }
                double x = X(px);
                double base = Y(py) + plain.getSize2D() * 0.35;
                for (int i = 0; i < items.length; i++) {
                    x += gaps[i] + (gaps[i] > 0 ? extra : 0);
                    String it = items[i];
                    if (it.startsWith("{")) {
                        blankPt(x, x + widths[i], base + 1.5, it.substring(it.indexOf(':') + 1, it.length() - 1));
                    } else {
                        boolean b = it.startsWith("**");
                        g2.setFont(b ? bold : plain);
                        g2.setColor(new Color(25, 25, 25));
                        g2.drawString(b ? it.substring(2) : it, (float) x, (float) base);
                    }
                    x += widths[i];
                }
            }

            private String val(String key) {
                String x = v.get(key);
                return x == null ? "" : x;
            }

            // ---- Certificate of Baptism (Baptism.jpg) ----

            private void paintBaptism() {
                frame(70, 122, 1056, 1424);
                clampRight = 1030;
                Color navy = new Color(28, 42, 120);
                border(navy, 78, 130, 1048, 1416, 2.4f, 0.8f, 9);
                // Greek-key style corner blocks
                g2.setColor(navy);
                g2.setStroke(new BasicStroke(0.8f));
                double[][] corners = {{78, 130}, {1048, 130}, {78, 1416}, {1048, 1416}};
                for (double[] c : corners) {
                    double cx = X(c[0]);
                    double cy = Y(c[1]);
                    g2.setColor(Color.WHITE);
                    g2.fill(new java.awt.geom.Rectangle2D.Double(cx - 6, cy - 6, 12, 12));
                    g2.setColor(navy);
                    g2.draw(new java.awt.geom.Rectangle2D.Double(cx - 6, cy - 6, 12, 12));
                    g2.draw(new java.awt.geom.Rectangle2D.Double(cx - 3, cy - 3, 6, 6));
                    g2.draw(new java.awt.geom.Line2D.Double(cx - 6, cy, cx - 3, cy));
                    g2.draw(new java.awt.geom.Line2D.Double(cx, cy - 6, cx, cy - 3));
                }

                image(logoCache, 138, 158, 322, 328);
                image(sealCache, 868, 175, 1002, 308);
                fitted(AdminSettingsView.setting("parish_diocese", "Diocese of Daet"), 580, 216, serif(Font.PLAIN, 10), 127);
                fitted(AdminSettingsView.setting("parish_name", "Parroquia de San Pedro Apostol").toUpperCase(Locale.ROOT), 591, 242, serif(Font.BOLD, 10), 540);
                fitted(AdminSettingsView.setting("parish_address", "Anacleto Guinto Street, Brgy. 3, Vinzons, Camarines Norte").toUpperCase(Locale.ROOT), 595, 268, sans(Font.PLAIN, 10), 446);
                fitted("CERTIFICATE OF BAPTISM", 579, 378, sans(Font.PLAIN, 10), 448);

                Font label = sans(Font.ITALIC, 8.6f);
                Font caption = sans(Font.PLAIN, 8.2f);
                blank(318, 842, 488, val("name"));
                centered("(Name  of Child)", 580, 508, caption);

                text("Child of", 132, 572, label);
                blank(232, 560, 584, val("father"));
                text("Of", 573, 570, label);
                blank(603, 1015, 582, val("fatherBirthplace"));
                centered("(Father's Name)", 396, 599, caption);
                centered("(Place of Birth)", 809, 596, caption);

                text("And", 130, 650, label);
                blank(232, 562, 664, val("mother"));
                text("Of", 573, 648, label);
                blank(603, 1018, 661, val("motherBirthplace"));
                centered("(Mother's name)", 396, 677, caption);
                centered("(Place of Birth)", 810, 675, caption);

                text("Was Born in", 130, 731, label);
                blank(230, 760, 745, val("birthplace"));
                text("Legitimacy", 770, 727, label);
                blank(870, 1043, 742, val("legitimacy"));

                text("On the", 128, 791, label);
                blank(228, 355, 806, val("birthDay"));
                text("day of", 392, 789, label);
                blank(470, 720, 804, val("birthMonth"));
                text("In the year", 742, 787, label);
                blank(836, 1046, 802, val("birthYear"));

                fitted("Was Solemnly Baptized", 584, 860, serif(Font.BOLD | Font.ITALIC, 10), 248);

                text("On the", 188, 916, label);
                blank(243, 362, 932, val("day"));
                text("day of", 378, 914, label);
                blank(437, 765, 930, val("month"));
                text("in the year", 782, 912, label);
                blank(873, 1050, 929, val("year"));

                text("By the Rev.", 125, 969, label);
                blank(233, 1052, 982, val("rev"));
                text("The sponsors being", 125, 1021, label);
                blank(268, 623, 1036, val("sponsor1"));
                text("and", 633, 1018, label);
                blank(673, 1053, 1033, val("sponsor2"));

                text("As appear on Baptismal register no.", 131, 1074, label);
                blank(393, 556, 1089, val("book"));
                text("Page no.", 577, 1071, label);
                blank(656, 811, 1088, val("page"));
                text("Entry no.", 825, 1071, label);
                blank(900, 1055, 1087, val("entry"));
                text("This Certificate was given for the purpose of", 122, 1127, label);
                blank(445, 1057, 1140, val("purpose"));
                text("Date Issued :", 122, 1180, label);
                blank(240, 446, 1195, val("issued"));

                text("Parish Seal", 188, 1252, label);
                rule(668, 1023, 1308, 0.8f);
                centered(signatoryLabel(), 853, 1325, serif(Font.ITALIC, 9f));
                footer(118, 507, 1353, 1375, label, sans(Font.BOLD | Font.ITALIC, 7f), 1030, 1404);
            }

            // ---- Certificate of Confirmation (Confirmation.jpg) ----

            private void paintConfirmation() {
                frame(120, 70, 1140, 1460);
                border(new Color(64, 150, 214), 125, 76, 1135, 1452, 3.6f, 0f, 0);

                image(logoCache, 528, 108, 702, 258);
                fitted(AdminSettingsView.setting("parish_name", "Parroquia de San Pedro Apostol").toUpperCase(Locale.ROOT), 639, 272, serif(Font.BOLD, 10), 462);
                fitted(AdminSettingsView.setting("parish_address", "Brgy 3, Anacleto Guinto Street, Vinzons, Camarines Norte").toUpperCase(Locale.ROOT), 663, 297, sans(Font.BOLD, 10), 462);
                fitted("CERTIFICATE OF CONFIRMATION", 640, 412, serif(Font.BOLD, 10), 616);

                Font label = serif(Font.PLAIN, 11f);
                Object[][] rows = {
                    {"Name:", 232, 508, 307, 990, 516, "name"},
                    {"Age:", 232, 561, 307, 990, 569, "age"},
                    {"Father:", 230, 613, 307, 992, 622, "father"},
                    {"Mother:", 230, 666, 332, 993, 679, "mother"},
                    {"Place of Baptism:", 228, 722, 417, 1042, 733, "placeOfBaptism"},
                    {"Date of Confirmation:", 228, 775, 478, 995, 788, "date"},
                    {"Minister:", 228, 829, 330, 995, 842, "rev"},
                    {"Sponsor:", 228, 883, 328, 996, 897, "sponsor1"},
                };
                for (Object[] r : rows) {
                    text((String) r[0], (int) r[1], (int) r[2], label);
                    blank((int) r[3], (int) r[4], (int) r[5], val((String) r[6]));
                }
                text("Book no.", 223, 964, label);
                blank(333, 457, 975, val("book"));
                text("Page no.", 223, 992, label);
                blank(333, 457, 1004, val("page"));
                text("Entry no.", 222, 1020, label);
                blank(333, 457, 1032, val("entry"));
                text("Remarks:", 536, 992, label);
                blank(704, 1070, 1008, val("remarks"));
                text("Date issued:", 220, 1102, label);
                blank(350, 613, 1115, val("issued"));

                text("Parish Seal:", 218, 1185, serif(Font.ITALIC, 11f));
                rule(541, 1030, 1228, 1f);
                centered(signatoryLabel(), 803, 1245, serif(Font.ITALIC, 10.5f));
                footer(215, 670, 1323, 1348, serif(Font.ITALIC, 10f), serif(Font.ITALIC, 7f), 1120, 1438);
            }

            // ---- Certificate of Death (Death.jpg) ----

            private void paintDeath() {
                frame(88, 62, 1112, 1510);
                border(new Color(70, 140, 205), 90, 64, 1110, 1508, 2.2f, 0.8f, 9);

                image(logoCache, 172, 102, 382, 272);
                fitted(AdminSettingsView.setting("parish_diocese", "Diocese of Daet"), 631, 169, serif(Font.PLAIN, 10), 138);
                fitted(AdminSettingsView.setting("parish_name", "Parroquia de San Pedro Apostol").toUpperCase(Locale.ROOT), 628, 196, serif(Font.BOLD, 10), 470);
                fitted(AdminSettingsView.setting("parish_address", "Brgy 3, Anacleto Guinto Street, Vinzons, Camarines Norte").toUpperCase(Locale.ROOT), 635, 221, sans(Font.BOLD, 10), 472);
                fitted("CERTIFICATE  OF  DEATH", 618, 405, serif(Font.BOLD, 10), 606);

                Font p = serif(Font.PLAIN, 10.6f);
                Font b = serif(Font.BOLD, 10.6f);
                double L = 143;
                double R = 1088;
                runs(218, R, 536, p, b, false, "This is to certify that", "{*:" + val("name") + "}", "a resident of");
                runs(L, R, 567, p, b, true, "{580:" + val("residence") + "}", ",", "**husband/wife/son/daughter", "of");
                runs(L, R, 598, p, b, true, "{372:" + val("relative") + "}", ", died on the", "{117:" + val("deathDay") + "}",
                    "day of", "{190:" + val("deathMonth") + "}", "at the");
                runs(L, R, 628, p, b, true, "age of", "{215:" + val("age") + "}", ", and was buried in the", "**Roman Catholic  Cemetery", "of this Parish on");
                runs(L, R, 659, p, b, true, "the", "{150:" + val("day") + "}", "day", "of", "{150:" + val("month") + "}", ".",
                    "The", "cause", "of", "death", "was");
                runs(L, R, 690, p, b, true, "{610:" + val("cause") + "}", ".", "**He/She", "received", "the", "last");
                runs(L, R, 720, p, b, true, "**Sacrament of confession, Extreme Unction", "and", "**Holy Viaticum",
                    "before", "death", "or", "he/she", "was", "not");
                runs(L, R, 748, p, b, false, "able to receive any Sacrament before death.");

                runs(210, R, 832, p, b, true, "This", "is", "a", "true", "copy", "of", "the", "original", "record", "as", "it",
                    "appears", "in", "the", "Register", "of", "Dead", "of", "this", "Parish,");
                runs(137, R, 860, p, b, false, "**Book No.", "{97:" + val("book") + "}", ",", "**Year", "{190:" + val("year") + "}", ",",
                    "**Page", "{110:" + val("page") + "}", ",", "**Line no.", "{95:" + val("entry") + "}", ".");
                runs(207, R, 943, p, b, true, "In", "witness", "whereof", "I", "affix", "my", "signature", "and", "put", "the",
                    "seal", "of", "this", "**Parroquia", "**de", "**San", "**Pedro");
                runs(134, R, 973, p, b, false, "**Apostol, Vinzons, Camarines Norte", ", on the", "{122:" + val("issuedDay") + "}",
                    "day of", "{277:" + val("issuedMonth") + "}", ".");

                Font label = sans(Font.ITALIC, 9.2f);
                text("Parish Seal", 130, 1075, serif(Font.ITALIC, 10.5f));
                rule(470, 1005, 1163, 1f);
                centered(signatoryLabel(), 727, 1183, label);
                footer(123, 535, 1300, 1325, label, sans(Font.BOLD | Font.ITALIC, 7.2f), 1095, 1494);
            }

            // ---- Certificate of Marriage (Marriage.jpg) ----

            private void paintMarriage() {
                frame(125, 112, 1090, 1405);
                border(new Color(70, 130, 200), 127, 115, 1088, 1402, 2.2f, 0.6f, 6);

                image(logoCache, 203, 132, 387, 302);
                fitted(AdminSettingsView.setting("parish_diocese", "Diocese of Daet"), 645, 182, serif(Font.PLAIN, 10), 115);
                fitted(AdminSettingsView.setting("parish_name", "Parroquia de San Pedro Apostol").toUpperCase(Locale.ROOT), 650, 205, serif(Font.BOLD, 10), 418);
                fitted(AdminSettingsView.setting("parish_address", "Brgy 3, Anacleto Guinto Street, Vinzons, Camarines Norte").toUpperCase(Locale.ROOT), 652, 224, sans(Font.BOLD, 10), 452);
                fitted("CERTIFICATE OF MARRIAGE", 620, 377, serif(Font.BOLD, 10), 540);
                fitted("This Certifies that", 622, 458, serif(Font.BOLD, 10), 160);

                Font bold = serif(Font.BOLD, 10.8f);
                Font p = serif(Font.PLAIN, 10.8f);
                String[][] rows = {
                    {"Name:", "groom", "bride"},
                    {"Age /Status:", "groomAge", "brideAge"},
                    {"Native of:", "groomNative", "brideNative"},
                    {"Residence:", "groomResidence", "brideResidence"},
                    {"Father:", "groomFather", "brideFather"},
                    {"Mother:", "groomMother", "brideMother"},
                };
                double[] ys = {528, 552, 579, 606, 633, 661};
                for (int i = 0; i < rows.length; i++) {
                    text(rows[i][0], 178, ys[i], bold);
                    blank(317, 657, ys[i] + 9, val(rows[i][1]));
                    blank(723, 1060, ys[i] + 7, val(rows[i][2]));
                }
                text("and", 677, 526, p);

                runs(178, 1003, 741, p, bold, false, "Were united in", "**HOLY MATRIMONY", "according to the rites of the",
                    "**Holy Roman Catholic", "on the");
                runs(178, 1003, 770, p, bold, false, "{107:" + val("day") + "}", "day of", "{260:" + val("month") + "}", ".");
                runs(176, 1068, 826, p, bold, false, "The Marriage was solemnized by", "{*:" + val("rev") + "}");
                runs(176, 1068, 853, p, bold, false, "In the presence of", "{312:" + val("witness1") + "}", "and", "{*:" + val("witness2") + "}");
                runs(176, 1068, 881, p, bold, false, "Residence of", "{*:" + val("residence") + "}");
                runs(176, 1068, 906, p, bold, false, "Witness as appears from the Marriage Records of this Church.");

                text("Book no.", 174, 993, p);
                blank(252, 360, 1002, val("book"));
                text("Page no. .", 453, 990, p);
                blank(540, 642, 999, val("page"));
                text("Entry no. .", 798, 988, p);
                blank(888, 992, 998, val("entry"));
                text("Date issued:", 172, 1050, p);
                blank(285, 593, 1058, val("issued"));

                text("Parish Seal", 172, 1136, serif(Font.ITALIC, 10.5f));
                rule(620, 1075, 1222, 1f);
                centered(signatoryLabel(), 830, 1243, serif(Font.ITALIC, 10.5f));
                footer(170, 567, 1306, 1327, serif(Font.ITALIC, 9.5f), sans(Font.BOLD | Font.ITALIC, 7f), 1075, 1392);
            }
        }

        private static String dayOf(LocalDate d) {
            if (d == null) return "";
            int n = d.getDayOfMonth();
            String suffix = (n % 100 >= 11 && n % 100 <= 13) ? "th" : n % 10 == 1 ? "st" : n % 10 == 2 ? "nd" : n % 10 == 3 ? "rd" : "th";
            return n + suffix;
        }

        private static String monthOf(LocalDate d) {
            return d == null ? "" : d.format(DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH));
        }

        private static String yearOf(LocalDate d) {
            return d == null ? "" : String.valueOf(d.getYear());
        }

        /** Builds the certificate from the request plus its linked Book Entity entry (when one exists). */
        private CertificatePage buildCertificatePage(String[] r, String number) {
            String type = certificateTypeFor(rec(r, 2));
            String[] book = findBookEntryForRequest(rec(r, 0));
            String subject = book != null ? book[BK_RECIPIENT] : (rec(r, 3).isBlank() ? rec(r, 1) : rec(r, 3));
            LocalDate when = book != null ? parseFlexibleDate(book[BK_DATE]) : null;
            LocalDate today = LocalDate.now();
            java.util.Map<String, String> v = new java.util.HashMap<>();
            v.put("name", subject);
            v.put("day", dayOf(when));
            v.put("month", monthOf(when));
            v.put("year", yearOf(when));
            v.put("date", when == null ? "" : when.format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)));
            v.put("rev", book == null ? "" : book[BK_OFFICIANT]);
            v.put("book", book == null ? "" : book[BK_BOOK]);
            v.put("page", book == null ? "" : book[BK_PAGE]);
            v.put("entry", book == null ? "" : book[BK_ENTRY]);
            v.put("purpose", rec(r, 6));
            v.put("issued", today.format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)));
            v.put("issuedDay", dayOf(today));
            v.put("issuedMonth", monthOf(today) + ", " + today.getYear());
            v.put("by", currentUsername == null ? "" : currentUsername);
            if ("Marriage".equals(type)) {
                // "Groom & Bride" (or "Groom and Bride") from the register entry / request subject.
                String[] couple = subject.split("\\s+(?:&|and)\\s+", 2);
                v.put("groom", couple[0].trim());
                v.put("bride", couple.length > 1 ? couple[1].trim() : "");
                // "on the ___ day of ________." takes the month and year together.
                v.put("month", when == null ? "" : monthOf(when) + ", " + when.getYear());
            }
            if ("Death Certificate".equals(type)) {
                // The register date is the burial; "buried ... on the ___ day of ___".
                v.put("month", when == null ? "" : monthOf(when) + ", " + when.getYear());
            }
            return new CertificatePage(type, subject, v, number);
        }

        // ---- Preview dialog ----

        private void showCertificatePreview(String[] r) {
            String type = certificateTypeFor(rec(r, 2));
            if (type == null) {
                Login.showStyledMessageDialog(this, displayService(rec(r, 2)) + " has no printable template yet.", "Certificates", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            if (!isCertificateEligible(r)) {
                Login.showStyledMessageDialog(this, "Record the OR first (Verify the request) before issuing a certificate.", "Certificates", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            String[] existing = activeCertificateFor(rec(r, 0));
            String subject = rec(r, 3).isBlank() ? rec(r, 1) : rec(r, 3);
            String[] book = findBookEntryForRequest(rec(r, 0));
            if (book != null) subject = book[BK_RECIPIENT];
            JDialog dialog = overlayDialog(SwingUtilities.getWindowAncestor(this), "Preview · " + type + " — " + subject, Color.WHITE);

            JPanel content = new JPanel(new BorderLayout(0, 12));
            content.setOpaque(false);
            content.setBorder(BorderFactory.createEmptyBorder(18, 22, 16, 22));
            JPanel banners = new JPanel();
            banners.setOpaque(false);
            banners.setLayout(new BoxLayout(banners, BoxLayout.Y_AXIS));
            if (existing != null) {
                banners.add(previewBanner("⚠  Already issued as " + existing[CERT_NO] + ". Reprinting requires a reason and is logged.",
                    new Color(255, 251, 235), new Color(146, 64, 14)));
            }
            if (book == null) {
                if (banners.getComponentCount() > 0) banners.add(Box.createVerticalStrut(8));
                banners.add(previewBanner("ⓘ  No Book Entity entry is linked to " + rec(r, 0)
                    + ", so the register details are blank. Encode the entry first to fill them in.",
                    new Color(239, 246, 255), new Color(30, 64, 175)));
            }
            content.add(banners, BorderLayout.NORTH);

            CertificatePage page = buildCertificatePage(r, existing == null ? null : existing[CERT_NO]);
            JPanel backdrop = new JPanel(new GridBagLayout());
            backdrop.setBackground(new Color(243, 241, 235));
            backdrop.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
            backdrop.add(page);
            JScrollPane scroll = new JScrollPane(backdrop);
            scroll.setBorder(BorderFactory.createLineBorder(UiKit.BORDER));
            scroll.getVerticalScrollBar().setUnitIncrement(24);
            scroll.setPreferredSize(new Dimension(840, 520));
            content.add(scroll, BorderLayout.CENTER);

            UiKit.RoundButton cancel = UiKit.outlineButton("Cancel");
            cancel.setForeground(UiKit.TEXT);
            cancel.addActionListener(e -> dialog.dispose());
            UiKit.RoundButton openRequest = UiKit.outlineButton("Open Request");
            openRequest.addActionListener(e -> {
                dialog.dispose();
                openRequestDetail(rec(r, 0));
            });
            UiKit.RoundButton issue = UiKit.primaryButton(existing == null ? "Print & Issue" : "Reprint " + existing[CERT_NO]);
            issue.addActionListener(e -> {
                if (existing == null) {
                    String number = generateCertificateNumber(type);
                    CertificatePage numbered = buildCertificatePage(r, number);
                    if (!showPrintScreen(dialog, numbered, number)) return;
                    String[] cert = new String[CERT_LEN];
                    cert[CERT_NO] = number;
                    cert[CERT_REQUEST] = rec(r, 0);
                    cert[CERT_TYPE] = type;
                    cert[CERT_SUBJECT] = numbered.name;
                    cert[CERT_BY] = currentUsername;
                    cert[CERT_AT] = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
                    cert[CERT_STATUS] = "Issued";
                    cert[CERT_REPRINTS] = "0";
                    cert[CERT_ISSUANCE_ID] = generateIssuanceId();
                    if (!saveCertificate(cert, "Issued", "")) return;
                    certificateRecords.add(cert);
                    dialog.dispose();
                    afterCertificateChange();
                    showToast(number + " issued to " + numbered.name + ".");
                } else if (reprintCertificate(dialog, existing, page)) {
                    dialog.dispose();
                }
            });

            dialog.add(content, BorderLayout.CENTER);
            dialog.add(overlayFooter(cancel, openRequest, issue), BorderLayout.SOUTH);
            dialog.pack();
            dialog.setLocationRelativeTo(SwingUtilities.getWindowAncestor(this));
            dialog.setVisible(true);
        }

        private static JComponent previewBanner(String text, Color fill, Color fg) {
            return previewBanner(text, fill, fg, 0);
        }

        /** width > 0 wraps the text at that many pixels. */
        private static JComponent previewBanner(String text, Color fill, Color fg, int width) {
            UiKit.RoundedPanel banner = new UiKit.RoundedPanel(new BorderLayout(), fill, new Color(fg.getRed(), fg.getGreen(), fg.getBlue(), 70), 8) {
                @Override
                protected void paintComponent(Graphics g) {
                    super.paintComponent(g);
                    g.setColor(fg);
                    g.fillRect(0, 0, 3, getHeight());
                }
            };
            banner.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 14));
            JLabel label = new JLabel(width > 0
                ? "<html><div style='width:" + width + "px'>" + UiKit.esc(text) + "</div></html>"
                : "<html>" + UiKit.esc(text) + "</html>");
            label.setFont(UiKit.font(Font.PLAIN, 13));
            label.setForeground(fg);
            banner.add(label, BorderLayout.CENTER);
            banner.setAlignmentX(Component.LEFT_ALIGNMENT);
            banner.setMaximumSize(new Dimension(Integer.MAX_VALUE, 200));
            return banner;
        }

        // ---- In-app modal windows (header with Close, dimmed background) ----

        /**
         * Borderless modal with rounded corners that dims the window behind it, like the prototype's modals.
         * With a title it gets the header row ("Title" ... "× Close"); add the body at CENTER and a footer at SOUTH.
         */
        private JDialog overlayDialog(Window owner, String title, Color fill) {
            JDialog d = new JDialog(owner, title == null ? "" : title, Dialog.ModalityType.APPLICATION_MODAL);
            d.setUndecorated(true);
            d.setBackground(new Color(0, 0, 0, 0));
            JPanel shell = new JPanel(new BorderLayout()) {
                private java.awt.geom.RoundRectangle2D shape() {
                    return new java.awt.geom.RoundRectangle2D.Double(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                }

                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(fill);
                    g2.fill(shape());
                    g2.dispose();
                }

                @Override
                protected void paintChildren(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.clip(shape());
                    super.paintChildren(g2);
                    g2.dispose();
                    Graphics2D o = (Graphics2D) g.create();
                    o.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    o.setColor(fill.equals(Color.WHITE) ? UiKit.BORDER : new Color(70, 72, 76));
                    o.draw(shape());
                    o.dispose();
                }
            };
            shell.setOpaque(false);
            d.setContentPane(shell);
            if (title != null) {
                JPanel header = new JPanel(new BorderLayout(16, 0));
                header.setOpaque(false);
                header.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, UiKit.BORDER),
                    BorderFactory.createEmptyBorder(14, 22, 14, 16)));
                header.add(UiKit.label(title, Font.BOLD, 18, UiKit.TEXT), BorderLayout.CENTER);
                UiKit.RoundButton close = UiKit.outlineButton("✕  Close");
                close.setForeground(UiKit.TEXT);
                close.addActionListener(e -> d.dispose());
                header.add(close, BorderLayout.EAST);
                shell.add(header, BorderLayout.NORTH);
            }
            d.getRootPane().registerKeyboardAction(e -> d.dispose(),
                KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
            if (owner instanceof RootPaneContainer container) {
                JRootPane rootPane = container.getRootPane();
                Component previous = rootPane.getGlassPane();
                boolean previousVisible = previous.isVisible();
                JComponent dim = new JComponent() {
                    @Override
                    protected void paintComponent(Graphics g) {
                        g.setColor(new Color(20, 18, 12, 110));
                        g.fillRect(0, 0, getWidth(), getHeight());
                    }
                };
                dim.addMouseListener(new java.awt.event.MouseAdapter() { });
                d.addWindowListener(new java.awt.event.WindowAdapter() {
                    @Override
                    public void windowOpened(java.awt.event.WindowEvent e) {
                        rootPane.setGlassPane(dim);
                        dim.setVisible(true);
                    }

                    @Override
                    public void windowClosed(java.awt.event.WindowEvent e) {
                        dim.setVisible(false);
                        rootPane.setGlassPane(previous);
                        previous.setVisible(previousVisible);
                    }
                });
            }
            return d;
        }

        /** Cream footer strip with right-aligned buttons, used by the overlay modals. */
        private static JPanel overlayFooter(JComponent... buttons) {
            JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            footer.setBackground(new Color(253, 250, 238));
            footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UiKit.BORDER),
                BorderFactory.createEmptyBorder(14, 20, 14, 20)));
            for (JComponent b : buttons) footer.add(b);
            return footer;
        }

        /** "Reprint Certificate" modal; returns the reason, or null when cancelled. */
        private String askReprintReason(Window owner, String number) {
            return askReason(owner, "Reprint Certificate", "Reprint <b>" + UiKit.esc(number)
                + "</b>? This uses the same certificate number and increases its reprint count.", "Reason for reprint", "Reprint", false);
        }

        /** Modal asking for a required reason (logged); returns it, or null when cancelled. */
        private String askReason(Window owner, String title, String messageHtml, String fieldName, String confirmText, boolean danger) {
            JDialog d = overlayDialog(owner, title, Color.WHITE);
            JPanel body = new JPanel(new BorderLayout(0, 12));
            body.setOpaque(false);
            body.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));
            JLabel message = new JLabel("<html><div style='width:400px'>" + messageHtml + "</div></html>");
            message.setFont(UiKit.font(Font.PLAIN, 14));
            message.setForeground(UiKit.TEXT);
            body.add(message, BorderLayout.NORTH);

            JTextArea reason = new JTextArea(4, 30) {
                @Override
                protected void paintComponent(Graphics g) {
                    super.paintComponent(g);
                    if (getText().isEmpty()) {
                        Graphics2D g2 = (Graphics2D) g.create();
                        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                        g2.setColor(new Color(140, 125, 95));
                        g2.setFont(getFont());
                        Insets in = getInsets();
                        g2.drawString("Recorded in the Activity Log", in.left, in.top + g2.getFontMetrics().getAscent());
                        g2.dispose();
                    }
                }
            };
            styledInput(reason);
            reason.setLineWrap(true);
            reason.setWrapStyleWord(true);
            reason.setBorder(BorderFactory.createCompoundBorder(UiKit.inputBorder(), BorderFactory.createEmptyBorder(4, 2, 4, 2)));
            JPanel field = labeled(fieldName, true, reason);
            JLabel error = UiKit.label(" ", Font.PLAIN, 12, UiKit.RED);
            JPanel middle = new JPanel(new BorderLayout(0, 6));
            middle.setOpaque(false);
            middle.add(field, BorderLayout.CENTER);
            middle.add(error, BorderLayout.SOUTH);
            body.add(middle, BorderLayout.CENTER);

            final String[] result = {null};
            UiKit.RoundButton cancel = UiKit.outlineButton("Cancel");
            cancel.setForeground(UiKit.TEXT);
            cancel.addActionListener(e -> d.dispose());
            UiKit.RoundButton ok = danger ? UiKit.dangerButton(confirmText) : UiKit.primaryButton(confirmText);
            ok.addActionListener(e -> {
                String text = reason.getText().trim();
                if (text.isEmpty()) {
                    error.setText(fieldName + " is required.");
                    reason.requestFocusInWindow();
                    return;
                }
                result[0] = text;
                d.dispose();
            });
            d.add(body, BorderLayout.CENTER);
            d.add(overlayFooter(cancel, ok), BorderLayout.SOUTH);
            d.pack();
            d.setLocationRelativeTo(owner);
            SwingUtilities.invokeLater(reason::requestFocusInWindow);
            d.setVisible(true);
            return result[0];
        }

        /** Small confirmation at the top-right of the window that fades out by itself. */
        private void showToast(String text) {
            JRootPane root = SwingUtilities.getRootPane(this);
            if (root == null) return;
            JLayeredPane layers = root.getLayeredPane();
            UiKit.RoundedPanel toast = new UiKit.RoundedPanel(new BorderLayout(10, 0), Color.WHITE, UiKit.BORDER, 10);
            toast.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 12));
            JLabel check = new JLabel("✓");
            check.setFont(UiKit.font(Font.BOLD, 14));
            check.setForeground(new Color(21, 128, 61));
            toast.add(check, BorderLayout.WEST);
            toast.add(UiKit.label(text, Font.PLAIN, 14, UiKit.TEXT), BorderLayout.CENTER);
            JButton close = new JButton("✕");
            close.setBorderPainted(false);
            close.setContentAreaFilled(false);
            close.setFocusPainted(false);
            close.setForeground(UiKit.MUTED);
            close.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            toast.add(close, BorderLayout.EAST);
            Dimension size = toast.getPreferredSize();
            toast.setBounds(layers.getWidth() - size.width - 28, 64, size.width, size.height);
            layers.add(toast, JLayeredPane.POPUP_LAYER);
            layers.repaint();
            Runnable remove = () -> {
                layers.remove(toast);
                layers.repaint();
            };
            close.addActionListener(e -> remove.run());
            javax.swing.Timer timer = new javax.swing.Timer(4500, e -> remove.run());
            timer.setRepeats(false);
            timer.start();
        }

        // ---- Print screen (prototype's print preview: page on the left, settings on the right) ----

        private static final Color PRINT_PANEL = new Color(32, 33, 36);
        private static final Color PRINT_TEXT = new Color(232, 234, 237);
        private static final Color PRINT_ACCENT = new Color(138, 180, 248);

        /** Dark drop-down used on the print screen. */
        private static class DarkSelect extends JComponent {
            final String[] items;
            int index;
            Runnable onChange = () -> { };

            DarkSelect(String... items) {
                this.items = items;
                setPreferredSize(new Dimension(200, 36));
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                setFocusable(true);
                addMouseListener(new java.awt.event.MouseAdapter() {
                    @Override
                    public void mousePressed(java.awt.event.MouseEvent e) {
                        if (!isEnabled() || DarkSelect.this.items.length < 2) return;
                        JPopupMenu menu = new JPopupMenu();
                        for (int i = 0; i < DarkSelect.this.items.length; i++) {
                            int pick = i;
                            JMenuItem item = new JMenuItem(DarkSelect.this.items[i]);
                            item.setFont(UiKit.font(Font.PLAIN, 13));
                            item.addActionListener(a -> {
                                index = pick;
                                repaint();
                                onChange.run();
                            });
                            menu.add(item);
                        }
                        menu.setPreferredSize(new Dimension(Math.max(getWidth(), menu.getPreferredSize().width), menu.getPreferredSize().height));
                        menu.show(DarkSelect.this, 0, getHeight());
                    }
                });
            }

            String value() {
                return items[index];
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setColor(PRINT_PANEL);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
                g2.setColor(new Color(95, 99, 104));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
                g2.setFont(UiKit.font(Font.PLAIN, 13));
                g2.setColor(isEnabled() ? PRINT_TEXT : new Color(154, 160, 166));
                FontMetrics fm = g2.getFontMetrics();
                String text = value();
                int textX = 12;
                if (text.equals("Save as PDF")) {
                    // small document icon like the prototype
                    g2.setColor(PRINT_TEXT);
                    int iy = (getHeight() - 14) / 2;
                    g2.fillRect(12, iy, 10, 14);
                    g2.setColor(PRINT_PANEL);
                    g2.fillPolygon(new int[] {18, 22, 22}, new int[] {iy, iy, iy + 4}, 3);
                    g2.setColor(PRINT_TEXT);
                    textX = 32;
                }
                while (fm.stringWidth(text) > getWidth() - textX - 28 && text.length() > 3) text = text.substring(0, text.length() - 2) + "…";
                g2.drawString(text, textX, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
                if (items.length > 1) {
                    int ax = getWidth() - 18;
                    int ay = getHeight() / 2 - 2;
                    g2.fillPolygon(new int[] {ax - 4, ax + 4, ax}, new int[] {ay, ay, ay + 5}, 3);
                }
                g2.dispose();
            }
        }

        /** Rounded pill button in the print screen's colours. */
        private static JButton printPill(String text, boolean filled) {
            JButton b = new JButton(text) {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                    int h = getHeight() - 1;
                    if (filled) {
                        g2.setColor(getModel().isRollover() ? new Color(160, 196, 250) : PRINT_ACCENT);
                        g2.fillRoundRect(0, 0, getWidth() - 1, h, h, h);
                    } else {
                        if (getModel().isRollover()) {
                            g2.setColor(new Color(138, 180, 248, 30));
                            g2.fillRoundRect(0, 0, getWidth() - 1, h, h, h);
                        }
                        g2.setColor(new Color(95, 99, 104));
                        g2.drawRoundRect(0, 0, getWidth() - 1, h, h, h);
                    }
                    g2.setFont(getFont());
                    FontMetrics fm = g2.getFontMetrics();
                    g2.setColor(filled ? PRINT_PANEL : PRINT_ACCENT);
                    g2.drawString(getText(), (getWidth() - fm.stringWidth(getText())) / 2, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
                    g2.dispose();
                }
            };
            b.setFont(UiKit.font(Font.BOLD, 14));
            b.setContentAreaFilled(false);
            b.setBorderPainted(false);
            b.setFocusPainted(false);
            b.setRolloverEnabled(true);
            b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            b.setPreferredSize(new Dimension(Math.max(78, b.getFontMetrics(b.getFont()).stringWidth(text) + 40), 38));
            return b;
        }

        /** "Print using system dialog… ↗" style link row. */
        private static JComponent printLink(String text, Runnable action) {
            JPanel row = new JPanel(new BorderLayout());
            row.setOpaque(false);
            row.setBorder(BorderFactory.createEmptyBorder(12, 0, 12, 0));
            JLabel label = new JLabel(text);
            label.setFont(UiKit.font(Font.PLAIN, 14));
            label.setForeground(PRINT_TEXT);
            JLabel icon = new JLabel("↗");
            icon.setFont(UiKit.font(Font.PLAIN, 14));
            icon.setForeground(new Color(154, 160, 166));
            row.add(label, BorderLayout.CENTER);
            row.add(icon, BorderLayout.EAST);
            row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            row.addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseClicked(java.awt.event.MouseEvent e) {
                    action.run();
                }

                @Override
                public void mouseEntered(java.awt.event.MouseEvent e) {
                    label.setForeground(PRINT_ACCENT);
                }

                @Override
                public void mouseExited(java.awt.event.MouseEvent e) {
                    label.setForeground(PRINT_TEXT);
                }
            });
            return row;
        }

        /**
         * The print screen. Save as PDF writes a PDF file; choosing a printer prints directly.
         * Returns true only when the certificate was actually saved, opened or sent to a printer.
         */
        private boolean showPrintScreen(Window owner, CertificatePage page, String number) {
            JDialog d = overlayDialog(owner, null, PRINT_PANEL);
            final boolean[] done = {false};

            // Left: the page as it will come out
            JComponent sheet = new JComponent() {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setColor(getBackground());
                    g2.fillRect(0, 0, getWidth(), getHeight());
                    double scale = Math.min((getWidth() - 48) / (double) CertificatePage.W, (getHeight() - 32) / (double) CertificatePage.H);
                    int w = (int) (CertificatePage.W * scale);
                    int h = (int) (CertificatePage.H * scale);
                    int x = (getWidth() - w) / 2;
                    int y = (getHeight() - h) / 2;
                    g2.setColor(new Color(0, 0, 0, 60));
                    g2.fillRect(x + 2, y + 3, w, h);
                    g2.translate(x, y);
                    g2.scale(scale, scale);
                    g2.clipRect(0, 0, CertificatePage.W, CertificatePage.H);
                    page.paintPage(g2);
                    g2.dispose();
                }
            };
            sheet.setOpaque(true);
            sheet.setBackground(new Color(82, 86, 89));
            JPanel left = new JPanel(new BorderLayout());
            left.setBackground(new Color(82, 86, 89));
            left.add(sheet, BorderLayout.CENTER);
            left.setPreferredSize(new Dimension(500, 640));

            // Right: settings
            javax.print.PrintService[] services = javax.print.PrintServiceLookup.lookupPrintServices(null, null);
            String[] destinations = new String[services.length + 1];
            destinations[0] = "Save as PDF";
            for (int i = 0; i < services.length; i++) destinations[i + 1] = services[i].getName();
            DarkSelect destination = new DarkSelect(destinations);
            DarkSelect pages = new DarkSelect("All");
            DarkSelect copies = new DarkSelect("1", "2", "3", "4", "5");
            DarkSelect paper = new DarkSelect("Letter");

            JPanel right = new JPanel(new BorderLayout());
            right.setOpaque(false);
            right.setBorder(BorderFactory.createEmptyBorder(26, 24, 22, 24));
            right.setPreferredSize(new Dimension(390, 640));
            JPanel top = new JPanel(new BorderLayout());
            top.setOpaque(false);
            JLabel heading = UiKit.label("Print", Font.PLAIN, 20, PRINT_TEXT);
            top.add(heading, BorderLayout.WEST);
            top.add(UiKit.label("1 page", Font.PLAIN, 14, PRINT_TEXT), BorderLayout.EAST);
            top.setBorder(BorderFactory.createEmptyBorder(0, 0, 22, 0));
            right.add(top, BorderLayout.NORTH);

            JPanel form = new JPanel(new GridBagLayout());
            form.setOpaque(false);
            GridBagConstraints c = new GridBagConstraints();
            c.anchor = GridBagConstraints.WEST;
            c.insets = new Insets(9, 0, 9, 0);
            Object[][] rows = {{"Destination", destination}, {"Pages", pages}, {"Copies", copies}, {"Paper size", paper}};
            JComponent[][] rowParts = new JComponent[rows.length][];
            for (int i = 0; i < rows.length; i++) {
                c.gridy = i;
                c.gridx = 0;
                c.weightx = 0;
                c.fill = GridBagConstraints.NONE;
                JLabel l = UiKit.label((String) rows[i][0], Font.PLAIN, 14, PRINT_TEXT);
                l.setPreferredSize(new Dimension(120, 20));
                form.add(l, c);
                c.gridx = 1;
                c.weightx = 1;
                c.fill = GridBagConstraints.HORIZONTAL;
                form.add((JComponent) rows[i][1], c);
                rowParts[i] = new JComponent[] {l, (JComponent) rows[i][1]};
            }
            c.gridy = rows.length;
            c.gridx = 0;
            c.gridwidth = 2;
            c.insets = new Insets(14, 0, 0, 0);
            JPanel separator = new JPanel();
            separator.setBackground(new Color(60, 64, 67));
            separator.setPreferredSize(new Dimension(10, 1));
            form.add(separator, c);
            c.insets = new Insets(4, 0, 0, 0);
            c.gridy++;
            form.add(printLink("Print using system dialog… (⌥⌘P)", () -> {
                if (printCertificate(page, number)) {
                    done[0] = true;
                    d.dispose();
                }
            }), c);
            c.gridy++;
            c.insets = new Insets(0, 0, 0, 0);
            form.add(printLink("Open PDF in Preview", () -> {
                try {
                    java.io.File dir = new java.io.File(System.getProperty("java.io.tmpdir"), "SARMS");
                    dir.mkdirs();
                    java.io.File file = new java.io.File(dir, number + ".pdf");
                    writeCertificatePdf(page, number, file);
                    Desktop.getDesktop().open(file);
                    done[0] = true;
                    d.dispose();
                } catch (Exception ex) {
                    Login.showStyledMessageDialog(d, "Could not open the PDF: " + ex.getMessage(), "Print", JOptionPane.ERROR_MESSAGE);
                }
            }), c);
            JPanel formWrap = new JPanel(new BorderLayout());
            formWrap.setOpaque(false);
            formWrap.add(form, BorderLayout.NORTH);
            right.add(formWrap, BorderLayout.CENTER);

            JButton cancel = printPill("Cancel", false);
            JButton go = printPill("Save", true);
            cancel.addActionListener(e -> d.dispose());
            Runnable sync = () -> {
                boolean pdf = destination.index == 0;
                go.setText(pdf ? "Save" : "Print");
                for (JComponent part : rowParts[2]) part.setVisible(!pdf);
                form.revalidate();
                form.repaint();
            };
            destination.onChange = sync;
            sync.run();
            go.addActionListener(e -> {
                if (destination.index == 0) {
                    FileDialog chooser = new FileDialog(d, "Save certificate as PDF", FileDialog.SAVE);
                    java.io.File downloads = new java.io.File(System.getProperty("user.home"), "Downloads");
                    if (downloads.isDirectory()) chooser.setDirectory(downloads.getAbsolutePath());
                    chooser.setFile(number + ".pdf");
                    chooser.setVisible(true);
                    if (chooser.getFile() == null) return;
                    String name = chooser.getFile().toLowerCase(Locale.ROOT).endsWith(".pdf") ? chooser.getFile() : chooser.getFile() + ".pdf";
                    java.io.File file = new java.io.File(chooser.getDirectory(), name);
                    try {
                        writeCertificatePdf(page, number, file);
                    } catch (java.io.IOException ex) {
                        Login.showStyledMessageDialog(d, "Could not save the PDF: " + ex.getMessage(), "Print", JOptionPane.ERROR_MESSAGE);
                        return;
                    }
                } else {
                    java.awt.print.PrinterJob job = java.awt.print.PrinterJob.getPrinterJob();
                    try {
                        job.setPrintService(services[destination.index - 1]);
                        job.setJobName(number);
                        job.setPrintable(certificatePrintable(page));
                        javax.print.attribute.PrintRequestAttributeSet attrs = new javax.print.attribute.HashPrintRequestAttributeSet();
                        attrs.add(new javax.print.attribute.standard.Copies(Integer.parseInt(copies.value())));
                        attrs.add(javax.print.attribute.standard.MediaSizeName.NA_LETTER);
                        job.print(attrs);
                    } catch (java.awt.print.PrinterException ex) {
                        Login.showStyledMessageDialog(d, "Printing failed: " + ex.getMessage(), "Print", JOptionPane.ERROR_MESSAGE);
                        return;
                    }
                }
                done[0] = true;
                d.dispose();
            });
            JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
            buttons.setOpaque(false);
            buttons.add(cancel);
            buttons.add(go);
            right.add(buttons, BorderLayout.SOUTH);

            d.getRootPane().registerKeyboardAction(e -> {
                if (printCertificate(page, number)) {
                    done[0] = true;
                    d.dispose();
                }
            }, KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_P,
                Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx() | java.awt.event.InputEvent.ALT_DOWN_MASK),
                JComponent.WHEN_IN_FOCUSED_WINDOW);

            d.add(left, BorderLayout.CENTER);
            d.add(right, BorderLayout.EAST);
            d.getRootPane().setDefaultButton(go);
            d.pack();
            d.setLocationRelativeTo(owner);
            d.setVisible(true);
            return done[0];
        }

        /** Draws the certificate scaled into the printer's printable area. */
        private static java.awt.print.Printable certificatePrintable(CertificatePage page) {
            return (graphics, format, index) -> {
                if (index > 0) return java.awt.print.Printable.NO_SUCH_PAGE;
                Graphics2D g2 = (Graphics2D) graphics;
                g2.translate(format.getImageableX(), format.getImageableY());
                double scale = Math.min(format.getImageableWidth() / CertificatePage.W, format.getImageableHeight() / CertificatePage.H);
                g2.scale(scale, scale);
                page.paintPage(g2);
                return java.awt.print.Printable.PAGE_EXISTS;
            };
        }

        /** Writes the certificate as a one-page Letter PDF (the page rendered at 300 dpi). */
        private static void writeCertificatePdf(CertificatePage page, String number, java.io.File file) throws java.io.IOException {
            double scale = 300 / 72.0;
            int w = (int) Math.round(CertificatePage.W * scale);
            int h = (int) Math.round(CertificatePage.H * scale);
            java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
            Graphics2D g2 = img.createGraphics();
            g2.scale(scale, scale);
            page.paintPage(g2);
            g2.dispose();

            java.io.ByteArrayOutputStream jpeg = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageWriter writer = javax.imageio.ImageIO.getImageWritersByFormatName("jpeg").next();
            javax.imageio.ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.92f);
            try (javax.imageio.stream.ImageOutputStream out = javax.imageio.ImageIO.createImageOutputStream(jpeg)) {
                writer.setOutput(out);
                writer.write(null, new javax.imageio.IIOImage(img, null, null), param);
            } finally {
                writer.dispose();
            }
            byte[] image = jpeg.toByteArray();
            byte[] contents = "q 612 0 0 792 0 0 cm /Im0 Do Q\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            String title = number == null ? "Certificate" : number.replaceAll("[()\\\\]", "");

            java.io.ByteArrayOutputStream pdf = new java.io.ByteArrayOutputStream();
            java.util.List<Integer> offsets = new java.util.ArrayList<>();
            java.util.function.Consumer<String> put = s -> pdf.writeBytes(s.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            put.accept("%PDF-1.4\n");
            offsets.add(pdf.size());
            put.accept("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");
            offsets.add(pdf.size());
            put.accept("2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n");
            offsets.add(pdf.size());
            put.accept("3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /XObject << /Im0 4 0 R >> >> /Contents 5 0 R >>\nendobj\n");
            offsets.add(pdf.size());
            put.accept("4 0 obj\n<< /Type /XObject /Subtype /Image /Width " + w + " /Height " + h
                + " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length " + image.length + " >>\nstream\n");
            pdf.writeBytes(image);
            put.accept("\nendstream\nendobj\n");
            offsets.add(pdf.size());
            put.accept("5 0 obj\n<< /Length " + contents.length + " >>\nstream\n");
            pdf.writeBytes(contents);
            put.accept("endstream\nendobj\n");
            offsets.add(pdf.size());
            put.accept("6 0 obj\n<< /Title (" + title + ") /Producer (SARMS) >>\nendobj\n");
            int xref = pdf.size();
            put.accept("xref\n0 7\n0000000000 65535 f \n");
            for (int off : offsets) put.accept(String.format("%010d 00000 n \n", off));
            put.accept("trailer\n<< /Size 7 /Root 1 0 R /Info 6 0 R >>\nstartxref\n" + xref + "\n%%EOF\n");
            java.nio.file.Files.write(file.toPath(), pdf.toByteArray());
        }

        /** Opens the macOS/system print dialog. Returns true only if printing went ahead. */
        private boolean printCertificate(CertificatePage page, String number) {
            java.awt.print.PrinterJob job = java.awt.print.PrinterJob.getPrinterJob();
            job.setJobName(number);
            job.setPrintable(certificatePrintable(page));
            if (!job.printDialog()) {
                return false;
            }
            try {
                job.print();
                return true;
            } catch (java.awt.print.PrinterException ex) {
                Login.showStyledMessageDialog(this, "Printing failed: " + ex.getMessage(), "Certificates", JOptionPane.ERROR_MESSAGE);
                return false;
            }
        }

        /** PdSPA-BAP-2026-0139: type code, year, then one running number shared by all types for the year. */
        private String generateCertificateNumber(String type) {
            int year = LocalDate.now().getYear();
            int highest = 0;
            for (String[] c : certificateRecords) {
                String[] parts = c[CERT_NO].split("-");
                if (parts.length == 4 && parts[2].equals(String.valueOf(year))) {
                    highest = Math.max(highest, parseIntOr(parts[3], 0));
                }
            }
            return String.format("PdSPA-%s-%d-%04d", certificateCode(type), year, highest + 1);
        }

        private void afterCertificateChange() {
            renderCertificatesTable();
            if (openRequestRef != null) renderRequestDetail();
            refreshDashboardData();
        }

        /** "Certificates Issued" card for the request page, or null when nothing was issued. */
        private JPanel createCertificatesIssuedCard(String[] r) {
            java.util.List<String[]> certs = certificatesFor(rec(r, 0));
            if (certs.isEmpty()) return null;
            JPanel list = new JPanel();
            list.setOpaque(false);
            list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
            for (String[] c : certs) {
                JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
                row.setOpaque(false);
                row.setAlignmentX(Component.LEFT_ALIGNMENT);
                row.add(UiKit.label(c[CERT_NO], Font.BOLD, 13, UiKit.TEXT));
                LocalDateTime at = null;
                try {
                    at = LocalDateTime.parse(c[CERT_AT], DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
                } catch (DateTimeParseException ignored) {
                }
                row.add(UiKit.label(at == null ? c[CERT_AT] : at.format(DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a", Locale.ENGLISH)),
                    Font.PLAIN, 13, UiKit.TEXT));
                JLabel pill = "Issued".equalsIgnoreCase(c[CERT_STATUS])
                    ? UiKit.pill("Issued", new Color(209, 250, 229), new Color(6, 95, 70), true)
                    : UiKit.statusPill(c[CERT_STATUS]);
                row.add(pill);
                int reprints = parseIntOr(c[CERT_REPRINTS], 0);
                if (reprints > 0) row.add(UiKit.label(reprints + " reprint(s)", Font.PLAIN, 12, UiKit.MUTED));
                list.add(row);
                list.add(Box.createVerticalStrut(6));
            }
            return UiKit.titledCard("Certificates Issued", null, null, list);
        }

        // ---- Database ----

        private void ensureCertificateTables() {
            try (Connection conn = DatabaseManager.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.executeUpdate("CREATE TABLE IF NOT EXISTS certificates ("
                    + "cert_no VARCHAR(30) PRIMARY KEY, request_ref VARCHAR(20), cert_type VARCHAR(40), subject VARCHAR(200), "
                    + "issued_by VARCHAR(150), issued_at VARCHAR(20), status VARCHAR(20) DEFAULT 'Issued', reprints INT DEFAULT 0)");
                stmt.executeUpdate("CREATE TABLE IF NOT EXISTS certificate_log ("
                    + "id INT AUTO_INCREMENT PRIMARY KEY, cert_no VARCHAR(30), action VARCHAR(20), reason VARCHAR(255), "
                    + "done_by VARCHAR(150), done_at VARCHAR(20))");
                stmt.executeUpdate("ALTER TABLE certificates ADD COLUMN IF NOT EXISTS issuance_id VARCHAR(20)");
            } catch (SQLException e) {
                Login.showStyledMessageDialog(this, "Unable to create the certificate tables.", "Database Error", JOptionPane.ERROR_MESSAGE);
            }
        }

        private java.util.List<String[]> queryCertificates() throws SQLException {
            java.util.List<String[]> rows = new java.util.ArrayList<>();
            try (Connection conn = DatabaseManager.getConnection();
                 Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery("SELECT " + CERT_COLUMNS + " FROM certificates ORDER BY issued_at, cert_no")) {
                while (rs.next()) {
                    String[] c = new String[CERT_LEN];
                    for (int i = 0; i < CERT_LEN; i++) {
                        String v = rs.getString(i + 1);
                        c[i] = v == null ? "" : v;
                    }
                    rows.add(c);
                }
            }
            return rows;
        }

        private void loadCertificates() {
            certificateRecords.clear();
            try {
                certificateRecords.addAll(queryCertificates());
            } catch (SQLException e) {
                Login.showStyledMessageDialog(this, "Unable to read certificates from the database.", "Database Error", JOptionPane.ERROR_MESSAGE);
            }
        }

        /** Saves the certificate row and adds a line to certificate_log, in one transaction. */
        private boolean saveCertificate(String[] cert, String action, String reason) {
            String upsert = "INSERT INTO certificates (" + CERT_COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE status = VALUES(status), reprints = VALUES(reprints)";
            String log = "INSERT INTO certificate_log (cert_no, action, reason, done_by, done_at) VALUES (?, ?, ?, ?, ?)";
            try (Connection conn = DatabaseManager.getConnection()) {
                conn.setAutoCommit(false);
                try (PreparedStatement ps = conn.prepareStatement(upsert)) {
                    for (int i = 0; i < CERT_LEN; i++) {
                        if (i == CERT_REPRINTS) ps.setInt(i + 1, parseIntOr(cert[i], 0));
                        else ps.setString(i + 1, cert[i] == null ? "" : cert[i]);
                    }
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement(log)) {
                    ps.setString(1, cert[CERT_NO]);
                    ps.setString(2, action);
                    ps.setString(3, reason);
                    ps.setString(4, currentUsername);
                    ps.setString(5, LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
                    ps.executeUpdate();
                }
                conn.commit();
                AuditLogView.record(currentDisplayName, "Certificate " + action, "Certificate Issuance", cert[CERT_SUBJECT], cert[CERT_NO],
                    (reason == null || reason.isBlank() ? "" : "Reason: " + reason));
                return true;
            } catch (SQLException e) {
                Login.showStyledMessageDialog(this, "The certificate printed, but saving the record failed. Note the number "
                    + cert[CERT_NO] + " and try again.", "Database Error", JOptionPane.ERROR_MESSAGE);
                return false;
            }
        }

        // ---- Book Entity: digital index of the parish registers ----
        // Record layout (book_entries table):
        private static final int BK_ID = 0;
        private static final int BK_TYPE = 1;          // Baptismal Register, ...
        private static final int BK_SACRAMENT = 2;     // Baptism, ...
        private static final int BK_BOOK = 3;
        private static final int BK_PAGE = 4;
        private static final int BK_ENTRY = 5;
        private static final int BK_RECIPIENT = 6;
        private static final int BK_OFFICIANT = 7;
        private static final int BK_DATE = 8;          // date of sacrament, YYYY-MM-DD
        private static final int BK_ARRIVAL = 9;       // date of arrival, YYYY-MM-DD
        private static final int BK_LINKED = 10;       // request reference, or ""
        private static final int BK_ENCODED_BY = 11;
        private static final int BK_ENCODED_AT = 12;   // YYYY-MM-DD
        private static final int BK_REMARKS = 13;
        private static final int BK_STATUS = 14;       // Active / Corrected
        private static final int BK_CORRECTIONS = 15;  // one line per correction
        private static final int BK_LEN = 16;
        private static final String BOOK_TABLE = "book_entries";
        private static final String BOOK_COLUMNS = "entry_id, book_type, sacrament_type, book_no, page_no, entry_no, recipient, officiant, "
            + "sacrament_date, arrival_date, linked_request, encoded_by, encoded_at, remarks, status, corrections";
        private static final String[] BOOK_TYPES = {
            "Baptismal Register", "Confirmation Register", "First Communion Register", "Marriage Register", "Register of Dead"
        };
        private static final double[] BOOK_COLUMNS_WEIGHTS = {0.7, 1.2, 1.25, 1.35, 1.15, 1.45, 1.0, 0.85, 1.05};
        private static final String NO_LINKED_REQUEST = "None (pre-existing record)";

        private JPanel bookRowsPanel;
        private UiKit.HintTextField bookSearchField;
        private JComboBox<String> bookRegisterFilter;
        private JComboBox<String> bookStatusFilter;

        private static String sacramentForBook(String bookType) {
            switch (bookType == null ? "" : bookType) {
                case "Baptismal Register": return "Baptism";
                case "Confirmation Register": return "Confirmation";
                case "First Communion Register": return "First Holy Communion";
                case "Marriage Register": return "Marriage";
                case "Register of Dead": return "Death / Burial";
                default: return "";
            }
        }

        private static String bookForService(String service) {
            String s = service == null ? "" : service.toLowerCase(Locale.ROOT);
            if (s.contains("bapt")) return "Baptismal Register";
            if (s.contains("confirm")) return "Confirmation Register";
            if (s.contains("communion")) return "First Communion Register";
            if (s.contains("matri") || s.contains("marri")) return "Marriage Register";
            if (s.contains("burial") || s.contains("death") || s.contains("funeral")) return "Register of Dead";
            return null;
        }

        /** "Rev. Fr. Rene B. Tabios (Parish Priest)" -> "Rev. Fr. Rene B. Tabios" */
        private static String priestName(String withRole) {
            int cut = withRole.indexOf(" (");
            return cut > 0 ? withRole.substring(0, cut) : withRole;
        }

        private static String longDate(String iso) {
            LocalDate d = parseFlexibleDate(iso);
            return d == null ? rec(new String[] {iso}, 0) : d.format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH));
        }

        private static String shortDate(String iso) {
            LocalDate d = parseFlexibleDate(iso);
            return d == null ? (iso == null || iso.isBlank() ? "—" : iso) : d.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH));
        }

        private String[] findBookEntry(String id) {
            for (String[] e : bookEntryRecords) {
                if (e[BK_ID].equals(id)) return e;
            }
            return null;
        }

        private String[] findBookEntryForRequest(String reference) {
            if (reference == null || reference.isBlank()) return null;
            for (String[] e : bookEntryRecords) {
                if (reference.equals(e[BK_LINKED])) return e;
            }
            return null;
        }

        private JPanel buildBookEntriesModule() {
            JPanel root = new JPanel(new BorderLayout(0, 14));
            root.setOpaque(false);

            JPanel header = new JPanel(new BorderLayout(16, 0));
            header.setOpaque(false);
            JPanel titles = new JPanel();
            titles.setOpaque(false);
            titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
            titles.add(UiKit.label("Book Entity", Font.BOLD, 26, UiKit.TEXT));
            titles.add(Box.createVerticalStrut(4));
            titles.add(UiKit.label("Digital index of the parish registers. The physical register remains the official record.",
                Font.PLAIN, 13, UiKit.MUTED));
            header.add(titles, BorderLayout.CENTER);

            JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            tools.setOpaque(false);
            bookSearchField = new UiKit.HintTextField("Search recipient, Book/Entry No.");
            bookSearchField.setFont(UiKit.font(Font.PLAIN, 13));
            bookSearchField.setBorder(UiKit.inputBorder());
            bookSearchField.setPreferredSize(new Dimension(260, 38));
            bookSearchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                public void insertUpdate(javax.swing.event.DocumentEvent e) { renderBookEntriesTable(); }
                public void removeUpdate(javax.swing.event.DocumentEvent e) { renderBookEntriesTable(); }
                public void changedUpdate(javax.swing.event.DocumentEvent e) { renderBookEntriesTable(); }
            });
            UiKit.RoundButton encode = new UiKit.RoundButton("+ Encode Entry", new Color(28, 22, 10), null, Color.WHITE, 10);
            encode.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));
            encode.addActionListener(e -> showBookEntryForm(null, null));
            tools.add(bookSearchField);
            tools.add(encode);
            JPanel toolsHolder = new JPanel(new GridBagLayout());
            toolsHolder.setOpaque(false);
            toolsHolder.add(tools);
            header.add(toolsHolder, BorderLayout.EAST);

            JPanel filters = new JPanel(new GridLayout(1, 2, 10, 0));
            filters.setOpaque(false);
            String[] registers = new String[BOOK_TYPES.length + 1];
            registers[0] = "All registers";
            System.arraycopy(BOOK_TYPES, 0, registers, 1, BOOK_TYPES.length);
            bookRegisterFilter = styledInput(new JComboBox<>(registers));
            bookStatusFilter = styledInput(new JComboBox<>(new String[] {"All statuses", "Active", "Corrected"}));
            bookRegisterFilter.addActionListener(e -> renderBookEntriesTable());
            bookStatusFilter.addActionListener(e -> renderBookEntriesTable());
            filters.add(bookRegisterFilter);
            filters.add(bookStatusFilter);

            JPanel north = new JPanel(new BorderLayout(0, 14));
            north.setOpaque(false);
            north.add(header, BorderLayout.NORTH);
            north.add(filters, BorderLayout.SOUTH);
            root.add(north, BorderLayout.NORTH);

            UiKit.RoundedPanel table = new UiKit.RoundedPanel(new BorderLayout(), Color.WHITE, UiKit.BORDER, 12);
            JPanel headRow = new JPanel(new UiKit.ColumnsLayout(12, BOOK_COLUMNS_WEIGHTS)) {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(new Color(253, 247, 228));
                    g2.fillRoundRect(1, 1, getWidth() - 2, getHeight() + 12, 12, 12);
                    g2.setColor(UiKit.BORDER);
                    g2.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
                    g2.dispose();
                }
            };
            headRow.setOpaque(false);
            headRow.setBorder(BorderFactory.createEmptyBorder(11, 16, 11, 16));
            for (String h : new String[] {"ID", "Register", "Book / Page / Entry", "Recipient", "Date of Sacrament", "Officiant", "Linked Request", "Status", ""}) {
                headRow.add(UiKit.label(h, Font.BOLD, 12, UiKit.TEXT));
            }
            table.add(headRow, BorderLayout.NORTH);

            bookRowsPanel = new JPanel();
            bookRowsPanel.setLayout(new BoxLayout(bookRowsPanel, BoxLayout.Y_AXIS));
            bookRowsPanel.setOpaque(false);
            UiKit.ScrollBody rowsBody = new UiKit.ScrollBody(new BorderLayout());
            rowsBody.setOpaque(false);
            rowsBody.add(bookRowsPanel, BorderLayout.NORTH);
            JScrollPane rowsScroll = UiKit.plainScroll(rowsBody);
            rowsScroll.setOpaque(false);
            rowsScroll.getViewport().setOpaque(false);
            table.add(rowsScroll, BorderLayout.CENTER);
            root.add(table, BorderLayout.CENTER);

            ensureBookEntriesTable();
            loadBookEntries();
            renderBookEntriesTable();
            return root;
        }

        private void renderBookEntriesTable() {
            if (bookRowsPanel == null) return;
            String keyword = bookSearchField.getText().trim().toLowerCase(Locale.ROOT);
            String register = (String) bookRegisterFilter.getSelectedItem();
            String status = (String) bookStatusFilter.getSelectedItem();
            java.util.List<String[]> rows = new java.util.ArrayList<>(bookEntryRecords);
            rows.sort((a, b) -> a[BK_ID].compareTo(b[BK_ID]));
            bookRowsPanel.removeAll();
            int shown = 0;
            for (String[] e : rows) {
                if (!"All registers".equals(register) && !register.equals(e[BK_TYPE])) continue;
                if (!"All statuses".equals(status) && !status.equalsIgnoreCase(e[BK_STATUS])) continue;
                if (!keyword.isEmpty()) {
                    String text = String.join(" ", e[BK_ID], e[BK_RECIPIENT], e[BK_TYPE], e[BK_BOOK] + "/" + e[BK_PAGE] + "/" + e[BK_ENTRY],
                        "book " + e[BK_BOOK], "entry " + e[BK_ENTRY], e[BK_OFFICIANT], e[BK_LINKED]).toLowerCase(Locale.ROOT);
                    if (!text.contains(keyword)) continue;
                }
                bookRowsPanel.add(createBookEntryRow(e, shown == 0));
                shown++;
            }
            if (shown == 0) {
                JLabel empty = UiKit.label(bookEntryRecords.isEmpty() ? "No entries yet. Use “+ Encode Entry” to index a register entry."
                    : "No entries match this filter.", Font.PLAIN, 13, UiKit.MUTED);
                empty.setBorder(BorderFactory.createEmptyBorder(24, 18, 24, 18));
                empty.setAlignmentX(Component.LEFT_ALIGNMENT);
                bookRowsPanel.add(empty);
            }
            bookRowsPanel.revalidate();
            bookRowsPanel.repaint();
        }

        private JPanel createBookEntryRow(String[] e, boolean first) {
            JPanel row = new JPanel(new UiKit.ColumnsLayout(12, BOOK_COLUMNS_WEIGHTS));
            row.setBackground(UiKit.TILE);
            row.setOpaque(false);
            row.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(first ? 0 : 1, 0, 0, 0, new Color(241, 234, 214)),
                BorderFactory.createEmptyBorder(14, 16, 14, 16)
            ));
            row.setAlignmentX(Component.LEFT_ALIGNMENT);
            row.add(UiKit.label(e[BK_ID], Font.PLAIN, 12, UiKit.TEXT));
            row.add(wrappingLabel(e[BK_TYPE], Font.PLAIN, 12, 16));
            row.add(UiKit.label(e[BK_BOOK] + " / " + e[BK_PAGE] + " / " + e[BK_ENTRY], Font.PLAIN, 12, UiKit.TEXT));
            row.add(wrappingLabel(e[BK_RECIPIENT], Font.BOLD, 13, 20));
            row.add(UiKit.label(shortDate(e[BK_DATE]), Font.PLAIN, 12, UiKit.TEXT));
            row.add(wrappingLabel(e[BK_OFFICIANT].isBlank() ? "—" : e[BK_OFFICIANT], Font.PLAIN, 12, 26));
            row.add(e[BK_LINKED].isBlank() ? UiKit.label("—", Font.PLAIN, 12, UiKit.TEXT) : twoLineCell(e[BK_LINKED], "-"));
            row.add(wrapLeft(UiKit.statusPill(e[BK_STATUS])));
            JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 3, 0));
            actions.setOpaque(false);
            JButton view = UiKit.linkButton("View");
            view.addActionListener(ev -> showBookEntryDrawer(e));
            JButton correct = UiKit.linkButton("Correct");
            correct.addActionListener(ev -> showBookEntryForm(e, null));
            actions.add(view);
            actions.add(UiKit.label("·", Font.BOLD, 12, UiKit.MUTED));
            actions.add(correct);
            row.add(actions);
            row.addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseEntered(java.awt.event.MouseEvent ev) {
                    row.setOpaque(true);
                    row.repaint();
                }

                @Override
                public void mouseExited(java.awt.event.MouseEvent ev) {
                    if (!row.contains(ev.getPoint())) {
                        row.setOpaque(false);
                        row.repaint();
                    }
                }
            });
            return row;
        }

        /** Label that breaks onto a second line (at a space) when longer than maxChars, like the design's narrow columns. */
        private static JLabel wrappingLabel(String text, int style, int size, int maxChars) {
            String html = UiKit.esc(text);
            if (text.length() > maxChars) {
                int cut = text.lastIndexOf(' ', maxChars);
                if (cut <= 0) cut = text.indexOf(' ');
                if (cut > 0) {
                    html = UiKit.esc(text.substring(0, cut)) + "<br>" + UiKit.esc(text.substring(cut + 1));
                }
            }
            JLabel label = new JLabel("<html>" + html + "</html>");
            label.setFont(UiKit.font(style, size));
            label.setForeground(UiKit.TEXT);
            return label;
        }

        // ---- Encode / Correct form ----

        private static JTextField readOnlyField(String text) {
            JTextField field = new JTextField(text);
            field.setEditable(false);
            field.setFocusable(false);
            field.setFont(UiKit.font(Font.PLAIN, 13));
            field.setBackground(new Color(253, 248, 230));
            field.setBorder(UiKit.inputBorder());
            return field;
        }

        private static JPanel columns(int count, JComponent... cells) {
            JPanel row = new JPanel(new GridLayout(1, count, 16, 0));
            row.setOpaque(false);
            for (JComponent c : cells) row.add(c);
            return row;
        }

        /**
         * Encode Book Entity (existing == null) or Correct Book Entity.
         * linkedRef pre-selects a request when encoding from a request page.
         */
        private void showBookEntryForm(String[] existing, String linkedRef) {
            boolean correcting = existing != null;
            JDialog dialog = newCalendarDialog(correcting ? "Correct Book Entity · " + existing[BK_ID] : "Encode Book Entity");
            JPanel form = new JPanel(new GridBagLayout());
            form.setBackground(Color.WHITE);
            form.setBorder(BorderFactory.createEmptyBorder(18, 22, 8, 22));
            GridBagConstraints c = new GridBagConstraints();
            c.gridx = 0;
            c.gridy = 0;
            c.weightx = 1;
            c.fill = GridBagConstraints.HORIZONTAL;
            c.insets = new Insets(0, 0, 12, 0);

            JComboBox<String> bookType = styledInput(new JComboBox<>(BOOK_TYPES));
            JTextField sacrament = readOnlyField("");
            bookType.addActionListener(e -> sacrament.setText(sacramentForBook((String) bookType.getSelectedItem())));
            JTextField bookNo = styledInput(new JTextField());
            JTextField pageNo = styledInput(new JTextField());
            JTextField entryNo = styledInput(new JTextField());
            JTextField recipient = styledInput(new JTextField());

            java.util.LinkedHashSet<String> officiants = new java.util.LinkedHashSet<>();
            officiants.add("—");
            for (String p : PARISH_PRIESTS) officiants.add(priestName(p));
            for (String[] e : bookEntryRecords) {
                if (!e[BK_OFFICIANT].isBlank()) officiants.add(e[BK_OFFICIANT]);
            }
            JComboBox<String> officiant = styledInput(new JComboBox<>(officiants.toArray(new String[0])));
            officiant.setEditable(true);
            officiant.setToolTipText("Pick a priest or type another name");

            UiKit.HintTextField sacramentDate = styledInput(new UiKit.HintTextField("mm/dd/yyyy"));
            UiKit.HintTextField arrivalDate = styledInput(new UiKit.HintTextField("mm/dd/yyyy"));

            java.util.List<String> linkOptions = new java.util.ArrayList<>();
            linkOptions.add(NO_LINKED_REQUEST);
            java.util.Map<String, String> optionToRef = new java.util.HashMap<>();
            for (String[] r : appointmentRecords) {
                String status = rec(r, 5);
                if ("Rejected".equalsIgnoreCase(status) || "Cancelled".equalsIgnoreCase(status)) continue;
                String label = rec(r, 0) + " · " + rec(r, 1);
                linkOptions.add(label);
                optionToRef.put(label, rec(r, 0));
            }
            JComboBox<String> linked = styledInput(new JComboBox<>(linkOptions.toArray(new String[0])));

            String encodedLine = correcting
                ? existing[BK_ENCODED_BY] + " · " + longDate(existing[BK_ENCODED_AT])
                : currentUsername + " · " + LocalDate.now().format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH));
            JTextField encodedBy = readOnlyField(encodedLine);
            JTextArea remarks = styledInput(new JTextArea(3, 30));
            remarks.setLineWrap(true);
            remarks.setWrapStyleWord(true);
            JTextArea reason = styledInput(new JTextArea(2, 30));
            reason.setLineWrap(true);
            reason.setWrapStyleWord(true);

            if (correcting) {
                bookType.setSelectedItem(existing[BK_TYPE]);
                bookNo.setText(existing[BK_BOOK]);
                pageNo.setText(existing[BK_PAGE]);
                entryNo.setText(existing[BK_ENTRY]);
                recipient.setText(existing[BK_RECIPIENT]);
                officiant.setSelectedItem(existing[BK_OFFICIANT].isBlank() ? "—" : existing[BK_OFFICIANT]);
                LocalDate sd = parseFlexibleDate(existing[BK_DATE]);
                LocalDate ad = parseFlexibleDate(existing[BK_ARRIVAL]);
                sacramentDate.setText(sd == null ? "" : sd.format(US_DATE));
                arrivalDate.setText(ad == null ? "" : ad.format(US_DATE));
                remarks.setText(existing[BK_REMARKS]);
                String[] r = findRequest(existing[BK_LINKED]);
                if (r != null) {
                    linked.setSelectedItem(rec(r, 0) + " · " + rec(r, 1));
                } else if (!existing[BK_LINKED].isBlank()) {
                    String label = existing[BK_LINKED];
                    linked.addItem(label);
                    optionToRef.put(label, label);
                    linked.setSelectedItem(label);
                }
            } else {
                // Choosing a request fills in what it already knows.
                linked.addActionListener(e -> {
                    String[] r = findRequest(optionToRef.get((String) linked.getSelectedItem()));
                    if (r == null) return;
                    String book = bookForService(rec(r, 2));
                    if (book != null) bookType.setSelectedItem(book);
                    if (recipient.getText().isBlank()) {
                        recipient.setText(rec(r, 3).isBlank() ? rec(r, 1) : rec(r, 3));
                    }
                    LocalDate when = parseAppointmentDate(rec(r, 4));
                    if (when != null && sacramentDate.getText().isBlank()) {
                        sacramentDate.setText(when.format(US_DATE));
                    }
                });
                if (linkedRef != null) {
                    String[] r = findRequest(linkedRef);
                    if (r != null) linked.setSelectedItem(rec(r, 0) + " · " + rec(r, 1));
                }
            }
            sacrament.setText(sacramentForBook((String) bookType.getSelectedItem()));

            form.add(columns(2, labeled("Book Type", true, bookType), labeled("Sacrament Type", false, sacrament)), c);
            c.gridy++;
            form.add(columns(3, labeled("Book No.", true, bookNo), labeled("Page", true, pageNo), labeled("Entry No.", true, entryNo)), c);
            c.gridy++;
            form.add(columns(2, labeled("Recipient", true, recipient), labeled("Officiant", false, officiant)), c);
            JPanel arrivalCell = labeled("Date of Arrival", false, arrivalDate);
            JLabel arrivalHint = new JLabel("<html>As written in the register — not the request submission date.</html>");
            arrivalHint.setFont(UiKit.font(Font.PLAIN, 11));
            arrivalHint.setForeground(new Color(146, 64, 14));
            JPanel arrivalWithHint = new JPanel(new BorderLayout(0, 4));
            arrivalWithHint.setOpaque(false);
            arrivalWithHint.add(arrivalCell, BorderLayout.NORTH);
            arrivalWithHint.add(arrivalHint, BorderLayout.CENTER);
            JPanel sacramentCell = new JPanel(new BorderLayout());
            sacramentCell.setOpaque(false);
            sacramentCell.add(labeled("Date of Sacrament", true, sacramentDate), BorderLayout.NORTH);
            c.gridy++;
            form.add(columns(2, sacramentCell, arrivalWithHint), c);
            c.gridy++;
            form.add(columns(2, labeled("Linked Request ID", false, linked), labeled("Encoded By / Date", false, encodedBy)), c);
            c.gridy++;
            form.add(labeled("Remarks", false, remarks), c);
            if (correcting) {
                c.gridy++;
                form.add(labeled("Reason for correction", true, reason), c);
            }
            JLabel error = UiKit.label(" ", Font.PLAIN, 12, UiKit.RED);
            c.gridy++;
            c.insets = new Insets(0, 0, 0, 0);
            form.add(error, c);

            JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            footer.setBackground(new Color(253, 250, 238));
            footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UiKit.BORDER),
                BorderFactory.createEmptyBorder(12, 22, 12, 22)));
            UiKit.RoundButton cancel = UiKit.outlineButton("Cancel");
            cancel.setForeground(UiKit.TEXT);
            cancel.addActionListener(e -> dialog.dispose());
            UiKit.RoundButton save = UiKit.primaryButton(correcting ? "Save Correction" : "Save Entry");
            save.addActionListener(e -> {
                String type = (String) bookType.getSelectedItem();
                String b = bookNo.getText().trim();
                String p = pageNo.getText().trim();
                String n = entryNo.getText().trim();
                String who = recipient.getText().trim();
                LocalDate sd = parseFlexibleDate(sacramentDate.getText());
                String arrivalText = arrivalDate.getText().trim();
                LocalDate ad = arrivalText.isEmpty() ? null : parseFlexibleDate(arrivalText);
                String priest = String.valueOf(officiant.getEditor().getItem()).trim();
                if ("—".equals(priest)) priest = "";
                if (b.isEmpty() || p.isEmpty() || n.isEmpty()) {
                    error.setText("Book No., Page and Entry No. are required.");
                    return;
                }
                if (who.isEmpty()) {
                    error.setText("Recipient is required.");
                    return;
                }
                if (sd == null) {
                    error.setText("Enter the Date of Sacrament as MM/DD/YYYY.");
                    return;
                }
                if (!arrivalText.isEmpty() && ad == null) {
                    error.setText("Enter the Date of Arrival as MM/DD/YYYY, or leave it blank.");
                    return;
                }
                if (correcting && reason.getText().isBlank()) {
                    error.setText("Give a reason for the correction.");
                    return;
                }
                for (String[] other : bookEntryRecords) {
                    if (other != existing && other[BK_TYPE].equals(type) && other[BK_BOOK].equalsIgnoreCase(b)
                            && other[BK_PAGE].equalsIgnoreCase(p) && other[BK_ENTRY].equalsIgnoreCase(n)) {
                        error.setText(type + " Book " + b + ", Page " + p + ", Entry " + n + " is already indexed as " + other[BK_ID] + ".");
                        return;
                    }
                }
                String ref = optionToRef.getOrDefault((String) linked.getSelectedItem(), "");
                String[] entry = correcting ? existing : new String[BK_LEN];
                String[] before = correcting ? existing.clone() : null;
                entry[BK_TYPE] = type;
                entry[BK_SACRAMENT] = sacramentForBook(type);
                entry[BK_BOOK] = b;
                entry[BK_PAGE] = p;
                entry[BK_ENTRY] = n;
                entry[BK_RECIPIENT] = who;
                entry[BK_OFFICIANT] = priest;
                entry[BK_DATE] = sd.toString();
                entry[BK_ARRIVAL] = ad == null ? "" : ad.toString();
                entry[BK_LINKED] = ref;
                entry[BK_REMARKS] = remarks.getText().trim();
                if (correcting) {
                    String changes = describeBookChanges(before, entry);
                    String line = LocalDate.now() + " · " + currentUsername + " · " + reason.getText().trim().replace('\n', ' ')
                        + (changes.isEmpty() ? "" : " (" + changes + ")");
                    entry[BK_CORRECTIONS] = entry[BK_CORRECTIONS].isBlank() ? line : entry[BK_CORRECTIONS] + "\n" + line;
                    entry[BK_STATUS] = "Corrected";
                } else {
                    entry[BK_ID] = generateNextBookEntryId();
                    entry[BK_ENCODED_BY] = currentUsername;
                    entry[BK_ENCODED_AT] = LocalDate.now().toString();
                    entry[BK_STATUS] = "Active";
                    entry[BK_CORRECTIONS] = "";
                }
                if (!saveBookEntry(entry)) {
                    if (correcting) System.arraycopy(before, 0, existing, 0, BK_LEN);
                    return;
                }
                if (!correcting) bookEntryRecords.add(entry);
                dialog.dispose();
                renderBookEntriesTable();
                if (openRequestRef != null) renderRequestDetail();
                Login.showStyledMessageDialog(this, correcting ? entry[BK_ID] + " corrected." : entry[BK_ID] + " saved to the Book Entity index.",
                    "Book Entity", JOptionPane.INFORMATION_MESSAGE);
            });
            footer.add(cancel);
            footer.add(save);

            dialog.add(form, BorderLayout.CENTER);
            dialog.add(footer, BorderLayout.SOUTH);
            dialog.pack();
            dialog.setSize(Math.max(660, dialog.getWidth()), dialog.getHeight());
            dialog.setResizable(false);
            dialog.setLocationRelativeTo(this);
            dialog.setVisible(true);
        }

        private static String describeBookChanges(String[] before, String[] after) {
            String[][] fields = {
                {"Book Type", String.valueOf(BK_TYPE)}, {"Book No.", String.valueOf(BK_BOOK)}, {"Page", String.valueOf(BK_PAGE)},
                {"Entry No.", String.valueOf(BK_ENTRY)}, {"Recipient", String.valueOf(BK_RECIPIENT)}, {"Officiant", String.valueOf(BK_OFFICIANT)},
                {"Date of Sacrament", String.valueOf(BK_DATE)}, {"Date of Arrival", String.valueOf(BK_ARRIVAL)},
                {"Linked Request", String.valueOf(BK_LINKED)}, {"Remarks", String.valueOf(BK_REMARKS)}
            };
            java.util.List<String> changes = new java.util.ArrayList<>();
            for (String[] f : fields) {
                int i = Integer.parseInt(f[1]);
                String a = rec(before, i);
                String b = rec(after, i);
                if (!a.equals(b)) {
                    changes.add(f[0] + ": " + (a.isBlank() ? "—" : a) + " → " + (b.isBlank() ? "—" : b));
                }
            }
            return String.join("; ", changes);
        }

        private String generateNextBookEntryId() {
            int highest = 0;
            for (String[] record : bookEntryRecords) {
                String id = record[BK_ID];
                if (id != null && id.startsWith("BK-")) {
                    try {
                        highest = Math.max(highest, Integer.parseInt(id.substring(3)));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            return String.format("BK-%04d", highest + 1);
        }

        // ---- View drawer (slides over the right side of the window) ----

        private void showBookEntryDrawer(String[] e) {
            showSideDrawer(close -> buildBookEntryDrawer(e, close));
        }

        /** Side panel over the right of the window (dimmed page behind); the builder gets the close action. */
        private void showSideDrawer(java.util.function.Function<Runnable, JPanel> builder) {
            JRootPane rootPane = SwingUtilities.getRootPane(this);
            if (rootPane == null) return;
            Component previousGlass = rootPane.getGlassPane();
            JPanel glass = new JPanel(null) {
                @Override
                protected void paintComponent(Graphics g) {
                    g.setColor(new Color(20, 16, 8, 90));
                    g.fillRect(0, 0, getWidth(), getHeight());
                }
            };
            glass.setOpaque(false);
            Runnable close = () -> {
                glass.setVisible(false);
                rootPane.setGlassPane(previousGlass);
                previousGlass.setVisible(false);
            };
            JPanel drawer = builder.apply(close);
            glass.add(drawer);
            Runnable place = () -> {
                int w = Math.min(560, glass.getWidth());
                drawer.setBounds(glass.getWidth() - w, 0, w, glass.getHeight());
                drawer.revalidate();
            };
            glass.addComponentListener(new java.awt.event.ComponentAdapter() {
                @Override
                public void componentResized(java.awt.event.ComponentEvent ev) {
                    place.run();
                }
            });
            // Clicking the dimmed area closes the drawer; the listener also stops clicks reaching the page underneath.
            glass.addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseClicked(java.awt.event.MouseEvent ev) {
                    if (!drawer.getBounds().contains(ev.getPoint())) close.run();
                }
            });
            glass.addMouseMotionListener(new java.awt.event.MouseMotionAdapter() { });
            rootPane.setGlassPane(glass);
            glass.setVisible(true);
            place.run();
        }

        JPanel buildBookEntryDrawer(String[] e, Runnable close) {
            JPanel drawer = new JPanel(new BorderLayout());
            drawer.setBackground(Color.WHITE);
            drawer.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, UiKit.BORDER));

            JPanel head = new JPanel(new BorderLayout(12, 0));
            head.setOpaque(false);
            head.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiKit.BORDER),
                BorderFactory.createEmptyBorder(18, 22, 16, 18)));
            JPanel titles = new JPanel();
            titles.setOpaque(false);
            titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
            titles.add(wrappingLabel(e[BK_RECIPIENT], Font.BOLD, 20, 34));
            titles.add(Box.createVerticalStrut(4));
            titles.add(UiKit.label(e[BK_ID] + " · " + e[BK_TYPE], Font.PLAIN, 12, UiKit.GOLD_TEXT));
            head.add(titles, BorderLayout.CENTER);
            UiKit.RoundButton closeButton = UiKit.outlineButton("✕  Close");
            closeButton.setForeground(UiKit.TEXT);
            closeButton.setFont(UiKit.font(Font.PLAIN, 12));
            closeButton.addActionListener(ev -> close.run());
            JPanel closeHolder = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
            closeHolder.setOpaque(false);
            closeHolder.add(closeButton);
            head.add(closeHolder, BorderLayout.EAST);
            drawer.add(head, BorderLayout.NORTH);

            JPanel rows = new JPanel(new GridBagLayout());
            rows.setBackground(Color.WHITE);
            rows.setBorder(BorderFactory.createEmptyBorder(10, 22, 16, 22));
            GridBagConstraints c = new GridBagConstraints();
            c.fill = GridBagConstraints.HORIZONTAL;
            c.weightx = 1;
            c.gridx = 0;
            c.gridy = 0;
            Object[][] items = {
                {"Book Type", e[BK_TYPE]},
                {"Book No.", e[BK_BOOK]},
                {"Page", e[BK_PAGE]},
                {"Entry No.", e[BK_ENTRY]},
                {"Date of Arrival", e[BK_ARRIVAL].isBlank() ? "—" : longDate(e[BK_ARRIVAL])},
                {"Sacrament Type", e[BK_SACRAMENT]},
                {"Recipient", e[BK_RECIPIENT]},
                {"Date of Sacrament", longDate(e[BK_DATE])},
                {"Officiant", e[BK_OFFICIANT].isBlank() ? "—" : e[BK_OFFICIANT]},
                {"Status", UiKit.statusPill(e[BK_STATUS])},
                {"Remarks", e[BK_REMARKS].isBlank() ? "—" : e[BK_REMARKS]},
                {"Linked Request", e[BK_LINKED].isBlank() ? "—" : e[BK_LINKED]},
                {"Encoded By", e[BK_ENCODED_BY]},
                {"Date Encoded", longDate(e[BK_ENCODED_AT])},
            };
            for (Object[] item : items) {
                rows.add(drawerRow((String) item[0], item[1]), c);
                c.gridy++;
            }
            if (!e[BK_CORRECTIONS].isBlank()) {
                StringBuilder html = new StringBuilder();
                for (String line : e[BK_CORRECTIONS].split("\n")) {
                    html.append("• ").append(UiKit.esc(line)).append("<br>");
                }
                rows.add(drawerRow("Correction history", html.toString()), c);
                c.gridy++;
            }
            c.insets = new Insets(14, 0, 0, 0);
            UiKit.RoundedPanel notice = new UiKit.RoundedPanel(new BorderLayout(), new Color(255, 251, 235), new Color(214, 180, 100), 10);
            notice.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
            JLabel noticeText = new JLabel("<html><div style='width:380px'>ⓘ&nbsp; Entries cannot be deleted. Use Correct to amend the index; the physical register governs.</div></html>");
            noticeText.setFont(UiKit.font(Font.PLAIN, 13));
            noticeText.setForeground(UiKit.TEXT);
            notice.add(noticeText, BorderLayout.CENTER);
            rows.add(notice, c);
            c.gridy++;
            c.weighty = 1;
            JPanel filler = new JPanel();
            filler.setOpaque(false);
            rows.add(filler, c);
            UiKit.ScrollBody body = new UiKit.ScrollBody(new BorderLayout());
            body.setBackground(Color.WHITE);
            body.add(rows, BorderLayout.NORTH);
            JScrollPane scroll = UiKit.plainScroll(body);
            scroll.getViewport().setBackground(Color.WHITE);
            drawer.add(scroll, BorderLayout.CENTER);

            JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            footer.setBackground(new Color(253, 250, 238));
            footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UiKit.BORDER),
                BorderFactory.createEmptyBorder(12, 18, 12, 18)));
            if (findRequest(e[BK_LINKED]) != null) {
                UiKit.RoundButton openRequest = UiKit.outlineButton("Open Request");
                openRequest.addActionListener(ev -> {
                    close.run();
                    openRequestDetail(e[BK_LINKED]);
                });
                footer.add(openRequest);
            }
            UiKit.RoundButton certificate = UiKit.primaryButton("Generate Certificate");
            certificate.addActionListener(ev -> {
                String[] linkedRequest = findRequest(e[BK_LINKED]);
                if (linkedRequest == null) {
                    Login.showStyledMessageDialog(this, "Certificates are issued against a paid request. Use Correct to link "
                        + e[BK_ID] + " to a request first.", "Generate Certificate", JOptionPane.INFORMATION_MESSAGE);
                    return;
                }
                close.run();
                showCertificatePreview(linkedRequest);
            });
            footer.add(certificate);
            UiKit.RoundButton correct = UiKit.outlineButton("Correct");
            correct.addActionListener(ev -> {
                close.run();
                showBookEntryForm(e, null);
            });
            footer.add(correct);
            drawer.add(footer, BorderLayout.SOUTH);
            return drawer;
        }

        private static JPanel drawerRow(String key, Object value) {
            JPanel row = new JPanel(new BorderLayout(16, 0));
            row.setOpaque(false);
            row.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(241, 234, 214)),
                BorderFactory.createEmptyBorder(11, 0, 11, 0)));
            JLabel k = UiKit.label(key, Font.BOLD, 13, UiKit.TEXT);
            k.setPreferredSize(new Dimension(170, k.getPreferredSize().height));
            k.setVerticalAlignment(SwingConstants.TOP);
            row.add(k, BorderLayout.WEST);
            JComponent v;
            if (value instanceof JComponent) {
                v = wrapLeft((JComponent) value);
            } else {
                String text = (String) value;
                JLabel label = new JLabel("<html><div style='width:250px'>" + (text.contains("<br>") ? text : UiKit.esc(text)) + "</div></html>");
                label.setFont(UiKit.font(Font.PLAIN, 13));
                label.setForeground(UiKit.TEXT);
                v = label;
            }
            row.add(v, BorderLayout.CENTER);
            return row;
        }

        // ---- Database ----

        private void ensureBookEntriesTable() {
            String sql = "CREATE TABLE IF NOT EXISTS " + BOOK_TABLE + " ("
                + "entry_id VARCHAR(20) PRIMARY KEY, book_type VARCHAR(60), sacrament_type VARCHAR(60), "
                + "book_no VARCHAR(20), page_no VARCHAR(20), entry_no VARCHAR(20), recipient VARCHAR(200), officiant VARCHAR(200), "
                + "sacrament_date VARCHAR(20), arrival_date VARCHAR(20), linked_request VARCHAR(20), encoded_by VARCHAR(150), "
                + "encoded_at VARCHAR(20), remarks TEXT, status VARCHAR(20) DEFAULT 'Active', corrections TEXT)";
            try (Connection conn = DatabaseManager.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.executeUpdate(sql);
            } catch (SQLException e) {
                Login.showStyledMessageDialog(this, "Unable to create the book_entries table.", "Database Error", JOptionPane.ERROR_MESSAGE);
            }
        }

        private java.util.List<String[]> queryBookEntries() throws SQLException {
            java.util.List<String[]> rows = new java.util.ArrayList<>();
            try (Connection conn = DatabaseManager.getConnection();
                 Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery("SELECT " + BOOK_COLUMNS + " FROM " + BOOK_TABLE + " ORDER BY entry_id")) {
                while (rs.next()) {
                    String[] e = new String[BK_LEN];
                    for (int i = 0; i < BK_LEN; i++) {
                        String v = rs.getString(i + 1);
                        e[i] = v == null ? "" : v;
                    }
                    if (e[BK_STATUS].isBlank()) e[BK_STATUS] = "Active";
                    if (e[BK_SACRAMENT].isBlank()) e[BK_SACRAMENT] = sacramentForBook(e[BK_TYPE]);
                    rows.add(e);
                }
            }
            return rows;
        }

        private void loadBookEntries() {
            bookEntryRecords.clear();
            try {
                bookEntryRecords.addAll(queryBookEntries());
            } catch (SQLException e) {
                Login.showStyledMessageDialog(this, "Unable to read book entries from the database.", "Database Error", JOptionPane.ERROR_MESSAGE);
            }
        }

        /** Inserts or updates one entry. Entries are never deleted. */
        private boolean saveBookEntry(String[] entry) {
            StringBuilder marks = new StringBuilder();
            StringBuilder updates = new StringBuilder();
            String[] names = BOOK_COLUMNS.split(",\\s*");
            for (int i = 0; i < names.length; i++) {
                marks.append(i == 0 ? "?" : ", ?");
                if (i > 0) updates.append(i == 1 ? "" : ", ").append(names[i]).append(" = VALUES(").append(names[i]).append(")");
            }
            String sql = "INSERT INTO " + BOOK_TABLE + " (" + BOOK_COLUMNS + ") VALUES (" + marks + ") ON DUPLICATE KEY UPDATE " + updates;
            try (Connection conn = DatabaseManager.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                for (int i = 0; i < BK_LEN; i++) {
                    ps.setString(i + 1, entry[i] == null ? "" : entry[i]);
                }
                ps.executeUpdate();
                AuditLogView.record(currentDisplayName, "Book Entity Saved", "Book Entity", entry[BK_RECIPIENT], entry[BK_ID], entry[BK_TYPE] + " · " + entry[BK_BOOK] + "/" + entry[BK_PAGE] + "/" + entry[BK_ENTRY]);
                return true;
            } catch (SQLException e) {
                Login.showStyledMessageDialog(this, "Unable to save the book entry to the database.", "Database Error", JOptionPane.ERROR_MESSAGE);
                return false;
            }
        }

        private JPanel buildFuneralModule() {
            JPanel root = new JPanel(new BorderLayout(16, 16));
            root.setBackground(UiKit.BG);
            root.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));

            JPanel top = new JPanel(new BorderLayout(12, 0));
            top.setOpaque(false);
            JTextField search = new JTextField();
            search.setPreferredSize(new Dimension(240, 36));
            search.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(203, 213, 225), 1),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)
            ));
            final JTable[] cemeteryTableRef = new JTable[1];
            search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                public void insertUpdate(javax.swing.event.DocumentEvent e) { renderCemeteryTable(cemeteryTableRef[0], search.getText()); }
                public void removeUpdate(javax.swing.event.DocumentEvent e) { renderCemeteryTable(cemeteryTableRef[0], search.getText()); }
                public void changedUpdate(javax.swing.event.DocumentEvent e) { renderCemeteryTable(cemeteryTableRef[0], search.getText()); }
            });
            JButton addRecord = Login.createChurchButton("+ Add Record", true);
            addRecord.setFont(new Font("SansSerif", Font.BOLD, 12));
            top.add(search, BorderLayout.CENTER);
            top.add(addRecord, BorderLayout.EAST);
            root.add(top, BorderLayout.NORTH);

            JPanel formPanel = new JPanel(new GridBagLayout());
            formPanel.setBackground(new Color(255, 255, 255));
            formPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(226, 232, 240), 1),
                BorderFactory.createEmptyBorder(16, 16, 16, 16)
            ));
            formPanel.setVisible(false);
            GridBagConstraints gc = new GridBagConstraints();
            gc.insets = new Insets(8, 8, 8, 8);
            gc.fill = GridBagConstraints.HORIZONTAL;
            JTextField deceasedNameField = new JTextField();
            JTextField deathDateField = new JTextField();
            JTextField burialDateField = new JTextField();
            JTextField blockField = new JTextField();
            JTextField lotField = new JTextField();
            JComboBox<String> sectionCombo = new JComboBox<>(new String[] {"Nicho", "Lawn", "Ground", "Crypt", "Ossuary"});
            JTextField nextOfKinField = new JTextField();
            JTextField contactField = new JTextField();
            JTextArea notesArea = new JTextArea(3, 20);
            notesArea.setLineWrap(true);
            notesArea.setWrapStyleWord(true);
            String[][] formFields = {
                {"Deceased Name*", "TEXT"},
                {"Date of Death*", "DATE"},
                {"Date of Burial*", "DATE"},
                {"Block*", "TEXT"},
                {"Lot*", "TEXT"},
                {"Section", "COMBO"},
                {"Next of Kin*", "TEXT"},
                {"Contact", "TEXT"},
                {"Notes", "AREA"}
            };
            for (int i = 0; i < formFields.length; i++) {
                gc.gridx = 0; gc.gridy = i; gc.weightx = 0.2;
                formPanel.add(new JLabel(formFields[i][0]), gc);
                gc.gridx = 1; gc.weightx = 0.8;
                switch (formFields[i][1]) {
                    case "DATE": {
                        JTextField dateField = i == 1 ? deathDateField : burialDateField;
                        dateField.setPreferredSize(new Dimension(0, 32));
                        formPanel.add(dateField, gc);
                        break;
                    }
                    case "COMBO": formPanel.add(sectionCombo, gc); break;
                    case "AREA": formPanel.add(new JScrollPane(notesArea), gc); break;
                    default: {
                        JTextField field = i == 0 ? deceasedNameField : i == 3 ? blockField : i == 4 ? lotField : i == 6 ? nextOfKinField : contactField;
                        field.setPreferredSize(new Dimension(0, 32));
                        formPanel.add(field, gc);
                        break;
                    }
                }
            }
            JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
            actions.setOpaque(false);
            JButton clearButton = new JButton("Clear");
            clearButton.addActionListener(e -> {
                deceasedNameField.setText("");
                deathDateField.setText("");
                burialDateField.setText("");
                blockField.setText("");
                lotField.setText("");
                sectionCombo.setSelectedIndex(0);
                nextOfKinField.setText("");
                contactField.setText("");
                notesArea.setText("");
            });
            JButton saveRecord = Login.createChurchButton("Save Record", true);
            saveRecord.addActionListener(e -> {
                String deceasedName = deceasedNameField.getText().trim();
                String deathDate = deathDateField.getText().trim();
                String burialDate = burialDateField.getText().trim();
                String block = blockField.getText().trim();
                String lot = lotField.getText().trim();
                String section = (String) sectionCombo.getSelectedItem();
                String nextOfKin = nextOfKinField.getText().trim();
                String contact = contactField.getText().trim();
                String notes = notesArea.getText().trim();
                if (deceasedName.isEmpty() || deathDate.isEmpty() || burialDate.isEmpty() || block.isEmpty() || lot.isEmpty() || nextOfKin.isEmpty()) {
                    Login.showStyledMessageDialog(this, "Please complete all required cemetery record fields.", "Validation Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                String locationBadge = "Blk " + block + "-" + lot + " (" + section + ")";
                String[] record = {generateNextCemeteryRecordId(), deceasedName, nextOfKin, block, lot, section, locationBadge, deathDate, burialDate, contact, notes};
                cemeteryRecords.add(record);
                renderCemeteryTable(cemeteryTableRef[0], search.getText());
                deceasedNameField.setText("");
                deathDateField.setText("");
                burialDateField.setText("");
                blockField.setText("");
                lotField.setText("");
                sectionCombo.setSelectedIndex(0);
                nextOfKinField.setText("");
                contactField.setText("");
                notesArea.setText("");
                formPanel.setVisible(false);
                addRecord.setText("+ Add Record");
                Login.showStyledMessageDialog(this, "Cemetery record saved successfully.", "Record Saved", JOptionPane.INFORMATION_MESSAGE);
            });
            actions.add(clearButton);
            actions.add(saveRecord);
            gc.gridx = 0; gc.gridy = formFields.length; gc.gridwidth = 2; gc.weightx = 1.0;
            formPanel.add(actions, gc);
            addRecord.addActionListener(e -> {
                formPanel.setVisible(!formPanel.isVisible());
                addRecord.setText(formPanel.isVisible() ? "Hide Form" : "+ Add Record");
            });
            root.add(formPanel, BorderLayout.CENTER);

            if (cemeteryRecords.isEmpty()) {
                cemeteryRecords.add(new String[] {"CEM-101", "Juan Dela Cruz", "Maria Dela Cruz", "A", "12", "Nicho", "Blk A-12 (Nicho)", "2026-08-01", "2026-08-05", "0917-111-2222", "Recorded by parish office"});
                cemeteryRecords.add(new String[] {"CEM-104", "Rosa Reyes", "Pedro Reyes", "B", "20", "Lawn", "Blk B-20 (Lawn)", "2026-07-18", "2026-07-22", "0917-333-4444", "Family request pending"});
            }
            DefaultTableModel cemeteryModel = new DefaultTableModel(new Object[] {"Record ID", "Deceased Name", "Location", "Next of Kin", "Date of Burial"}, 0);
            JTable cemeteryTable = new JTable(cemeteryModel);
            cemeteryTable.setRowHeight(28);
            cemeteryTableRef[0] = cemeteryTable;
            cemeteryTable.getColumnModel().getColumn(2).setCellRenderer(new DefaultTableCellRenderer() {
                @Override
                public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
                    JLabel label = (JLabel) super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                    String text = value == null ? "" : value.toString();
                    label.setText("<html><span style='background:#E0F2FE;color:#1D4ED8;padding:4px 8px;border-radius:999px;display:inline-block;'>" + text + "</span></html>");
                    return label;
                }
            });
            JScrollPane tableScroll = new JScrollPane(cemeteryTable);
            root.add(tableScroll, BorderLayout.SOUTH);
            renderCemeteryTable(cemeteryTable, search.getText());

            JScrollPane moduleScroll = new JScrollPane(root,
                ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            moduleScroll.setBorder(BorderFactory.createEmptyBorder());
            moduleScroll.getViewport().setBackground(UiKit.BG);
            moduleScroll.getVerticalScrollBar().setUnitIncrement(24);

            JPanel scrollContainer = new JPanel(new BorderLayout());
            scrollContainer.setBackground(UiKit.BG);
            scrollContainer.add(moduleScroll, BorderLayout.CENTER);
            return scrollContainer;
        }

        private void renderCemeteryTable(JTable table, String keyword) {
            if (table == null) {
                return;
            }
            DefaultTableModel model = (DefaultTableModel) table.getModel();
            model.setRowCount(0);
            String query = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
            for (String[] record : cemeteryRecords) {
                String location = record[6];
                String haystack = String.join(" ", record[1], record[2], location).toLowerCase(Locale.ROOT);
                if (!query.isEmpty() && !haystack.contains(query)) {
                    continue;
                }
                model.addRow(new Object[] {record[0], record[1], location, record[2], record[8]});
            }
        }

        private String generateNextCemeteryRecordId() {
            int highest = 0;
            for (String[] record : cemeteryRecords) {
                String id = record[0];
                if (id != null && id.startsWith("CEM-")) {
                    try {
                        int number = Integer.parseInt(id.substring(4));
                        highest = Math.max(highest, number);
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            return String.format("CEM-%03d", highest + 1);
        }

        // ---- Calendar of Activities ----
        // Activity record layout (calendar_activities table):
        private static final int ACT_DATE = 0;       // activity_date (YYYY-MM-DD)
        private static final int ACT_CATEGORY = 1;   // activity_type
        private static final int ACT_TITLE = 2;      // description
        private static final int ACT_STATUS = 3;     // Active / Cancelled
        private static final int ACT_START = 4;      // e.g. 9:00 AM
        private static final int ACT_END = 5;
        private static final int ACT_ALL_DAY = 6;    // "1" / "0"
        private static final int ACT_BLOCKING = 7;   // "1" / "0"
        private static final int ACT_LOCATION = 8;
        private static final int ACT_PRIESTS = 9;    // names separated by "; "
        private static final int ACT_NOTES = 10;
        private static final int ACT_LEN = 11;
        private static final String ACTIVITY_COLUMNS =
            "activity_date, activity_type, description, status, start_time, end_time, all_day, blocking, location, priests, notes";

        private static final String[] ACTIVITY_CATEGORIES = {
            "Wedding Mass", "Funeral Mass", "Fiesta Mass", "Holy Mass", "Barangay Mass",
            "Parish Activity", "Holiday", "Closed Office Day"
        };
        private static final String[] PARISH_PRIESTS = {
            "Rev. Fr. Rene B. Tabios (Parish Priest)",
            "Rev. Fr. Domingo S. Cruz (Parochial Vicar)",
            "Rev. Fr. Mark Anthony L. Ibasco (Assisting Priest)"
        };
        private static final String DEFAULT_LOCATION = "Parroquia de San Pedro Apostol";
        private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
        private static final DateTimeFormatter US_DATE = DateTimeFormatter.ofPattern("MM/dd/yyyy");

        private String calendarCategoryFilter = "All categories";
        private boolean calendarShowCancelled;
        private JPanel calendarFilterBar;
        private JLabel calendarShowCancelledState;

        private JPanel buildCalendarModule() {
            UiKit.ScrollBody body = new UiKit.ScrollBody(new BorderLayout(0, 14));
            body.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 4));

            // Title + month navigation
            JPanel header = new JPanel(new BorderLayout(16, 0));
            header.setOpaque(false);
            JPanel texts = new JPanel();
            texts.setOpaque(false);
            texts.setLayout(new BoxLayout(texts, BoxLayout.Y_AXIS));
            texts.add(UiKit.label("Calendar of Activities", Font.BOLD, 24, UiKit.TEXT));
            texts.add(Box.createVerticalStrut(4));
            texts.add(UiKit.label("Approved appointments come from Requests (read-only). Parish activities are added here.",
                Font.PLAIN, 13, UiKit.MUTED));
            header.add(texts, BorderLayout.CENTER);

            JPanel nav = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            nav.setOpaque(false);
            UiKit.RoundButton previousButton = smallSquareButton("‹");
            UiKit.RoundButton nextButton = smallSquareButton("›");
            UiKit.RoundButton todayButton = UiKit.outlineButton("Today");
            todayButton.setForeground(UiKit.TEXT);
            todayButton.setFont(UiKit.font(Font.PLAIN, 12));
            previousButton.addActionListener(e -> {
                displayedCalendarMonth = displayedCalendarMonth.minusMonths(1);
                refreshCalendar();
            });
            nextButton.addActionListener(e -> {
                displayedCalendarMonth = displayedCalendarMonth.plusMonths(1);
                refreshCalendar();
            });
            todayButton.addActionListener(e -> {
                displayedCalendarMonth = YearMonth.now();
                selectedCalendarDate = LocalDate.now();
                refreshCalendar();
            });
            calendarMonthLabel = UiKit.label("", Font.BOLD, 16, UiKit.TEXT);
            calendarMonthLabel.setHorizontalAlignment(SwingConstants.CENTER);
            calendarMonthLabel.setPreferredSize(new Dimension(140, 30));
            UiKit.RoundButton addActivityButton = UiKit.primaryButton("+ Add Activity");
            addActivityButton.addActionListener(e -> showActivityForm(null, selectedCalendarDate));
            nav.add(previousButton);
            nav.add(calendarMonthLabel);
            nav.add(nextButton);
            nav.add(todayButton);
            nav.add(addActivityButton);
            JPanel navHolder = new JPanel(new GridBagLayout());
            navHolder.setOpaque(false);
            navHolder.add(nav);
            header.add(navHolder, BorderLayout.EAST);

            // Category chips + "Show cancelled"
            JPanel filterRow = new JPanel(new BorderLayout(12, 0));
            filterRow.setOpaque(false);
            calendarFilterBar = new JPanel(new UiKit.WrapLayout(FlowLayout.LEFT, 5, 4));
            calendarFilterBar.setBorder(BorderFactory.createEmptyBorder(-4, -6, -4, 0));
            calendarFilterBar.setOpaque(false);
            filterRow.add(calendarFilterBar, BorderLayout.CENTER);
            UiKit.ToggleSwitch cancelledToggle = new UiKit.ToggleSwitch(false);
            cancelledToggle.addItemListener(e -> {
                calendarShowCancelled = cancelledToggle.isSelected();
                refreshCalendar();
            });
            JPanel cancelledRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            cancelledRow.setOpaque(false);
            cancelledRow.add(cancelledToggle);
            cancelledRow.add(UiKit.label("Show cancelled", Font.BOLD, 13, UiKit.TEXT));
            calendarShowCancelledState = UiKit.label("OFF", Font.BOLD, 10, UiKit.MUTED);
            cancelledToggle.addItemListener(e -> calendarShowCancelledState.setText(cancelledToggle.isSelected() ? "ON" : "OFF"));
            cancelledRow.add(calendarShowCancelledState);
            JPanel cancelledHolder = new JPanel(new GridBagLayout());
            cancelledHolder.setOpaque(false);
            cancelledHolder.add(cancelledRow);
            filterRow.add(cancelledHolder, BorderLayout.EAST);

            // Banner shown while approving a schedule or picking a preferred date
            UiKit.RoundedPanel banner = new UiKit.RoundedPanel(new BorderLayout(12, 0), new Color(255, 248, 225), new Color(214, 180, 100), 12);
            banner.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 12));
            calendarSelectionLabel = UiKit.label(" ", Font.PLAIN, 13, UiKit.TEXT);
            banner.add(calendarSelectionLabel, BorderLayout.CENTER);
            JPanel bannerActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            bannerActions.setOpaque(false);
            calendarTimeCombo = new JComboBox<>(new String[] {"8:00 AM", "9:00 AM", "10:00 AM", "11:00 AM", "1:00 PM", "2:00 PM", "3:00 PM", "4:00 PM"});
            calendarTimeCombo.setFont(UiKit.font(Font.PLAIN, 13));
            JLabel timeLabel = UiKit.label("Time", Font.BOLD, 12, UiKit.TEXT);
            saveScheduleButton = UiKit.primaryButton("Save Schedule");
            saveScheduleButton.addActionListener(e -> saveSelectedAppointmentSchedule());
            UiKit.RoundButton cancelPickButton = UiKit.outlineButton("Cancel");
            cancelPickButton.addActionListener(e -> cancelCalendarPick());
            bannerActions.add(timeLabel);
            bannerActions.add(calendarTimeCombo);
            bannerActions.add(saveScheduleButton);
            bannerActions.add(cancelPickButton);
            banner.add(bannerActions, BorderLayout.EAST);
            // Wrapper adds the space under the banner, and disappears with it.
            JPanel bannerHolder = new JPanel(new BorderLayout());
            bannerHolder.setOpaque(false);
            bannerHolder.setBorder(BorderFactory.createEmptyBorder(0, 0, 14, 0));
            bannerHolder.add(banner, BorderLayout.CENTER);
            calendarSchedulePanel = bannerHolder;
            calendarSchedulePanel.setVisible(false);
            // Time controls only make sense when approving a schedule.
            bannerHolder.putClientProperty("timeControls", new JComponent[] {timeLabel, calendarTimeCombo, saveScheduleButton});

            JPanel top = new JPanel();
            top.setOpaque(false);
            top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
            for (JComponent c : new JComponent[] {header, filterRow, bannerHolder}) {
                c.setAlignmentX(Component.LEFT_ALIGNMENT);
                top.add(c);
                if (c != bannerHolder) top.add(Box.createVerticalStrut(14));
            }
            body.add(top, BorderLayout.NORTH);

            // Month grid
            UiKit.RoundedPanel gridCard = new UiKit.RoundedPanel(new BorderLayout(), Color.WHITE, UiKit.BORDER, 12);
            gridCard.setBorder(BorderFactory.createEmptyBorder(1, 1, 1, 1));
            JPanel dayNames = new JPanel(new GridLayout(1, 7)) {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(new Color(250, 244, 222));
                    g2.fillRoundRect(0, 0, getWidth(), getHeight() + 12, 12, 12);
                    g2.dispose();
                }
            };
            dayNames.setOpaque(false);
            dayNames.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, UiKit.BORDER));
            for (String day : new String[] {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"}) {
                JLabel d = UiKit.label(day, Font.BOLD, 12, UiKit.TEXT);
                d.setHorizontalAlignment(SwingConstants.CENTER);
                d.setBorder(BorderFactory.createEmptyBorder(9, 0, 9, 0));
                dayNames.add(d);
            }
            gridCard.add(dayNames, BorderLayout.NORTH);
            calendarGrid = new JPanel(new GridLayout(6, 7, 0, 0));
            calendarGrid.setOpaque(false);
            gridCard.add(calendarGrid, BorderLayout.CENTER);

            JPanel legend = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 0));
            legend.setOpaque(false);
            legend.add(legendItem(new CalendarEventBar("◆", Color.WHITE, UiKit.TEXT, UiKit.TEXT), "Approved appointment (from Requests)"));
            legend.add(legendItem(new CalendarEventBar("", new Color(92, 68, 22), null, Color.WHITE), "Parish activity"));
            HatchSwatch closedSwatch = new HatchSwatch();
            legend.add(legendItem(closedSwatch, "Closed Office Day — blocks all scheduling"));

            JPanel center = new JPanel(new BorderLayout(0, 10));
            center.setOpaque(false);
            center.add(gridCard, BorderLayout.CENTER);
            center.add(legend, BorderLayout.SOUTH);
            body.add(center, BorderLayout.CENTER);

            ensureCalendarColumns();
            loadCalendarActivities();
            refreshCalendar();

            JPanel root = new JPanel(new BorderLayout());
            root.setOpaque(false);
            root.add(UiKit.plainScroll(body), BorderLayout.CENTER);
            return root;
        }

        private UiKit.RoundButton smallSquareButton(String text) {
            UiKit.RoundButton button = new UiKit.RoundButton(text, Color.WHITE, new Color(214, 200, 160), UiKit.GOLD, 8);
            button.setFont(UiKit.font(Font.BOLD, 15));
            button.setBorder(BorderFactory.createEmptyBorder(3, 9, 5, 9));
            return button;
        }

        private JPanel legendItem(JComponent swatch, String text) {
            JPanel item = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
            item.setOpaque(false);
            swatch.setPreferredSize(new Dimension(swatch instanceof CalendarEventBar && ((CalendarEventBar) swatch).text.isEmpty() ? 12 : 16, 12));
            item.add(swatch);
            item.add(UiKit.label(text, Font.PLAIN, 11, UiKit.MUTED));
            return item;
        }

        /** Pink diagonal stripes, the "Closed Office Day" swatch. */
        private static class HatchSwatch extends JComponent {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                paintHatch(g2, 0, 0, getWidth(), getHeight());
                g2.setColor(new Color(252, 165, 165));
                g2.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
                g2.dispose();
            }
        }

        private static void paintHatch(Graphics2D g2, int x, int y, int w, int h) {
            g2.setColor(new Color(254, 242, 242));
            g2.fillRect(x, y, w, h);
            Shape old = g2.getClip();
            g2.clipRect(x, y, w, h);
            g2.setColor(new Color(252, 205, 205));
            g2.setStroke(new BasicStroke(1.2f));
            for (int i = -h; i < w; i += 7) {
                g2.drawLine(x + i, y + h, x + i + h, y);
            }
            g2.setClip(old);
        }

        /** One event on the month grid: a colored bar, or a white outlined bar for approved appointments. */
        private static class CalendarEventBar extends JComponent {
            final String text;
            private final Color fill;
            private final Color stroke;
            private final Color textColor;
            private boolean struck;

            CalendarEventBar(String text, Color fill, Color stroke, Color textColor) {
                this.text = text;
                this.fill = fill;
                this.stroke = stroke;
                this.textColor = textColor;
                setFont(UiKit.font(Font.BOLD, 10));
                setPreferredSize(new Dimension(60, 17));
                setMaximumSize(new Dimension(Integer.MAX_VALUE, 17));
                setAlignmentX(Component.LEFT_ALIGNMENT);
                setToolTipText(text);
            }

            void setStruck(boolean value) {
                struck = value;
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                if (struck) {
                    g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.45f));
                }
                int w = getWidth() - 1;
                int h = getHeight() - 1;
                g2.setColor(fill);
                g2.fillRoundRect(0, 0, w, h, 4, 4);
                if (stroke != null) {
                    g2.setColor(stroke);
                    g2.drawRoundRect(0, 0, w, h, 4, 4);
                }
                g2.setFont(getFont());
                FontMetrics fm = g2.getFontMetrics();
                String s = text;
                int room = getWidth() - 10;
                if (fm.stringWidth(s) > room) {
                    while (s.length() > 1 && fm.stringWidth(s + "…") > room) {
                        s = s.substring(0, s.length() - 1);
                    }
                    s = s + "…";
                }
                g2.setColor(textColor);
                int ty = (getHeight() - fm.getHeight()) / 2 + fm.getAscent();
                g2.drawString(s, 5, ty);
                if (struck) {
                    g2.drawLine(5, getHeight() / 2, 5 + fm.stringWidth(s), getHeight() / 2);
                }
                g2.dispose();
            }
        }

        /** A day square: white, cream when selected, pink stripes on a Closed Office Day. */
        private static class CalendarDayCell extends JPanel {
            boolean closed;
            boolean selected;
            boolean inMonth;

            CalendarDayCell() {
                super(new BorderLayout(0, 3));
                setOpaque(false);
                setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 1, new Color(241, 234, 214)),
                    BorderFactory.createEmptyBorder(6, 6, 6, 6)
                ));
                setPreferredSize(new Dimension(110, 104));
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                if (!inMonth) {
                    g2.setColor(new Color(253, 252, 247));
                    g2.fillRect(0, 0, getWidth(), getHeight());
                } else if (closed) {
                    paintHatch(g2, 0, 0, getWidth(), getHeight());
                } else {
                    g2.setColor(selected ? new Color(255, 248, 225) : Color.WHITE);
                    g2.fillRect(0, 0, getWidth(), getHeight());
                }
                g2.dispose();
                super.paintComponent(g);
            }
        }

        /** Day number; today's is white on a gold circle. */
        private static JLabel dayNumberLabel(int day, boolean today) {
            JLabel label = new JLabel(String.valueOf(day), SwingConstants.CENTER) {
                @Override
                protected void paintComponent(Graphics g) {
                    if (today) {
                        Graphics2D g2 = (Graphics2D) g.create();
                        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                        g2.setColor(UiKit.GOLD_BRIGHT);
                        int d = Math.min(getWidth(), getHeight());
                        g2.fillOval((getWidth() - d) / 2, (getHeight() - d) / 2, d, d);
                        g2.dispose();
                    }
                    super.paintComponent(g);
                }
            };
            label.setFont(UiKit.font(Font.BOLD, 12));
            label.setForeground(today ? Color.WHITE : UiKit.TEXT);
            label.setPreferredSize(new Dimension(today ? 20 : 18, 20));
            return label;
        }

        private static Color activityColor(String category) {
            String c = category == null ? "" : category;
            switch (c) {
                case "Wedding Mass": return new Color(219, 39, 119);
                case "Funeral Mass": return new Color(71, 85, 105);
                case "Fiesta Mass": return new Color(194, 65, 12);
                case "Holy Mass": return new Color(37, 99, 235);
                case "Barangay Mass": return new Color(161, 98, 7);
                case "Holiday": return new Color(15, 118, 110);
                case "Closed Office Day": return new Color(220, 38, 38);
                default: return new Color(124, 58, 237); // Parish Activity and older categories
            }
        }

        /** Text color used for a service, matching the service pills on the Requests page. */
        private static Color serviceColor(String displayName) {
            String s = displayName == null ? "" : displayName.toLowerCase(Locale.ROOT);
            if (s.contains("bapt")) return new Color(29, 78, 216);
            if (s.contains("confirm")) return new Color(109, 40, 217);
            if (s.contains("communion")) return new Color(194, 65, 12);
            if (s.contains("marri") || s.contains("matri")) return new Color(190, 24, 93);
            if (s.contains("good standing")) return new Color(21, 128, 61);
            return new Color(51, 65, 85);
        }

        /** Which category chip an approved appointment belongs to (null = only under "All categories"). */
        private String categoryForService(String service) {
            String configured = AdminSettingsView.configuredCategory(service);
            if (!configured.isBlank()) return configured;
            String s = service == null ? "" : service.toLowerCase(Locale.ROOT);
            if (s.contains("matri") || s.contains("marri") || s.contains("wedding")) return "Wedding Mass";
            if (s.contains("burial") || s.contains("funeral") || s.contains("death")) return "Funeral Mass";
            return null;
        }

        private static String flag(boolean value) {
            return value ? "1" : "0";
        }

        private static boolean isOn(String value) {
            return value != null && (value.equals("1") || value.equalsIgnoreCase("true"));
        }

        private static boolean isCancelledActivity(String[] a) {
            return "Cancelled".equalsIgnoreCase(a[ACT_STATUS]);
        }

        private static LocalTime parseClock(String value) {
            if (value == null || value.isBlank()) {
                return null;
            }
            String v = value.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", " ");
            if (!v.contains(" ") && (v.endsWith("AM") || v.endsWith("PM"))) {
                v = v.substring(0, v.length() - 2) + " " + v.substring(v.length() - 2);
            }
            if (v.startsWith("0") && v.length() > 1 && Character.isDigit(v.charAt(1))) {
                v = v.substring(1);
            }
            try {
                return LocalTime.parse(v, CLOCK);
            } catch (DateTimeParseException e) {
                try {
                    return LocalTime.parse(value.trim());
                } catch (DateTimeParseException ignored) {
                    return null;
                }
            }
        }

        private static LocalDate parseFlexibleDate(String value) {
            if (value == null) {
                return null;
            }
            String v = value.trim();
            try {
                return LocalDate.parse(v);
            } catch (DateTimeParseException e) {
                try {
                    return LocalDate.parse(v, DateTimeFormatter.ofPattern("M/d/yyyy"));
                } catch (DateTimeParseException ignored) {
                    return null;
                }
            }
        }

        private String activityLabel(String[] a) {
            String title = a[ACT_TITLE] == null || a[ACT_TITLE].isBlank() ? a[ACT_CATEGORY] : a[ACT_TITLE];
            LocalTime start = parseClock(a[ACT_START]);
            if (isOn(a[ACT_ALL_DAY]) || start == null) {
                return title;
            }
            return start.format(CLOCK) + " " + title;
        }

        private boolean isClosedOfficeDay(LocalDate date) {
            for (String[] a : calendarActivities) {
                if (!isCancelledActivity(a) && "Closed Office Day".equals(a[ACT_CATEGORY])
                        && date.toString().equals(a[ACT_DATE])) {
                    return true;
                }
            }
            return false;
        }

        /**
         * The active blocking activity that overlaps [start, start + 1 hour) on that date, or null.
         * A Closed Office Day always blocks. All-day blocking activities block the whole day.
         */
        private String[] findBlockingActivity(LocalDate date, LocalTime start) {
            for (String[] a : calendarActivities) {
                if (isCancelledActivity(a) || !date.toString().equals(a[ACT_DATE])) continue;
                boolean closed = "Closed Office Day".equals(a[ACT_CATEGORY]);
                if (!closed && !isOn(a[ACT_BLOCKING])) continue;
                if (closed || isOn(a[ACT_ALL_DAY]) || start == null) return a;
                LocalTime aStart = parseClock(a[ACT_START]);
                LocalTime aEnd = parseClock(a[ACT_END]);
                if (aStart == null) return a;
                if (aEnd == null || !aEnd.isAfter(aStart)) aEnd = aStart.plusHours(1);
                LocalTime end = start.plusHours(1);
                if (start.isBefore(aEnd) && aStart.isBefore(end)) return a;
            }
            return null;
        }

        /** Scheduled requests on that date that overlap the given time range (all of them if allDay). */
        private java.util.List<String[]> findOverlappingAppointments(LocalDate date, LocalTime start, LocalTime end, boolean allDay) {
            java.util.List<String[]> hits = new java.util.ArrayList<>();
            for (String[] r : appointmentRecords) {
                if (r.length <= 5 || !"Scheduled".equalsIgnoreCase(r[5]) || !date.equals(parseAppointmentDate(r[4]))) continue;
                LocalTime t = parseClock(rec(r, REC_APPROVED_TIME));
                if (allDay || t == null || start == null || end == null
                        || (t.isBefore(end) && start.isBefore(t.plusHours(1)))) {
                    hits.add(r);
                }
            }
            return hits;
        }

        private void renderCalendarFilters() {
            if (calendarFilterBar == null) return;
            calendarFilterBar.removeAll();
            java.util.List<String> options = new java.util.ArrayList<>();
            options.add("All categories");
            options.addAll(java.util.Arrays.asList(ACTIVITY_CATEGORIES));
            for (String option : options) {
                UiKit.FilterPill pill;
                if ("All categories".equals(option)) {
                    pill = new UiKit.FilterPill(option, 0);
                    pill.setText(option);
                } else {
                    pill = UiKit.dotPill(option, activityColor(option));
                }
                pill.setChosen(option.equals(calendarCategoryFilter));
                pill.setFont(UiKit.font(option.equals(calendarCategoryFilter) ? Font.BOLD : Font.PLAIN, 11));
                pill.setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));
                pill.addActionListener(e -> {
                    calendarCategoryFilter = option;
                    refreshCalendar();
                });
                calendarFilterBar.add(pill);
            }
            calendarFilterBar.revalidate();
            calendarFilterBar.repaint();
        }

        /** Events for one day, already filtered and sorted (all-day first, then by time). */
        private java.util.List<JComponent> eventsForDay(LocalDate date) {
            java.util.List<Object[]> items = new java.util.ArrayList<>(); // {sortKey, component}
            boolean allCategories = "All categories".equals(calendarCategoryFilter);
            for (String[] r : appointmentRecords) {
                if (r.length <= 5) continue;
                boolean scheduled = "Scheduled".equalsIgnoreCase(r[5]) || "Completed".equalsIgnoreCase(r[5]);
                boolean cancelled = "Cancelled".equalsIgnoreCase(r[5]);
                if (!scheduled && !(cancelled && calendarShowCancelled)) continue;
                if (!date.equals(parseAppointmentDate(r[4]))) continue;
                if (!allCategories && !calendarCategoryFilter.equals(categoryForService(r[2]))) continue;
                String service = displayService(r[2]);
                LocalTime t = parseClock(rec(r, REC_APPROVED_TIME));
                String text = "◆ " + (t == null ? "" : t.format(CLOCK) + " ") + service;
                Color color = serviceColor(service);
                CalendarEventBar bar = new CalendarEventBar(text, Color.WHITE, color, color);
                bar.setStruck(cancelled);
                bar.setToolTipText(text + " — " + rec(r, 1) + " (" + rec(r, 0) + ")");
                String ref = r[0];
                attachClick(bar, () -> openRequestDetail(ref));
                items.add(new Object[] {t == null ? "1" : "1" + t, bar});
            }
            for (String[] a : calendarActivities) {
                if (!date.toString().equals(a[ACT_DATE])) continue;
                if (isCancelledActivity(a) && !calendarShowCancelled) continue;
                if (!allCategories && !calendarCategoryFilter.equals(a[ACT_CATEGORY])) continue;
                String text = activityLabel(a);
                CalendarEventBar bar = new CalendarEventBar(text, activityColor(a[ACT_CATEGORY]), null, Color.WHITE);
                bar.setStruck(isCancelledActivity(a));
                bar.setToolTipText(text + " · " + a[ACT_CATEGORY] + (isCancelledActivity(a) ? " (Cancelled)" : ""));
                attachClick(bar, () -> showActivityDetails(a));
                LocalTime t = parseClock(a[ACT_START]);
                items.add(new Object[] {isOn(a[ACT_ALL_DAY]) || t == null ? "0" : "1" + t, bar});
            }
            items.sort((x, y) -> ((String) x[0]).compareTo((String) y[0]));
            java.util.List<JComponent> result = new java.util.ArrayList<>();
            for (Object[] item : items) {
                result.add((JComponent) item[1]);
            }
            return result;
        }

        private static void attachClick(JComponent component, Runnable action) {
            component.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            component.addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseClicked(java.awt.event.MouseEvent e) {
                    action.run();
                }
            });
        }

        private void refreshCalendar() {
            if (calendarGrid == null) {
                return;
            }
            renderCalendarFilters();
            calendarMonthLabel.setText(displayedCalendarMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)));
            calendarGrid.removeAll();
            int leadingBlankDays = displayedCalendarMonth.atDay(1).getDayOfWeek().getValue() % 7;
            int weeks = (int) Math.ceil((leadingBlankDays + displayedCalendarMonth.lengthOfMonth()) / 7.0);
            calendarGrid.setLayout(new GridLayout(weeks, 7, 0, 0));
            boolean picking = appointmentBeingScheduled != null || calendarDateFieldTarget != null;
            LocalDate today = LocalDate.now();
            for (int i = 0; i < weeks * 7; i++) {
                CalendarDayCell dayCell = new CalendarDayCell();
                int dayOfMonth = i - leadingBlankDays + 1;
                boolean inMonth = dayOfMonth >= 1 && dayOfMonth <= displayedCalendarMonth.lengthOfMonth();
                dayCell.inMonth = inMonth;
                if (!inMonth) {
                    calendarGrid.add(dayCell);
                    continue;
                }
                LocalDate cellDate = displayedCalendarMonth.atDay(dayOfMonth);
                dayCell.closed = isClosedOfficeDay(cellDate);
                dayCell.selected = cellDate.equals(selectedCalendarDate);

                JPanel numberRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
                numberRow.setOpaque(false);
                numberRow.add(dayNumberLabel(dayOfMonth, cellDate.equals(today)));
                dayCell.add(numberRow, BorderLayout.NORTH);

                java.util.List<JComponent> events = eventsForDay(cellDate);
                JPanel eventsPanel = new JPanel();
                eventsPanel.setOpaque(false);
                eventsPanel.setLayout(new BoxLayout(eventsPanel, BoxLayout.Y_AXIS));
                int shown = Math.min(events.size(), events.size() > 3 ? 2 : 3);
                for (int k = 0; k < shown; k++) {
                    eventsPanel.add(events.get(k));
                    eventsPanel.add(Box.createVerticalStrut(3));
                }
                if (events.size() > shown) {
                    JLabel more = UiKit.label("+" + (events.size() - shown) + " more", Font.BOLD, 10, UiKit.GOLD);
                    more.setAlignmentX(Component.LEFT_ALIGNMENT);
                    final LocalDate moreDate = cellDate;
                    attachClick(more, () -> showDayEvents(moreDate));
                    eventsPanel.add(more);
                }
                dayCell.add(eventsPanel, BorderLayout.CENTER);

                final LocalDate chosenDate = cellDate;
                boolean selectable = !picking || !cellDate.isBefore(today);
                if (selectable) {
                    dayCell.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                }
                dayCell.addMouseListener(new java.awt.event.MouseAdapter() {
                    @Override
                    public void mouseClicked(java.awt.event.MouseEvent e) {
                        if (!selectable) return;
                        if (calendarDateFieldTarget != null) {
                            if (isClosedOfficeDay(chosenDate)) {
                                Login.showStyledMessageDialog(DashboardView.this, "The parish office is closed on "
                                    + chosenDate.format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)) + ". Pick another date.",
                                    "Closed Office Day", JOptionPane.WARNING_MESSAGE);
                                return;
                            }
                            calendarDateFieldTarget.setText(chosenDate.toString());
                            calendarDateFieldTarget = null;
                            requestsCards.show(requestsCardPanel, "NEW");
                            switchModule("APPOINTMENTS");
                            refreshCalendar();
                            return;
                        }
                        selectedCalendarDate = chosenDate;
                        if (!picking && e.getClickCount() == 2) {
                            showActivityForm(null, chosenDate);
                            return;
                        }
                        refreshCalendar();
                    }
                });
                calendarGrid.add(dayCell);
            }
            updateCalendarBanner();
            calendarGrid.revalidate();
            calendarGrid.repaint();
        }

        private void updateCalendarBanner() {
            if (calendarSchedulePanel == null) return;
            JComponent[] timeControls = (JComponent[]) ((JComponent) calendarSchedulePanel).getClientProperty("timeControls");
            if (appointmentBeingScheduled != null) {
                String when = selectedCalendarDate == null ? "pick a date"
                    : "on <b>" + selectedCalendarDate.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.ENGLISH)) + "</b>";
                calendarSelectionLabel.setText("<html>Approving schedule for <b>" + UiKit.esc(appointmentBeingScheduled[0]) + "</b> · "
                    + UiKit.esc(displayService(appointmentBeingScheduled[2])) + " — " + UiKit.esc(appointmentBeingScheduled[1])
                    + "<br>" + when + ". Click another day to change it, then choose a time.</html>");
                for (JComponent c : timeControls) c.setVisible(true);
                saveScheduleButton.setEnabled(selectedCalendarDate != null);
                calendarSchedulePanel.setVisible(true);
            } else if (calendarDateFieldTarget != null) {
                calendarSelectionLabel.setText("<html><b>Pick the preferred date</b> for the new request by clicking a day.</html>");
                for (JComponent c : timeControls) c.setVisible(false);
                calendarSchedulePanel.setVisible(true);
            } else {
                calendarSchedulePanel.setVisible(false);
            }
        }

        private void cancelCalendarPick() {
            if (appointmentBeingScheduled != null) {
                String ref = appointmentBeingScheduled[0];
                appointmentBeingScheduled = null;
                refreshCalendar();
                openRequestDetail(ref);
            } else if (calendarDateFieldTarget != null) {
                calendarDateFieldTarget = null;
                refreshCalendar();
                requestsCards.show(requestsCardPanel, "NEW");
                switchModule("APPOINTMENTS");
            }
        }

        // ---- Dialogs ----

        private JDialog newCalendarDialog(String title) {
            JDialog dialog = new JDialog((Frame) SwingUtilities.getWindowAncestor(this), title, true);
            dialog.setLayout(new BorderLayout());
            dialog.getContentPane().setBackground(Color.WHITE);
            return dialog;
        }

        private static JLabel fieldLabel(String text, boolean required) {
            JLabel label = new JLabel("<html><b>" + UiKit.esc(text) + "</b>"
                + (required ? " <font color='#B91C1C' size='-2'>* required</font>" : "") + "</html>");
            label.setFont(UiKit.font(Font.PLAIN, 12));
            label.setForeground(UiKit.TEXT);
            return label;
        }

        private static <T extends JComponent> T styledInput(T field) {
            field.setFont(UiKit.font(Font.PLAIN, 13));
            if (field instanceof JTextField || field instanceof JTextArea) {
                field.setBorder(UiKit.inputBorder());
            }
            return field;
        }

        private JPanel labeled(String label, boolean required, JComponent field) {
            JPanel p = new JPanel(new BorderLayout(0, 5));
            p.setOpaque(false);
            p.add(fieldLabel(label, required), BorderLayout.NORTH);
            p.add(field, BorderLayout.CENTER);
            return p;
        }

        private static JComboBox<String> timeCombo(String value) {
            java.util.List<String> times = new java.util.ArrayList<>();
            for (LocalTime t = LocalTime.of(5, 0); !t.isAfter(LocalTime.of(21, 0)); t = t.plusMinutes(30)) {
                times.add(t.format(CLOCK));
                if (t.equals(LocalTime.of(21, 0))) break;
            }
            JComboBox<String> combo = new JComboBox<>(times.toArray(new String[0]));
            combo.setEditable(true);
            combo.setSelectedItem(value);
            combo.setFont(UiKit.font(Font.PLAIN, 13));
            return combo;
        }

        /** Add Activity / Edit Activity form, laid out like the design. */
        private void showActivityForm(String[] existing, LocalDate defaultDate) {
            boolean editing = existing != null;
            String[] a = editing ? existing : new String[ACT_LEN];
            LocalDate date = editing ? parseAppointmentDate(a[ACT_DATE]) : (defaultDate == null ? LocalDate.now() : defaultDate);
            if (date == null) date = LocalDate.now();

            JDialog dialog = newCalendarDialog(editing ? "Edit Activity" : "Add Activity");
            JPanel form = new JPanel(new GridBagLayout());
            form.setBackground(Color.WHITE);
            form.setBorder(BorderFactory.createEmptyBorder(18, 20, 10, 20));
            GridBagConstraints c = new GridBagConstraints();
            c.fill = GridBagConstraints.HORIZONTAL;
            c.weightx = 1;
            c.insets = new Insets(0, 0, 12, 0);

            JComboBox<String> categoryCombo = styledInput(new JComboBox<>(ACTIVITY_CATEGORIES));
            categoryCombo.setSelectedItem(editing ? a[ACT_CATEGORY] : "Holy Mass");
            JComboBox<String> statusCombo = styledInput(new JComboBox<>(new String[] {"Active", "Cancelled"}));
            statusCombo.setSelectedItem(editing && isCancelledActivity(a) ? "Cancelled" : "Active");
            UiKit.HintTextField titleField = styledInput(new UiKit.HintTextField("Activity title"));
            titleField.setText(editing ? a[ACT_TITLE] : "");
            JTextField dateField = styledInput(new JTextField(date.format(US_DATE)));
            JComboBox<String> startCombo = timeCombo(editing && parseClock(a[ACT_START]) != null ? parseClock(a[ACT_START]).format(CLOCK) : "8:00 AM");
            JComboBox<String> endCombo = timeCombo(editing && parseClock(a[ACT_END]) != null ? parseClock(a[ACT_END]).format(CLOCK) : "9:00 AM");
            UiKit.ToggleSwitch allDayToggle = new UiKit.ToggleSwitch(editing && isOn(a[ACT_ALL_DAY]));
            UiKit.ToggleSwitch blockingToggle = new UiKit.ToggleSwitch(!editing || isOn(a[ACT_BLOCKING]));
            JTextField locationField = styledInput(new JTextField(editing ? rec(a, ACT_LOCATION) : DEFAULT_LOCATION));
            JTextArea notesArea = styledInput(new JTextArea(editing ? rec(a, ACT_NOTES) : "", 3, 30));
            notesArea.setLineWrap(true);
            notesArea.setWrapStyleWord(true);

            java.util.Set<String> chosenPriests = new java.util.HashSet<>();
            if (editing && a[ACT_PRIESTS] != null) {
                for (String p : a[ACT_PRIESTS].split(";")) {
                    if (!p.isBlank()) chosenPriests.add(p.trim());
                }
            }
            JPanel priestsPanel = new JPanel();
            priestsPanel.setOpaque(false);
            priestsPanel.setLayout(new BoxLayout(priestsPanel, BoxLayout.Y_AXIS));
            java.util.List<JCheckBox> priestBoxes = new java.util.ArrayList<>();
            java.util.LinkedHashSet<String> priestNames = new java.util.LinkedHashSet<>(java.util.Arrays.asList(PARISH_PRIESTS));
            priestNames.addAll(chosenPriests); // keep names saved earlier even if the list changes
            for (String name : priestNames) {
                JCheckBox box = new JCheckBox(name, chosenPriests.contains(name));
                box.setOpaque(false);
                box.setFont(UiKit.font(Font.PLAIN, 13));
                box.setForeground(UiKit.TEXT);
                priestBoxes.add(box);
                priestsPanel.add(box);
            }

            Runnable syncAllDay = () -> {
                startCombo.setEnabled(!allDayToggle.isSelected());
                endCombo.setEnabled(!allDayToggle.isSelected());
            };
            allDayToggle.addItemListener(e -> syncAllDay.run());
            syncAllDay.run();
            if (!editing) {
                categoryCombo.addActionListener(e -> {
                    String cat = (String) categoryCombo.getSelectedItem();
                    if ("Holiday".equals(cat) || "Closed Office Day".equals(cat)) {
                        allDayToggle.setSelected(true);
                    }
                    if ("Closed Office Day".equals(cat)) {
                        blockingToggle.setSelected(true);
                    }
                });
            }

            JPanel row1 = new JPanel(new GridLayout(1, 2, 14, 0));
            row1.setOpaque(false);
            row1.add(labeled("Category", true, categoryCombo));
            row1.add(labeled("Status", false, statusCombo));
            c.gridy = 0;
            form.add(row1, c);
            c.gridy++;
            form.add(labeled("Title", true, titleField), c);

            JPanel row3 = new JPanel(new GridLayout(1, 3, 14, 0));
            row3.setOpaque(false);
            row3.add(labeled("Date", true, dateField));
            row3.add(labeled("Start", true, startCombo));
            row3.add(labeled("End", true, endCombo));
            c.gridy++;
            form.add(row3, c);

            JPanel row4 = new JPanel(new GridLayout(1, 2, 14, 0));
            row4.setOpaque(false);
            row4.add(UiKit.toggleWithState(allDayToggle, "All-day"));
            JPanel blockingCell = new JPanel();
            blockingCell.setOpaque(false);
            blockingCell.setLayout(new BoxLayout(blockingCell, BoxLayout.Y_AXIS));
            JPanel blockingRow = UiKit.toggleWithState(blockingToggle, "Blocking");
            blockingRow.setAlignmentX(Component.LEFT_ALIGNMENT);
            JLabel blockingNote = UiKit.label("Prevents overlapping appointments", Font.PLAIN, 11, UiKit.MUTED);
            blockingNote.setBorder(BorderFactory.createEmptyBorder(0, 50, 0, 0));
            blockingNote.setAlignmentX(Component.LEFT_ALIGNMENT);
            blockingCell.add(blockingRow);
            blockingCell.add(blockingNote);
            row4.add(blockingCell);
            c.gridy++;
            form.add(row4, c);

            c.gridy++;
            form.add(labeled("Location", false, locationField), c);
            c.gridy++;
            form.add(labeled("Priest(s)", false, priestsPanel), c);
            c.gridy++;
            form.add(labeled("Notes", false, notesArea), c);
            JLabel error = UiKit.label(" ", Font.PLAIN, 12, UiKit.RED);
            c.gridy++;
            c.insets = new Insets(0, 0, 0, 0);
            form.add(error, c);

            JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            footer.setBackground(new Color(253, 250, 238));
            footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UiKit.BORDER),
                BorderFactory.createEmptyBorder(12, 20, 12, 20)));
            UiKit.RoundButton close = UiKit.outlineButton("Close");
            close.setForeground(UiKit.TEXT);
            UiKit.RoundButton save = UiKit.primaryButton(editing ? "Save Changes" : "Add to Calendar");
            close.addActionListener(e -> dialog.dispose());
            save.addActionListener(e -> {
                String title = titleField.getText().trim();
                LocalDate chosen = parseFlexibleDate(dateField.getText());
                boolean allDay = allDayToggle.isSelected();
                LocalTime start = parseClock(String.valueOf(startCombo.getEditor().getItem()));
                LocalTime end = parseClock(String.valueOf(endCombo.getEditor().getItem()));
                if (title.isEmpty()) {
                    error.setText("Title is required.");
                    titleField.requestFocusInWindow();
                    return;
                }
                if (chosen == null) {
                    error.setText("Enter the date as MM/DD/YYYY, e.g. " + LocalDate.now().format(US_DATE) + ".");
                    return;
                }
                if (!allDay && (start == null || end == null)) {
                    error.setText("Enter a start and end time, e.g. 8:00 AM.");
                    return;
                }
                if (!allDay && !end.isAfter(start)) {
                    error.setText("The end time must be after the start time.");
                    return;
                }
                String category = (String) categoryCombo.getSelectedItem();
                boolean active = "Active".equals(statusCombo.getSelectedItem());
                boolean blocks = blockingToggle.isSelected() || "Closed Office Day".equals(category);
                if (active && blocks) {
                    java.util.List<String[]> clashes = findOverlappingAppointments(chosen, start, end, allDay || "Closed Office Day".equals(category));
                    if (!clashes.isEmpty()) {
                        StringBuilder names = new StringBuilder();
                        for (String[] r : clashes) {
                            names.append("\n• ").append(r[0]).append(" — ").append(displayService(r[2]))
                                .append(rec(r, REC_APPROVED_TIME).isEmpty() ? "" : " at " + rec(r, REC_APPROVED_TIME));
                        }
                        int choice = JOptionPane.showConfirmDialog(dialog,
                            "This blocking activity overlaps approved appointments:" + names
                                + "\n\nThose appointments stay scheduled. Save anyway?",
                            "Overlapping appointments", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                        if (choice != JOptionPane.YES_OPTION) return;
                    }
                }
                java.util.List<String> priests = new java.util.ArrayList<>();
                for (JCheckBox box : priestBoxes) {
                    if (box.isSelected()) priests.add(box.getText());
                }
                a[ACT_DATE] = chosen.toString();
                a[ACT_CATEGORY] = category;
                a[ACT_TITLE] = title;
                a[ACT_STATUS] = active ? "Active" : "Cancelled";
                a[ACT_START] = allDay ? "" : start.format(CLOCK);
                a[ACT_END] = allDay ? "" : end.format(CLOCK);
                a[ACT_ALL_DAY] = flag(allDay);
                a[ACT_BLOCKING] = flag(blocks);
                a[ACT_LOCATION] = locationField.getText().trim();
                a[ACT_PRIESTS] = String.join("; ", priests);
                a[ACT_NOTES] = notesArea.getText().trim();
                if (!editing) {
                    calendarActivities.add(a);
                }
                saveCalendarActivities();
                displayedCalendarMonth = YearMonth.from(chosen);
                selectedCalendarDate = chosen;
                dialog.dispose();
                refreshCalendar();
                refreshDashboardData();
            });
            footer.add(close);
            footer.add(save);

            dialog.add(form, BorderLayout.CENTER);
            dialog.add(footer, BorderLayout.SOUTH);
            dialog.getRootPane().setDefaultButton(save);
            dialog.pack();
            dialog.setSize(Math.max(560, dialog.getWidth()), dialog.getHeight());
            dialog.setResizable(false);
            dialog.setLocationRelativeTo(this);
            dialog.setVisible(true);
        }

        private void showActivityDetails(String[] a) {
            JDialog dialog = newCalendarDialog(a[ACT_TITLE]);
            JPanel content = new JPanel(new BorderLayout(0, 12));
            content.setBackground(Color.WHITE);
            content.setBorder(BorderFactory.createEmptyBorder(18, 20, 12, 20));

            JPanel head = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
            head.setOpaque(false);
            JLabel title = UiKit.label(a[ACT_TITLE], Font.BOLD, 17, UiKit.TEXT);
            head.add(title);
            Color color = activityColor(a[ACT_CATEGORY]);
            head.add(UiKit.pill(a[ACT_CATEGORY], new Color(color.getRed(), color.getGreen(), color.getBlue(), 30), color, false));
            if (isCancelledActivity(a)) head.add(UiKit.statusPill("Cancelled"));
            content.add(head, BorderLayout.NORTH);

            LocalDate date = parseAppointmentDate(a[ACT_DATE]);
            String when = (date == null ? a[ACT_DATE] : date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.ENGLISH)))
                + (isOn(a[ACT_ALL_DAY]) ? " · All day" : " · " + rec(a, ACT_START) + " – " + rec(a, ACT_END));
            String[][] rows = {
                {"When", when},
                {"Blocking", isOn(a[ACT_BLOCKING]) || "Closed Office Day".equals(a[ACT_CATEGORY]) ? "Yes — no appointments can be approved at this time" : "No"},
                {"Location", rec(a, ACT_LOCATION).isEmpty() ? "—" : rec(a, ACT_LOCATION)},
                {"Priest(s)", rec(a, ACT_PRIESTS).isEmpty() ? "—" : rec(a, ACT_PRIESTS).replace("; ", "<br>")},
                {"Notes", rec(a, ACT_NOTES).isEmpty() ? "—" : UiKit.esc(rec(a, ACT_NOTES))},
            };
            JPanel grid = new JPanel(new GridBagLayout());
            grid.setOpaque(false);
            GridBagConstraints c = new GridBagConstraints();
            c.anchor = GridBagConstraints.NORTHWEST;
            c.insets = new Insets(0, 0, 8, 16);
            for (int i = 0; i < rows.length; i++) {
                c.gridy = i;
                c.gridx = 0;
                c.weightx = 0;
                grid.add(UiKit.label(rows[i][0], Font.PLAIN, 12, UiKit.MUTED), c);
                c.gridx = 1;
                c.weightx = 1;
                JLabel value = new JLabel("<html><div style='width:320px'>" + rows[i][1] + "</div></html>");
                value.setFont(UiKit.font(Font.PLAIN, 13));
                value.setForeground(UiKit.TEXT);
                grid.add(value, c);
            }
            content.add(grid, BorderLayout.CENTER);

            JPanel footer = new JPanel(new BorderLayout());
            footer.setBackground(new Color(253, 250, 238));
            footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UiKit.BORDER),
                BorderFactory.createEmptyBorder(12, 20, 12, 20)));
            JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            left.setOpaque(false);
            if (!"STAFF".equals(currentRole)) {
                JButton delete = UiKit.linkButton("Delete activity");
                delete.setForeground(UiKit.RED);
                delete.addActionListener(e -> {
                    int choice = JOptionPane.showConfirmDialog(dialog, "Delete \"" + a[ACT_TITLE] + "\" permanently?\nTo keep a record of it, cancel it instead.",
                        "Delete activity", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                    if (choice != JOptionPane.YES_OPTION) return;
                    calendarActivities.remove(a);
                    saveCalendarActivities();
                    dialog.dispose();
                    refreshCalendar();
                    refreshDashboardData();
                });
                left.add(delete);
            }
            footer.add(left, BorderLayout.WEST);
            JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            right.setOpaque(false);
            UiKit.RoundButton close = UiKit.outlineButton("Close");
            close.setForeground(UiKit.TEXT);
            close.addActionListener(e -> dialog.dispose());
            boolean cancelled = isCancelledActivity(a);
            UiKit.RoundButton toggle = cancelled ? UiKit.outlineButton("Restore") : UiKit.dangerButton("Cancel Activity");
            toggle.addActionListener(e -> {
                a[ACT_STATUS] = cancelled ? "Active" : "Cancelled";
                saveCalendarActivities();
                dialog.dispose();
                refreshCalendar();
                refreshDashboardData();
            });
            UiKit.RoundButton edit = UiKit.primaryButton("Edit");
            edit.addActionListener(e -> {
                dialog.dispose();
                showActivityForm(a, null);
            });
            right.add(close);
            right.add(toggle);
            right.add(edit);
            footer.add(right, BorderLayout.EAST);

            dialog.add(content, BorderLayout.CENTER);
            dialog.add(footer, BorderLayout.SOUTH);
            dialog.pack();
            dialog.setResizable(false);
            dialog.setLocationRelativeTo(this);
            dialog.setVisible(true);
        }

        /** "+N more" in a crowded day: list everything on that day. */
        private void showDayEvents(LocalDate date) {
            JDialog dialog = newCalendarDialog(date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.ENGLISH)));
            JPanel list = new JPanel();
            list.setBackground(Color.WHITE);
            list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
            list.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
            JLabel heading = UiKit.label(dialog.getTitle(), Font.BOLD, 16, UiKit.TEXT);
            heading.setAlignmentX(Component.LEFT_ALIGNMENT);
            list.add(heading);
            list.add(Box.createVerticalStrut(10));
            for (JComponent event : eventsForDay(date)) {
                event.setPreferredSize(new Dimension(380, 22));
                event.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
                event.addMouseListener(new java.awt.event.MouseAdapter() {
                    @Override
                    public void mouseClicked(java.awt.event.MouseEvent e) {
                        dialog.dispose();
                    }
                });
                list.add(event);
                list.add(Box.createVerticalStrut(5));
            }
            dialog.add(list, BorderLayout.CENTER);
            dialog.pack();
            dialog.setResizable(false);
            dialog.setLocationRelativeTo(this);
            dialog.setVisible(true);
        }

        // ---- Database ----

        private void ensureCalendarColumns() {
            String[] columns = {
                "status VARCHAR(20) DEFAULT 'Active'",
                "start_time VARCHAR(20)",
                "end_time VARCHAR(20)",
                "all_day VARCHAR(1) DEFAULT '0'",
                "blocking VARCHAR(1) DEFAULT '0'",
                "location VARCHAR(255)",
                "priests VARCHAR(500)",
                "notes TEXT"
            };
            try (Connection conn = DatabaseManager.getConnection();
                 Statement stmt = conn.createStatement()) {
                for (String column : columns) {
                    stmt.executeUpdate("ALTER TABLE " + Login.CALENDAR_ACTIVITIES_FILE + " ADD COLUMN IF NOT EXISTS " + column);
                }
            } catch (SQLException e) {
                Login.showStyledMessageDialog(this, "Unable to update the calendar table for the new activity fields.", "Database Error", JOptionPane.ERROR_MESSAGE);
            }
        }

        private java.util.List<String[]> queryCalendarActivities() throws SQLException {
            java.util.List<String[]> rows = new java.util.ArrayList<>();
            String sql = "SELECT " + ACTIVITY_COLUMNS + " FROM " + Login.CALENDAR_ACTIVITIES_FILE + " ORDER BY id";
            try (Connection conn = DatabaseManager.getConnection();
                 Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery(sql)) {
                while (rs.next()) {
                    String[] a = new String[ACT_LEN];
                    for (int i = 0; i < ACT_LEN; i++) {
                        String v = rs.getString(i + 1);
                        a[i] = v == null ? "" : v;
                    }
                    if (a[ACT_STATUS].isEmpty()) a[ACT_STATUS] = "Active";
                    rows.add(a);
                }
            }
            return rows;
        }

        private void loadCalendarActivities() {
            calendarActivities.clear();
            try {
                calendarActivities.addAll(queryCalendarActivities());
            } catch (SQLException e) {
                Login.showStyledMessageDialog(this, "Unable to read saved calendar activities from the database.", "Database Error", JOptionPane.ERROR_MESSAGE);
            }
        }

        private void saveCalendarActivities() {
            // Mirrors the old "rewrite everything" behavior.
            String delete = "DELETE FROM " + Login.CALENDAR_ACTIVITIES_FILE;
            String insert = "INSERT INTO " + Login.CALENDAR_ACTIVITIES_FILE + " (" + ACTIVITY_COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
            try (Connection conn = DatabaseManager.getConnection()) {
                conn.setAutoCommit(false);
                try (Statement stmt = conn.createStatement()) {
                    stmt.executeUpdate(delete);
                }
                try (PreparedStatement ps = conn.prepareStatement(insert)) {
                    for (String[] activity : calendarActivities) {
                        for (int i = 0; i < ACT_LEN; i++) {
                            ps.setString(i + 1, activity[i] == null ? "" : activity[i]);
                        }
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
                conn.commit();
                AuditLogView.record(currentDisplayName, "Calendar Activities Updated", "Calendar", "", "", calendarActivities.size() + " activity records saved.");
            } catch (SQLException e) {
                Login.showStyledMessageDialog(this, "Unable to save calendar activities to the database.", "Database Error", JOptionPane.ERROR_MESSAGE);
            }
        }

        private void saveSelectedAppointmentSchedule() {
            if (appointmentBeingScheduled == null || selectedCalendarDate == null) {
                Login.showStyledMessageDialog(this, "Choose an appointment and date first.", "Schedule Appointment", JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (selectedCalendarDate.isBefore(LocalDate.now())) {
                Login.showStyledMessageDialog(this, "Appointments cannot be scheduled on a date that has already passed.", "Schedule Appointment", JOptionPane.WARNING_MESSAGE);
                return;
            }
            LocalTime chosenTime = parseClock(String.valueOf(calendarTimeCombo.getSelectedItem()));
            String[] blocker = findBlockingActivity(selectedCalendarDate, chosenTime);
            if (blocker != null) {
                String reason = "Closed Office Day".equals(blocker[ACT_CATEGORY])
                    ? "The parish office is closed on that day (" + blocker[ACT_TITLE] + ")."
                    : "\"" + activityLabel(blocker) + "\" is a blocking activity at that time.";
                Login.showStyledMessageDialog(this, reason + "\nPick another date or time.", "Schedule Appointment", JOptionPane.WARNING_MESSAGE);
                return;
            }
            appointmentBeingScheduled[4] = selectedCalendarDate.toString();
            appointmentBeingScheduled[REC_APPROVED_TIME] = String.valueOf(calendarTimeCombo.getSelectedItem());
            appointmentBeingScheduled[5] = "Scheduled";
            String reference = appointmentBeingScheduled[0];
            appointmentBeingScheduled = null;
            calendarSchedulePanel.setVisible(false);
            saveAppointmentsToFile();
            renderAppointmentRows();
            refreshCalendar();
            openRequestDetail(reference);
            Login.showStyledMessageDialog(this, reference + " was scheduled successfully.", "Schedule Saved", JOptionPane.INFORMATION_MESSAGE);
        }

        private String normalizeReportService(String service) {
            if (service == null || service.isBlank()) {
                return "No Record";
            }
            if (service.equalsIgnoreCase("Baptism") || service.equalsIgnoreCase("Baptismal")) {
                return "Baptism";
            }
            if (service.equalsIgnoreCase("Marriage") || service.equalsIgnoreCase("Matrimony")) {
                return "Marriage";
            }
            if (service.equalsIgnoreCase("Burial") || service.equalsIgnoreCase("Burial/Death")) {
                return "Burial";
            }
            return service;
        }

        private Object[][] createReportRows() {
            java.util.Map<String, int[]> counts = new java.util.LinkedHashMap<>();
            for (String[] record : appointmentRecords) {
                if (record.length <= 5) {
                    continue;
                }
                String service = normalizeReportService(record[2]);
                int[] serviceCounts = counts.computeIfAbsent(service, key -> new int[4]);
                serviceCounts[0]++;
                if ("Completed".equalsIgnoreCase(record[5])) {
                    serviceCounts[1]++;
                } else if ("Pending".equalsIgnoreCase(record[5])) {
                    serviceCounts[2]++;
                } else if ("Cancelled".equalsIgnoreCase(record[5])) {
                    serviceCounts[3]++;
                }
            }

            Object[][] rows = new Object[counts.size()][5];
            int rowIndex = 0;
            for (java.util.Map.Entry<String, int[]> entry : counts.entrySet()) {
                int[] serviceCounts = entry.getValue();
                rows[rowIndex++] = new Object[] {
                    entry.getKey(), serviceCounts[0], serviceCounts[1], serviceCounts[2], serviceCounts[3]
                };
            }
            return rows;
        }

        private void refreshReportsData() {
            if (reportsCardsPanel == null || reportsStatusChartPanel == null || reportsTableModel == null) {
                return;
            }

            int totalRequests = appointmentRecords.size();
            int completedRequests = countAppointmentsWithStatus("Completed");
            int pendingRequests = countAppointmentsWithStatus("Pending");
            int completionRate = totalRequests == 0 ? 0 : (completedRequests * 100) / totalRequests;

            reportsCardsPanel.removeAll();
            reportsCardsPanel.add(createMetricCard("Total Requests", String.valueOf(totalRequests), "Overall", new Color(234, 179, 8)));
            reportsCardsPanel.add(createMetricCard("Completed", String.valueOf(completedRequests), "Closed", new Color(34, 197, 94)));
            reportsCardsPanel.add(createMetricCard("Pending", String.valueOf(pendingRequests), "In review", new Color(245, 158, 11)));
            reportsCardsPanel.add(createMetricCard("Completion Rate", completionRate + "%", "Across all requests", new Color(59, 130, 246)));

            String[] statusLabels = {"Completed", "Pending", "Scheduled", "Cancelled"};
            int[] statusValues = {
                countAppointmentsWithStatus("Completed"),
                countAppointmentsWithStatus("Pending"),
                countAppointmentsWithStatus("Scheduled"),
                countAppointmentsWithStatus("Cancelled")
            };
            Color[] statusColors = {new Color(34, 197, 94), new Color(245, 158, 11), new Color(59, 130, 246), new Color(239, 68, 68)};
            reportsServiceChartPanel.removeAll();
            reportsServiceChartPanel.add(createRequestsChartPanel(), BorderLayout.CENTER);
            reportsStatusChartPanel.removeAll();
            reportsStatusChartPanel.add(createValueBarChart("Requests by Status", statusLabels, statusValues, statusColors), BorderLayout.CENTER);

            reportsTableModel.setDataVector(createReportRows(), new String[] {"Sacrament/Service", "Total", "Completed", "Pending", "Cancelled"});
            reportsCardsPanel.revalidate();
            reportsCardsPanel.repaint();
            reportsServiceChartPanel.revalidate();
            reportsServiceChartPanel.repaint();
            reportsStatusChartPanel.revalidate();
            reportsStatusChartPanel.repaint();
        }

        private JPanel buildReportsModule() {
            JPanel root = new JPanel(new BorderLayout(18, 18));
            root.setBackground(UiKit.BG);
            root.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));

            reportsCardsPanel = new JPanel(new GridLayout(1, 4, 16, 0));
            reportsCardsPanel.setOpaque(false);
            root.add(reportsCardsPanel, BorderLayout.NORTH);

            JPanel charts = new JPanel(new GridLayout(1, 2, 18, 0));
            charts.setOpaque(false);
            reportsServiceChartPanel = new JPanel(new BorderLayout());
            reportsServiceChartPanel.setOpaque(false);
            charts.add(reportsServiceChartPanel);
            reportsStatusChartPanel = new JPanel(new BorderLayout());
            reportsStatusChartPanel.setOpaque(false);
            charts.add(reportsStatusChartPanel);
            root.add(charts, BorderLayout.CENTER);

            JPanel tablePanel = new JPanel(new BorderLayout());
            tablePanel.setBackground(new Color(255, 255, 255));
            tablePanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(226, 232, 240), 1),
                BorderFactory.createEmptyBorder(16, 16, 16, 16)
            ));
            reportsTableModel = new DefaultTableModel(createReportRows(), new String[] {"Sacrament/Service", "Total", "Completed", "Pending", "Cancelled"});
            JTable reportTable = new JTable(reportsTableModel);
            reportTable.setRowHeight(28);
            tablePanel.add(new JScrollPane(reportTable), BorderLayout.CENTER);
            root.add(tablePanel, BorderLayout.SOUTH);
            refreshReportsData();
            return root;
        }

        // ---- Staff Accounts: accounts are never deleted; Deactivate removes access ----

        private static final double[] ACCOUNT_COLUMN_WEIGHTS = {1.15, 1.2, 0.95, 1.5, 1.35, 0.9, 1.4, 2.35};
        private JPanel accountRowsPanel;
        private UiKit.HintTextField accountSearchField;

        private JPanel buildAccountsModule() {
            JPanel root = new JPanel(new BorderLayout(0, 18));
            root.setOpaque(false);

            JPanel header = new JPanel(new BorderLayout(16, 0));
            header.setOpaque(false);
            JPanel titles = new JPanel();
            titles.setOpaque(false);
            titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
            titles.add(UiKit.label("Staff Accounts", Font.BOLD, 26, UiKit.TEXT));
            titles.add(Box.createVerticalStrut(4));
            titles.add(UiKit.label("Accounts are never deleted. Deactivate to remove access.", Font.PLAIN, 13, UiKit.MUTED));
            header.add(titles, BorderLayout.CENTER);

            JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
            tools.setOpaque(false);
            accountSearchField = new UiKit.HintTextField("Search name, username, Employee ID");
            accountSearchField.setFont(UiKit.font(Font.PLAIN, 13));
            accountSearchField.setBorder(UiKit.inputBorder());
            accountSearchField.setPreferredSize(new Dimension(240, 44));
            accountSearchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                public void insertUpdate(javax.swing.event.DocumentEvent e) { refreshAccountsTable(); }
                public void removeUpdate(javax.swing.event.DocumentEvent e) { refreshAccountsTable(); }
                public void changedUpdate(javax.swing.event.DocumentEvent e) { refreshAccountsTable(); }
            });
            UiKit.RoundButton create = UiKit.primaryButton("+ Create Account");
            create.setPreferredSize(new Dimension(create.getPreferredSize().width, 44));
            create.addActionListener(e -> showAccountForm(null));
            tools.add(accountSearchField);
            tools.add(create);
            JPanel toolsHolder = new JPanel(new BorderLayout());
            toolsHolder.setOpaque(false);
            toolsHolder.add(tools, BorderLayout.NORTH);
            header.add(toolsHolder, BorderLayout.EAST);
            root.add(header, BorderLayout.NORTH);

            UiKit.RoundedPanel table = new UiKit.RoundedPanel(new BorderLayout(), Color.WHITE, UiKit.BORDER, 12);
            JPanel headRow = new JPanel(new UiKit.ColumnsLayout(12, ACCOUNT_COLUMN_WEIGHTS)) {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(new Color(253, 247, 228));
                    g2.fillRoundRect(1, 1, getWidth() - 2, getHeight() + 12, 12, 12);
                    g2.setColor(UiKit.BORDER);
                    g2.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
                    g2.dispose();
                }
            };
            headRow.setOpaque(false);
            headRow.setBorder(BorderFactory.createEmptyBorder(13, 16, 13, 16));
            for (String h : new String[] {"Employee ID", "Full Name", "Username", "Position", "Role", "Status", "Last Login", ""}) {
                headRow.add(UiKit.label(h, Font.BOLD, 13, UiKit.TEXT));
            }
            table.add(headRow, BorderLayout.NORTH);
            accountRowsPanel = new JPanel();
            accountRowsPanel.setLayout(new BoxLayout(accountRowsPanel, BoxLayout.Y_AXIS));
            accountRowsPanel.setOpaque(false);
            table.add(accountRowsPanel, BorderLayout.CENTER);

            JPanel listArea = new JPanel(new BorderLayout(0, 12));
            listArea.setOpaque(false);
            listArea.add(table, BorderLayout.NORTH);
            listArea.add(UiKit.label("The Superadmin is a designated Admin account and is not assignable from this screen.",
                Font.PLAIN, 12, UiKit.GOLD_TEXT), BorderLayout.CENTER);
            UiKit.ScrollBody body = new UiKit.ScrollBody(new BorderLayout());
            body.setOpaque(false);
            body.add(listArea, BorderLayout.NORTH);
            JScrollPane scroll = UiKit.plainScroll(body);
            scroll.setOpaque(false);
            scroll.getViewport().setOpaque(false);
            root.add(scroll, BorderLayout.CENTER);

            refreshAccountsTable();
            return root;
        }

        /** Super Admin first, then Admins, then Staff; by Employee ID within each. */
        private static int accountRank(Login.UserAccount a) {
            return "SUPER_ADMIN".equals(a.role) ? 0 : "ADMIN".equals(a.role) ? 1 : 2;
        }

        private void refreshAccountsTable() {
            if (accountRowsPanel == null) return;
            String keyword = accountSearchField.getText().trim().toLowerCase(Locale.ROOT);
            java.util.List<Login.UserAccount> list = new java.util.ArrayList<>();
            for (Login.UserAccount a : Login.users.values()) {
                if (!keyword.isEmpty()) {
                    String text = String.join(" ", a.employeeId, a.fullName, a.email, "@" + a.email, a.position).toLowerCase(Locale.ROOT);
                    if (!text.contains(keyword)) continue;
                }
                list.add(a);
            }
            list.sort((a, b) -> {
                int rank = Integer.compare(accountRank(a), accountRank(b));
                return rank != 0 ? rank : a.employeeId.compareToIgnoreCase(b.employeeId);
            });
            java.util.Map<String, LocalDateTime> logins = Login.lastLogins();
            accountRowsPanel.removeAll();
            for (int i = 0; i < list.size(); i++) {
                accountRowsPanel.add(createAccountRow(list.get(i), logins.get(list.get(i).email), i == 0));
            }
            if (list.isEmpty()) {
                JLabel empty = UiKit.label("No accounts match the search.", Font.PLAIN, 13, UiKit.MUTED);
                empty.setBorder(BorderFactory.createEmptyBorder(22, 18, 22, 18));
                empty.setAlignmentX(Component.LEFT_ALIGNMENT);
                accountRowsPanel.add(empty);
            }
            accountRowsPanel.revalidate();
            accountRowsPanel.repaint();
        }

        private JPanel createAccountRow(Login.UserAccount a, LocalDateTime lastLogin, boolean first) {
            boolean active = a.isActive();
            boolean self = a.email.equals(currentUsername);
            Color text = active ? UiKit.TEXT : new Color(120, 110, 90);
            JPanel row = new JPanel(new UiKit.ColumnsLayout(12, ACCOUNT_COLUMN_WEIGHTS));
            row.setOpaque(false);
            row.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(first ? 0 : 1, 0, 0, 0, new Color(241, 234, 214)),
                BorderFactory.createEmptyBorder(15, 16, 15, 16)));
            row.setAlignmentX(Component.LEFT_ALIGNMENT);
            row.add(UiKit.label(a.employeeId.isBlank() ? "—" : a.employeeId, Font.PLAIN, 13, text));
            JLabel name = new JLabel("<html><b>" + UiKit.esc(a.displayName()) + "</b>"
                + (self ? " <font color='#8A6A14' size='-1'>(you)</font>" : "") + "</html>");
            name.setFont(UiKit.font(Font.PLAIN, 14));
            name.setForeground(text);
            row.add(name);
            row.add(UiKit.label("@" + a.email, Font.PLAIN, 13, text));
            row.add(wrappingLabel(a.position.isBlank() ? "—" : a.position, Font.PLAIN, 13, 26));
            JPanel roles = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
            roles.setOpaque(false);
            roles.add(UiKit.roleTag("STAFF".equals(a.role) ? "Staff" : "Admin", false));
            if ("SUPER_ADMIN".equals(a.role)) roles.add(UiKit.roleTag("Superadmin", true));
            row.add(roles);
            row.add(wrapLeft(UiKit.statusPill(active ? "Active" : "Inactive")));
            row.add(UiKit.label(lastLogin == null ? "Never"
                : lastLogin.format(DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a", Locale.ENGLISH)), Font.PLAIN, 13, text));

            JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
            actions.setOpaque(false);
            JButton edit = UiKit.linkButton("Edit");
            edit.addActionListener(e -> {
                if (!isProtectedSuperAdmin(a)) showAccountForm(a);
            });
            JButton reset = UiKit.linkButton("Reset Password");
            reset.addActionListener(e -> {
                if (!isProtectedSuperAdmin(a)) showResetPasswordMenu(reset);
            });
            JButton toggle = UiKit.linkButton(active ? "Deactivate" : "Activate");
            if (active && !self) toggle.setForeground(UiKit.RED);
            toggle.addActionListener(e -> toggleAccountStatus(a));
            // An Admin can see the Super Admin but not manage it: links greyed (clicking explains why).
            boolean locked = "SUPER_ADMIN".equals(a.role) && !isSuperAdminLoggedIn;
            for (JButton b : new JButton[] {edit, reset, toggle}) {
                b.setFont(UiKit.font(Font.BOLD, 13));
                if (locked) {
                    b.setForeground(new Color(180, 170, 145));
                    b.setToolTipText("Only the Super Admin can manage this account.");
                }
                if (actions.getComponentCount() > 0) actions.add(UiKit.label("·", Font.BOLD, 13, UiKit.MUTED));
                actions.add(b);
            }
            row.add(actions);
            return row;
        }

        /** "Reset Password": the same registration-password options as the System Settings menu. */
        private void showResetPasswordMenu(JComponent anchor) {
            JPopupMenu menu = new JPopupMenu();
            if (isSuperAdminLoggedIn) {
                JMenuItem change = new JMenuItem("Change Registration Password");
                change.addActionListener(e -> onChangeRegistrationPassword.run());
                menu.add(change);
            }
            JMenuItem forget = new JMenuItem("Forget Password");
            forget.addActionListener(e -> onForgetRegistrationPassword.run());
            menu.add(forget);
            menu.show(anchor, 0, anchor.getHeight());
        }

        private void toggleAccountStatus(Login.UserAccount a) {
            if (isProtectedSuperAdmin(a)) return;
            boolean deactivate = a.isActive();
            if (deactivate && a.email.equals(currentUsername)) {
                Login.showStyledMessageDialog(this, "You can't deactivate the account you're signed in with.", "Staff Accounts", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            String question = deactivate
                ? "Deactivate " + a.displayName() + " (@" + a.email + ")?\nThey won't be able to sign in. The account and its history are kept, and it can be activated again."
                : "Activate " + a.displayName() + " (@" + a.email + ")?\nThey will be able to sign in again.";
            if (Login.showStyledConfirmDialog(this, question, deactivate ? "Deactivate Account" : "Activate Account") != JOptionPane.YES_OPTION) {
                return;
            }
            String previous = a.status;
            a.status = deactivate ? "Inactive" : "Active";
            if (!Login.saveUser(a, currentDisplayName, deactivate ? "Account Deactivated" : "Account Activated")) {
                a.status = previous;
                return;
            }
            refreshAccountsTable();
            showToast("@" + a.email + (deactivate ? " deactivated." : " activated."));
        }

        /** Create Account (existing == null) or Edit. */
        private void showAccountForm(Login.UserAccount existing) {
            boolean creating = existing == null;
            boolean superAdminRow = !creating && "SUPER_ADMIN".equals(existing.role);
            boolean self = !creating && existing.email.equals(currentUsername);
            JDialog d = overlayDialog(SwingUtilities.getWindowAncestor(this),
                creating ? "Create Account" : "Edit " + existing.displayName(), Color.WHITE);

            JTextField employeeId = styledInput(new JTextField(creating ? Login.nextEmployeeId() : existing.employeeId));
            JTextField fullName = styledInput(new JTextField(creating ? "" : existing.fullName));
            JTextField username = styledInput(new JTextField(creating ? "" : existing.email));
            UiKit.HintTextField position = styledInput(new UiKit.HintTextField("e.g. Parish Secretary"));
            if (!creating) position.setText(existing.position);
            JComboBox<String> role = styledInput(new JComboBox<>(new String[] {"Staff", "Admin"}));
            role.setSelectedItem(creating || "STAFF".equals(existing.role) ? "Staff" : "Admin");
            // The Super Admin stays Super Admin, and nobody changes their own role while signed in.
            role.setEnabled(!superAdminRow && !self);
            JTextField status = styledInput(new JTextField(creating ? "Active" : (existing.isActive() ? "Active" : "Inactive")));
            status.setEditable(false);
            status.setBackground(new Color(253, 250, 238));
            for (JComponent field : new JComponent[] {employeeId, fullName, username, position, role, status}) {
                field.setPreferredSize(new Dimension(250, 44));
            }

            JPanel grid = new JPanel(new GridLayout(3, 2, 16, 14));
            grid.setOpaque(false);
            grid.add(labeled("Employee ID", true, employeeId));
            grid.add(labeled("Full Name", true, fullName));
            grid.add(labeled("Username", true, username));
            grid.add(labeled("Position", true, position));
            grid.add(labeled("Role", true, role));
            grid.add(labeled("Status", false, status));

            JPanel body = new JPanel(new BorderLayout(0, 14));
            body.setOpaque(false);
            body.setBorder(BorderFactory.createEmptyBorder(18, 22, 16, 22));
            body.add(grid, BorderLayout.NORTH);
            JPanel bottom = new JPanel(new BorderLayout(0, 8));
            bottom.setOpaque(false);
            if (creating) {
                bottom.add(previewBanner("ⓘ  A one-time temporary password is generated and shown to you once, to hand to the user privately. "
                    + "It is never shown again or recorded in the Activity Log.", new Color(255, 251, 235), new Color(120, 90, 20), 440), BorderLayout.NORTH);
            } else if (superAdminRow) {
                bottom.add(previewBanner("ⓘ  The Superadmin keeps the Admin role. It is not assignable from this screen.",
                    new Color(255, 251, 235), new Color(120, 90, 20), 440), BorderLayout.NORTH);
            }
            JLabel error = UiKit.label(" ", Font.PLAIN, 12, UiKit.RED);
            bottom.add(error, BorderLayout.SOUTH);
            body.add(bottom, BorderLayout.CENTER);

            UiKit.RoundButton cancel = UiKit.outlineButton("Cancel");
            cancel.setForeground(UiKit.TEXT);
            cancel.addActionListener(e -> d.dispose());
            UiKit.RoundButton save = UiKit.primaryButton(creating ? "Create Account" : "Save Changes");
            save.addActionListener(e -> {
                String id = employeeId.getText().trim();
                String name = fullName.getText().trim();
                String user = username.getText().trim();
                String pos = position.getText().trim();
                if (id.isEmpty() || name.isEmpty() || user.isEmpty() || pos.isEmpty()) {
                    error.setText("Fill in Employee ID, Full Name, Username and Position.");
                    return;
                }
                if (!user.matches("[A-Za-z0-9._-]+")) {
                    error.setText("Username: letters, numbers, dot, dash or underscore only (no spaces).");
                    return;
                }
                for (Login.UserAccount other : Login.users.values()) {
                    if (other == existing) continue;
                    if (other.email.equalsIgnoreCase(user)) {
                        error.setText("The username @" + user + " is already taken.");
                        return;
                    }
                    if (other.employeeId.equalsIgnoreCase(id)) {
                        error.setText("Employee ID " + id + " already belongs to " + other.displayName() + ".");
                        return;
                    }
                }
                String newRole = superAdminRow ? "SUPER_ADMIN" : "Admin".equals(role.getSelectedItem()) ? "ADMIN" : "STAFF";
                if (creating) {
                    String temporary = temporaryPassword();
                    Login.UserAccount account = new Login.UserAccount(user, temporary, newRole);
                    account.employeeId = id;
                    account.fullName = name;
                    account.position = pos;
                    account.status = "Active";
                    account.mustChangePassword = true;
                    if (!Login.saveUser(account, currentDisplayName, "Account Created")) return;
                    Login.users.put(user, account);
                    d.dispose();
                    refreshAccountsTable();
                    refreshDashboardData();
                    showTemporaryPassword(account, temporary);
                } else {
                    String oldUsername = existing.email;
                    String[] before = {existing.employeeId, existing.fullName, existing.email, existing.position, existing.role};
                    existing.employeeId = id;
                    existing.fullName = name;
                    existing.email = user;
                    existing.position = pos;
                    existing.role = newRole;
                    boolean ok = user.equals(oldUsername) ? Login.saveUser(existing, currentDisplayName, "Account Updated") : Login.renameUser(oldUsername, existing);
                    if (!ok) {
                        existing.employeeId = before[0];
                        existing.fullName = before[1];
                        existing.email = before[2];
                        existing.position = before[3];
                        existing.role = before[4];
                        return;
                    }
                    if (!user.equals(oldUsername)) {
                        AuditLogView.record(currentDisplayName, "Account Renamed", "Staff Accounts", existing.displayName(), existing.employeeId,
                            "Username changed from @" + oldUsername + " to @" + user + ".");
                        Login.users.remove(oldUsername);
                        Login.users.put(user, existing);
                    }
                    if (self) {
                        // Keep the sidebar ("Signed in as") and the stamps on new records in step.
                        currentUsername = existing.email;
                        currentDisplayName = existing.displayName();
                        userRoleLabel.setText(existing.displayName());
                        userEmailLabel.setText("@" + existing.email);
                    }
                    d.dispose();
                    refreshAccountsTable();
                    refreshDashboardData();
                    showToast(existing.displayName() + " saved.");
                }
            });
            d.add(body, BorderLayout.CENTER);
            d.add(overlayFooter(cancel, save), BorderLayout.SOUTH);
            d.getRootPane().setDefaultButton(save);
            d.pack();
            d.setLocationRelativeTo(SwingUtilities.getWindowAncestor(this));
            SwingUtilities.invokeLater((creating ? fullName : employeeId)::requestFocusInWindow);
            d.setVisible(true);
        }

        /** 10 characters, without look-alikes (0/O, 1/l/I). */
        private static String temporaryPassword() {
            String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
            java.security.SecureRandom random = new java.security.SecureRandom();
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < 10; i++) out.append(alphabet.charAt(random.nextInt(alphabet.length())));
            return out.toString();
        }

        /** Shown once, right after the account is created. */
        private void showTemporaryPassword(Login.UserAccount account, String temporary) {
            JDialog d = overlayDialog(SwingUtilities.getWindowAncestor(this), "Account Created", Color.WHITE);
            JPanel body = new JPanel(new BorderLayout(0, 14));
            body.setOpaque(false);
            body.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));
            JLabel message = new JLabel("<html><div style='width:400px'>Give this temporary password to <b>"
                + UiKit.esc(account.displayName()) + "</b> (@" + UiKit.esc(account.email) + ") privately. "
                + "They will choose their own password the first time they sign in.<br><br>"
                + "This is the only time it is shown.</div></html>");
            message.setFont(UiKit.font(Font.PLAIN, 14));
            message.setForeground(UiKit.TEXT);
            body.add(message, BorderLayout.NORTH);
            UiKit.RoundedPanel box = new UiKit.RoundedPanel(new FlowLayout(FlowLayout.CENTER, 0, 0), new Color(253, 247, 228), UiKit.BORDER, 10);
            box.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
            JLabel code = new JLabel(temporary);
            code.setFont(new Font(Font.MONOSPACED, Font.BOLD, 24));
            code.setForeground(UiKit.TEXT);
            box.add(code);
            body.add(box, BorderLayout.CENTER);
            UiKit.RoundButton copy = UiKit.outlineButton("Copy");
            copy.setForeground(UiKit.TEXT);
            copy.addActionListener(e -> {
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(temporary), null);
                copy.setText("Copied");
            });
            UiKit.RoundButton done = UiKit.primaryButton("Done");
            done.addActionListener(e -> d.dispose());
            d.add(body, BorderLayout.CENTER);
            d.add(overlayFooter(copy, done), BorderLayout.SOUTH);
            d.pack();
            d.setLocationRelativeTo(SwingUtilities.getWindowAncestor(this));
            d.setVisible(true);
        }

        void setUser(Login.UserAccount account) {
            currentRole = account.role == null ? "" : account.role.trim().toUpperCase(Locale.ROOT);
            currentUsername = account.email;
            currentDisplayName = account.displayName();
            boolean isSuperAdmin = "SUPER_ADMIN".equals(currentRole);
            boolean isStaff = "STAFF".equals(currentRole);
            isSuperAdminLoggedIn = isSuperAdmin;

            userRoleLabel.setText(account.displayName());
            userEmailLabel.setText("@" + account.email);
            roleTagsPanel.removeAll();
            if (isStaff) {
                roleTagsPanel.add(UiKit.roleTag("Staff", false));
            } else {
                roleTagsPanel.add(UiKit.roleTag("Admin", false));
                if (isSuperAdmin) {
                    roleTagsPanel.add(UiKit.roleTag("Superadmin", true));
                }
            }
            roleTagsPanel.revalidate();
            roleTagsPanel.repaint();

            // Staff only get the Operations section; Admin and Superadmin also get Administration.
            for (JComponent component : adminOnlyComponents) {
                component.setVisible(!isStaff);
            }
            for (JComponent component : superAdminOnlyComponents) {
                component.setVisible(isSuperAdmin);
            }
            changeRegistrationPasswordItem.setVisible(isSuperAdmin);
            refreshAccountsTable();
            refreshDashboardData();
        }

        /** An Admin may not change, view or remove the Super Admin's account. */
        private boolean isProtectedSuperAdmin(Login.UserAccount account) {
            if ("SUPER_ADMIN".equals(account.role) && !isSuperAdminLoggedIn) {
                Login.showStyledMessageDialog(this, "Only the Super Admin can manage the Super Admin account.",
                    "Access Restricted", JOptionPane.WARNING_MESSAGE);
                return true;
            }
            return false;
        }
    }
