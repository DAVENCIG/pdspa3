import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.Border;

/**
 * Shared look for the SARMS redesign: colors, rounded cards, buttons,
 * badges and image loading. Used by Login.java and DashboardView.java.
 */
final class UiKit {
    private UiKit() {
    }

    // ---- Palette (sampled from the Figma recording) ----
    static final Color BG = new Color(253, 251, 243);            // page cream
    static final Color SURFACE = Color.WHITE;                     // cards
    static final Color TILE = new Color(255, 253, 242);           // inner tiles
    static final Color TILE_HOVER = new Color(250, 243, 219);
    static final Color BORDER = new Color(234, 225, 196);
    static final Color GOLD = new Color(133, 98, 16);             // active nav, primary buttons
    static final Color GOLD_TEXT = new Color(150, 110, 20);       // accent text
    static final Color GOLD_BRIGHT = new Color(201, 146, 23);     // login button
    static final Color GOLD_ARROW = new Color(214, 158, 30);
    static final Color TEXT = new Color(28, 25, 23);
    static final Color MUTED = new Color(92, 84, 70);
    static final Color FAINT = new Color(150, 142, 125);
    static final Color RED = new Color(220, 38, 38);
    static final Color SIDEBAR_FOOTER = new Color(252, 248, 234);

    static final String FONT = "SansSerif";

    static Font font(int style, int size) {
        return new Font(FONT, style, size);
    }

    /** Small, bold, letter-spaced caps label such as "OPERATIONS". */
    static JLabel caps(String text, Color color, int size) {
        JLabel label = new JLabel(text.toUpperCase());
        Map<java.awt.font.TextAttribute, Object> attrs = new HashMap<>();
        attrs.put(java.awt.font.TextAttribute.TRACKING, 0.12);
        label.setFont(font(Font.BOLD, size).deriveFont(attrs));
        label.setForeground(color);
        return label;
    }

    static JLabel label(String text, int style, int size, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(font(style, size));
        label.setForeground(color);
        return label;
    }

    static String esc(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // ---- Rounded card ----
    static class RoundedPanel extends JPanel {
        private Color fill;
        private Color stroke;
        private final int radius;
        private Color topAccent;

        RoundedPanel(LayoutManager layout, Color fill, Color stroke, int radius) {
            super(layout);
            this.fill = fill;
            this.stroke = stroke;
            this.radius = radius;
            setOpaque(false);
        }

        void setFill(Color fill) {
            this.fill = fill;
            repaint();
        }

        void setTopAccent(Color accent) {
            this.topAccent = accent;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            if (fill != null) {
                g2.setColor(fill);
                g2.fillRoundRect(0, 0, w - 1, h - 1, radius, radius);
            }
            if (topAccent != null) {
                Shape old = g2.getClip();
                g2.clip(new java.awt.geom.RoundRectangle2D.Float(0, 0, w - 1, h - 1, radius, radius));
                g2.setColor(topAccent);
                g2.fillRect(0, 0, w, 3);
                g2.setClip(old);
            }
            if (stroke != null) {
                g2.setColor(stroke);
                g2.drawRoundRect(0, 0, w - 1, h - 1, radius, radius);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    static RoundedPanel card(LayoutManager layout) {
        RoundedPanel panel = new RoundedPanel(layout, SURFACE, BORDER, 14);
        panel.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
        return panel;
    }

    /** Card with a bold title, optional subtitle and an optional right-side action. */
    static RoundedPanel titledCard(String title, String subtitle, JComponent action, JComponent body) {
        RoundedPanel panel = new RoundedPanel(new BorderLayout(0, 12), SURFACE, BORDER, 14);
        panel.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        JPanel texts = new JPanel();
        texts.setOpaque(false);
        texts.setLayout(new BoxLayout(texts, BoxLayout.Y_AXIS));
        texts.add(label(title, Font.BOLD, 16, TEXT));
        if (subtitle != null && !subtitle.isEmpty()) {
            texts.add(Box.createVerticalStrut(4));
            texts.add(label(subtitle, Font.PLAIN, 12, MUTED));
        }
        head.add(texts, BorderLayout.CENTER);
        if (action != null) {
            JPanel holder = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
            holder.setOpaque(false);
            holder.add(action);
            head.add(holder, BorderLayout.EAST);
        }
        panel.add(head, BorderLayout.NORTH);
        if (body != null) {
            panel.add(body, BorderLayout.CENTER);
        }
        return panel;
    }

    /** Clickable inner tile: "Title →" with a small description underneath. */
    static RoundedPanel linkTile(String title, String description, Runnable onClick) {
        RoundedPanel tile = new RoundedPanel(new BorderLayout(0, 4), TILE, BORDER, 8);
        tile.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        JLabel titleLabel = new JLabel("<html><b>" + esc(title) + "</b> <span style='color:#D69E1E'>&rarr;</span></html>");
        titleLabel.setFont(font(Font.PLAIN, 13));
        titleLabel.setForeground(TEXT);
        tile.add(titleLabel, BorderLayout.NORTH);
        tile.add(label(description, Font.PLAIN, 12, MUTED), BorderLayout.CENTER);
        makeClickable(tile, onClick);
        return tile;
    }

    static void makeClickable(RoundedPanel panel, Runnable onClick) {
        panel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        panel.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                panel.setFill(TILE_HOVER);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                panel.setFill(TILE);
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                onClick.run();
            }
        });
    }

    // ---- Buttons ----
    static class RoundButton extends JButton {
        private final Color fill;
        private final Color stroke;
        private final int radius;

        RoundButton(String text, Color fill, Color stroke, Color textColor, int radius) {
            super(text);
            this.fill = fill;
            this.stroke = stroke;
            this.radius = radius;
            setForeground(textColor);
            setFont(font(Font.BOLD, 13));
            setFocusPainted(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color base = fill;
            if (base != null && getModel().isRollover()) {
                base = base.darker();
            }
            if (base != null) {
                g2.setColor(base);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            } else if (getModel().isRollover()) {
                g2.setColor(TILE_HOVER);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            }
            if (stroke != null) {
                g2.setColor(stroke);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    static RoundButton primaryButton(String text) {
        return new RoundButton(text, GOLD, null, Color.WHITE, 10);
    }

    static RoundButton outlineButton(String text) {
        return new RoundButton(text, null, new Color(201, 170, 100), GOLD, 10);
    }

    /** Text-only link such as "All requests →". */
    static JButton linkButton(String text) {
        JButton button = new JButton("<html><u>" + esc(text) + "</u></html>");
        button.setFont(font(Font.BOLD, 12));
        button.setForeground(GOLD);
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setOpaque(false);
        button.setBorder(BorderFactory.createEmptyBorder());
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return button;
    }

    // ---- Badges ----
    /** Rounded pill. dot=true adds a leading "●" like the status pills in the design. */
    static JLabel pill(String text, Color bg, Color fg, boolean dot) {
        JLabel label = new JLabel((dot ? "● " : "") + text) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(bg);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, getHeight(), getHeight());
                g2.dispose();
                super.paintComponent(g);
            }
        };
        label.setOpaque(false);
        label.setForeground(fg);
        label.setFont(font(Font.BOLD, 11));
        label.setBorder(BorderFactory.createEmptyBorder(3, 9, 3, 9));
        return label;
    }

    static JLabel statusPill(String status) {
        String s = status == null ? "" : status;
        switch (s.toLowerCase()) {
            case "pending": return pill(s, new Color(254, 243, 199), new Color(146, 64, 14), true);
            case "verified": return pill(s, new Color(219, 234, 254), new Color(30, 64, 175), true);
            case "scheduled": return pill(s, new Color(209, 250, 229), new Color(6, 95, 70), true);
            case "completed": return pill(s, new Color(220, 252, 231), new Color(22, 101, 52), true);
            case "active": return pill(s, new Color(220, 252, 231), new Color(21, 128, 61), true);
            case "issued": return pill(s, new Color(209, 250, 229), new Color(6, 95, 70), true);
            case "voided": return pill(s, new Color(254, 226, 226), new Color(153, 27, 27), true);
            case "inactive": return pill(s, new Color(241, 241, 239), new Color(107, 114, 128), true);
            case "corrected": return pill(s, new Color(254, 243, 199), new Color(180, 83, 9), true);
            case "cancelled":
            case "rejected": return pill(s, new Color(254, 226, 226), new Color(153, 27, 27), true);
            default: return pill(s, new Color(243, 244, 246), new Color(55, 65, 81), true);
        }
    }

    /** Small square-ish role tag: "Admin" (cream) or "Superadmin" (dark). */
    static JLabel roleTag(String text, boolean dark) {
        JLabel label = new JLabel(text) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(dark ? new Color(28, 22, 10) : new Color(255, 249, 225));
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 6, 6);
                if (!dark) {
                    g2.setColor(new Color(214, 180, 100));
                    g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 6, 6);
                }
                g2.dispose();
                super.paintComponent(g);
            }
        };
        label.setOpaque(false);
        label.setFont(font(Font.BOLD, 11));
        label.setForeground(dark ? new Color(250, 204, 21) : GOLD);
        label.setBorder(BorderFactory.createEmptyBorder(3, 7, 3, 7));
        return label;
    }

    /** Red circle with a number, used for the Requests count in the sidebar. */
    static JLabel countBadge() {
        JLabel label = new JLabel("", SwingConstants.CENTER) {
            @Override
            protected void paintComponent(Graphics g) {
                if (getText().isEmpty()) {
                    return;
                }
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(RED);
                int d = Math.min(getWidth(), getHeight());
                g2.fillRoundRect(0, (getHeight() - d) / 2, getWidth(), d, d, d);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        label.setForeground(Color.WHITE);
        label.setFont(font(Font.BOLD, 11));
        label.setPreferredSize(new Dimension(20, 18));
        return label;
    }

    // ---- Text fields with a bottom line and placeholder (login screen) ----
    static Border underline() {
        return BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(226, 210, 165)),
            BorderFactory.createEmptyBorder(8, 2, 8, 2)
        );
    }

    static void paintPlaceholder(JTextField field, Graphics g, String placeholder) {
        if (placeholder == null || !field.getText().isEmpty()) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setColor(FAINT);
        g2.setFont(field.getFont());
        Insets in = field.getInsets();
        FontMetrics fm = g2.getFontMetrics();
        int y = in.top + ((field.getHeight() - in.top - in.bottom) - fm.getHeight()) / 2 + fm.getAscent();
        g2.drawString(placeholder, in.left, y);
        g2.dispose();
    }

    static class HintTextField extends JTextField {
        private final String hint;

        HintTextField(String hint) {
            this.hint = hint;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            paintPlaceholder(this, g, hint);
        }
    }

    static class HintPasswordField extends JPasswordField {
        private final String hint;

        HintPasswordField(String hint) {
            this.hint = hint;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            paintPlaceholder(this, g, hint);
        }
    }

    // ---- Images ----
    private static final Map<String, BufferedImage> imageCache = new HashMap<>();
    private static final Map<String, Image> scaledCache = new HashMap<>();

    /** Looks for a file next to the app (or in IM/) and caches it. Returns null if missing. */
    static BufferedImage loadImage(String... names) {
        for (String name : names) {
            if (imageCache.containsKey(name)) {
                return imageCache.get(name);
            }
            String[] candidates = {
                name,
                "IM/" + name,
                new File(System.getProperty("user.dir"), name).getAbsolutePath(),
                new File(System.getProperty("user.dir"), "IM/" + name).getAbsolutePath()
            };
            for (String path : candidates) {
                File file = new File(path);
                if (file.exists()) {
                    try {
                        BufferedImage image = ImageIO.read(file);
                        if (image != null) {
                            imageCache.put(name, image);
                            return image;
                        }
                    } catch (Exception ignored) {
                        // fall through to the next candidate
                    }
                }
            }
        }
        return null;
    }

    static BufferedImage logo() {
        String customPath = AdminSettingsView.setting("parish_logo_path", "");
        if (customPath != null && !customPath.isBlank()) {
            try {
                File custom = new File(customPath);
                if (custom.isFile()) {
                    BufferedImage image = ImageIO.read(custom);
                    if (image != null) return image;
                }
            } catch (Exception ignored) {
                // Use the bundled parish seal if the configured file is unavailable.
            }
        }
        return loadImage("logo.png");
    }

    /** The church photo used for the login background and dashboard banner (optional). */
    static BufferedImage churchPhoto() {
        return loadImage("church.jpg", "church.jpeg", "church.png");
    }

    static ImageIcon logoIcon(int size) {
        BufferedImage image = logo();
        if (image == null) {
            return null;
        }
        String key = "logo@" + size;
        Image scaled = scaledCache.get(key);
        if (scaled == null) {
            scaled = scaleToFit(image, size, size);
            scaledCache.put(key, scaled);
        }
        return new ImageIcon(scaled);
    }

    static void refreshLogoCache() {
        scaledCache.keySet().removeIf(key -> key.startsWith("logo@"));
    }

    /** High-quality downscale that keeps the aspect ratio. */
    static BufferedImage scaleToFit(BufferedImage source, int maxW, int maxH) {
        double ratio = Math.min(maxW / (double) source.getWidth(), maxH / (double) source.getHeight());
        int w = Math.max(1, (int) Math.round(source.getWidth() * ratio));
        int h = Math.max(1, (int) Math.round(source.getHeight() * ratio));
        BufferedImage current = source;
        int cw = source.getWidth();
        int ch = source.getHeight();
        // Halve in steps so large images (logo.png is huge) stay smooth.
        while (cw / 2 >= w && ch / 2 >= h) {
            cw /= 2;
            ch /= 2;
            current = resize(current, cw, ch);
        }
        return resize(current, w, h);
    }

    private static BufferedImage resize(BufferedImage source, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = out.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2.drawImage(source, 0, 0, w, h, null);
        g2.dispose();
        return out;
    }

    /** Cheap blur: shrink a lot, then let the stretch back up smear it. */
    static BufferedImage blurred(BufferedImage source) {
        String key = "blur@" + System.identityHashCode(source);
        Image cached = scaledCache.get(key);
        if (cached instanceof BufferedImage b) {
            return b;
        }
        BufferedImage small = scaleToFit(source, 80, 80);
        scaledCache.put(key, small);
        return small;
    }

    /** Draws an image so it covers the whole area (like CSS background-size: cover). */
    static void drawCover(Graphics2D g2, Image image, int imgW, int imgH, int x, int y, int w, int h) {
        double scale = Math.max(w / (double) imgW, h / (double) imgH);
        int dw = (int) Math.ceil(imgW * scale);
        int dh = (int) Math.ceil(imgH * scale);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.drawImage(image, x + (w - dw) / 2, y + (h - dh) / 2, dw, dh, null);
    }

    /**
     * Lays children side by side, each taking a fixed share of the width.
     * Used for table rows so every row's columns line up exactly.
     */
    static class ColumnsLayout implements LayoutManager {
        private final double[] weights;
        private final int gap;

        ColumnsLayout(int gap, double... weights) {
            this.weights = weights;
            this.gap = gap;
        }

        @Override
        public void addLayoutComponent(String name, Component comp) {
        }

        @Override
        public void removeLayoutComponent(Component comp) {
        }

        @Override
        public Dimension preferredLayoutSize(Container parent) {
            Insets in = parent.getInsets();
            int h = 0;
            for (Component c : parent.getComponents()) {
                h = Math.max(h, c.getPreferredSize().height);
            }
            return new Dimension(in.left + in.right + 100, h + in.top + in.bottom);
        }

        @Override
        public Dimension minimumLayoutSize(Container parent) {
            return preferredLayoutSize(parent);
        }

        @Override
        public void layoutContainer(Container parent) {
            Insets in = parent.getInsets();
            Component[] children = parent.getComponents();
            int n = Math.min(children.length, weights.length);
            double total = 0;
            for (int i = 0; i < n; i++) {
                total += weights[i];
            }
            int innerW = parent.getWidth() - in.left - in.right - gap * Math.max(0, n - 1);
            int innerH = parent.getHeight() - in.top - in.bottom;
            double x = in.left;
            for (int i = 0; i < n; i++) {
                int w = (int) Math.round(innerW * weights[i] / total);
                int ph = Math.min(innerH, children[i].getPreferredSize().height);
                children[i].setBounds((int) Math.round(x), in.top + (innerH - ph) / 2, w, ph);
                x += w + gap;
            }
        }
    }

    /** Rounded filter chip like "Pending 3"; gold outline when selected. */
    static class FilterPill extends JButton {
        private boolean selected;

        FilterPill(String text, int count) {
            super("<html>" + esc(text) + " <font size='-2'>" + count + "</font></html>");
            setFont(font(Font.PLAIN, 12));
            setForeground(TEXT);
            setFocusPainted(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        }

        void setChosen(boolean value) {
            selected = value;
            setFont(font(value ? Font.BOLD : Font.PLAIN, 12));
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int r = getHeight() - 1;
            g2.setColor(selected ? new Color(255, 248, 225) : (getModel().isRollover() ? TILE : Color.WHITE));
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, r, r);
            g2.setColor(selected ? GOLD_TEXT : new Color(214, 200, 160));
            g2.setStroke(new BasicStroke(selected ? 1.6f : 1f));
            g2.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, r, r);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Rounded outline for search boxes and form inputs. */
    static Border inputBorder() {
        Border rounded = new Border() {
            @Override
            public void paintBorder(Component c, Graphics g, int x, int y, int w, int h) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(214, 200, 160));
                g2.drawRoundRect(x, y, w - 1, h - 1, 10, 10);
                g2.dispose();
            }

            @Override
            public Insets getBorderInsets(Component c) {
                return new Insets(1, 1, 1, 1);
            }

            @Override
            public boolean isBorderOpaque() {
                return false;
            }
        };
        return BorderFactory.createCompoundBorder(rounded, BorderFactory.createEmptyBorder(8, 10, 8, 10));
    }

    /** Colored pill for a service type, e.g. blue "Baptism", pink "Marriage". */
    static JLabel servicePill(String displayName) {
        String s = displayName == null ? "" : displayName.toLowerCase();
        Color bg;
        Color fg;
        if (s.contains("bapt")) { bg = new Color(219, 234, 254); fg = new Color(29, 78, 216); }
        else if (s.contains("confirm")) { bg = new Color(237, 233, 254); fg = new Color(109, 40, 217); }
        else if (s.contains("communion")) { bg = new Color(255, 237, 213); fg = new Color(194, 65, 12); }
        else if (s.contains("marri") || s.contains("matri")) { bg = new Color(252, 231, 243); fg = new Color(190, 24, 93); }
        else if (s.contains("good standing")) { bg = new Color(220, 252, 231); fg = new Color(21, 128, 61); }
        else if (s.contains("no record")) { bg = new Color(254, 226, 226); fg = new Color(185, 28, 28); }
        else { bg = new Color(241, 245, 249); fg = new Color(51, 65, 85); }
        JLabel pill = pill(displayName, bg, fg, false);
        pill.setFont(font(Font.PLAIN, 11));
        return pill;
    }

    static RoundButton dangerButton(String text) {
        return new RoundButton(text, new Color(220, 38, 38), null, Color.WHITE, 8);
    }

    /** Panel that stretches to the scroll pane's width and only scrolls vertically. */
    static class ScrollBody extends JPanel implements Scrollable {
        ScrollBody(LayoutManager layout) {
            super(layout);
            setBackground(BG);
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 24;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return visibleRect.height - 48;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    /** Vertical bar chart with light gridlines and labels under each bar. */
    static class BarChart extends JComponent {
        private final String[] labels;
        private final int[] values;
        private final Color[] colors;

        BarChart(String[] labels, int[] values, Color[] colors) {
            this.labels = labels;
            this.values = values;
            this.colors = colors;
            setPreferredSize(new Dimension(300, 230));
            StringBuilder tip = new StringBuilder("<html>");
            for (int i = 0; i < labels.length; i++) {
                tip.append(esc(labels[i])).append(": <b>").append(values[i]).append("</b><br>");
            }
            setToolTipText(tip.append("</html>").toString());
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int max = 1;
            for (int v : values) {
                max = Math.max(max, v);
            }
            int step = Math.max(1, (int) Math.ceil(max / 4.0));
            int top = step * (int) Math.ceil(max / (double) step);

            g2.setFont(font(Font.PLAIN, 11));
            FontMetrics fm = g2.getFontMetrics();
            int left = 30;
            int bottom = getHeight() - 36;
            int chartTop = 10;
            int chartH = bottom - chartTop;
            int chartW = getWidth() - left - 10;

            for (int t = 0; t <= top; t += step) {
                int y = bottom - (int) Math.round(chartH * (t / (double) top));
                g2.setColor(new Color(241, 236, 220));
                g2.drawLine(left, y, left + chartW, y);
                g2.setColor(FAINT);
                String s = String.valueOf(t);
                g2.drawString(s, left - 8 - fm.stringWidth(s), y + fm.getAscent() / 2 - 1);
            }

            int n = labels.length;
            double slot = chartW / (double) n;
            int barW = (int) Math.max(10, Math.min(46, slot * 0.55));
            for (int i = 0; i < n; i++) {
                int x = left + (int) Math.round(slot * i + (slot - barW) / 2);
                int h = (int) Math.round(chartH * (values[i] / (double) top));
                g2.setColor(colors[i % colors.length]);
                g2.fillRoundRect(x, bottom - h, barW, h, 4, 4);
                if (h > 0) {
                    g2.fillRect(x, bottom - Math.min(h, 4), barW, Math.min(h, 4));
                }

                g2.setColor(MUTED);
                g2.setFont(font(Font.PLAIN, 10));
                fm = g2.getFontMetrics();
                String[] words = labels[i].split(" ", 2);
                int cx = left + (int) Math.round(slot * i + slot / 2);
                for (int line = 0; line < words.length; line++) {
                    String w = words[line];
                    while (fm.stringWidth(w) > slot - 2 && w.length() > 3) {
                        w = w.substring(0, w.length() - 2) + "…";
                    }
                    g2.drawString(w, cx - fm.stringWidth(w) / 2, bottom + 14 + line * 13);
                }
            }
            g2.dispose();
        }
    }

    static JScrollPane plainScroll(JComponent view) {
        JScrollPane scroll = new JScrollPane(view);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(BG);
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        return scroll;
    }

    /** Chip with a small colored square before the text, e.g. "■ Wedding Mass". */
    static FilterPill dotPill(String text, Color dot) {
        String hex = String.format("#%02x%02x%02x", dot.getRed(), dot.getGreen(), dot.getBlue());
        FilterPill pill = new FilterPill(text, 0);
        pill.setText("<html><font color='" + hex + "'>&#9632;</font>&nbsp; " + esc(text) + "</html>");
        return pill;
    }

    /** Pill-shaped on/off switch, like "Show cancelled" and "Blocking" in the design. */
    static class ToggleSwitch extends JToggleButton {
        ToggleSwitch(boolean on) {
            super("", on);
            setFocusPainted(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(38, 22));
            setMinimumSize(new Dimension(38, 22));
            setMaximumSize(new Dimension(38, 22));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int h = 20;
            int y = (getHeight() - h) / 2;
            g2.setColor(isSelected() ? GOLD_BRIGHT : new Color(214, 200, 160));
            g2.fillRoundRect(0, y, 36, h, h, h);
            g2.setColor(Color.WHITE);
            int knob = h - 4;
            g2.fillOval(isSelected() ? 36 - knob - 2 : 2, y + 2, knob, knob);
            g2.dispose();
        }
    }

    /** Toggle with an ON/OFF word next to it; returns the panel, the switch is its first child. */
    static JPanel toggleWithState(ToggleSwitch toggle, String text) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        row.setOpaque(false);
        JLabel state = label(toggle.isSelected() ? "ON" : "OFF", Font.BOLD, 10, toggle.isSelected() ? new Color(21, 128, 61) : MUTED);
        toggle.addItemListener(e -> {
            state.setText(toggle.isSelected() ? "ON" : "OFF");
            state.setForeground(toggle.isSelected() ? new Color(21, 128, 61) : MUTED);
        });
        row.add(toggle);
        if (text != null) {
            row.add(label(text, Font.BOLD, 13, TEXT));
        }
        row.add(state);
        return row;
    }

    /** Small line icons for the sidebar, drawn so no image files are needed. */
    static Icon navIcon(String kind, boolean light) {
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.translate(x, y);
                g2.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.setColor(c instanceof AbstractButton && !c.getForeground().equals(TEXT) ? c.getForeground() : (light ? Color.WHITE : MUTED));
                switch (kind) {
                    case "DASHBOARD":
                        g2.drawRoundRect(1, 1, 6, 6, 2, 2); g2.drawRoundRect(9, 1, 6, 6, 2, 2);
                        g2.drawRoundRect(1, 9, 6, 6, 2, 2); g2.drawRoundRect(9, 9, 6, 6, 2, 2);
                        break;
                    case "APPOINTMENTS":
                        g2.drawRoundRect(1, 3, 14, 11, 3, 3);
                        g2.drawPolyline(new int[] {1, 5, 6, 10, 11, 15}, new int[] {9, 9, 11, 11, 9, 9}, 6);
                        break;
                    case "CALENDAR":
                        g2.drawRoundRect(1, 3, 14, 12, 3, 3); g2.drawLine(1, 7, 15, 7);
                        g2.drawLine(5, 1, 5, 4); g2.drawLine(11, 1, 11, 4);
                        break;
                    case "BOOK_ENTRIES":
                        g2.drawRoundRect(2, 1, 12, 14, 2, 2); g2.drawLine(5, 1, 5, 15);
                        break;
                    case "CERTIFICATES":
                        g2.drawPolygon(new int[] {3, 10, 13, 13, 3}, new int[] {1, 1, 4, 15, 15}, 5);
                        g2.drawLine(5, 7, 11, 7); g2.drawLine(5, 10, 11, 10);
                        break;
                    case "CERT_ISSUANCE":
                        g2.drawPolygon(new int[] {3, 10, 13, 13, 3}, new int[] {1, 1, 4, 15, 15}, 5);
                        g2.drawPolyline(new int[] {5, 7, 11}, new int[] {9, 11, 6}, 3);
                        break;
                    case "REPORTS":
                        g2.drawLine(1, 15, 15, 15); g2.drawLine(4, 12, 4, 8); g2.drawLine(8, 12, 8, 3); g2.drawLine(12, 12, 12, 6);
                        break;
                    case "ACCOUNTS":
                        g2.drawOval(3, 2, 5, 5); g2.drawArc(1, 9, 9, 10, 0, 180);
                        g2.drawOval(10, 3, 4, 4); g2.drawArc(10, 9, 6, 8, 0, 180);
                        break;
                    case "SERVICE_CONFIG":
                        g2.drawLine(1, 4, 15, 4); g2.drawLine(1, 12, 15, 12);
                        g2.fillOval(9, 2, 4, 4); g2.fillOval(3, 10, 4, 4);
                        break;
                    case "SETTINGS":
                        g2.drawOval(5, 5, 6, 6);
                        for (int i = 0; i < 8; i++) {
                            double a = Math.PI / 4 * i;
                            g2.drawLine(8 + (int) Math.round(Math.cos(a) * 5), 8 + (int) Math.round(Math.sin(a) * 5),
                                8 + (int) Math.round(Math.cos(a) * 7), 8 + (int) Math.round(Math.sin(a) * 7));
                        }
                        break;
                    case "ACTIVITY_LOGS":
                        g2.drawPolygon(new int[] {8, 14, 14, 8, 2, 2}, new int[] {1, 3, 8, 15, 8, 3}, 6);
                        g2.drawPolyline(new int[] {5, 7, 11}, new int[] {8, 10, 6}, 3);
                        break;
                    default:
                        g2.drawOval(4, 4, 8, 8);
                }
                g2.dispose();
            }

            @Override
            public int getIconWidth() {
                return 16;
            }

            @Override
            public int getIconHeight() {
                return 16;
            }
        };
    }

    /** FlowLayout that wraps onto a new line and reports the wrapped height, so chips never get cut off. */
    static class WrapLayout extends FlowLayout {
        WrapLayout(int align, int hgap, int vgap) {
            super(align, hgap, vgap);
        }

        @Override
        public Dimension preferredLayoutSize(Container target) {
            return wrappedSize(target);
        }

        @Override
        public Dimension minimumLayoutSize(Container target) {
            Dimension d = wrappedSize(target);
            d.width = 0;
            return d;
        }

        /** Left-aligned rows, using exactly the same wrapping rule as wrappedSize. */
        @Override
        public void layoutContainer(Container target) {
            synchronized (target.getTreeLock()) {
                Insets in = target.getInsets();
                int maxWidth = target.getWidth() - in.left - in.right - getHgap() * 2;
                int x = 0;
                int y = in.top + getVgap();
                int rowH = 0;
                for (Component c : target.getComponents()) {
                    if (!c.isVisible()) continue;
                    Dimension d = c.getPreferredSize();
                    if (x > 0 && x + getHgap() + d.width > maxWidth) {
                        y += rowH + getVgap();
                        x = 0;
                        rowH = 0;
                    }
                    if (x > 0) x += getHgap();
                    c.setBounds(in.left + getHgap() + x, y, d.width, d.height);
                    x += d.width;
                    rowH = Math.max(rowH, d.height);
                }
            }
        }

        private Dimension wrappedSize(Container target) {
            synchronized (target.getTreeLock()) {
                int width = target.getWidth();
                if (width <= 0 && target.getParent() != null) {
                    width = target.getParent().getWidth();
                }
                if (width <= 0) {
                    width = Integer.MAX_VALUE;
                }
                Insets in = target.getInsets();
                int maxWidth = width - in.left - in.right - getHgap() * 2;
                int rowW = 0;
                int rowH = 0;
                int totalW = 0;
                int totalH = 0;
                for (Component c : target.getComponents()) {
                    if (!c.isVisible()) continue;
                    Dimension d = c.getPreferredSize();
                    if (rowW > 0 && rowW + getHgap() + d.width > maxWidth) {
                        totalW = Math.max(totalW, rowW);
                        totalH += rowH + getVgap();
                        rowW = 0;
                        rowH = 0;
                    }
                    rowW += (rowW > 0 ? getHgap() : 0) + d.width;
                    rowH = Math.max(rowH, d.height);
                }
                totalW = Math.max(totalW, rowW);
                totalH += rowH;
                return new Dimension(totalW + in.left + in.right + getHgap() * 2, totalH + in.top + in.bottom + getVgap() * 2);
            }
        }
    }
}
