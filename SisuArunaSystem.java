import javax.swing.*;
import javax.swing.event.ListSelectionListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.plaf.FontUIResource;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Ponnilava Central School - Grade 11 Sisu Aruna Thoothanna System
 * Java Swing + MySQL. Developer: W. Tharindu Indrajith Subhasinghe
 */
public class SisuArunaSystem {

    // ===== DATABASE SETTINGS (change user / password to match your MySQL) =====
    static final String HOST = "jdbc:mysql://localhost:3306/";
    static final String NAME = "sisu_aruna_thoothanna_db";
    static final String USER = "root";
    static final String PASS = "";
    static final String OPTS = "?useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=UTF-8";

    // ===== COLOURS (taken from the school logo) =====
    static final Color NAVY = new Color(0x0B, 0x2A, 0x6B), GOLD = new Color(0xFF, 0xD1, 0x00);
    static final Color BLUE = new Color(0x1E, 0x63, 0xD6), SILVER = new Color(0xC0, 0xC0, 0xC0);
    static final Color RED = new Color(0xD3, 0x2F, 0x2F), BG = new Color(0xF2, 0xF5, 0xFB);

    static final String FOOT = "Developed by W. Tharindu Indrajith Subhasinghe  |  Computing and Software Engineering  |  ICBT Campus / Cardiff Metropolitan University - UK";

    // ===== DEVELOPER CONTACT DETAILS (shown in the "උදව් අවශ්‍යයි" window) =====
    static final String DEV_PHONE = "0714685156";
    static final String DEV_EMAIL = "tharinduwipsubhasinghe@gmail.com";

    // ===== SINHALA SYSTEM NAME (login + main frame + Excel / file headings) =====
    static final String SI_SCHOOL = "පොන්නිලව මහා විද්‍යාලය";
    static final String SI_SYSTEM = "11 - ශ්‍රේණිය සිසු අරුණ තෝතැන්න පද්ධතිය";
    // (kept for compatibility; the downloaded files now use the Sinhala school name + system name, see baseHead())
    static final String SCHOOL_TITLE = SI_SCHOOL + " - " + SI_SYSTEM;

    // ===== SUBJECTS =====
    // NOTE: English (slot 4) now comes BEFORE History (slot 5).
    static final String[] CORE = {"ආගම", "සිංහල භාෂාව හා සාහිත්‍යය", "ගණිතය", "විද්‍යාව", "ඉංග්‍රීසි", "ඉතිහාසය"};
    static final String[] CAT1 = {"ව්‍යාපාර හා ගිණුම්කරණ අධ්‍යයනය", "භූගෝල විද්‍යාව", "පුරවැසි අධ්‍යාපනය", "දෙමළ"};
    static final String[] CAT2 = {"චිත්‍ර", "නැටුම්", "සංගීතය"};
    static final String[] CAT3 = {"තොරතුරු හා සන්නිවේදන තාක්ෂණය", "ගෘහ ආර්ථික විද්‍යාව", "සෞඛ්‍යය හා ශාරීරික අධ්‍යාපනය", "කෘෂිකර්ම හා ආහාර තාක්ෂණය"};
    static final String[] EXAMS = {"පළමු වාර පරීක්ෂණය", "දෙවන වාර පරීක්ෂණය", "තෙවන වාර පරීක්ෂණය", "අමතර විභාගය"};
    static final String ALL = "සියලු විභාග";

    static volatile Connection con;

    // ===== STARTUP: the database is prepared in the background so the login window appears at once =====
    static final CountDownLatch DB_READY = new CountDownLatch(1);
    static volatile Exception dbError = null;

    // ===================================================== MAIN
    public static void main(String[] args) {
        // 1) Database connection + tables are prepared in a background thread (the login window does not wait for it)
        Thread dbThread = new Thread(() -> {
            try {
                initDb();
            } catch (Exception e) {
                dbError = e;
                SwingUtilities.invokeLater(() -> {
                    JOptionPane.showMessageDialog(null, "දත්ත ගබඩාවට සම්බන්ධ විය නොහැක.\nMySQL ක්‍රියාත්මකදැයි සහ MySQL Connector/J ගොනුව (jar) ඇතුළත් කර ඇතිදැයි බලන්න.\n\n" + e.getMessage(),
                            "දත්ත ගබඩා දෝෂයකි", JOptionPane.ERROR_MESSAGE);
                    System.exit(0);
                });
            } finally {
                DB_READY.countDown();
            }
        }, "db-init");
        dbThread.setDaemon(true);
        dbThread.start();

        // 2) Look & feel + fonts are set first on the Swing thread
        SwingUtilities.invokeLater(() -> {
            try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) { }
            for (String k : new String[]{"Label.font", "TextField.font", "PasswordField.font", "ComboBox.font", "Table.font",
                    "TabbedPane.font", "RadioButton.font", "CheckBox.font", "OptionPane.messageFont", "OptionPane.buttonFont", "Button.font"})
                UIManager.put(k, new FontUIResource(font(Font.PLAIN, 14)));
        });

        // 3) The logo is loaded and scaled in a background thread. The login window is then built and shown in ONE go,
        //    completely drawn (logo already in place), so it opens smoothly and never looks half-loaded or frozen.
        Thread logoThread = new Thread(() -> {
            preloadLogo();
            SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
        }, "logo-preload");
        logoThread.setDaemon(true);
        logoThread.start();
    }

    /** Loads the logo and prepares every logo size used in the program (runs in the background). */
    static void preloadLogo() {
        try {
            if (loadLogo() == null) return;
            roundLogoIcon(220);   // login window
            roundLogoIcon(96);    // main frame header
            roundLogoIcon(72);    // help / statistics / bulk entry windows
            logoIcon(88);         // student report panel
            logoIcon(72);         // students list panel
        } catch (Throwable ignored) { }
    }

    /** Puts the round logo on a label without making the window wait for the scaling. */
    static void setRoundLogoAsync(JLabel l, int size, Runnable ifMissing) {
        Thread th = new Thread(() -> {
            ImageIcon ic = roundLogoIcon(size);
            SwingUtilities.invokeLater(() -> {
                if (ic != null) l.setIcon(ic);
                else if (ifMissing != null) ifMissing.run();
            });
        }, "logo-label");
        th.setDaemon(true);
        th.start();
    }

    // ===================================================== DATABASE
    static void initDb() throws SQLException {
        // one connection only - the database is created automatically when it does not exist yet
        con = DriverManager.getConnection(HOST + NAME + OPTS + "&createDatabaseIfNotExist=true", USER, PASS);
        try (Statement s = con.createStatement()) {
            // make sure Sinhala text is stored correctly (utf8mb4) - done BEFORE creating the tables so they inherit it
            try { s.executeUpdate("ALTER DATABASE " + NAME + " CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"); } catch (SQLException ignored) { }
            s.executeUpdate("CREATE TABLE IF NOT EXISTS users(username VARCHAR(50) PRIMARY KEY, password VARCHAR(64) NOT NULL, role VARCHAR(20) NOT NULL, full_name VARCHAR(100))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS login_history(id INT AUTO_INCREMENT PRIMARY KEY, username VARCHAR(50), role VARCHAR(20), login_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS students(reg_no VARCHAR(20) PRIMARY KEY, name VARCHAR(100) NOT NULL, gender VARCHAR(10), grade INT DEFAULT 11, cat1 VARCHAR(80), cat2 VARCHAR(80), cat3 VARCHAR(80))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS exam_results(reg_no VARCHAR(20), exam VARCHAR(40), slot INT, subject VARCHAR(80), marks INT, PRIMARY KEY(reg_no, exam, slot))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS exam_summary(reg_no VARCHAR(20), exam VARCHAR(40), a_count INT, b_count INT, c_count INT, s_count INT, w_count INT, status VARCHAR(40), saved_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, PRIMARY KEY(reg_no, exam))");
            try { s.executeUpdate("DROP TABLE IF EXISTS results"); s.executeUpdate("DROP TABLE IF EXISTS report_summary"); } catch (SQLException ignored) { }
        }
        // Old databases only: convert the tables that are not utf8mb4 yet. Normally nothing is found, so start-up stays fast.
        try {
            for (Object[] r : qry("SELECT TABLE_NAME FROM information_schema.TABLES WHERE TABLE_SCHEMA=? "
                    + "AND TABLE_NAME IN ('users','login_history','students','exam_results','exam_summary') "
                    + "AND TABLE_COLLATION<>'utf8mb4_unicode_ci'", NAME)) {
                Object o = r[0];
                String tb = o instanceof byte[] ? new String((byte[]) o, StandardCharsets.UTF_8) : String.valueOf(o);
                try { upd("ALTER TABLE " + tb + " CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"); } catch (SQLException ignored) { }
            }
        } catch (SQLException ignored) { }
        // One-time (safe to repeat) fix: English and History were swapped (slot 4 = ඉංග්‍රීසි, slot 5 = ඉතිහාසය).
        // Marks saved with the OLD order are moved to the new slots, so nothing is lost or mixed up.
        try {
            upd("UPDATE exam_results SET slot=104 WHERE slot=4 AND subject=?", "ඉතිහාසය");
            upd("UPDATE exam_results SET slot=4 WHERE slot=5 AND subject=?", "ඉංග්‍රීසි");
            upd("UPDATE exam_results SET slot=5 WHERE slot=104");
        } catch (SQLException ignored) { }
        if (qry("SELECT username FROM users LIMIT 1").isEmpty())   // first run: default principal account
            upd("INSERT INTO users VALUES(?,?,?,?)", "principal", hash("principal123"), "PRINCIPAL", "විදුහල්පති");
        // Principal (විදුහල්පති) login:  user name = upul   |   password = 1234
        // It is saved in the database (the password is stored as a SHA-256 hash) and is created / refreshed at every start-up.
        upd("INSERT INTO users(username,password,role,full_name) VALUES(?,?,?,?) "
                + "ON DUPLICATE KEY UPDATE password=VALUES(password), role=VALUES(role), full_name=VALUES(full_name)",
                "upul", hash("1234"), "PRINCIPAL", "විදුහල්පති");
    }

    static List<Object[]> qry(String sql, Object... p) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < p.length; i++) ps.setObject(i + 1, p[i]);
            try (ResultSet rs = ps.executeQuery()) {
                int n = rs.getMetaData().getColumnCount();
                List<Object[]> l = new ArrayList<>();
                while (rs.next()) {
                    Object[] r = new Object[n];
                    for (int i = 0; i < n; i++) r[i] = rs.getObject(i + 1);
                    l.add(r);
                }
                return l;
            }
        }
    }

    static int upd(String sql, Object... p) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < p.length; i++) ps.setObject(i + 1, p[i]);
            return ps.executeUpdate();
        }
    }

    static String hash(String s) {
        try {
            StringBuilder sb = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8))) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    static String roleName(String r) {
        if ("PRINCIPAL".equals(r)) return "විදුහල්පති";
        if ("OFFICE".equals(r)) return "කාර්යාල කාර්ය සහායක";
        return "පන්ති භාර ගුරුතුමා";
    }

    static final String ST_PASS = "සමත්", ST_WARN = "උනන්දු විය යුතු", ST_FAIL = "අසමත්";
    static final String ST_MID = "මධ්‍යස්ථ";   // passed, no W, but 1 or 2 S grades (counted as "needs effort" too)
    static final String RANK = "ස්ථානය";
    static final String TICK = "✔";
    /** NEW: serial number column ("අංකය") shown BEFORE the registration number: 1, 2, 3, 4, 5 ... */
    static final String SNO = "අංකය";

    // ===== ABSENT (AB) =====
    // A student who did not sit a subject is entered as "AB". It is stored as -1 in the marks column,
    // counts as a W grade, adds 0 to the total, and is shown as "AB" everywhere.
    static final int AB = -1;
    static final int EMPTY = -3;   // (bulk entry) box left empty = no marks

    /** Reads a marks box: 0-100, or "ab" (any case) = absent. Returns -2 when the text is not valid. */
    static int parseMark(String v) {
        v = v.trim();
        if (v.equalsIgnoreCase("ab")) return AB;
        try {
            int x = Integer.parseInt(v);
            return x >= 0 && x <= 100 ? x : -2;
        } catch (NumberFormatException e) { return -2; }
    }

    static String markText(int m) { return m == AB ? "AB" : String.valueOf(m); }

    // ===================================================== COLOURED COLUMNS (total / average / rank / pass / fail / needs-effort)
    /** 0 = normal column, 1 = total, 2 = average, 3 = rank, 4 = pass, 5 = fail, 6 = needs effort, 7 = moderate (මධ්‍යස්ථ) */
    static int kind(String cn) {
        if (cn == null) return 0;
        if (cn.equals("එකතුව")) return 1;
        if (cn.equals("සාමාන්‍යය")) return 2;
        if (cn.equals(RANK)) return 3;
        if (cn.equals(ST_PASS)) return 4;
        if (cn.equals(ST_FAIL)) return 5;
        if (cn.equals(ST_WARN)) return 6;
        if (cn.equals(ST_MID)) return 7;
        return 0;
    }
    // header colour, body colour, pale colour (status columns without a tick)
    static final String[] HEAD_HEX = {"#0B2A6B", "#1E63D6", "#6A1B9A", "#B8860B", "#2E7D32", "#C62828", "#EF6C00", "#00838F"};
    static final String[] BODY_HEX = {"#FFFFFF", "#DCE6F7", "#E8DDF7", "#FFE066", "#C8E6C9", "#FFCDD2", "#FFE0B2", "#B2EBF2"};
    static final String[] PALE_HEX = {"#FFFFFF", "#DCE6F7", "#E8DDF7", "#FFE066", "#F1F8F1", "#FDECEE", "#FFF4E5", "#E8F7F9"};
    static final String[] TEXT_HEX = {"#000000", "#0B2A6B", "#4A148C", "#0B2A6B", "#1B5E20", "#B71C1C", "#E65100", "#006064"};

    /** mk[slot] = marks or null. Returns {A,B,C,S,W, subjects, passes, credits, sinhalaPass, mathsPass}. Slot 1 = Sinhala, 2 = Maths. */
    static int[] tally(Integer[] mk) {
        int[] a = new int[10];
        for (int i = 0; i < mk.length; i++) {
            Integer v = mk[i];
            if (v == null) continue;
            a["ABCSW".indexOf(grade(v))]++;
            a[5]++;
            if (v >= 35) a[6]++;
            if (v >= 50) a[7]++;
            if (i == 1 && v >= 35) a[8] = 1;
            if (i == 2 && v >= 35) a[9] = 1;
        }
        return a;
    }

    static String status(int[] a) {
        if (a[5] == 0) return "ලකුණු ඇතුළත් කර නැත";
        if (a[5] < 9) return "ලකුණු අසම්පූර්ණයි";
        boolean pass = a[6] >= 6 && a[7] >= 3 && a[8] == 1 && a[9] == 1;
        if (!pass) return ST_FAIL;
        if (a[4] >= 1 || a[3] >= 3) return ST_WARN;
        if (a[3] >= 1) return ST_MID;   // 1 or 2 S grades, no W
        return ST_PASS;
    }

    static String grade(int m) { return m >= 75 ? "A" : m >= 65 ? "B" : m >= 50 ? "C" : m >= 35 ? "S" : "W"; }

    /**
     * Class position (rank) for one exam, by TOTAL marks (highest total = 1).
     * Only students who have marks for all 9 subjects are ranked. Equal totals share the same rank (1,2,2,4 ...).
     * Returns reg_no -> rank. The map's size() = number of ranked students.
     */
    static Map<String, Integer> ranks(String exam) throws SQLException {
        Map<String, int[]> tot = new LinkedHashMap<>();   // reg -> {sum, count}
        for (Object[] x : qry("SELECT reg_no, marks FROM exam_results WHERE exam=? AND slot BETWEEN 0 AND 8", exam)) {
            int[] v = tot.computeIfAbsent((String) x[0], k -> new int[2]);
            v[0] += Math.max(0, ((Number) x[1]).intValue());   // AB (absent) adds 0
            v[1]++;
        }
        List<Map.Entry<String, int[]>> l = new ArrayList<>();
        for (Map.Entry<String, int[]> e : tot.entrySet()) if (e.getValue()[1] == 9) l.add(e);
        l.sort((a, b) -> Integer.compare(b.getValue()[0], a.getValue()[0]));
        Map<String, Integer> res = new HashMap<>();
        int pos = 0, prev = -1, rank = 0;
        for (Map.Entry<String, int[]> e : l) {
            pos++;
            if (e.getValue()[0] != prev) { rank = pos; prev = e.getValue()[0]; }
            res.put(e.getKey(), rank);
        }
        return res;
    }

    // ===================================================== COMMON RESULT TABLE (one student / all students / reports)
    static final String[] GENERIC_CATS = {"1 වන කාණ්ඩය", "2 වන කාණ්ඩය", "3 වන කාණ්ඩය"};

    /** NEW: serial no (අංකය), reg, name, 9 subjects, A B C S W, total, average, rank, pass, moderate, fail, needs-effort  (24 columns) */
    static String[] mainCols(String c1, String c2, String c3) {
        List<String> l = new ArrayList<>();
        l.add(SNO);
        l.add("ලියාපදිංචි අංකය"); l.add("නම");
        l.addAll(Arrays.asList(CORE));
        l.add(c1); l.add(c2); l.add(c3);
        l.addAll(Arrays.asList("A", "B", "C", "S", "W", "එකතුව", "සාමාන්‍යය", RANK, ST_PASS, ST_MID, ST_FAIL, ST_WARN));
        return l.toArray(new String[0]);
    }

    /** NEW: puts the serial number n in front of a row (n = 1, 2, 3 ...). */
    static Object[] withNo(int n, Object[] r) {
        Object[] o = new Object[r.length + 1];
        o[0] = n;
        System.arraycopy(r, 0, o, 1, r.length);
        return o;
    }

    /** One result row (23 values, WITHOUT the serial number - use withNo() when adding it to the table).
     *  Failed and moderate (මධ්‍යස්ථ) students are also marked under "උනන්දු විය යුතු". rank may be null. */
    static Object[] resRow(String id, String name, Integer[] a, Integer rank) {
        int[] tl = tally(a);
        int sum = 0;
        for (Integer v : a) if (v != null) sum += Math.max(0, v);   // AB (absent) adds 0
        String st = status(tl);
        Object[] r = new Object[23];
        r[0] = id; r[1] = name;
        for (int i = 0; i < 9; i++) r[2 + i] = a[i] == null ? "-" : a[i] == AB ? "AB" : a[i];
        for (int k = 0; k < 5; k++) r[11 + k] = tl[k];
        r[16] = tl[5] == 0 ? "-" : String.valueOf(sum);
        r[17] = tl[5] == 0 ? "-" : String.format(Locale.ROOT, "%.1f", (double) sum / tl[5]);
        r[18] = rank == null ? "-" : String.valueOf(rank);
        r[19] = ST_PASS.equals(st) ? TICK : "-";
        r[20] = ST_MID.equals(st) ? TICK : "-";
        r[21] = ST_FAIL.equals(st) ? TICK : "-";
        r[22] = (ST_WARN.equals(st) || ST_MID.equals(st) || ST_FAIL.equals(st)) ? TICK : "-";   // moderate + failed are "needs effort" too
        return r;
    }

    /** Column widths for the on-screen table. off = 1 when an extra first column (exam) exists. */
    static void fit(JTable t, int off) {
        t.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        for (int i = 0; i < t.getColumnCount(); i++) {
            int j = i - off, w;
            if (j < 0) w = 170;
            else if (j == 0) w = 70;          // serial no (අංකය)
            else if (j == 1) w = 120;         // registration no
            else if (j == 2) w = 210;         // name
            else if (j <= 11) w = 150;        // 9 subjects
            else if (j <= 16) w = 50;         // A B C S W
            else if (j == 17) w = 75;         // total
            else if (j == 18) w = 90;         // average
            else if (j == 19) w = 75;         // rank
            else w = 120;
            t.getColumnModel().getColumn(i).setPreferredWidth(w);
        }
    }

    /** Summary table (header row + value row). The "needs effort" count includes moderate (මධ්‍යස්ථ) and failed students. */
    static String[][] summaryOf(int total, int pass, int mid, int fail, int warnOnly, int other) {
        return new String[][]{
                {"සම්පූර්ණ සිසුන් ගණන", "සමත් ගණන", "මධ්‍යස්ථ ගණන", "අසමත් ගණන", "උනන්දු විය යුතු ගණන (මධ්‍යස්ථ සහ අසමත් ඇතුළුව)", "ලකුණු අසම්පූර්ණ / නැති ගණන"},
                {String.valueOf(total), String.valueOf(pass), String.valueOf(mid), String.valueOf(fail), String.valueOf(warnOnly + mid + fail), String.valueOf(other)}};
    }

    // ===================================================== UI HELPERS
    static Font font(int style, int size) { return new Font("Nirmala UI", style, size); }

    static Image logoImg;
    static boolean logoTried = false;
    static String logoSearched = "";
    static final String[] LOGO_NAMES = {"logo.jpg", "logo.png", "logo.jpeg", "Logo.jpg", "logo.jpg.jpg", "logo.png.png"};
    static final Map<String, ImageIcon> ICON_CACHE = new HashMap<>();   // scaled logos are made once per size

    /** Looks for the logo in the project folder, next to the compiled classes and on the classpath. */
    static synchronized Image loadLogo() {
        if (logoTried) return logoImg;
        logoTried = true;
        List<File> dirs = new ArrayList<>();
        dirs.add(new File(System.getProperty("user.dir")));
        try {
            File cs = new File(SisuArunaSystem.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            File d = cs.isFile() ? cs.getParentFile() : cs;
            for (int i = 0; i < 4 && d != null; i++) { dirs.add(d); d = d.getParentFile(); }
        } catch (Exception ignored) { }
        for (File d : dirs) {
            logoSearched += d.getAbsolutePath() + "\n";
            File[] list = d.listFiles();
            if (list == null) continue;
            for (File f : list) {   // any file called logo*.jpg / logo*.jpeg / logo*.png (e.g. logo.jpg.jpg, logo.png.jpg)
                String n = f.getName().toLowerCase();
                if (!f.isFile() || !n.startsWith("logo") || !(n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png"))) continue;
                try {
                    Image im = javax.imageio.ImageIO.read(f);
                    if (im != null) { logoImg = im; return im; }
                } catch (IOException ignored) { }
            }
        }
        for (String n : LOGO_NAMES) {
            java.net.URL u = SisuArunaSystem.class.getResource("/" + n);
            if (u == null) continue;
            try {
                Image im = javax.imageio.ImageIO.read(u);
                if (im != null) { logoImg = im; return im; }
            } catch (IOException ignored) { }
        }
        System.err.println("Logo not found. Searched in:\n" + logoSearched);
        return null;
    }

    /** One high quality scaling step (bicubic + quality rendering hints). */
    static BufferedImage drawScaled(Image src, int w, int h) {
        BufferedImage out = new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(src, 0, 0, out.getWidth(), out.getHeight(), null);
        g.dispose();
        return out;
    }

    /**
     * Sharp down-scaling: the picture is halved step by step until it is close to the final size
     * (scaling a big picture to a small size in ONE step is what makes a logo look blurry / jagged).
     */
    static BufferedImage hqScale(Image src, int w, int h) {
        int cw = src.getWidth(null), ch = src.getHeight(null);
        if (cw <= 0 || ch <= 0) return drawScaled(src, w, h);
        Image cur = src;
        while (cw / 2 >= w && ch / 2 >= h) {
            cw /= 2; ch /= 2;
            cur = drawScaled(cur, cw, ch);
        }
        return drawScaled(cur, w, h);
    }

    /** Logo scaled to fit inside s x s (keeps the picture shape, no stretching). */
    static synchronized ImageIcon logoIcon(int s) {
        Image im = loadLogo();
        if (im == null) return null;
        String key = "sq" + s;
        ImageIcon cached = ICON_CACHE.get(key);
        if (cached != null) return cached;
        double k = Math.min((double) s / im.getWidth(null), (double) s / im.getHeight(null));
        int w = Math.max(1, (int) Math.round(im.getWidth(null) * k)), h = Math.max(1, (int) Math.round(im.getHeight(null) * k));
        ImageIcon ic = new ImageIcon(hqScale(im, w, h));
        ICON_CACHE.put(key, ic);
        return ic;
    }

    /**
     * Same logo (white background kept) cut into a smooth circle with a thin gold ring.
     * The logo is drawn at its real shape (not stretched) and scaled with the sharp multi-step method,
     * so the badge stays clear even at small sizes.
     */
    static synchronized ImageIcon roundLogoIcon(int s) {
        Image im = loadLogo();
        if (im == null) return null;
        String key = "round" + s;
        ImageIcon cached = ICON_CACHE.get(key);
        if (cached != null) return cached;
        int ring = Math.max(2, s / 40);                     // gold ring thickness
        int inner = s - ring * 2;                           // picture area inside the ring
        double k = Math.min((double) inner / im.getWidth(null), (double) inner / im.getHeight(null));
        int w = Math.max(1, (int) Math.round(im.getWidth(null) * k)), h = Math.max(1, (int) Math.round(im.getHeight(null) * k));
        BufferedImage scaled = hqScale(im, w, h);

        BufferedImage out = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setColor(Color.WHITE);
        g.fillOval(0, 0, s, s);                             // white round base
        g.setComposite(AlphaComposite.SrcAtop);             // picture only inside the circle
        g.drawImage(scaled, (s - w) / 2, (s - h) / 2, null);
        g.setComposite(AlphaComposite.SrcOver);
        g.setColor(GOLD);                                   // gold ring
        g.setStroke(new BasicStroke(ring));
        g.drawOval(ring / 2, ring / 2, s - ring, s - ring);
        g.dispose();
        ImageIcon ic = new ImageIcon(out);
        ICON_CACHE.put(key, ic);
        return ic;
    }

    static class Btn extends JButton {
        Color bg;
        Btn(String t, Color bg, Color fg) {
            super(t);
            this.bg = bg;
            setForeground(fg);
            setFont(font(Font.BOLD, 14));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(9, 18, 9, 18));
        }
        void setBg(Color c) { bg = c; repaint(); }
        void mark(boolean sel) { setBg(sel ? NAVY : BLUE); setForeground(sel ? GOLD : Color.WHITE); }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(getModel().isRollover() || getModel().isPressed() ? bg.darker() : bg);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    static Btn blue(String t) { return new Btn(t, BLUE, Color.WHITE); }
    static Btn silver(String t) { return new Btn(t, SILVER, Color.BLACK); }
    static Btn red(String t) { return new Btn(t, RED, Color.WHITE); }
    static Btn gold(String t) { return new Btn(t, GOLD, NAVY); }

    /** Small blue button (kept for compatibility). */
    static Btn small(String t) {
        Btn b = blue(t);
        b.setFont(font(Font.BOLD, 12));
        b.setBorder(BorderFactory.createEmptyBorder(5, 12, 5, 12));
        return b;
    }

    static JLabel lbl(String s) { JLabel l = new JLabel(s); l.setFont(font(Font.BOLD, 13)); l.setForeground(NAVY); return l; }

    /** Text field. When it gets the focus its text is selected, so the next typing replaces it. */
    static JTextField tf(int c) {
        JTextField t = new JTextField(c);
        t.setFont(font(Font.PLAIN, 14));
        t.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { SwingUtilities.invokeLater(t::selectAll); }
        });
        return t;
    }
    static javax.swing.border.Border pad(int a) { return BorderFactory.createEmptyBorder(a, a, a, a); }

    // ===================================================== ENTER KEY NAVIGATION
    /** Runs r when Enter is pressed in component c (text fields use their action event, others a key listener). */
    static void onEnter(JComponent c, Runnable r) {
        if (c instanceof JTextField) {
            ((JTextField) c).addActionListener(e -> r.run());
        } else {
            c.addKeyListener(new KeyAdapter() {
                @Override public void keyPressed(KeyEvent e) {
                    if (e.getKeyCode() != KeyEvent.VK_ENTER) return;
                    if (c instanceof JComboBox && ((JComboBox<?>) c).isPopupVisible()) return;   // let the list choose first
                    e.consume();
                    r.run();
                }
            });
        }
    }

    /** Enter moves the focus to the next component in the list; Enter in the last one runs atEnd (may be null). */
    static void chain(Runnable atEnd, JComponent... cs) {
        for (int i = 0; i < cs.length; i++) {
            final JComponent nx = i + 1 < cs.length ? cs[i + 1] : null;
            onEnter(cs[i], () -> {
                if (nx != null) nx.requestFocusInWindow();
                else if (atEnd != null) atEnd.run();
            });
        }
    }

    /** Selects the cell (r, c) and starts editing it so the person can type straight away. */
    static void goCell(JTable t, int r, int c) {
        t.changeSelection(r, c, false, false);
        if (t.editCellAt(r, c)) {
            Component ed = t.getEditorComponent();
            if (ed != null) ed.requestFocusInWindow();
        } else {
            t.requestFocusInWindow();
        }
        t.scrollRectToVisible(t.getCellRect(r, c, true));
    }

    /** Enter in the table: save the cell, go to the next editable cell on the right, then to the next row. */
    static void moveNext(JTable t, Runnable atEnd) {
        if (t.isEditing()) t.getCellEditor().stopCellEditing();
        int rows = t.getRowCount(), cols = t.getColumnCount();
        if (rows == 0) return;
        int fc = 0;
        while (fc < cols && !t.isCellEditable(0, fc)) fc++;
        if (fc >= cols) return;
        int r = t.getSelectedRow(), c = t.getSelectedColumn();
        if (r < 0 || c < 0) { goCell(t, 0, fc); return; }
        c++;
        if (c >= cols) { c = fc; r++; }
        if (r >= rows) { if (atEnd != null) atEnd.run(); return; }
        goCell(t, r, c);
    }

    /** Makes Enter work like "next cell" in a table (no mouse needed). atEnd runs after the very last cell. */
    static void enterNext(JTable t, Runnable atEnd) {
        JTextField ed = new JTextField();
        ed.setFont(font(Font.PLAIN, 14));
        ed.setHorizontalAlignment(SwingConstants.CENTER);
        ed.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { SwingUtilities.invokeLater(ed::selectAll); }
        });
        KeyStroke enter = KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0);
        ed.getInputMap(JComponent.WHEN_FOCUSED).put(enter, "none");   // let Enter reach the table
        DefaultCellEditor ce = new DefaultCellEditor(ed);
        ce.setClickCountToStart(1);
        t.setDefaultEditor(Object.class, ce);
        Action nx = new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { moveNext(t, atEnd); }
        };
        t.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(enter, "nextCellOnEnter");
        t.getInputMap(JComponent.WHEN_FOCUSED).put(enter, "nextCellOnEnter");
        t.getActionMap().put("nextCellOnEnter", nx);
    }

    static JCheckBox rankBox() {
        JCheckBox c = new JCheckBox("ස්ථානය අනුව පෙළගස්වන්න");
        c.setFont(font(Font.BOLD, 13));
        c.setForeground(NAVY);
        c.setOpaque(false);
        return c;
    }

    static JPanel card() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0xD0D7E5)), pad(14)));
        return p;
    }

    /** Card with all four corners rounded (used for the login form). */
    static JPanel roundCard() {
        JPanel p = new JPanel(new GridBagLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(Color.WHITE);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 36, 36);
                g2.setColor(new Color(0xD0D7E5));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 36, 36);
                g2.dispose();
            }
        };
        p.setOpaque(false);
        p.setBorder(pad(30));
        return p;
    }

    static void row(JPanel p, int y, String l, Component c) {
        GridBagConstraints g = new GridBagConstraints();
        g.gridy = y; g.insets = new Insets(6, 6, 6, 6); g.anchor = GridBagConstraints.WEST;
        g.gridx = 0; p.add(lbl(l), g);
        g.gridx = 1; g.fill = GridBagConstraints.HORIZONTAL; g.weightx = 1; p.add(c, g);
    }

    static void full(JPanel p, int y, Component c) {
        GridBagConstraints g = new GridBagConstraints();
        g.gridy = y; g.gridx = 0; g.gridwidth = 2; g.insets = new Insets(6, 6, 6, 6); g.fill = GridBagConstraints.HORIZONTAL;
        p.add(c, g);
    }

    static JComponent footer() {
        JLabel l = new JLabel(FOOT, SwingConstants.CENTER);
        l.setOpaque(true); l.setBackground(NAVY); l.setForeground(GOLD);
        l.setFont(font(Font.PLAIN, 12)); l.setBorder(BorderFactory.createEmptyBorder(7, 5, 7, 5));
        return l;
    }

    static DefaultTableModel model(String... cols) {
        return new DefaultTableModel(cols, 0) { @Override public boolean isCellEditable(int r, int c) { return false; } };
    }

    /** Table header: coloured per column type (total / average / rank / pass / fail / needs effort), navy for the rest. */
    static class HeadRenderer extends DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foc, int r, int c) {
            super.getTableCellRendererComponent(t, v, sel, foc, r, c);
            int k = kind(t.getColumnName(c));
            setBackground(Color.decode(HEAD_HEX[k]));
            setForeground(Color.WHITE);
            setFont(font(Font.BOLD, 14));
            setHorizontalAlignment(SwingConstants.CENTER);
            setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, Color.WHITE));
            return this;
        }
    }

    /**
     * Table cells: coloured total / average columns, rank drawn inside a circle,
     * and the pass / fail / needs-effort columns drawn as a small check box
     * (empty box = not this status, box with a tick = this status).
     */
    static class ResRenderer extends DefaultTableCellRenderer {
        boolean circle = false, box = false, ticked = false;
        Color bgc = Color.WHITE, circleFill = Color.WHITE, boxColor = Color.BLACK;

        @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foc, int r, int c) {
            super.getTableCellRendererComponent(t, v, sel, foc, r, c);
            int k = kind(t.getColumnName(c));
            String s = v == null ? "" : v.toString();
            circle = false; box = false; ticked = false;
            setOpaque(true);
            setFont(font(Font.PLAIN, 14));
            if (k == 0) {
                // serial no (අංකය) is centred and bold, the other normal columns are left aligned
                boolean sn = SNO.equals(t.getColumnName(c));
                setHorizontalAlignment(sn ? SwingConstants.CENTER : SwingConstants.LEFT);
                if (sn) setFont(font(Font.BOLD, 14));
                return this;
            }
            setHorizontalAlignment(SwingConstants.CENTER);
            boolean tick = TICK.equals(s);
            if (k == 1 || k == 2) {
                bgc = Color.decode(BODY_HEX[k]);
                setBackground(bgc); setForeground(Color.decode(TEXT_HEX[k])); setFont(font(Font.BOLD, 14));
            } else if (k == 3) {
                bgc = new Color(0xFF, 0xF6, 0xC9);
                setBackground(bgc); setForeground(NAVY); setFont(font(Font.BOLD, 14));
                if (!"-".equals(s) && !s.isEmpty()) {
                    circle = true;
                    setOpaque(false);
                    int rk = 0;
                    try { rk = Integer.parseInt(s); } catch (NumberFormatException ignored) { }
                    circleFill = rk == 1 ? GOLD : rk == 2 ? new Color(0xD9, 0xD9, 0xD9) : rk == 3 ? new Color(0xE0, 0xA0, 0x60) : Color.WHITE;
                }
            } else {
                // pass / fail / needs effort: small box, with a tick inside when it applies
                box = true;
                ticked = tick;
                boxColor = Color.decode(TEXT_HEX[k]);
                setText("");
                setBackground(Color.decode(tick ? BODY_HEX[k] : PALE_HEX[k]));
            }
            return this;
        }

        @Override protected void paintComponent(Graphics g) {
            if (circle) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(bgc);
                g2.fillRect(0, 0, getWidth(), getHeight());
                int d = Math.min(getHeight() - 4, 26);
                int x = (getWidth() - d) / 2, y = (getHeight() - d) / 2;
                g2.setColor(circleFill);
                g2.fillOval(x, y, d, d);
                g2.setColor(NAVY);
                g2.setStroke(new BasicStroke(1.6f));
                g2.drawOval(x, y, d, d);
                g2.dispose();
            }
            super.paintComponent(g);
            if (box) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                int d = 16;
                int x = (getWidth() - d) / 2, y = (getHeight() - d) / 2;
                g2.setColor(Color.WHITE);
                g2.fillRoundRect(x, y, d, d, 4, 4);
                g2.setColor(ticked ? boxColor : new Color(0x9E, 0x9E, 0x9E));
                g2.setStroke(new BasicStroke(1.5f));
                g2.drawRoundRect(x, y, d, d, 4, 4);
                if (ticked) {   // small tick mark inside the box
                    g2.setColor(boxColor);
                    g2.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.drawLine(x + 3, y + 8, x + 6, y + 12);
                    g2.drawLine(x + 6, y + 12, x + 13, y + 4);
                }
                g2.dispose();
            }
        }
    }

    static JTable table(DefaultTableModel m) {
        JTable t = new JTable(m);
        t.setRowHeight(28); t.setFont(font(Font.PLAIN, 14)); t.setFillsViewportHeight(true);
        t.setGridColor(new Color(0xD0D7E5)); t.setSelectionBackground(new Color(0xBBD3FA)); t.setSelectionForeground(Color.BLACK);
        t.setDefaultRenderer(Object.class, new ResRenderer());
        t.getTableHeader().setDefaultRenderer(new HeadRenderer());
        t.getTableHeader().setPreferredSize(new Dimension(100, 34));
        return t;
    }

    /** Fills a table. When the first column is the serial number (අංකය), 1, 2, 3 ... is added in front of every row automatically. */
    static void fill(DefaultTableModel m, List<Object[]> rows) {
        m.setRowCount(0);
        boolean no = m.getColumnCount() > 0 && SNO.equals(m.getColumnName(0));
        int n = 0;
        for (Object[] r : rows) m.addRow(no ? withNo(++n, r) : r);
    }

    static void info(Component p, String m) { JOptionPane.showMessageDialog(p, m, "Sisu Aruna Thoothanna", JOptionPane.INFORMATION_MESSAGE); }
    static void bad(Component p, String m) { JOptionPane.showMessageDialog(p, m, "දෝෂයකි", JOptionPane.ERROR_MESSAGE); }
    static void err(Component p, Exception e) { bad(p, "දෝෂයක් සිදුවිය:\n" + e.getMessage()); }
    static boolean ask(Component p, String m) { return JOptionPane.showConfirmDialog(p, m, "තහවුරු කරන්න", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION; }

    static String csv(String s) { return "\"" + s.replace("\"", "\"\"") + "\""; }

    static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

    /** Makes a safe file name part (keeps Sinhala letters, digits and underscores). */
    static String safe(String s) { return s.replaceAll("[^\\p{L}\\p{N}\\p{M}_]+", "_"); }

    // ===================================================== HELP / CONTACT WINDOW ("උදව් අවශ්‍යයි")
    /** One contact line of the help window: label, value and a "copy" button (sizes kept moderate so nothing is cut off). */
    static void contactRow(JPanel p, int y, String label, String value, Component parent) {
        GridBagConstraints g = new GridBagConstraints();
        g.gridy = y; g.insets = new Insets(8, 10, 8, 10); g.anchor = GridBagConstraints.WEST;

        JLabel l = new JLabel(label);
        l.setFont(font(Font.BOLD, 15));
        l.setForeground(NAVY);
        g.gridx = 0; p.add(l, g);

        JLabel v = new JLabel(value);
        v.setFont(font(Font.BOLD, 17));
        v.setForeground(BLUE);
        g.gridx = 1; g.weightx = 1; g.fill = GridBagConstraints.HORIZONTAL; p.add(v, g);

        Btn cp = silver("පිටපත් කරන්න");
        cp.setFont(font(Font.BOLD, 13));
        cp.setBorder(BorderFactory.createEmptyBorder(7, 14, 7, 14));
        cp.addActionListener(e -> {
            try {
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(value), null);
                info(parent, "පිටපත් කරන ලදී:\n" + value);
            } catch (Exception x) { bad(parent, "පිටපත් කිරීමට නොහැකි විය."); }
        });
        g.gridx = 2; g.weightx = 0; g.fill = GridBagConstraints.NONE; p.add(cp, g);
    }

    /**
     * Opens the help window: a heading and the developer's phone number and e-mail address.
     * The window is NOT given a fixed big size: pack() makes it exactly as large as its content,
     * the heading text wraps inside a fixed width, so every letter is fully visible.
     */
    static void showHelp(Component parent) {
        Window owner = SwingUtilities.getWindowAncestor(parent);
        JDialog d = new JDialog(owner, "උදව් අවශ්‍යයි", Dialog.ModalityType.APPLICATION_MODAL);
        d.setLayout(new BorderLayout());

        // ----- heading (logo on the left, text on the right; the text wraps inside 460px) -----
        JPanel head = new JPanel(new BorderLayout(14, 0));
        head.setBackground(NAVY);
        head.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        JLabel hl = new JLabel("<html><div style='width:460px'>"
                + "<span style='font-size:16px;color:#FFD100'><b>ගැටළුකාරී අවශ්‍යතා සඳහා සම්බන්ධ කරගන්න</b></span><br>"
                + "<span style='font-size:12px;color:white'>පද්ධතිය භාවිතයේදී ඔබට යම් ගැටළුවක් හෝ උදව්වක් අවශ්‍ය නම්, පහත දුරකථන අංකයට හෝ ඊමේල් ලිපිනයට සම්බන්ධ වන්න.</span>"
                + "</div></html>");
        ImageIcon ic = roundLogoIcon(72);
        if (ic != null) {
            JLabel lg = new JLabel(ic);
            lg.setVerticalAlignment(SwingConstants.CENTER);
            head.add(lg, BorderLayout.WEST);
        }
        head.add(hl, BorderLayout.CENTER);

        // ----- contact details -----
        JPanel box = card();
        JLabel who = new JLabel("පද්ධති සංවර්ධකයා: W. Tharindu Indrajith Subhasinghe");
        who.setFont(font(Font.BOLD, 14));
        who.setForeground(NAVY);
        GridBagConstraints gw = new GridBagConstraints();
        gw.gridx = 0; gw.gridy = 0; gw.gridwidth = 3; gw.anchor = GridBagConstraints.WEST; gw.insets = new Insets(4, 10, 10, 10);
        box.add(who, gw);
        contactRow(box, 1, "දුරකථන අංකය", DEV_PHONE, d);
        contactRow(box, 2, "ඊමේල් ලිපිනය", DEV_EMAIL, d);

        JPanel mid = new JPanel(new GridBagLayout());
        mid.setBackground(BG);
        mid.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        mid.add(box);

        // ----- bottom -----
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 8));
        bottom.setBackground(Color.WHITE);
        bottom.setBorder(BorderFactory.createMatteBorder(3, 0, 0, 0, GOLD));
        Btn close = red("වසන්න");
        close.addActionListener(e -> d.dispose());
        bottom.add(close);

        d.add(head, BorderLayout.NORTH);
        d.add(mid, BorderLayout.CENTER);
        d.add(bottom, BorderLayout.SOUTH);
        d.pack();                                   // window size = exactly what the content needs (small, nothing cut off)
        d.setMinimumSize(d.getSize());
        d.setLocationRelativeTo(owner);
        d.setVisible(true);
    }

    // ===================================================== RESULT GUIDE WINDOW ("ප්‍රතිඵල උපදෙස්")
    static final String G_FONT = "Nirmala UI";

    /** Section heading bar used in the guide. */
    static String gHead(String color, String title) {
        return "<table width='100%' cellpadding='7' cellspacing='0' style='margin-top:14px'><tr><td bgcolor='" + color + "'>"
                + "<font face='" + G_FONT + "' size='5' color='#FFFFFF'><b>" + title + "</b></font></td></tr></table><br>";
    }

    /** One row of a two-column table (coloured label cell + description cell). */
    static String gRow(String labelBg, String labelFg, String label, String text) {
        return "<tr><td bgcolor='" + labelBg + "' width='28%' valign='middle'><font face='" + G_FONT + "' size='4' color='" + labelFg + "'><b>" + label + "</b></font></td>"
                + "<td bgcolor='#FFFFFF' valign='middle'><font face='" + G_FONT + "' size='4' color='#222222'>" + text + "</font></td></tr>";
    }

    static String gTableOpen() { return "<table width='100%' border='1' cellpadding='8' cellspacing='0' bordercolor='#C9D3E8'>"; }

    static String gPara(String text) { return "<p><font face='" + G_FONT + "' size='4' color='#222222'>" + text + "</font></p>"; }

    static String guideHtml() {
        StringBuilder h = new StringBuilder("<html><body bgcolor='#F2F5FB'><div style='margin:10px'>");

        // 1. grades
        h.append(gHead("#0B2A6B", "1. ශ්‍රේණි (ලකුණු අනුව)"));
        h.append(gTableOpen());
        h.append(gRow("#C8E6C9", "#1B5E20", "A ශ්‍රේණිය", "ලකුණු 75 - 100"));
        h.append(gRow("#DCE6F7", "#0B2A6B", "B ශ්‍රේණිය", "ලකුණු 65 - 74"));
        h.append(gRow("#FFF6C9", "#7A5B00", "C ශ්‍රේණිය", "ලකුණු 50 - 64"));
        h.append(gRow("#FFE0B2", "#E65100", "S ශ්‍රේණිය", "ලකුණු 35 - 49"));
        h.append(gRow("#FFCDD2", "#B71C1C", "W ශ්‍රේණිය", "ලකුණු 0 - 34"));
        h.append("</table>");

        // 2. pass rule
        h.append(gHead("#2E7D32", "2. සමත් වීමේ නීතිය"));
        h.append(gPara("සිසුවෙක් <b>සමත්</b> ලෙස සලකන්නේ පහත කොන්දේසි <b>සියල්ලම</b> සපුරා ඇත්නම් පමණි:"));
        h.append(gTableOpen());
        h.append(gRow("#E8F5E9", "#1B5E20", "කොන්දේසිය 1", "විෂය 6ක් <b>S හෝ ඉහළ</b> (ලකුණු 35+) ලබා තිබීම."));
        h.append(gRow("#E8F5E9", "#1B5E20", "කොන්දේසිය 2", "එම විෂයන්ගෙන් අවම වශයෙන් 3ක් <b>C හෝ ඉහළ</b> (ලකුණු 50+) වීම."));
        h.append(gRow("#E8F5E9", "#1B5E20", "කොන්දේසිය 3", "<b>සිංහල භාෂාව හා සාහිත්‍යය</b> විෂයෙන් S හෝ ඉහළ ලැබීම."));
        h.append(gRow("#E8F5E9", "#1B5E20", "කොන්දේසිය 4", "<b>ගණිතය</b> විෂයෙන් S හෝ ඉහළ ලැබීම."));
        h.append("</table>");
        h.append(gPara("<font color='#B71C1C'><b>සටහන:</b></font> ප්‍රතිඵලය තීරණය වන්නේ <b>විෂය 9ටම ලකුණු ඇතුළත් කර ඇති</b> සිසුන්ට පමණි. "
                + "විෂය 9ට අඩුවෙන් ඇතුළත් කර ඇත්නම් \"ලකුණු අසම්පූර්ණයි\" ලෙසත්, කිසිවක් නැත්නම් \"ලකුණු ඇතුළත් කර නැත\" ලෙසත් සලකයි."));
        h.append(gPara("<font color='#B71C1C'><b>AB (විභාගයට පැමිණ නැත):</b></font> සිසුවෙක් විභාගයේ යම් විෂයකට පැමිණ නැත්නම් එම විෂයේ ලකුණු කොටුවට <b>AB</b> ලෙස ඇතුළත් කරන්න. "
                + "එය විෂයක් ඇතුළත් කළ බවට සලකන අතර <b>W ශ්‍රේණියක්</b> ලෙස ගණන් ගනී, එකතුවට ලකුණු <b>0</b> ක් ලෙස එකතු වේ. වගුවල \"AB\" ලෙස පෙන්වයි."));

        // 3. result types
        h.append(gHead("#00838F", "3. ප්‍රතිඵල වර්ග (තීරුවල ✔ වැටෙන ආකාරය)"));
        h.append(gTableOpen());
        h.append(gRow("#C8E6C9", "#1B5E20", "සමත්", "සමත් වීමේ නීතිය සපුරා, <b>W නැති</b> සහ <b>S ශ්‍රේණි එකක්වත් නැති</b> අය. (\"සමත්\" තීරුවේ ✔)"));
        h.append(gRow("#B2EBF2", "#006064", "මධ්‍යස්ථ", "සමත් වූ, W නැති, <b>S ශ්‍රේණි 1ක් හෝ 2ක්</b> ඇති අය. (\"මධ්‍යස්ථ\" තීරුවේත්, \"උනන්දු විය යුතු\" තීරුවේත් ✔)"));
        h.append(gRow("#FFCDD2", "#B71C1C", "අසමත්", "සමත් වීමේ නීතිය නොසපුරන අය. (\"අසමත්\" තීරුවේත්, \"උනන්දු විය යුතු\" තීරුවේත් ✔)"));
        h.append(gRow("#FFE0B2", "#E65100", "උනන්දු විය යුතු", "සමත් වුවත් <b>W එකක් හෝ ඊට වැඩි</b> ගණනක් හෝ <b>S ශ්‍රේණි 3ක් හෝ ඊට වැඩි</b> ගණනක් ඇති අය; "
                + "එමෙන්ම <b>මධ්‍යස්ථ සහ අසමත් සිසුන්ද</b> මෙයට ඇතුළත් වේ (ඔවුන්ගේ ගණනත් මෙම ගණනට එකතු වේ)."));
        h.append(gRow("#EEEEEE", "#555555", "ලකුණු අසම්පූර්ණයි", "විෂය 9ටම ලකුණු ඇතුළත් කර නැති සිසුන්. ප්‍රතිඵලයක් හෝ ස්ථානයක් නොලැබේ."));
        h.append("</table>");

        // 4. rank
        h.append(gHead("#B8860B", "4. ස්ථානය (පන්තියේ ස්ථානය)"));
        h.append(gTableOpen());
        h.append(gRow("#FFE066", "#0B2A6B", "ගණනය කරන ආකාරය", "විෂය 9ටම ලකුණු ඇති සිසුන් අතර <b>මුළු ලකුණු (එකතුව)</b> අනුව ඉහළම එකතුවට 1 වන ස්ථානය ලැබේ."));
        h.append(gRow("#FFE066", "#0B2A6B", "සමාන ලකුණු", "එකතුව සමාන සිසුන්ට <b>සමාන ස්ථානය</b> ලැබේ (උදා: 1, 2, 2, 4 ...)."));
        h.append(gRow("#FFE066", "#0B2A6B", "පෙනුම", "1 වන ස්ථානය රන්වන් ද, 2 වන රිදී ද, 3 වන ලෝකඩ ද වෘත්තයක් තුළ පෙන්වයි."));
        h.append("</table>");

        // 5. columns
        h.append(gHead("#6A1B9A", "5. වගුවේ තීරු"));
        h.append(gTableOpen());
        h.append(gRow("#FFFFFF", "#0B2A6B", "අංකය", "ලියාපදිංචි අංකයට කලින් ඇති <b>අනුපිළිවෙල අංකය</b> (1, 2, 3, 4, 5 ...). වගුවේ පෙනෙන සිසුන් අනුව ස්වයංක්‍රීයව වැටේ; ලියාපදිංචි අංකය නොවේ."));
        h.append(gRow("#DCE6F7", "#0B2A6B", "විෂය 9", "මූලික විෂය 6ත්, සිසුවා තෝරාගත් 1 / 2 / 3 වන කාණ්ඩවල විෂය 3ත් ලකුණු."));
        h.append(gRow("#FFFFFF", "#0B2A6B", "A  B  C  S  W", "එක් එක් ශ්‍රේණියෙන් ලැබූ විෂය ගණන."));
        h.append(gRow("#DCE6F7", "#0B2A6B", "එකතුව", "ඇතුළත් කළ සියලු ලකුණුවල එකතුව."));
        h.append(gRow("#E8DDF7", "#4A148C", "සාමාන්‍යය", "එකතුව ÷ ලකුණු ඇතුළත් කළ විෂය ගණන."));
        h.append(gRow("#FFE066", "#0B2A6B", "ස්ථානය", "ඉහත 4 වන කොටසේ විස්තර කළ පරිදි."));
        h.append(gRow("#C8E6C9", "#1B5E20", "සමත්", "කුඩා කොටුවක් පෙන්වයි; අදාළ සිසුවාට ✔ කොටුව ඇතුළත වැටේ."));
        h.append(gRow("#B2EBF2", "#006064", "මධ්‍යස්ථ", "කුඩා කොටුවක් පෙන්වයි; අදාළ සිසුවාට ✔ වැටේ."));
        h.append(gRow("#FFCDD2", "#B71C1C", "අසමත්", "කුඩා කොටුවක් පෙන්වයි; අදාළ සිසුවාට ✔ වැටේ."));
        h.append(gRow("#FFE0B2", "#E65100", "උනන්දු විය යුතු", "කුඩා කොටුවක් පෙන්වයි; උනන්දු විය යුතු, මධ්‍යස්ථ සහ අසමත් සිසුන්ට ✔ වැටේ."));
        h.append("</table>");

        // 6. buttons
        h.append(gHead("#1E63D6", "6. බටන් වලින් වෙන්නේ මොනවාද?"));
        h.append(gPara("සෑම බටනයක්ම මත ඇති <b>(අංකය)</b> යනු එම පෙරහනට ගැළපෙන සිසුන් ගණනයි. බටනයක් ඔබූ විට වගුවේ ඒ සිසුන් පමණක් බටන් වලට පහළින් පෙන්වයි. "
                + "බටන් <b>කොටස් 6කට</b> වෙන් කර පිළිවෙලට සකසා ඇත; දැනට තෝරාගෙන ඇති බටනය තද නිල් (රන්වන් අකුරු) පාටින් පෙනේ."));
        h.append(gTableOpen());
        h.append(gRow("#DCE6F7", "#0B2A6B", "සියලු සිසුන්", "තෝරාගත් විභාගයට ලකුණු ඇතුළත් කර ඇති සියලු සිසුන් පෙන්වයි."));
        h.append(gRow("#C8E6C9", "#1B5E20", "9A", "විෂය 9ටම A ශ්‍රේණිය ලබාගත් සිසුන්."));
        h.append(gRow("#DCE6F7", "#0B2A6B", "9B", "විෂය 9ටම B ශ්‍රේණිය ලබාගත් සිසුන්."));
        h.append(gRow("#FFF6C9", "#7A5B00", "9C", "විෂය 9ටම C ශ්‍රේණිය ලබාගත් සිසුන්."));
        h.append(gRow("#FFE0B2", "#E65100", "9S", "විෂය 9ටම S ශ්‍රේණිය ලබාගත් සිසුන්."));
        h.append(gRow("#FFCDD2", "#B71C1C", "9W", "විෂය 9ටම W ශ්‍රේණිය ලබාගත් සිසුන්."));
        h.append(gRow("#C8E6C9", "#1B5E20", "සමත් වූවන්", "ප්‍රතිඵලය \"සමත්\" වූ සිසුන්."));
        h.append(gRow("#B2EBF2", "#006064", "මධ්‍යස්ථ", "ප්‍රතිඵලය \"මධ්‍යස්ථ\" වූ සිසුන්."));
        h.append(gRow("#FFCDD2", "#B71C1C", "අසමත් වූවන්", "ප්‍රතිඵලය \"අසමත්\" වූ සිසුන්."));
        h.append(gRow("#FFE0B2", "#E65100", "උනන්දු විය යුතු", "උනන්දු විය යුතු + මධ්‍යස්ථ + අසමත් සිසුන් සියල්ලම."));
        h.append(gRow("#DCE6F7", "#0B2A6B", "A, B, C පමණක් ඇති සිසුන්", "විෂය 9ටම ලකුණු ඇති, S හෝ W එකක්වත් නොමැති සිසුන්."));
        h.append(gRow("#FFE0B2", "#E65100", "S, W ඇති සිසුන්", "S හෝ W ශ්‍රේණියක් එකක් හෝ ඊට වැඩි ගණනක් ඇති සිසුන්."));
        h.append(gRow("#EEEEEE", "#555555", "ලකුණු ඇතුළත් කර නැති සිසුන්",
                "තෝරාගත් විභාගයට <b>විෂයක් සඳහාවත් ලකුණු ඇතුළත් කර නැති</b> සිසුන් (ලියාපදිංචි වී ඇති නමුත් ඒ විභාගයට කිසිදු ලකුණක් නොමැති අය). "
                + "විෂය කිහිපයකට පමණක් ලකුණු ඇති (අසම්පූර්ණ) සිසුන් මෙහි නොපෙන්වයි. ඔවුන්ගේ ලකුණු තීරු \"-\" ලෙසත්, ස්ථානය \"-\" ලෙසත් පෙන්වයි."));
        h.append("</table>");

        h.append(gHead("#1E63D6", "7. \"ශ්‍රේණි පමණක්\" බටන්"));
        h.append(gPara("මේවායින් පෙන්වන්නේ <b>විෂය 9ටම ලකුණු ඇති</b>, සඳහන් ශ්‍රේණි පමණක් (සෑම ශ්‍රේණියක්ම අවම වශයෙන් එක් වරක්) ඇති සිසුන් පමණි. වෙනත් ශ්‍රේණියක් එකක් හෝ තිබුණොත් ඔවුන් නොපෙන්වයි."));
        h.append(gTableOpen());
        h.append(gRow("#DCE6F7", "#0B2A6B", "BC පමණක්", "B සහ C ශ්‍රේණි පමණක් ඇති අය (A, S, W නැත)."));
        h.append(gRow("#DCE6F7", "#0B2A6B", "CS පමණක්", "C සහ S ශ්‍රේණි පමණක් ඇති අය."));
        h.append(gRow("#FFE0B2", "#E65100", "CSW පමණක්", "C, S සහ W ශ්‍රේණි පමණක් ඇති අය (A, B නැත)."));
        h.append(gRow("#DCE6F7", "#0B2A6B", "AB පමණක්", "A සහ B ශ්‍රේණි පමණක් ඇති අය."));
        h.append(gRow("#DCE6F7", "#0B2A6B", "BCS පමණක්", "B, C සහ S ශ්‍රේණි පමණක් ඇති අය."));
        h.append(gRow("#DCE6F7", "#0B2A6B", "BCSW පමණක්", "B, C, S සහ W ශ්‍රේණි පමණක් ඇති අය."));
        h.append(gRow("#C8E6C9", "#1B5E20", "ABCS පමණක්", "A, B, C සහ S ශ්‍රේණි හතරම අවම වශයෙන් එක් වරක් ඇති, W එකක්වත් නැති අය."));
        h.append(gRow("#FFFFFF", "#0B2A6B", "A / B / C / S / W පමණක්", "විෂය 9ම එකම ශ්‍රේණියේ ඇති අය (9A, 9B, 9C, 9S, 9W ට සමානයි)."));
        h.append("</table>");

        h.append(gHead("#455A64", "8. වෙනත් පාලක"));
        h.append(gTableOpen());
        h.append(gRow("#ECEFF1", "#263238", "විභාගය", "ලැයිස්තුවෙන් විභාගය තෝරන විට වගුව සහ බටන් වල ගණන් ස්වයංක්‍රීයව යාවත්කාලීන වේ."));
        h.append(gRow("#ECEFF1", "#263238", "ස්ථානය අනුව පෙළගස්වන්න", "ටික් කළ විට සිසුන් ස්ථානය අනුව (1 වන ස්ථානය මුලින්) පෙළගැසේ. ස්ථානයක් නැති සිසුන් අවසානයේ පෙන්වයි."));
        h.append(gRow("#ECEFF1", "#263238", "දත්ත ගබඩාවේ සුරකින්න", "තෝරාගත් විභාගයේ සියලු සිසුන්ගේ A / B / C / S / W ගණන් සහ ප්‍රතිඵලය දත්ත ගබඩාවේ සුරකියි."));
        h.append(gRow("#ECEFF1", "#263238", "ගොනුවක් ලෙස බාගන්න (A4)", "දැනට වගුවේ පෙනෙන දත්ත Excel (.xlsx), A4 වෙබ් පිටුව (.html - PDF ලෙස මුද්‍රණය කළ හැක) හෝ CSV ලෙස බාගත කරයි. "
                + "ගොනුවේ ඉහළ ශීර්ෂයේ <b>පාසලේ නම සහ පද්ධතියේ නම</b> සිංහලෙන් පෙන්වයි."));
        h.append(gRow("#E8DDF7", "#4A148C", "Excel හි පත්‍ර (Sheets) - එකතුව සහ වෙන වෙනම",
                "සියලු සිසුන්ගේ වාර්තාව Excel (.xlsx) ලෙස බාගන්නා විට, තේරීම් කවුළුවකින් පහත පත්‍ර තෝරාගත හැක: "
                + "<b>All_In_One</b> (සාරාංශ වගුව, ප්‍රතිශත වගුව, සම්මාන සාමාර්ථ වගුව, <b>ශ්‍රේණි මට්ටම් වගුව</b> සහ ප්‍රතිඵල ලොකු වගුව <b>සියල්ල එකම පත්‍රයක</b>), "
                + "<b>Summary</b> (සිසුන් පිළිබඳ සාරාංශය), <b>Percentages</b> (ප්‍රතිඵල සටහන් - ප්‍රතිශත), <b>Credits</b> (සමත් සහ සම්මාන සාමාර්ථ වගුව), "
                + "<b>Grades</b> (ශ්‍රේණි මට්ටම් වගුව) සහ <b>Results</b> (ප්‍රතිඵල ලොකු වගුව). "
                + "ඒවා එකම Excel ගොනුවේ ඇතුළත් වේ; අවශ්‍ය පත්‍ර පමණක් ටික් කර ගත හැක."));
        h.append(gRow("#DCE6F7", "#0B2A6B", "ශ්‍රේණි මට්ටම් වගුව",
                "A, B, C, S, W, ABC, SW, BC, CS, CSW, AB, BCS, BCSW, ABCS <b>පමණක්</b> ඇති සිසුන් ගණන සහ ප්‍රතිශතය පෙන්වයි (විෂය 9ටම ලකුණු ඇති සිසුන් අතරින්). "
                + "\"පමණක්\" යනු සඳහන් සෑම ශ්‍රේණියක්ම අවම වශයෙන් එක් වරක් ඇති අතර වෙනත් ශ්‍රේණියක් නොමැති බවයි."));
        h.append(gRow("#ECEFF1", "#263238", "ප්‍රතිඵල සටහන් (ප්‍රතිශත)", "විභාග 4 සඳහා වෙන වෙනම, විභාගය ලියූ සිසුන් ගණන සහ සමත් / මධ්‍යස්ථ / අසමත් / උනන්දු විය යුතු සිසුන් ගණන සහ ප්‍රතිශත වගුවක් ලෙස පෙන්වයි."));
        h.append("</table>");

        // 9. NEW: pass + credit filters
        h.append(gHead("#6A1B9A", "9. \"සමත් සහ සම්මාන සාමාර්ථ\" බටන් 5"));
        h.append(gPara("<b>සමත්</b> = ලකුණු 35+ (S හෝ ඉහළ). <b>සම්මාන සාමාර්ථ (Credit)</b> = ලකුණු 50+ (C හෝ ඉහළ). "
                + "මේ බටන් 5 සඳහාම <b>විෂය 9ටම ලකුණු ඇතුළත් කර ඇති</b> සිසුන් පමණක් සලකයි. AB (නොපැමිණීම) සමත් හෝ සම්මාන සාමාර්ථයක් ලෙස නොගනී."));
        h.append(gTableOpen());
        h.append(gRow("#E8DDF7", "#4A148C", "සමත් 6 | C 3 | ගණිතය හෝ සිංහල",
                "විෂය 6ක් හෝ ඊට වැඩි ගණනක් සමත්, සම්මාන සාමාර්ථ අවම වශයෙන් 3ක්, ඒවා අතර <b>ගණිතය හෝ සිංහල</b> (එකක්වත්) ඇතුළත්."));
        h.append(gRow("#E8DDF7", "#4A148C", "සමත් 6 | C 3 | ගණිතය සහ සිංහල",
                "විෂය 6ක් හෝ ඊට වැඩි ගණනක් සමත්, සම්මාන සාමාර්ථ අවම වශයෙන් 3ක්, ඒවා අතර <b>ගණිතය සහ සිංහල දෙකම</b> ඇතුළත්."));
        h.append(gRow("#E8DDF7", "#4A148C", "සමත් 6 | C 2 | ගණිතය හෝ සිංහල",
                "විෂය 6ක් හෝ ඊට වැඩි ගණනක් සමත්, සම්මාන සාමාර්ථ <b>හරියටම 2ක්</b>, ඒවා අතර <b>ගණිතය හෝ සිංහල</b> (එකක්වත්) ඇතුළත්."));
        h.append(gRow("#E8DDF7", "#4A148C", "සමත් 5 | C 3 | ගණිතය සහ සිංහල",
                "<b>හරියටම</b> විෂය 5ක් සමත්, සම්මාන සාමාර්ථ අවම වශයෙන් 3ක්, ඒවා අතර <b>ගණිතය සහ සිංහල දෙකම</b> ඇතුළත්."));
        h.append(gRow("#E8DDF7", "#4A148C", "සමත් 5 | C 3 | ගණිතය හෝ සිංහල",
                "<b>හරියටම</b> විෂය 5ක් සමත්, සම්මාන සාමාර්ථ අවම වශයෙන් 3ක්, ඒවා අතර <b>ගණිතය හෝ සිංහල</b> (එකක්වත්) ඇතුළත්."));
        h.append("</table>");

        // 10. marks entry + report hints (moved here from the other windows)
        h.append(gHead("#455A64", "10. ලකුණු ඇතුළත් කිරීම සහ වාර්තා පිළිබඳ උපදෙස්"));
        h.append(gTableOpen());
        h.append(gRow("#FFCDD2", "#B71C1C", "AB (විභාගයට පැමිණ නැත)",
                "විභාගයට පැමිණ නැත්නම් ලකුණු කොටුවට <b>AB</b> ඇතුළත් කරන්න. එය W ශ්‍රේණියක් ලෙස ගණන් ගන්නා අතර එකතුවට 0 ක් එකතු වේ."));
        h.append(gRow("#DCE6F7", "#0B2A6B", "ලකුණු පරාසය", "ලකුණු කොටුවට <b>0 - 100</b> අතර අගයක් හෝ <b>AB</b> පමණක් ඇතුළත් කළ හැක."));
        h.append(gRow("#ECEFF1", "#263238", "හිස් කොටුව (එකවර ඇතුළත් කිරීම)",
                "\"සියලු සිසුන්ගේ ලකුණු එකවර ඇතුළත් කරන්න\" වගුවේ <b>හිස් කොටුව = ලකුණු නැත</b>. සුරකින විට එම විෂයේ කලින් ඇති ලකුණු මැකේ."));
        h.append(gRow("#E8DDF7", "#4A148C", "1 / 2 / 3 වන කාණ්ඩ තීරු",
                "මේ තීරුවල ඇත්තේ සිසුවා තෝරාගත් කාණ්ඩ විෂයයේ ලකුණුයි. එකවර ඇතුළත් කිරීමේ වගුවේ ඒ කොටුවට මූසිකය ගෙනගිය විට හෝ කොටුව තෝරා ගත් විට විෂයේ නම පෙනේ."));
        h.append(gRow("#FFE0B2", "#E65100", "සියලු සිසුන්ගේ ලකුණු වාර්තාව",
                "මධ්‍යස්ථ සහ අසමත් සිසුන්ට \"උනන්දු විය යුතු\" තීරුවේද ✔ වැටේ. ස්ථානය = විෂය 9ටම ලකුණු ඇති සිසුන් අතර මුළු ලකුණු අනුව පන්තියේ ස්ථානය (සමාන ලකුණු සඳහා සමාන ස්ථානය)."));
        h.append(gRow("#C8E6C9", "#1B5E20", "ප්‍රතිශත සටහන",
                "ප්‍රතිශත ගණනය කරන්නේ එම විභාගයට ලකුණු (අවම වශයෙන් එක් විෂයක්වත්) ඇතුළත් කළ සිසුන් ගණනටයි. \"උනන්දු විය යුතු\" ගණනට මධ්‍යස්ථ සහ අසමත් සිසුන්ද ඇතුළත් වේ. "
                + "විෂය 9ටම ලකුණු නොමැති සිසුන් \"ලකුණු අසම්පූර්ණ\" තීරුවේ පෙන්වයි."));
        h.append("</table><br></div></body></html>");
        return h.toString();
    }

    /** Opens the guide window. */
    static void showGuide(Component parent) {
        Window owner = SwingUtilities.getWindowAncestor(parent);
        JDialog d = new JDialog(owner, "ප්‍රතිඵල උපදෙස්", Dialog.ModalityType.APPLICATION_MODAL);
        d.setLayout(new BorderLayout());

        JPanel head = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 10));
        head.setBackground(NAVY);
        JLabel hl = new JLabel("<html><span style='font-size:17px;color:#FFD100'><b>ප්‍රතිඵල උපදෙස්</b></span><br>"
                + "<span style='color:white'>ප්‍රතිඵල ගණනය වන ආකාරය, නීතිරීති සහ බටන් වල කාර්යය</span></html>");
        ImageIcon ic = roundLogoIcon(72);
        if (ic != null) hl.setIcon(ic);
        hl.setIconTextGap(14);
        head.add(hl);

        JEditorPane ep = new JEditorPane();
        ep.setContentType("text/html");
        ep.setEditable(false);
        ep.setText(guideHtml());
        ep.setCaretPosition(0);
        JScrollPane sp = new JScrollPane(ep);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.getVerticalScrollBar().setUnitIncrement(18);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 8));
        bottom.setBackground(Color.WHITE);
        bottom.setBorder(BorderFactory.createMatteBorder(3, 0, 0, 0, GOLD));
        Btn close = red("වසන්න");
        close.addActionListener(e -> d.dispose());
        bottom.add(close);

        d.add(head, BorderLayout.NORTH);
        d.add(sp, BorderLayout.CENTER);
        d.add(bottom, BorderLayout.SOUTH);
        d.setSize(980, 760);
        d.setLocationRelativeTo(owner);
        d.setVisible(true);
    }

    // ===================================================== EXAM RESULT STATISTICS ("ප්‍රතිඵල සටහන් - ප්‍රතිශත")
    static final String[] STAT_COLS = {"විභාගය", "විභාගය ලියූ සිසුන් ගණන", "සමත් ගණන", "සමත් %", "මධ්‍යස්ථ ගණන", "මධ්‍යස්ථ %",
            "අසමත් ගණන", "අසමත් %", "උනන්දු විය යුතු ගණන", "උනන්දු විය යුතු %", "ලකුණු අසම්පූර්ණ ගණන"};

    static String pct(int part, int whole) { return whole == 0 ? "-" : String.format(Locale.ROOT, "%.1f%%", part * 100.0 / whole); }

    /** One row per exam: students who sat, pass / moderate / fail / needs-effort counts and percentages. */
    static List<Object[]> statRows() throws SQLException {
        List<Object[]> out = new ArrayList<>();
        for (String en : EXAMS) {
            Map<String, Integer[]> st = new HashMap<>();
            for (Object[] x : qry("SELECT reg_no,slot,marks FROM exam_results WHERE exam=? AND slot BETWEEN 0 AND 8", en))
                st.computeIfAbsent((String) x[0], k -> new Integer[9])[((Number) x[1]).intValue()] = ((Number) x[2]).intValue();
            int sat = st.size(), pass = 0, mid = 0, warn = 0, fail = 0, inc = 0;
            for (Integer[] a : st.values()) {
                String s = status(tally(a));
                if (ST_PASS.equals(s)) pass++; else if (ST_MID.equals(s)) mid++; else if (ST_WARN.equals(s)) warn++; else if (ST_FAIL.equals(s)) fail++; else inc++;
            }
            int need = warn + mid + fail;   // needs effort includes moderate and failed students
            out.add(new Object[]{en, sat, pass, pct(pass, sat), mid, pct(mid, sat), fail, pct(fail, sat), need, pct(need, sat), inc});
        }
        return out;
    }

    /** Colour group of a statistics column (index into the HEAD_HEX / BODY_HEX tables). */
    static int statKind(int c) { return c <= 1 || c == 10 ? 0 : c <= 3 ? 4 : c <= 5 ? 7 : c <= 7 ? 5 : 6; }

    static class StatHead extends DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foc, int r, int c) {
            super.getTableCellRendererComponent(t, "<html><div style='text-align:center'>" + v + "</div></html>", sel, foc, r, c);
            setBackground(Color.decode(HEAD_HEX[statKind(c)]));
            setForeground(Color.WHITE);
            setFont(font(Font.BOLD, 13));
            setHorizontalAlignment(SwingConstants.CENTER);
            setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, Color.WHITE));
            return this;
        }
    }

    static class StatCell extends DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foc, int r, int c) {
            super.getTableCellRendererComponent(t, v, sel, foc, r, c);
            int k = statKind(c);
            setBackground(Color.decode(c % 2 == 1 && c >= 3 ? BODY_HEX[k] : PALE_HEX[k]));   // % columns a little stronger
            setForeground(Color.decode(TEXT_HEX[k]));
            setFont(font(c == 0 || (c >= 3 && c % 2 == 1) ? Font.BOLD : Font.PLAIN, 14));
            setHorizontalAlignment(c == 0 ? SwingConstants.LEFT : SwingConstants.CENTER);
            return this;
        }
    }

    /** Window with the percentage table (one row for each of the 4 exams). */
    static void showStats(Component parent) {
        Window owner = SwingUtilities.getWindowAncestor(parent);
        JDialog d = new JDialog(owner, "ප්‍රතිඵල සටහන් - ප්‍රතිශත", Dialog.ModalityType.APPLICATION_MODAL);
        d.setLayout(new BorderLayout());

        JPanel head = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 10));
        head.setBackground(NAVY);
        JLabel hl = new JLabel("<html><span style='font-size:17px;color:#FFD100'><b>ප්‍රතිඵල සටහන් - ප්‍රතිශත</b></span><br>"
                + "<span style='color:white'>එක් එක් විභාගයේ සමත් / මධ්‍යස්ථ / අසමත් / උනන්දු විය යුතු සිසුන් ගණන සහ ප්‍රතිශත</span></html>");
        ImageIcon ic = roundLogoIcon(72);
        if (ic != null) hl.setIcon(ic);
        hl.setIconTextGap(14);
        head.add(hl);

        DefaultTableModel m = model(STAT_COLS);
        try { fill(m, statRows()); } catch (Exception x) { err(parent, x); }
        JTable t = table(m);
        t.setDefaultRenderer(Object.class, new StatCell());
        t.getTableHeader().setDefaultRenderer(new StatHead());
        t.getTableHeader().setPreferredSize(new Dimension(100, 58));
        t.setRowHeight(36);
        t.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        t.getColumnModel().getColumn(0).setPreferredWidth(190);
        JScrollPane sp = new JScrollPane(t);
        sp.setBorder(pad(10));

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 8));
        bottom.setBackground(Color.WHITE);
        bottom.setBorder(BorderFactory.createMatteBorder(3, 0, 0, 0, GOLD));
        Btn dl = gold("ගොනුවක් ලෙස බාගන්න (A4)");
        Btn close = red("වසන්න");
        Btn gd = gold("ප්‍රතිඵල උපදෙස්");
        gd.addActionListener(e -> showGuide(d));
        dl.addActionListener(e -> export(t, d, "ප්‍රතිඵල_සටහන්_ප්‍රතිශත",
                new String[]{"විභාග ප්‍රතිඵල සටහන - ප්‍රතිශත වගුව (11 ශ්‍රේණිය)", "ප්‍රතිශත = විභාගය ලියූ (ලකුණු ඇතුළත් කළ) සිසුන් ගණනට අනුව"}, null));
        close.addActionListener(e -> d.dispose());
        bottom.add(dl); bottom.add(gd); bottom.add(close);

        JPanel center = new JPanel(new BorderLayout());
        center.add(sp, BorderLayout.CENTER);
        d.add(head, BorderLayout.NORTH);
        d.add(center, BorderLayout.CENTER);
        d.add(bottom, BorderLayout.SOUTH);
        d.setSize(1250, 520);
        d.setLocationRelativeTo(owner);
        d.setVisible(true);
    }

    // ===================================================== REAL EXCEL (.xlsx) WRITER  (no external library needed)
    static final String XH = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>";
    static final String NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    // cell style ids (see styles xml below)
    static final int S_TITLE = 1, S_SUB = 2, S_HEAD = 3, S_CELL = 4, S_LEFT = 5, S_PASS = 6, S_FAIL = 7, S_WARN = 8, S_SVAL = 9, S_SLAB = 10, S_AVG = 11,
            S_TOT = 12, S_RANK = 13, S_HTOT = 14, S_HAVG = 15, S_HRANK = 16, S_HPASS = 17, S_HFAIL = 18, S_HWARN = 19, S_PP = 20, S_PF = 21, S_PW = 22, S_HMID = 23, S_MID = 24, S_PM = 25;

    /** Header style id for the Excel file, by column kind. */
    static int headStyle(String cn) {
        switch (kind(cn)) {
            case 1: return S_HTOT;
            case 2: return S_HAVG;
            case 3: return S_HRANK;
            case 4: return S_HPASS;
            case 5: return S_HFAIL;
            case 6: return S_HWARN;
            case 7: return S_HMID;
            default: return S_HEAD;
        }
    }

    static String colName(int c) {
        StringBuilder s = new StringBuilder();
        c++;
        while (c > 0) { int r = (c - 1) % 26; s.insert(0, (char) ('A' + r)); c = (c - 1) / 26; }
        return s.toString();
    }

    static String rowOpen(int r, int ht) {
        return "<row r=\"" + (r + 1) + "\"" + (ht > 0 ? " ht=\"" + ht + "\" customHeight=\"1\"" : "") + ">";
    }

    /** Writes one cell. Numbers are written as real numbers unless forceText is true. */
    static void xcell(StringBuilder sb, int r, int c, Object v, int style, boolean forceText) {
        String ref = colName(c) + (r + 1);
        String s = v == null ? "" : v.toString();
        if (s.isEmpty()) { sb.append("<c r=\"").append(ref).append("\" s=\"").append(style).append("\"/>"); return; }
        if (!forceText && s.matches("-?\\d+(\\.\\d+)?"))
            sb.append("<c r=\"").append(ref).append("\" s=\"").append(style).append("\"><v>").append(s).append("</v></c>");
        else
            sb.append("<c r=\"").append(ref).append("\" s=\"").append(style).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
              .append(esc(s)).append("</t></is></c>");
    }

    static double colW(String cn, int maxLen) {
        if (cn.equals(SNO)) return 8;                       // serial no (අංකය)
        if (cn.equals("ලියාපදිංචි අංකය")) return 17;
        if (cn.equals("නම")) return Math.max(28, Math.min(40, maxLen * 1.3 + 2));
        if (cn.equals("විභාගය")) return 24;
        if (cn.equals(GR_COL)) return Math.max(34, Math.min(50, maxLen * 1.3 + 2));
        if (cn.length() == 1) return 6;                     // A B C S W
        if (cn.equals("එකතුව")) return 9;
        if (cn.equals("සාමාන්‍යය")) return 11;
        if (cn.equals(RANK)) return 10;
        if (cn.equals(ST_PASS) || cn.equals(ST_MID) || cn.equals(ST_FAIL) || cn.equals(ST_WARN)) return 13;
        return Math.max(14, Math.min(38, maxLen * 1.3 + 2));
    }

    static String xf(int font, int fill, int border, int numFmt, String horiz, boolean wrap) {
        return "<xf numFmtId=\"" + numFmt + "\" fontId=\"" + font + "\" fillId=\"" + fill + "\" borderId=\"" + border + "\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\""
                + (numFmt > 0 ? " applyNumberFormat=\"1\"" : "") + " applyAlignment=\"1\"><alignment horizontal=\"" + horiz + "\" vertical=\"center\""
                + (wrap ? " wrapText=\"1\"" : "") + "/></xf>";
    }

    static String stylesXml() {
        String fn = "<name val=\"Nirmala UI\"/>";
        StringBuilder s = new StringBuilder(XH);
        s.append("<styleSheet xmlns=\"").append(NS).append("\">");
        s.append("<numFmts count=\"1\"><numFmt numFmtId=\"164\" formatCode=\"0.0\"/></numFmts>");
        s.append("<fonts count=\"6\">")
         .append("<font><sz val=\"10\"/>").append(fn).append("</font>")
         .append("<font><b/><sz val=\"14\"/><color rgb=\"FF0B2A6B\"/>").append(fn).append("</font>")
         .append("<font><b/><sz val=\"10\"/><color rgb=\"FF0B2A6B\"/>").append(fn).append("</font>")
         .append("<font><b/><sz val=\"10\"/><color rgb=\"FFFFFFFF\"/>").append(fn).append("</font>")
         .append("<font><b/><sz val=\"11\"/>").append(fn).append("</font>")
         .append("<font><b/><sz val=\"10\"/>").append(fn).append("</font>")
         .append("</fonts>");
        // fills: 0 none, 1 gray125, 2 navy, 3 green, 4 red, 5 orange, 6 light blue, 7 gold, 8 lavender,
        //        9 head blue, 10 head purple, 11 head dark gold, 12 head green, 13 head red, 14 head orange,
        //        15 pale green, 16 pale red, 17 pale orange
        s.append("<fills count=\"21\">")
         .append("<fill><patternFill patternType=\"none\"/></fill>")
         .append("<fill><patternFill patternType=\"gray125\"/></fill>");
        for (String c : new String[]{"FF0B2A6B", "FFC8E6C9", "FFFFCDD2", "FFFFE0B2", "FFDCE6F7", "FFFFE066", "FFE8DDF7",
                "FF1E63D6", "FF6A1B9A", "FFB8860B", "FF2E7D32", "FFC62828", "FFEF6C00", "FFF1F8F1", "FFFDECEE", "FFFFF4E5", "FF00838F", "FFB2EBF2", "FFE8F7F9"})
            s.append("<fill><patternFill patternType=\"solid\"><fgColor rgb=\"").append(c).append("\"/><bgColor indexed=\"64\"/></patternFill></fill>");
        s.append("</fills>");
        s.append("<borders count=\"2\"><border><left/><right/><top/><bottom/><diagonal/></border>")
         .append("<border><left style=\"thin\"><color rgb=\"FF000000\"/></left><right style=\"thin\"><color rgb=\"FF000000\"/></right>")
         .append("<top style=\"thin\"><color rgb=\"FF000000\"/></top><bottom style=\"thin\"><color rgb=\"FF000000\"/></bottom><diagonal/></border></borders>");
        s.append("<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>");
        s.append("<cellXfs count=\"26\">")
         .append(xf(0, 0, 0, 0, "left", false))      // 0 default
         .append(xf(1, 0, 0, 0, "left", false))      // 1 title
         .append(xf(2, 0, 0, 0, "left", false))      // 2 sub heading
         .append(xf(3, 2, 1, 0, "center", true))     // 3 table header (navy)
         .append(xf(0, 0, 1, 0, "center", false))    // 4 normal cell
         .append(xf(0, 0, 1, 0, "left", false))      // 5 left aligned cell
         .append(xf(5, 3, 1, 0, "center", false))    // 6 pass tick (green)
         .append(xf(5, 4, 1, 0, "center", false))    // 7 fail tick (red)
         .append(xf(5, 5, 1, 0, "center", false))    // 8 warn tick (orange)
         .append(xf(4, 0, 1, 0, "center", false))    // 9 summary value
         .append(xf(5, 6, 1, 0, "left", true))       // 10 summary label
         .append(xf(5, 8, 1, 164, "center", false))  // 11 average 0.0 (lavender, bold)
         .append(xf(5, 6, 1, 0, "center", false))    // 12 total (light blue, bold)
         .append(xf(5, 7, 1, 0, "center", false))    // 13 rank (gold, bold)
         .append(xf(3, 9, 1, 0, "center", true))     // 14 header total (blue)
         .append(xf(3, 10, 1, 0, "center", true))    // 15 header average (purple)
         .append(xf(3, 11, 1, 0, "center", true))    // 16 header rank (dark gold)
         .append(xf(3, 12, 1, 0, "center", true))    // 17 header pass (green)
         .append(xf(3, 13, 1, 0, "center", true))    // 18 header fail (red)
         .append(xf(3, 14, 1, 0, "center", true))    // 19 header needs effort (orange)
         .append(xf(0, 15, 1, 0, "center", false))   // 20 pale pass (no tick)
         .append(xf(0, 16, 1, 0, "center", false))   // 21 pale fail (no tick)
         .append(xf(0, 17, 1, 0, "center", false))   // 22 pale warn (no tick)
         .append(xf(3, 18, 1, 0, "center", true))    // 23 header moderate (teal)
         .append(xf(5, 19, 1, 0, "center", false))   // 24 moderate tick (teal)
         .append(xf(0, 20, 1, 0, "center", false))   // 25 pale moderate (no tick)
         .append("</cellXfs>");
        s.append("<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>");
        return s.toString();
    }

    static void zput(ZipOutputStream z, String name, String content) throws IOException {
        z.putNextEntry(new ZipEntry(name));
        z.write(content.getBytes(StandardCharsets.UTF_8));
        z.closeEntry();
    }

    /**
     * One block (table) inside an Excel sheet.
     *  - table block   : m != null  (a normal table with a coloured header row)
     *  - summary block : m == null and summary != null  (row 0 = headings, row 1 = values; printed as "label | value" lines)
     */
    static class XBlock {
        final String title;
        final TableModel m;
        final String[][] summary;
        XBlock(String title, TableModel m, String[][] summary) { this.title = title; this.m = m; this.summary = summary; }
        static XBlock tab(String title, TableModel m) { return new XBlock(title, m, null); }
        static XBlock sum(String title, String[][] s) { return new XBlock(title, null, s); }
    }

    /** One worksheet (sheet) of the Excel file: its own headings and one or MANY blocks (tables) stacked under each other. */
    static class XSheet {
        final String name;            // sheet (tab) name - plain English letters only
        final List<String> hd;
        final List<XBlock> blocks;
        XSheet(String name, List<String> hd, List<XBlock> blocks) {
            this.name = name; this.hd = hd; this.blocks = blocks;
        }
        /** Old style: one main table with an optional summary table before it. */
        XSheet(String name, TableModel m, List<String> hd, String[][] summary) {
            this(name, hd, legacyBlocks(m, summary));
        }
    }

    static List<XBlock> legacyBlocks(TableModel m, String[][] summary) {
        List<XBlock> l = new ArrayList<>();
        if (summary != null) l.add(XBlock.sum("වගුව 1 - සිසුන් පිළිබඳ සාරාංශය", summary));
        l.add(XBlock.tab(summary != null ? "වගුව 2 - ප්‍රතිඵල වගුව" : "ප්‍රතිඵල වගුව", m));
        return l;
    }

    /** Old single-sheet call (kept so other code keeps working). */
    static void writeXlsx(File f, TableModel m, List<String> hd, String[][] summary) throws IOException {
        writeXlsx(f, Collections.singletonList(new XSheet("Results", m, hd, summary)));
    }

    /**
     * Builds the XML of one worksheet. All blocks are written one under the other.
     * headerRowOut[0] receives the 1-based header row (used for "print titles") - only when the sheet has exactly ONE table, otherwise 0.
     */
    static String sheetXml(List<String> hd, List<XBlock> blocks, int[] headerRowOut) {
        int nc = 3, tables = 0;
        for (XBlock b : blocks) if (b.m != null) { nc = Math.max(nc, b.m.getColumnCount()); tables++; }
        boolean land = nc > 8;
        double[] cw = new double[nc];
        StringBuilder sd = new StringBuilder();
        List<String> merges = new ArrayList<>();
        headerRowOut[0] = 0;
        int r = 0;

        // headings (the first two lines = Sinhala school name + Sinhala system name, both shown as big titles)
        for (int i = 0; i < hd.size(); i++) {
            sd.append(rowOpen(r, i < 2 ? 26 : 19));
            xcell(sd, r, 0, hd.get(i), i < 2 ? S_TITLE : S_SUB, true);
            sd.append("</row>");
            if (nc > 1) merges.add("A" + (r + 1) + ":" + colName(nc - 1) + (r + 1));
            r++;
        }
        r++;   // blank row

        for (XBlock b : blocks) {
            // block title
            sd.append(rowOpen(r, 22));
            xcell(sd, r, 0, b.title, S_SUB, true);
            sd.append("</row>");
            r++;

            if (b.m == null) {
                // summary block (one line per item: label in A:B, value in C)
                cw[0] = Math.max(cw[0], 17); cw[1] = Math.max(cw[1], 28); cw[2] = Math.max(cw[2], 14);
                for (int i = 0; i < b.summary[0].length; i++) {
                    sd.append(rowOpen(r, b.summary[0][i].length() > 38 ? 34 : 20));
                    xcell(sd, r, 0, b.summary[0][i], S_SLAB, true);
                    xcell(sd, r, 1, "", S_SLAB, true);
                    xcell(sd, r, 2, b.summary[1][i], S_SVAL, false);
                    sd.append("</row>");
                    merges.add("A" + (r + 1) + ":B" + (r + 1));
                    r++;
                }
                r++;   // blank row
            } else {
                TableModel m = b.m;
                int bc = m.getColumnCount(), bn = m.getRowCount();
                if (tables == 1) headerRowOut[0] = r + 1;   // 1-based, used for "print titles"
                sd.append(rowOpen(r, land ? 66 : 32));
                for (int c = 0; c < bc; c++) xcell(sd, r, c, m.getColumnName(c), headStyle(m.getColumnName(c)), true);
                sd.append("</row>");
                r++;

                int[] maxLen = new int[bc];
                for (int i = 0; i < bn; i++) {
                    sd.append(rowOpen(r, 0));
                    for (int c = 0; c < bc; c++) {
                        String cn = m.getColumnName(c);
                        Object v = m.getValueAt(i, c);
                        String s = v == null ? "" : v.toString();
                        maxLen[c] = Math.max(maxLen[c], s.length());
                        int style = S_CELL;
                        boolean text = false;
                        int kd = kind(cn);
                        if (cn.equals("ලියාපදිංචි අංකය") || cn.equals("නම") || cn.equals("විභාගය") || cn.equals(GR_COL)) { style = S_LEFT; text = true; }
                        else if (kd == 1) style = S_TOT;
                        else if (kd == 2) style = S_AVG;
                        else if (kd == 3) style = S_RANK;
                        else if (kd >= 4) {
                            boolean tk = TICK.equals(s);
                            style = kd == 4 ? (tk ? S_PASS : S_PP) : kd == 5 ? (tk ? S_FAIL : S_PF) : kd == 7 ? (tk ? S_MID : S_PM) : (tk ? S_WARN : S_PW);
                        }
                        else if (TICK.equals(s)) style = S_PASS;   // tick in a credits column
                        xcell(sd, r, c, s, style, text);
                    }
                    sd.append("</row>");
                    r++;
                }
                for (int c = 0; c < bc; c++) cw[c] = Math.max(cw[c], colW(m.getColumnName(c), maxLen[c]));
                r++;   // blank row between tables
            }
        }

        StringBuilder x = new StringBuilder(XH);
        x.append("<worksheet xmlns=\"").append(NS).append("\"><sheetPr><pageSetUpPr fitToPage=\"1\"/></sheetPr>")
         .append("<sheetViews><sheetView showGridLines=\"0\" workbookViewId=\"0\"/></sheetViews>")
         .append("<sheetFormatPr defaultRowHeight=\"18\" customHeight=\"1\"/><cols>");
        for (int c = 0; c < nc; c++)
            x.append("<col min=\"").append(c + 1).append("\" max=\"").append(c + 1).append("\" width=\"")
             .append(String.format(Locale.ROOT, "%.1f", cw[c] == 0 ? 14 : cw[c])).append("\" customWidth=\"1\"/>");
        x.append("</cols><sheetData>").append(sd).append("</sheetData>");
        if (!merges.isEmpty()) {
            x.append("<mergeCells count=\"").append(merges.size()).append("\">");
            for (String mg : merges) x.append("<mergeCell ref=\"").append(mg).append("\"/>");
            x.append("</mergeCells>");
        }
        x.append("<printOptions horizontalCentered=\"1\"/>")
         .append("<pageMargins left=\"0.3\" right=\"0.3\" top=\"0.4\" bottom=\"0.4\" header=\"0.2\" footer=\"0.2\"/>")
         .append("<pageSetup paperSize=\"9\" orientation=\"").append(land ? "landscape" : "portrait").append("\" fitToWidth=\"1\" fitToHeight=\"0\"/>")
         .append("</worksheet>");
        return x.toString();
    }

    /** Writes an Excel file with one worksheet (tab) for every XSheet in the list. */
    static void writeXlsx(File f, List<XSheet> sheets) throws IOException {
        int n = sheets.size();
        String[] xml = new String[n];
        int[] hdr = new int[n];
        for (int i = 0; i < n; i++) {
            int[] h = new int[1];
            XSheet s = sheets.get(i);
            xml[i] = sheetXml(s.hd, s.blocks, h);
            hdr[i] = h[0];
        }

        StringBuilder wb = new StringBuilder(XH);
        wb.append("<workbook xmlns=\"").append(NS).append("\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>");
        for (int i = 0; i < n; i++)
            wb.append("<sheet name=\"").append(esc(sheets.get(i).name)).append("\" sheetId=\"").append(i + 1).append("\" r:id=\"rId").append(i + 1).append("\"/>");
        wb.append("</sheets>");
        StringBuilder dn = new StringBuilder();
        for (int i = 0; i < n; i++)
            if (hdr[i] > 0)
                dn.append("<definedName name=\"_xlnm.Print_Titles\" localSheetId=\"").append(i).append("\">")
                  .append(sheets.get(i).name).append("!$").append(hdr[i]).append(":$").append(hdr[i]).append("</definedName>");
        if (dn.length() > 0) wb.append("<definedNames>").append(dn).append("</definedNames>");
        wb.append("</workbook>");

        StringBuilder wbRels = new StringBuilder(XH);
        wbRels.append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
        for (int i = 0; i < n; i++)
            wbRels.append("<Relationship Id=\"rId").append(i + 1).append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet")
                  .append(i + 1).append(".xml\"/>");
        wbRels.append("<Relationship Id=\"rId").append(n + 1).append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>")
              .append("</Relationships>");

        String rels = XH + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + "</Relationships>";

        StringBuilder types = new StringBuilder(XH);
        types.append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
             .append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
             .append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
             .append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>");
        for (int i = 0; i < n; i++)
            types.append("<Override PartName=\"/xl/worksheets/sheet").append(i + 1).append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
        types.append("<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>")
             .append("</Types>");

        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(f), StandardCharsets.UTF_8)) {
            zput(z, "[Content_Types].xml", types.toString());
            zput(z, "_rels/.rels", rels);
            zput(z, "xl/workbook.xml", wb.toString());
            zput(z, "xl/_rels/workbook.xml.rels", wbRels.toString());
            zput(z, "xl/styles.xml", stylesXml());
            for (int i = 0; i < n; i++) zput(z, "xl/worksheets/sheet" + (i + 1) + ".xml", xml[i]);
        }
    }

    // ===================================================== EXTRA EXCEL SHEETS FOR THE "ALL STUDENTS" REPORT
    // Credits (සම්මාන) sheet, Percentages (ප්‍රතිශත) sheet and Grades (ශ්‍රේණි මට්ටම්) sheet. They can be saved as separate
    // sheets AND/OR inside the combined "All_In_One" sheet of the same Excel file.

    static String stamp() { return "සකස් කළ දිනය: " + java.time.LocalDateTime.now().toString().replace('T', ' ').substring(0, 16); }

    /** The first heading lines of every downloaded file: the Sinhala school name and the Sinhala system name (same as the login window). */
    static List<String> baseHead() {
        List<String> hd = new ArrayList<>();
        hd.add(SI_SCHOOL);
        hd.add(SI_SYSTEM);
        return hd;
    }

    static List<String> heads(String... lines) {
        List<String> hd = baseHead();
        hd.addAll(Arrays.asList(lines));
        hd.add(stamp());
        return hd;
    }

    /** "Passes + credits" sheet: every student who has all 9 subjects, with a tick under each of the 5 credit conditions.
     *  blocks.get(0) = small count summary, blocks.get(1) = the credits table. The first column is the serial number (අංකය). */
    static XSheet creditSheet(String exam) throws SQLException {
        Map<String, Integer[]> st = new LinkedHashMap<>();
        Map<String, String> nm = new HashMap<>();
        for (Object[] x : qry("SELECT s.reg_no,s.name,r.slot,r.marks FROM students s JOIN exam_results r ON r.reg_no=s.reg_no WHERE r.exam=? ORDER BY s.reg_no", exam)) {
            String id = (String) x[0];
            nm.put(id, (String) x[1]);
            Integer[] a = st.computeIfAbsent(id, k -> new Integer[9]);
            int slot = ((Number) x[2]).intValue();
            if (slot >= 0 && slot < 9) a[slot] = ((Number) x[3]).intValue();
        }
        String[] cols = new String[7 + 5];
        cols[0] = SNO; cols[1] = "ලියාපදිංචි අංකය"; cols[2] = "නම";
        cols[3] = "සමත් විෂය ගණන (35+)"; cols[4] = "සම්මාන විෂය ගණන (50+)";
        cols[5] = "ගණිතය ලකුණු"; cols[6] = "සිංහල ලකුණු";
        for (int i = 0; i < 5; i++) cols[7 + i] = ReportPanel.NAMES[ReportPanel.FIRST_CR + i];
        DefaultTableModel cm = model(cols);
        int[] cnt = new int[5];
        for (Map.Entry<String, Integer[]> e : st.entrySet()) {
            Integer[] mk = e.getValue();
            int[] a = tally(mk);
            if (a[5] != 9) continue;   // only students with all 9 subjects
            int sum = 0;
            for (Integer v : mk) if (v != null) sum += Math.max(0, v);
            Object[] r = new Object[]{e.getKey(), nm.get(e.getKey()), a[0], a[1], a[2], a[3], a[4], a[5],
                    sum, String.format(Locale.ROOT, "%.1f", (double) sum / a[5]), status(a), mk};
            Object[] row = new Object[12];
            row[0] = cm.getRowCount() + 1;   // serial no (1, 2, 3 ...)
            row[1] = e.getKey(); row[2] = nm.get(e.getKey());
            row[3] = a[6]; row[4] = a[7];
            row[5] = mk[2] == null ? "-" : markText(mk[2]);
            row[6] = mk[1] == null ? "-" : markText(mk[1]);
            for (int i = 0; i < 5; i++) {
                boolean ok = ReportPanel.matches(r, ReportPanel.CR + (i + 1));
                row[7 + i] = ok ? TICK : "-";
                if (ok) cnt[i]++;
            }
            cm.addRow(row);
        }
        String[][] summ = new String[2][6];
        summ[0][0] = "විෂය 9ටම ලකුණු ඇති සිසුන් ගණන";
        summ[1][0] = String.valueOf(cm.getRowCount());
        for (int i = 0; i < 5; i++) {
            summ[0][1 + i] = ReportPanel.NAMES[ReportPanel.FIRST_CR + i] + " - සිසුන් ගණන";
            summ[1][1 + i] = String.valueOf(cnt[i]);
        }
        List<XBlock> bl = new ArrayList<>();
        bl.add(XBlock.sum("සම්මාන සාමාර්ථ ගණන් සාරාංශය", summ));
        bl.add(XBlock.tab("සමත් සහ සම්මාන සාමාර්ථ වගුව", cm));
        return new XSheet("Credits", heads("සමත් සහ සම්මාන සාමාර්ථ වාර්තාව (11 ශ්‍රේණිය)", "විභාගය: " + exam,
                "සමත් = ලකුණු 35+   |   සම්මාන සාමාර්ථ (Credit) = ලකුණු 50+   |   විෂය 9ටම ලකුණු ඇති සිසුන් පමණි"), bl);
    }

    // ----- "grade levels" table (A only, B only, C only, S only, W only, ABC only, SW only, BC only, CS only, CSW only, AB only, BCS only, BCSW only, ABCS only)
    static final String GR_COL = "ශ්‍රේණි සංයෝජනය";
    static final String[] GR_KEYS = {"A", "B", "C", "S", "W", "ABC", "SW", "BC", "CS", "CSW", "AB", "BCS", "BCSW", "ABCS"};

    /**
     * Grade levels sheet: for the chosen exam it counts the students (who have marks for all 9 subjects) that have ONLY the
     * listed grades (every listed grade at least once, no other grade). Gives the number of students and the percentage.
     * blocks.get(0) = the grade levels table.
     */
    static XSheet gradeSheet(String exam) throws SQLException {
        Map<String, Integer[]> st = new LinkedHashMap<>();
        for (Object[] x : qry("SELECT reg_no,slot,marks FROM exam_results WHERE exam=? AND slot BETWEEN 0 AND 8", exam))
            st.computeIfAbsent((String) x[0], k -> new Integer[9])[((Number) x[1]).intValue()] = ((Number) x[2]).intValue();
        int[] cnt = new int[GR_KEYS.length];
        int full = 0;
        for (Integer[] mk : st.values()) {
            int[] a = tally(mk);
            if (a[5] != 9) continue;   // only students with all 9 subjects
            full++;
            int sum = 0;
            for (Integer v : mk) if (v != null) sum += Math.max(0, v);
            Object[] r = new Object[]{"", "", a[0], a[1], a[2], a[3], a[4], a[5], sum, "", status(a), mk};
            for (int i = 0; i < GR_KEYS.length; i++)
                if (ReportPanel.matches(r, ReportPanel.P + GR_KEYS[i])) cnt[i]++;
        }
        DefaultTableModel gm = model(GR_COL, "සිසුන් ගණන", "ප්‍රතිශතය (%)");
        int listed = 0;
        for (int i = 0; i < GR_KEYS.length; i++) {
            gm.addRow(new Object[]{GR_KEYS[i] + " පමණක්", cnt[i], pct(cnt[i], full)});
            listed += cnt[i];
        }
        gm.addRow(new Object[]{"වෙනත් ශ්‍රේණි සංයෝජන (ඉහත ඒවාට නොවැටෙන)", full - listed, pct(full - listed, full)});
        gm.addRow(new Object[]{"විෂය 9ටම ලකුණු ඇති සිසුන් (මුළු ගණන)", full, full == 0 ? "-" : "100.0%"});
        List<XBlock> bl = new ArrayList<>();
        bl.add(XBlock.tab("ශ්‍රේණි මට්ටම් වගුව (සඳහන් ශ්‍රේණි පමණක් ඇති සිසුන්)", gm));
        return new XSheet("Grades", heads("ශ්‍රේණි මට්ටම් වාර්තාව (11 ශ්‍රේණිය)", "විභාගය: " + exam,
                "පමණක් = සඳහන් සෑම ශ්‍රේණියක්ම අවම වශයෙන් එක් වරක් ඇති, වෙනත් ශ්‍රේණියක් නැති සිසුන්   |   ප්‍රතිශත = විෂය 9ටම ලකුණු ඇති සිසුන් ගණනට අනුව"), bl);
    }

    /** Percentage sheet (the 4 exams). blocks.get(0) = the percentage table. */
    static XSheet statSheet() throws SQLException {
        DefaultTableModel sm = model(STAT_COLS);
        fill(sm, statRows());
        List<XBlock> bl = new ArrayList<>();
        bl.add(XBlock.tab("ප්‍රතිඵල සටහන් - ප්‍රතිශත වගුව", sm));
        return new XSheet("Percentages", heads("විභාග ප්‍රතිඵල සටහන - ප්‍රතිශත වගුව (11 ශ්‍රේණිය)",
                "ප්‍රතිශත = විභාගය ලියූ (ලකුණු ඇතුළත් කළ) සිසුන් ගණනට අනුව"), bl);
    }

    /** The extra sheets: index 0 = Credits (selected exam), index 1 = Percentages (all 4 exams), index 2 = Grades (selected exam). */
    static List<XSheet> extraSheets(String exam) throws SQLException {
        List<XSheet> l = new ArrayList<>();
        l.add(creditSheet(exam));
        l.add(statSheet());
        l.add(gradeSheet(exam));
        return l;
    }

    /**
     * Asks which sheets of the Excel file are wanted.
     * Returns {allInOne, summary, percentages, credits, results, grades} or null when cancelled.
     */
    static boolean[] askSheets(Component p) {
        JCheckBox all = new JCheckBox("All_In_One - සියලු වගු එකම පත්‍රයක (සාරාංශය, ප්‍රතිශත, සම්මාන, ශ්‍රේණි මට්ටම්, ප්‍රතිඵල)", true);
        JCheckBox sm = new JCheckBox("Summary - සිසුන් පිළිබඳ සාරාංශ වගුව (වෙනම පත්‍රයක්)", true);
        JCheckBox pc = new JCheckBox("Percentages - ප්‍රතිඵල සටහන් (ප්‍රතිශත) (වෙනම පත්‍රයක්)", true);
        JCheckBox cr = new JCheckBox("Credits - සමත් සහ සම්මාන සාමාර්ථ වගුව (වෙනම පත්‍රයක්)", true);
        JCheckBox gr = new JCheckBox("Grades - ශ්‍රේණි මට්ටම් වගුව: A, B, C, S, W, ABC, SW, BC, CS, CSW, AB, BCS, BCSW, ABCS පමණක් (වෙනම පත්‍රයක්)", true);
        JCheckBox rs = new JCheckBox("Results - ප්‍රතිඵල ලොකු වගුව (වෙනම පත්‍රයක්)", true);
        for (JCheckBox x : new JCheckBox[]{all, sm, pc, cr, gr, rs}) x.setFont(font(Font.PLAIN, 14));
        while (true) {
            Object[] msg = {"Excel ගොනුවට ඇතුළත් කළ යුතු පත්‍ර (Sheets) තෝරන්න:\n(සියල්ල එකම පත්‍රයක ද, වෙන වෙනම පත්‍ර ලෙසද, හෝ දෙකම ගත හැක)", all, sm, pc, cr, gr, rs};
            int o = JOptionPane.showConfirmDialog(p, msg, "Excel පත්‍ර තෝරන්න", JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
            if (o != JOptionPane.OK_OPTION) return null;
            if (all.isSelected() || sm.isSelected() || pc.isSelected() || cr.isSelected() || gr.isSelected() || rs.isSelected())
                return new boolean[]{all.isSelected(), sm.isSelected(), pc.isSelected(), cr.isSelected(), rs.isSelected(), gr.isSelected()};
            bad(p, "අවම වශයෙන් එක් පත්‍රයක්වත් තෝරන්න.");
        }
    }

    /** Download without the extra Excel sheets. */
    static void export(JTable t, Component p, String fileName, String[] titles, String[][] summary) {
        export(t, p, fileName, titles, summary, null);
    }

    /**
     * Download the table currently shown.
     *  - Excel (.xlsx): real Excel file, A4 paper, landscape for wide tables, fit to one page wide, coloured header, header repeated on every printed page.
     *    When "extra" is given (all-students report) the person can choose:
     *       All_In_One  = summary + percentages + credits + grade levels + big results table, all in ONE sheet (one under the other)
     *       Summary / Percentages / Credits / Grades / Results = each as its OWN separate sheet
     *    (any combination of these; they all go into the same Excel file).
     *  - A4 web page (.html): open it in a browser and Print -> "Save as PDF" (A4).
     *  - CSV (.csv).
     * The heading of every file starts with the Sinhala school name and the Sinhala system name.
     * "titles"  = heading lines printed above the tables.
     * "summary" = optional small table (row 0 = headings, row 1 = values) printed before the main table (may be null).
     * "extra"   = optional producer of the extra Excel sheets (may be null).
     */
    static void export(JTable t, Component p, String fileName, String[] titles, String[][] summary, Callable<List<XSheet>> extra) {
        JFileChooser fc = new JFileChooser();
        FileNameExtensionFilter xf = new FileNameExtensionFilter("Excel වගුව - A4 (*.xlsx)", "xlsx");
        FileNameExtensionFilter hf = new FileNameExtensionFilter("A4 වෙබ් පිටුව - PDF ලෙස මුද්‍රණය කළ හැක (*.html)", "html");
        FileNameExtensionFilter cf = new FileNameExtensionFilter("CSV ගොනුව (*.csv)", "csv");
        fc.setAcceptAllFileFilterUsed(false);
        fc.addChoosableFileFilter(xf);
        fc.addChoosableFileFilter(hf);
        fc.addChoosableFileFilter(cf);
        fc.setFileFilter(xf);
        fc.setSelectedFile(new File(fileName + ".xlsx"));
        fc.addPropertyChangeListener(JFileChooser.FILE_FILTER_CHANGED_PROPERTY, ev -> {
            File s = fc.getSelectedFile();
            String base = s == null ? fileName : s.getName().replaceAll("\\.[^.]*$", "");
            javax.swing.filechooser.FileFilter ff = fc.getFileFilter();
            fc.setSelectedFile(new File(base + (ff == cf ? ".csv" : ff == hf ? ".html" : ".xlsx")));
        });
        if (fc.showSaveDialog(p) != JFileChooser.APPROVE_OPTION) return;
        File f = fc.getSelectedFile();
        String n = f.getName().toLowerCase();
        String ext;
        if (n.endsWith(".csv")) ext = "csv";
        else if (n.endsWith(".html")) ext = "html";
        else if (n.endsWith(".xlsx")) ext = "xlsx";
        else {
            ext = fc.getFileFilter() == cf ? "csv" : fc.getFileFilter() == hf ? "html" : "xlsx";
            f = new File(f.getAbsolutePath() + "." + ext);
        }
        if (f.exists() && !ask(p, "මෙම ගොනුව දැනටමත් පවතී. මත ලියන්නද?")) return;

        // heading: Sinhala school name, Sinhala system name, then the report titles
        List<String> hd = baseHead();
        hd.addAll(Arrays.asList(titles));
        hd.add(stamp());

        TableModel m = t.getModel();
        int nc = m.getColumnCount();

        if (ext.equals("xlsx")) {
            try {
                List<XSheet> sheets = new ArrayList<>();
                if (extra == null) {
                    sheets.add(new XSheet("Results", m, hd, summary));
                } else {
                    boolean[] pick = askSheets(p);   // {allInOne, summary, percentages, credits, results, grades}
                    if (pick == null) return;
                    List<XSheet> ex = extra.call();
                    XSheet cr = ex.get(0), st = ex.get(1), gr = ex.get(2);

                    // (1) everything together in ONE sheet
                    if (pick[0]) {
                        List<XBlock> cb = new ArrayList<>();
                        if (summary != null) cb.add(XBlock.sum("වගුව 1 - සිසුන් පිළිබඳ සාරාංශය", summary));
                        cb.add(XBlock.tab("වගුව 2 - ප්‍රතිඵල සටහන් - ප්‍රතිශත වගුව", st.blocks.get(0).m));
                        cb.add(XBlock.sum("වගුව 3 - සම්මාන සාමාර්ථ ගණන් සාරාංශය", cr.blocks.get(0).summary));
                        cb.add(XBlock.tab("වගුව 4 - සමත් සහ සම්මාන සාමාර්ථ වගුව", cr.blocks.get(1).m));
                        cb.add(XBlock.tab("වගුව 5 - ශ්‍රේණි මට්ටම් වගුව (A, B, C, S, W, ABC, SW, BC, CS, CSW, AB, BCS, BCSW, ABCS පමණක්)", gr.blocks.get(0).m));
                        cb.add(XBlock.tab("වගුව 6 - ප්‍රතිඵල වගුව (විෂයන්ගේ ලකුණු)", m));
                        sheets.add(new XSheet("All_In_One", hd, cb));
                    }
                    // (2) each one as its own separate sheet
                    if (pick[1] && summary != null)
                        sheets.add(new XSheet("Summary", hd, Collections.singletonList(XBlock.sum("සිසුන් පිළිබඳ සාරාංශය", summary))));
                    if (pick[2]) sheets.add(st);
                    if (pick[3]) sheets.add(cr);
                    if (pick[5]) sheets.add(gr);
                    if (pick[4]) sheets.add(new XSheet("Results", hd, Collections.singletonList(XBlock.tab("ප්‍රතිඵල වගුව", m))));
                    if (sheets.isEmpty()) { bad(p, "තෝරාගත් පත්‍ර සඳහා දත්ත නොමැත."); return; }
                }
                writeXlsx(f, sheets);
                info(p, "ගොනුව සාර්ථකව බාගත කරන ලදී:\n" + f.getAbsolutePath()
                        + (sheets.size() > 1 ? "\n(Excel පත්‍ර " + sheets.size() + "ක් ඇතුළත්)" : ""));
            } catch (Exception e) {
                bad(p, "ගොනුව සුරැකීමට නොහැකි විය. (Excel එකේ මෙම ගොනුව විවෘතව ඇත්නම් එය වසා නැවත උත්සාහ කරන්න.)\n" + e.getMessage());
            }
            return;
        }

        try (Writer w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
            w.write('\uFEFF');
            if (ext.equals("csv")) {
                for (String s : hd) w.write(csv(s) + "\r\n");
                w.write("\r\n");
                if (summary != null) {
                    for (String[] sr : summary) {
                        for (int c = 0; c < sr.length; c++) w.write((c > 0 ? "," : "") + csv(sr[c]));
                        w.write("\r\n");
                    }
                    w.write("\r\n");
                }
                for (int c = 0; c < nc; c++) w.write((c > 0 ? "," : "") + csv(m.getColumnName(c)));
                w.write("\r\n");
                for (int r = 0; r < m.getRowCount(); r++) {
                    for (int c = 0; c < nc; c++) {
                        Object v = m.getValueAt(r, c);
                        w.write((c > 0 ? "," : "") + csv(v == null ? "" : v.toString()));
                    }
                    w.write("\r\n");
                }
            } else {
                boolean land = nc > 8;
                String orient = land ? "landscape" : "portrait";
                StringBuilder sb = new StringBuilder();
                sb.append("<html><head><meta http-equiv=\"Content-Type\" content=\"text/html; charset=utf-8\"><title>").append(esc(hd.get(0) + " - " + hd.get(1))).append("</title>");
                sb.append("<style>")
                  .append("@page{size:A4 ").append(orient).append(";margin:8mm}")
                  .append("body{font-family:'Nirmala UI',Arial,sans-serif;-webkit-print-color-adjust:exact;print-color-adjust:exact}")
                  .append("table{border-collapse:collapse;width:100%}")
                  .append(".g td,.g th{border:1px solid #000000;padding:2px 3px;font-size:8pt;text-align:center;vertical-align:middle}")
                  .append(".g th{background:#0B2A6B;color:#FFFFFF;font-weight:bold}")
                  .append(".g tr{page-break-inside:avoid}")
                  .append(".h td{border:none;text-align:left;font-weight:bold;color:#0B2A6B}")
                  .append(".rk{display:inline-block;min-width:16px;height:16px;line-height:16px;padding:0 2px;border-radius:9px;border:1.5px solid #0B2A6B;background:#FFFFFF;font-weight:bold;color:#0B2A6B}")
                  .append("</style></head><body>");
                // headings (first two lines = Sinhala school name + Sinhala system name)
                sb.append("<table class=\"h\">");
                for (int i = 0; i < hd.size(); i++)
                    sb.append("<tr><td colspan=\"").append(nc).append("\" style=\"font-size:").append(i < 2 ? "14" : "10").append("pt\">").append(esc(hd.get(i))).append("</td></tr>");
                sb.append("</table><br>");
                // table 1: summary
                if (summary != null) {
                    int k = summary[0].length;
                    sb.append("<table class=\"h\"><tr><td colspan=\"").append(nc).append("\" style=\"font-size:10pt\">වගුව 1 - සිසුන් පිළිබඳ සාරාංශය</td></tr></table>");
                    sb.append("<table class=\"g\"><tr>");
                    for (int i = 0; i < k; i++)
                        sb.append("<th colspan=\"").append(nc / k + (i < nc % k ? 1 : 0)).append("\">").append(esc(summary[0][i])).append("</th>");
                    sb.append("</tr><tr>");
                    for (int i = 0; i < k; i++)
                        sb.append("<td colspan=\"").append(nc / k + (i < nc % k ? 1 : 0)).append("\" style=\"font-size:11pt;font-weight:bold\">").append(esc(summary[1][i])).append("</td>");
                    sb.append("</tr></table><br>");
                }
                // table 2: results
                sb.append("<table class=\"h\"><tr><td colspan=\"").append(nc).append("\" style=\"font-size:10pt\">")
                  .append(summary != null ? "වගුව 2 - ප්‍රතිඵල වගුව" : "ප්‍රතිඵල වගුව").append("</td></tr></table>");
                sb.append("<table class=\"g\"><thead><tr>");
                for (int c = 0; c < nc; c++) {
                    int kd = kind(m.getColumnName(c));
                    sb.append("<th").append(kd > 0 ? " style=\"background:" + HEAD_HEX[kd] + "\"" : "").append(">").append(esc(m.getColumnName(c))).append("</th>");
                }
                sb.append("</tr></thead><tbody>");
                for (int r = 0; r < m.getRowCount(); r++) {
                    sb.append("<tr>");
                    for (int c = 0; c < nc; c++) {
                        String cn = m.getColumnName(c);
                        Object v = m.getValueAt(r, c);
                        String s = v == null ? "" : v.toString();
                        int kd = kind(cn);
                        boolean tk = TICK.equals(s);
                        StringBuilder st = new StringBuilder();
                        if (cn.equals("ලියාපදිංචි අංකය") || cn.equals("නම") || cn.equals("විභාගය")) st.append("text-align:left;");
                        String cellHtml = esc(s);
                        if (kd == 1 || kd == 2) {
                            st.append("background:").append(BODY_HEX[kd]).append(";font-weight:bold;color:").append(TEXT_HEX[kd]).append(";");
                        } else if (kd == 3) {
                            st.append("background:#FFF6C9;font-weight:bold;color:#0B2A6B;");
                            if (!s.equals("-") && !s.isEmpty()) {
                                String fillc = "#FFFFFF";
                                try {
                                    int rk = Integer.parseInt(s);
                                    fillc = rk == 1 ? "#FFD100" : rk == 2 ? "#D9D9D9" : rk == 3 ? "#E0A060" : "#FFFFFF";
                                } catch (NumberFormatException ignored) { }
                                cellHtml = "<span class=\"rk\" style=\"background:" + fillc + "\">" + esc(s) + "</span>";
                            }
                        } else if (kd >= 4) {
                            if (tk) st.append("background:").append(BODY_HEX[kd]).append(";font-weight:bold;font-size:10pt;color:").append(TEXT_HEX[kd]).append(";");
                            else st.append("background:").append(PALE_HEX[kd]).append(";color:#888888;");
                        }
                        sb.append("<td").append(st.length() > 0 ? " style=\"" + st + "\"" : "").append(">").append(cellHtml).append("</td>");
                    }
                    sb.append("</tr>");
                }
                sb.append("</tbody></table></body></html>");
                w.write(sb.toString());
            }
            info(p, "ගොනුව සාර්ථකව බාගත කරන ලදී:\n" + f.getAbsolutePath());
        } catch (IOException e) { err(p, e); }
    }

    // ===================================================== LOGIN FRAME
    static class LoginFrame extends JFrame {
        JTextField user = tf(22);
        JPasswordField pass = new JPasswordField(22);
        Btn loginBtn;
        JLabel statusL = new JLabel(" ", SwingConstants.CENTER);
        boolean busy = false;

        LoginFrame() {
            super("ආයුබෝවන්! " + SI_SCHOOL + " - " + SI_SYSTEM);
            setDefaultCloseOperation(EXIT_ON_CLOSE);
            setSize(860, 920);
            setLocationRelativeTo(null);
            pass.setFont(font(Font.PLAIN, 16));
            user.setFont(font(Font.PLAIN, 16));
            user.setPreferredSize(new Dimension(300, 40));
            pass.setPreferredSize(new Dimension(300, 40));

            JPanel root = new JPanel(new BorderLayout());
            root.setBackground(NAVY);

            JPanel top = new JPanel();
            top.setOpaque(false);
            top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
            top.setBorder(BorderFactory.createEmptyBorder(22, 10, 10, 10));
            // the logo is already prepared (cached) before this window is built, so this is instant
            JLabel logo = new JLabel(roundLogoIcon(220));
            logo.setAlignmentX(0.5f);
            JLabel w = new JLabel("ආයුබෝවන්!"); w.setFont(font(Font.BOLD, 30)); w.setForeground(Color.WHITE); w.setAlignmentX(0.5f);
            JLabel t1 = new JLabel(SI_SCHOOL); t1.setFont(font(Font.BOLD, 46)); t1.setForeground(GOLD); t1.setAlignmentX(0.5f);
            JLabel t2 = new JLabel(SI_SYSTEM);
            // Sinhala text: no letter-spacing (tracking would break Sinhala letter joining)
            t2.setFont(font(Font.BOLD, 40));
            t2.setForeground(Color.WHITE); t2.setAlignmentX(0.5f);
            if (logo.getIcon() == null) {
                JLabel nl = new JLabel("<html><center>logo.jpg ගොනුව සොයාගත නොහැක.<br>එය මෙම folder එකට දමන්න:<br>" + System.getProperty("user.dir") + "</center></html>");
                nl.setForeground(GOLD); nl.setFont(font(Font.PLAIN, 12)); nl.setAlignmentX(0.5f);
                top.add(nl);
            }
            top.add(logo); top.add(Box.createVerticalStrut(12)); top.add(w); top.add(t1); top.add(Box.createVerticalStrut(4)); top.add(t2);

            JPanel card = roundCard();
            row(card, 0, "පරිශීලක නාමය", user);
            row(card, 1, "මුරපදය", pass);
            loginBtn = blue("ඇතුල් වන්න");
            loginBtn.setFont(font(Font.BOLD, 16));
            loginBtn.setBorder(BorderFactory.createEmptyBorder(13, 18, 13, 18));
            full(card, 2, loginBtn);
            for (Component c : card.getComponents())
                if (c instanceof JLabel) ((JLabel) c).setFont(font(Font.BOLD, 15));
            statusL.setFont(font(Font.PLAIN, 13));
            statusL.setForeground(BLUE);
            full(card, 3, statusL);   // small status line (checking / waiting for the database)
            JPanel wrap = new JPanel(new GridBagLayout());
            wrap.setOpaque(false);
            wrap.add(card);

            root.add(top, BorderLayout.NORTH);
            root.add(wrap, BorderLayout.CENTER);
            root.add(footer(), BorderLayout.SOUTH);
            setContentPane(root);
            getRootPane().setDefaultButton(loginBtn);
            loginBtn.addActionListener(e -> doLogin());
            chain(this::doLogin, user, pass);   // Enter: user name -> password -> log in
            addWindowListener(new WindowAdapter() {
                @Override public void windowOpened(WindowEvent e) { user.requestFocusInWindow(); }
            });
            setExtendedState(MAXIMIZED_BOTH);   // full screen
        }

        /** Checks the user in a background thread, then shows a success or an error message. */
        void doLogin() {
            if (busy) return;
            final String u = user.getText().trim(), p = new String(pass.getPassword());
            if (u.isEmpty() && p.isEmpty()) { bad(this, "පරිශීලක නාමය සහ මුරපදය ඇතුළත් කරන්න."); user.requestFocusInWindow(); return; }
            if (u.isEmpty()) { bad(this, "පරිශීලක නාමය ඇතුළත් කරන්න."); user.requestFocusInWindow(); return; }
            if (p.isEmpty()) { bad(this, "මුරපදය ඇතුළත් කරන්න."); pass.requestFocusInWindow(); return; }
            busy = true;
            loginBtn.setEnabled(false);
            statusL.setText(DB_READY.getCount() > 0 ? "දත්ත ගබඩාව සූදානම් වෙමින් පවතී... කරුණාකර රැඳී සිටින්න." : "පරීක්ෂා කරමින් පවතී...");
            setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
            new SwingWorker<Object[], Void>() {
                @Override protected Object[] doInBackground() throws Exception {
                    DB_READY.await();
                    if (dbError != null) throw dbError;
                    List<Object[]> r = qry("SELECT role, full_name FROM users WHERE username=? AND password=?", u, hash(p));
                    if (r.isEmpty()) return null;
                    String role = (String) r.get(0)[0];
                    upd("INSERT INTO login_history(username, role) VALUES(?,?)", u, role);
                    return new Object[]{role, r.get(0)[1]};
                }
                @Override protected void done() {
                    busy = false;
                    loginBtn.setEnabled(true);
                    statusL.setText(" ");
                    setCursor(Cursor.getDefaultCursor());
                    try {
                        Object[] res = get();
                        if (res == null) {   // wrong user name / password -> error message
                            bad(LoginFrame.this, "පරිශීලක නාමය හෝ මුරපදය වැරදියි!");
                            pass.setText("");
                            pass.requestFocusInWindow();
                            return;
                        }
                        String role = (String) res[0], full = res[1] == null ? u : (String) res[1];
                        // success message first, then the main window opens
                        info(LoginFrame.this, "ඇතුල් වීම සාර්ථකයි! සාදරයෙන් පිළිගනිමු, " + full);
                        new MainFrame(u, role, full).setVisible(true);
                        dispose();
                    } catch (Exception e) {
                        Throwable c = e.getCause() != null ? e.getCause() : e;
                        bad(LoginFrame.this, "දෝෂයක් සිදුවිය:\n" + c.getMessage());
                    }
                }
            }.execute();
        }
    }

    // ===================================================== MAIN FRAME
    static class MainFrame extends JFrame {
        final List<Runnable> rf = new ArrayList<>();

        MainFrame(String username, String role, String full) {
            super(SI_SCHOOL + " - " + SI_SYSTEM + " (" + roleName(role) + ")");
            setDefaultCloseOperation(EXIT_ON_CLOSE);
            setSize(1200, 780);
            setLocationRelativeTo(null);
            setExtendedState(MAXIMIZED_BOTH);   // full screen

            JPanel head = new JPanel(new BorderLayout(15, 0));
            head.setBackground(NAVY);
            head.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 3, 0, GOLD),          // thin gold line under the header
                    BorderFactory.createEmptyBorder(8, 15, 8, 15)));
            JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 0));
            left.setOpaque(false);
            // bigger, sharp round logo (already prepared in the background at start-up, so this is instant)
            JLabel logoL = new JLabel();
            logoL.setPreferredSize(new Dimension(96, 96));
            setRoundLogoAsync(logoL, 96, () -> logoL.setPreferredSize(new Dimension(1, 1)));
            left.add(logoL);
            JLabel title = new JLabel("<html><span style='font-size:20px;color:#FFD100'><b>" + SI_SCHOOL + "</b></span><br>"
                    + "<span style='font-size:13px;color:white'>" + SI_SYSTEM + "</span></html>");
            left.add(title);
            JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 26));
            right.setOpaque(false);
            JLabel who = new JLabel(full + "  (" + roleName(role) + ")");
            who.setForeground(Color.WHITE);
            Btn help = gold("උදව් අවශ්‍යයි");   // contact details of the developer (principal + staff frames)
            Btn refresh = silver("නැවුම් කරන්න");
            Btn logout = red("පිටවීම");
            right.add(who); right.add(help); right.add(refresh); right.add(logout);
            head.add(left, BorderLayout.WEST);
            head.add(right, BorderLayout.EAST);

            help.addActionListener(e -> showHelp(this));
            refresh.addActionListener(e -> { for (Runnable r : rf) r.run(); });
            logout.addActionListener(e -> {
                if (ask(this, "පිටවීමට අවශ්‍යද?")) { dispose(); new LoginFrame().setVisible(true); }
            });

            CardLayout cl = new CardLayout();
            JPanel cards = new JPanel(cl);
            JPanel nav = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
            nav.setBackground(Color.WHITE);
            nav.setBorder(BorderFactory.createMatteBorder(0, 0, 3, 0, GOLD));
            List<Btn> nb = new ArrayList<>();
            // Tabs are built only when first opened (lazy). NO tab is opened automatically:
            // the welcome page is shown first, with big buttons for the tabs.
            List<Object[]> items = new ArrayList<>();   // {title, Runnable that opens the tab}
            if ("PRINCIPAL".equals(role)) {
                tab(nav, cards, cl, nb, items, "ගිණුම්", () -> new AccountsPanel(rf));
                tab(nav, cards, cl, nb, items, "ඇතුල් වූ වාර්තා", () -> new HistoryPanel(rf));
                tab(nav, cards, cl, nb, items, "සිසුන් බැලීම", () -> new ViewPanel(rf));
                tab(nav, cards, cl, nb, items, "සිසුවාගේ සම්පූර්ණ වාර්තාව", () -> new StudentReportPanel(rf));
                tab(nav, cards, cl, nb, items, "ප්‍රතිඵල වාර්තා", () -> new ReportPanel(rf));
            } else {
                tab(nav, cards, cl, nb, items, "සිසුන් ඇතුළත් කිරීම", () -> new StudentPanel(rf));
                tab(nav, cards, cl, nb, items, "ලකුණු ඇතුළත් කිරීම", () -> new MarksPanel(rf));
                tab(nav, cards, cl, nb, items, "සිසුන් බැලීම", () -> new ViewPanel(rf));
                tab(nav, cards, cl, nb, items, "සිසුවාගේ සම්පූර්ණ වාර්තාව", () -> new StudentReportPanel(rf));
                tab(nav, cards, cl, nb, items, "ප්‍රතිඵල වාර්තා", () -> new ReportPanel(rf));
            }
            cards.add(welcomePanel(items), "__welcome__");
            cl.show(cards, "__welcome__");
            JPanel center = new JPanel(new BorderLayout());
            center.add(nav, BorderLayout.NORTH);
            center.add(cards, BorderLayout.CENTER);
            JPanel root = new JPanel(new BorderLayout());
            root.add(head, BorderLayout.NORTH);
            root.add(center, BorderLayout.CENTER);
            root.add(footer(), BorderLayout.SOUTH);
            setContentPane(root);
        }
    }

    /** Adds a tab button. The panel itself is created only the first time the tab is opened. */
    static void tab(JPanel nav, JPanel cards, CardLayout cl, List<Btn> nb, List<Object[]> items, String title,
                    java.util.function.Supplier<JPanel> sup) {
        Btn b = blue(title);
        nb.add(b);
        nav.add(b);
        boolean[] built = {false};
        Runnable show = () -> {
            if (!built[0]) {
                built[0] = true;
                cards.add(sup.get(), title);
                cards.revalidate();
            }
            cl.show(cards, title);
            for (Btn x : nb) x.mark(x == b);
        };
        b.addActionListener(e -> show.run());
        items.add(new Object[]{title, show});
    }

    /** Welcome page shown first when the main window opens: big message + big buttons for the tabs. */
    static JPanel welcomePanel(List<Object[]> items) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(BG);
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));

        JLabel logo = new JLabel(roundLogoIcon(160));
        logo.setAlignmentX(0.5f);
        JLabel msg = new JLabel("<html><div style='text-align:center;width:1000px'>ඔබව පද්ධතිය තුලට සාදරයෙන් පිළිගන්නවා!<br>"
                + "ඔබට අවශ්‍ය කාර්ය අනුව ඉදිරියට යන්න.<br>ස්තූතීයි!</div></html>");
        msg.setFont(font(Font.BOLD, 38));
        msg.setForeground(NAVY);
        msg.setAlignmentX(0.5f);

        JPanel bp = new JPanel(new GridLayout(0, 3, 18, 18));
        bp.setOpaque(false);
        for (Object[] it : items) {
            Btn b = blue((String) it[0]);
            b.setFont(font(Font.BOLD, 20));
            b.setBorder(BorderFactory.createEmptyBorder(18, 30, 18, 30));
            final Runnable r = (Runnable) it[1];
            b.addActionListener(e -> r.run());
            bp.add(b);
        }
        JPanel bw = new JPanel(new FlowLayout(FlowLayout.CENTER));
        bw.setOpaque(false);
        bw.add(bp);
        bw.setAlignmentX(0.5f);

        box.add(logo);
        box.add(Box.createVerticalStrut(22));
        box.add(msg);
        box.add(Box.createVerticalStrut(34));
        box.add(bw);
        p.add(box);
        return p;
    }

    // ===================================================== PRINCIPAL: ACCOUNTS
    static class AccountsPanel extends JPanel {
        DefaultTableModel m = model("පරිශීලක නාමය", "සම්පූර්ණ නම", "තනතුර");
        JTable t = table(m);
        JTextField name = tf(18), uname = tf(18);
        JPasswordField pw = new JPasswordField(18);
        JComboBox<String> role = new JComboBox<>(new String[]{"කාර්යාල කාර්ය සහායක", "පන්ති භාර ගුරුතුමා"});

        AccountsPanel(List<Runnable> rf) {
            setLayout(new BorderLayout(12, 12));
            setBorder(pad(12)); setBackground(BG);
            JPanel f = card();
            row(f, 0, "සම්පූර්ණ නම", name);
            row(f, 1, "පරිශීලක නාමය", uname);
            row(f, 2, "මුරපදය", pw);
            row(f, 3, "තනතුර", role);
            Btn add = blue("ගිණුම සාදන්න");
            Btn del = blue("ගිණුම මකන්න");
            full(f, 4, add); full(f, 5, del);
            JPanel w = new JPanel(new BorderLayout()); w.setOpaque(false); w.add(f, BorderLayout.NORTH);
            add(w, BorderLayout.WEST);
            add(new JScrollPane(t), BorderLayout.CENTER);
            add.addActionListener(e -> doAdd());
            del.addActionListener(e -> doDel());
            chain(this::doAdd, name, uname, pw, role);   // Enter moves to the next field; Enter on the last one creates the account
            rf.add(this::load);
            load();
        }

        void doAdd() {
            String n = name.getText().trim(), u = uname.getText().trim(), p = new String(pw.getPassword());
            if (n.isEmpty() || u.isEmpty() || p.length() < 4) { bad(this, "සියලු විස්තර ඇතුළත් කරන්න (මුරපදය අවම වශයෙන් අකුරු 4ක්)."); return; }
            try {
                upd("INSERT INTO users VALUES(?,?,?,?)", u, hash(p), role.getSelectedIndex() == 0 ? "OFFICE" : "TEACHER", n);
                info(this, "නව ගිණුම සාර්ථකව සාදන ලදී.");
                name.setText(""); uname.setText(""); pw.setText("");
                load();
                name.requestFocusInWindow();
            } catch (SQLIntegrityConstraintViolationException x) {
                bad(this, "මෙම පරිශීලක නාමය දැනටමත් පවතී.");
            } catch (Exception x) { err(this, x); }
        }

        void doDel() {
            int r = t.getSelectedRow();
            if (r < 0) { bad(this, "මකා දැමීමට ගිණුමක් තෝරන්න."); return; }
            String u = (String) m.getValueAt(r, 0);
            if (!ask(this, "'" + u + "' ගිණුම මකන්නද?")) return;
            try { upd("DELETE FROM users WHERE username=? AND role<>'PRINCIPAL'", u); load(); } catch (Exception x) { err(this, x); }
        }

        void load() {
            try {
                List<Object[]> rows = qry("SELECT username, full_name, role FROM users WHERE role<>'PRINCIPAL' ORDER BY role, username");
                for (Object[] r : rows) r[2] = roleName((String) r[2]);
                fill(m, rows);
            } catch (Exception x) { err(this, x); }
        }
    }

    // ===================================================== PRINCIPAL: LOGIN HISTORY
    /**
     * The principal sees who logged in and when. A card on the left side has the delete buttons:
     *  - "තෝරාගත් වාර්තා මකන්න"  : deletes only the rows selected in the table (Ctrl / Shift for many rows)
     *  - "සියලු වාර්තා මකන්න"    : deletes the whole login history (asks twice)
     * The database row ids are kept in a separate list (the table shows only 3 columns).
     */
    static class HistoryPanel extends JPanel {
        DefaultTableModel m = model("පරිශීලක නාමය", "තනතුර", "ඇතුල් වූ වේලාව");
        JTable t = table(m);
        final List<Integer> ids = new ArrayList<>();   // database id of every table row (same order)
        final JLabel countL = new JLabel(" ");

        HistoryPanel(List<Runnable> rf) {
            setLayout(new BorderLayout(12, 12));
            setBorder(pad(12)); setBackground(BG);
            JLabel h = new JLabel("පද්ධතියට ඇතුල් වූ අයගේ විස්තර ");
            h.setFont(font(Font.BOLD, 16)); h.setForeground(NAVY);
            add(h, BorderLayout.NORTH);

            t.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);   // several rows can be chosen

            // ----- side card with the delete buttons -----
            JPanel f = card();
            countL.setFont(font(Font.BOLD, 13));
            countL.setForeground(NAVY);
            full(f, 0, countL);
            JLabel tip = new JLabel("<html><small>මකා දැමීමට වගුවෙන් වාර්තා එකක් හෝ කිහිපයක් තෝරන්න<br>(Ctrl / Shift යතුර භාවිතා කළ හැක).</small></html>");
            full(f, 1, tip);
            Btn delSel = blue("තෝරාගත් වාර්තා මකන්න");
            Btn delAll = red("සියලු වාර්තා මකන්න");
            full(f, 2, delSel);
            full(f, 3, delAll);
            JPanel w = new JPanel(new BorderLayout()); w.setOpaque(false); w.add(f, BorderLayout.NORTH);
            add(w, BorderLayout.WEST);
            add(new JScrollPane(t), BorderLayout.CENTER);

            delSel.addActionListener(e -> doDelSelected());
            delAll.addActionListener(e -> doDelAll());
            rf.add(this::load);
            load();
        }

        /** Deletes the rows that are selected in the table. */
        void doDelSelected() {
            int[] sel = t.getSelectedRows();
            if (sel.length == 0) { bad(this, "මකා දැමීමට වාර්තා එකක් හෝ කිහිපයක් වගුවෙන් තෝරන්න."); return; }
            if (!ask(this, "තෝරාගත් වාර්තා " + sel.length + " ක් මකන්නද?")) return;
            try {
                con.setAutoCommit(false);
                try {
                    for (int viewRow : sel) {
                        int mr = t.convertRowIndexToModel(viewRow);
                        if (mr >= 0 && mr < ids.size()) upd("DELETE FROM login_history WHERE id=?", ids.get(mr));
                    }
                    con.commit();
                } catch (SQLException x) {
                    con.rollback();
                    throw x;
                } finally {
                    con.setAutoCommit(true);
                }
                info(this, "තෝරාගත් වාර්තා " + sel.length + " ක් මකා දමන ලදී.");
                load();
            } catch (Exception x) { err(this, x); }
        }

        /** Deletes the WHOLE login history (asks twice). */
        void doDelAll() {
            try {
                int n = ((Number) qry("SELECT COUNT(*) FROM login_history").get(0)[0]).intValue();
                if (n == 0) { info(this, "මකා දැමීමට වාර්තා කිසිවක් නොමැත."); return; }
                if (!ask(this, "ඇතුල් වූ වාර්තා " + n + " ම මකන්නද?")) return;
                if (!ask(this, "අවසන් තහවුරු කිරීම!\nසියලුම ඇතුල් වූ වාර්තා සම්පූර්ණයෙන්ම මැකෙනු ඇත. මෙය ආපසු හැරවිය නොහැක.\nඉදිරියට යන්නද?")) return;
                upd("DELETE FROM login_history");
                info(this, "සියලුම ඇතුල් වූ වාර්තා (" + n + ") මකා දමන ලදී.");
                load();
            } catch (Exception x) { err(this, x); }
        }

        void load() {
            try {
                List<Object[]> rows = qry("SELECT id, username, role, login_time FROM login_history ORDER BY id DESC LIMIT 500");
                ids.clear();
                m.setRowCount(0);
                for (Object[] r : rows) {
                    ids.add(((Number) r[0]).intValue());
                    m.addRow(new Object[]{r[1], roleName((String) r[2]), r[3]});
                }
                int total = ((Number) qry("SELECT COUNT(*) FROM login_history").get(0)[0]).intValue();
                countL.setText("මුළු වාර්තා ගණන: " + total + (total > 500 ? "  (අලුත්ම 500 පෙන්වයි)" : ""));
            } catch (Exception x) { err(this, x); }
        }
    }

    // ===================================================== STAFF: ADD / DELETE STUDENT
    static class StudentPanel extends JPanel {
        JTextField reg = tf(18), nm = tf(24);
        JRadioButton male = new JRadioButton("පිරිමි", true), female = new JRadioButton("ගැහැණු");
        JComboBox<String> c1 = new JComboBox<>(CAT1), c2 = new JComboBox<>(CAT2), c3 = new JComboBox<>(CAT3);
        // NEW: first column = serial number (අංකය) 1, 2, 3 ... (added automatically by fill())
        DefaultTableModel m = model(SNO, "ලියාපදිංචි අංකය", "නම", "ස්ත්‍රී/පුරුෂ", "1 වන කාණ්ඩය", "2 වන කාණ්ඩය", "3 වන කාණ්ඩය");
        JTable t = table(m);
        String selReg = null;                 // reg no of the student chosen from the table for updating
        String[] selCat = new String[3];      // categories the chosen student had before editing

        StudentPanel(List<Runnable> rf) {
            setLayout(new BorderLayout(12, 12));
            setBorder(pad(12)); setBackground(BG);
            ButtonGroup bg = new ButtonGroup(); bg.add(male); bg.add(female);
            male.setOpaque(false); female.setOpaque(false);
            JPanel gp = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0)); gp.setOpaque(false); gp.add(male); gp.add(female);
            JTextField grade = tf(6); grade.setText("11"); grade.setEditable(false);
            JPanel f = card();
            row(f, 0, "ලියාපදිංචි අංකය", reg);
            row(f, 1, "සිසුවාගේ නම", nm);
            row(f, 2, "ස්ත්‍රී / පුරුෂ භාවය", gp);
            row(f, 3, "ශ්‍රේණිය (ස්වයංක්‍රීය)", grade);
            row(f, 4, "මූලික විෂයන්", new JLabel("<html><small>" + String.join(", ", CORE) + "</small></html>"));
            row(f, 5, "1 වන කාණ්ඩය (එකක්)", c1);
            row(f, 6, "2 වන කාණ්ඩය (එකක්)", c2);
            row(f, 7, "3 වන කාණ්ඩය (එකක්)", c3);
            Btn add = blue("සිසුවා ඇතුළත් කරන්න");
            Btn upd = blue("සිසුවාගේ තොරතුරු යාවත්කාලීන කරන්න");
            Btn del = blue("සිසුවා මකන්න");
            Btn clr = blue("හිස් කරන්න");
            Btn delAll = red("සියලුම සිසුන් එකවර මකන්න");
            full(f, 8, add); full(f, 9, upd); full(f, 10, del); full(f, 11, clr); full(f, 12, delAll);
            JPanel w = new JPanel(new BorderLayout()); w.setOpaque(false); w.add(f, BorderLayout.NORTH);
            add(w, BorderLayout.WEST);
            add(new JScrollPane(t), BorderLayout.CENTER);
            // serial no column is narrow
            t.getColumnModel().getColumn(0).setPreferredWidth(60);
            t.getColumnModel().getColumn(0).setMaxWidth(90);
            add.addActionListener(e -> doAdd());
            del.addActionListener(e -> doDel());
            upd.addActionListener(e -> doUpdate());
            delAll.addActionListener(e -> doDelAll());
            clr.addActionListener(e -> { reg.setText(""); nm.setText(""); male.setSelected(true); selReg = null; t.clearSelection(); reg.requestFocusInWindow(); });
            // Enter key: reg no -> name -> gender -> 3 categories -> add student (no mouse needed)
            chain(this::doAdd, reg, nm, male, c1, c2, c3);
            onEnter(female, () -> c1.requestFocusInWindow());
            // choosing a row in the table loads that student into the form, ready for editing
            t.getSelectionModel().addListSelectionListener(e -> {
                if (!e.getValueIsAdjusting() && t.getSelectedRow() >= 0) fillForm(t.getSelectedRow());
            });
            rf.add(this::load);
            load();
        }

        void doAdd() {
            String r = reg.getText().trim(), n = nm.getText().trim();
            if (r.isEmpty() || n.isEmpty()) { bad(this, "ලියාපදිංචි අංකය සහ නම ඇතුළත් කරන්න."); return; }
            try {
                upd("INSERT INTO students(reg_no,name,gender,grade,cat1,cat2,cat3) VALUES(?,?,?,?,?,?,?)",
                        r, n, male.isSelected() ? "පිරිමි" : "ගැහැණු", 11, c1.getSelectedItem(), c2.getSelectedItem(), c3.getSelectedItem());
                info(this, "සිසුවා සාර්ථකව ඇතුළත් කරන ලදී. දැන් 'ලකුණු ඇතුළත් කිරීම' පටිත්තෙන් ලකුණු ඇතුළත් කරන්න.");
                reg.setText(""); nm.setText("");
                load();
                reg.requestFocusInWindow();   // ready for the next student
            } catch (SQLIntegrityConstraintViolationException x) {
                bad(this, "මෙම ලියාපදිංචි අංකය දැනටමත් පවතී.");
            } catch (Exception x) { err(this, x); }
        }

        void doDel() {
            String r = reg.getText().trim();
            if (r.isEmpty()) { bad(this, "මකා දැමිය යුතු ලියාපදිංචි අංකය ඇතුළත් කරන්න."); return; }
            try {
                if (qry("SELECT reg_no FROM students WHERE reg_no=?", r).isEmpty()) { bad(this, "මෙම ලියාපදිංචි අංකය හමු නොවීය."); return; }
                if (!ask(this, r + " සිසුවා සහ ඔහුගේ සියලු ලකුණු මකන්නද?")) return;
                upd("DELETE FROM exam_results WHERE reg_no=?", r);
                upd("DELETE FROM exam_summary WHERE reg_no=?", r);
                upd("DELETE FROM students WHERE reg_no=?", r);
                info(this, "සිසුවා මකා දමන ලදී.");
                reg.setText(""); load();
            } catch (Exception x) { err(this, x); }
        }

        /** Deletes EVERY student together with all of their marks (asks twice). */
        void doDelAll() {
            try {
                int n = ((Number) qry("SELECT COUNT(*) FROM students").get(0)[0]).intValue();
                if (n == 0) { info(this, "මකා දැමීමට සිසුන් කිසිවෙක් නොමැත."); return; }
                if (!ask(this, "සිසුන් " + n + " දෙනා සහ ඔවුන්ගේ සියලු ලකුණු (සියලු විභාග) මකන්නද?")) return;
                if (!ask(this, "අවසන් තහවුරු කිරීම!\nසියලුම සිසුන් සහ ඔවුන්ගේ සියලු ලකුණු සම්පූර්ණයෙන්ම මැකෙනු ඇත. මෙය ආපසු හැරවිය නොහැක.\nඉදිරියට යන්නද?")) return;
                con.setAutoCommit(false);
                try {
                    upd("DELETE FROM exam_results");
                    upd("DELETE FROM exam_summary");
                    upd("DELETE FROM students");
                    con.commit();
                } catch (SQLException x) {
                    con.rollback();
                    throw x;
                } finally {
                    con.setAutoCommit(true);
                }
                info(this, "සියලුම සිසුන් (" + n + " දෙනා) සහ ඔවුන්ගේ ලකුණු මකා දමන ලදී.");
                reg.setText(""); nm.setText(""); male.setSelected(true);
                load();
                reg.requestFocusInWindow();
            } catch (Exception x) { err(this, x); }
        }

        /** Loads the chosen table row into the form. (column 0 = serial no, so the data starts at column 1) */
        void fillForm(int row) {
            selReg = String.valueOf(m.getValueAt(row, 1));
            reg.setText(selReg);
            nm.setText(String.valueOf(m.getValueAt(row, 2)));
            if ("ගැහැණු".equals(m.getValueAt(row, 3))) female.setSelected(true); else male.setSelected(true);
            for (int i = 0; i < 3; i++) selCat[i] = String.valueOf(m.getValueAt(row, 4 + i));
            c1.setSelectedItem(selCat[0]); c2.setSelectedItem(selCat[1]); c3.setSelectedItem(selCat[2]);
        }

        /** Updates the chosen student (name, gender, categories and even the registration number). */
        void doUpdate() {
            if (selReg == null) { bad(this, "යාවත්කාලීන කිරීමට පළමුව වගුවෙන් සිසුවෙකු තෝරන්න."); return; }
            String r = reg.getText().trim(), n = nm.getText().trim();
            if (r.isEmpty() || n.isEmpty()) { bad(this, "ලියාපදිංචි අංකය සහ නම ඇතුළත් කරන්න."); return; }
            boolean same = r.equals(selReg);
            try {
                if (!same && !qry("SELECT reg_no FROM students WHERE reg_no=?", r).isEmpty()) {
                    bad(this, "මෙම ලියාපදිංචි අංකය වෙනත් සිසුවෙකුට දැනටමත් පවතී.");
                    return;
                }
                if (!ask(this, "'" + selReg + "' සිසුවාගේ තොරතුරු යාවත්කාලීන කරන්නද?")) return;
                String g = male.isSelected() ? "පිරිමි" : "ගැහැණු";
                String s1 = (String) c1.getSelectedItem(), s2 = (String) c2.getSelectedItem(), s3 = (String) c3.getSelectedItem();
                boolean catChanged = !s1.equals(selCat[0]) || !s2.equals(selCat[1]) || !s3.equals(selCat[2]);
                con.setAutoCommit(false);
                try {
                    upd("UPDATE students SET reg_no=?, name=?, gender=?, cat1=?, cat2=?, cat3=? WHERE reg_no=?", r, n, g, s1, s2, s3, selReg);
                    if (!same) {   // keep the marks with the student when the registration number changes
                        upd("UPDATE exam_results SET reg_no=? WHERE reg_no=?", r, selReg);
                        upd("UPDATE exam_summary SET reg_no=? WHERE reg_no=?", r, selReg);
                    }
                    upd("UPDATE exam_results SET subject=? WHERE reg_no=? AND slot=6", s1, r);
                    upd("UPDATE exam_results SET subject=? WHERE reg_no=? AND slot=7", s2, r);
                    upd("UPDATE exam_results SET subject=? WHERE reg_no=? AND slot=8", s3, r);
                    con.commit();
                } catch (SQLException x) {
                    con.rollback();
                    throw x;
                } finally {
                    con.setAutoCommit(true);
                }
                info(this, "සිසුවාගේ තොරතුරු සාර්ථකව යාවත්කාලීන කරන ලදී."
                        + (catChanged ? "\n(සටහන: වෙනස් කළ කාණ්ඩ විෂයන් සඳහා කලින් ඇතුළත් කළ ලකුණු තවමත් පවතී. අවශ්‍ය නම් 'ලකුණු ඇතුළත් කිරීම' පටිත්තෙන් නිවැරදි කරන්න.)" : ""));
                reg.setText(""); nm.setText(""); male.setSelected(true);
                load();
            } catch (Exception x) { err(this, x); }
        }

        void load() {
            selReg = null;
            try { fill(m, qry("SELECT reg_no,name,gender,cat1,cat2,cat3 FROM students ORDER BY reg_no")); } catch (Exception x) { err(this, x); }
        }
    }

    // ===================================================== STAFF: MARKS ENTRY
    static class MarksPanel extends JPanel {
        JTextField reg = tf(14);
        JComboBox<String> exam = new JComboBox<>(EXAMS);
        JLabel infoL = new JLabel(" ");
        JPanel grid = new JPanel(new GridLayout(0, 2, 12, 10));
        List<String> subs = new ArrayList<>();
        List<JTextField> fs = new ArrayList<>();
        String cur = null;

        MarksPanel(List<Runnable> rf) {
            setLayout(new BorderLayout(12, 12));
            setBorder(pad(12)); setBackground(BG);
            JPanel top = card();
            GridBagConstraints g = new GridBagConstraints();
            g.insets = new Insets(4, 6, 4, 6);
            top.add(lbl("ලියාපදිංචි අංකය"), g); top.add(reg, g);
            top.add(lbl("විභාගය"), g); top.add(exam, g);
            Btn load = blue("සිසුවා සොයන්න");
            top.add(load, g);
            Btn gdm = gold("ප්‍රතිඵල උපදෙස්");
            gdm.addActionListener(e -> showGuide(this));
            top.add(gdm, g);
            JPanel center = card();
            infoL.setFont(font(Font.BOLD, 16)); infoL.setForeground(NAVY);
            GridBagConstraints c = new GridBagConstraints();
            c.gridx = 0; c.gridy = 0; c.anchor = GridBagConstraints.WEST; c.insets = new Insets(0, 0, 10, 0);
            center.add(infoL, c);
            c.gridy = 1; c.fill = GridBagConstraints.HORIZONTAL; c.weightx = 1;
            center.add(grid, c);
            c.gridy = 2; c.weighty = 1; center.add(new JLabel(), c);
            Btn save = blue("ලකුණු සුරකින්න / යාවත්කාලීන කරන්න");
            Btn del = blue("මෙම විභාගයේ ලකුණු මකන්න");
            Btn bulk = gold("සියලු සිසුන්ගේ ලකුණු එකවර ඇතුළත් කරන්න");
            JPanel south = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0)); south.setOpaque(false);
            south.add(save); south.add(del); south.add(bulk);
            // one red button per exam: removes ALL students' marks of that exam only
            JPanel wipe = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0)); wipe.setOpaque(false);
            wipe.add(lbl("සියලු සිසුන්ගේ සම්පූර්ණ ලකුණු මකන්න:"));
            for (String en : EXAMS) {
                Btn wb = red(en);
                wb.setFont(font(Font.BOLD, 12));
                wb.addActionListener(e -> doWipeExam(en));
                wipe.add(wb);
            }
            JPanel bottom = new JPanel(new GridLayout(2, 1, 0, 8)); bottom.setOpaque(false);
            bottom.add(south); bottom.add(wipe);
            add(top, BorderLayout.NORTH);
            add(new JScrollPane(center), BorderLayout.CENTER);
            add(bottom, BorderLayout.SOUTH);
            load.addActionListener(e -> findStudent());
            onEnter(reg, this::findStudent);   // Enter in the reg no box: find the student and jump to the first subject
            exam.addActionListener(e -> { if (cur != null) loadStudent(cur); });
            save.addActionListener(e -> doSave());
            del.addActionListener(e -> doDel());
            bulk.addActionListener(e -> {
                new BulkMarksDialog(SwingUtilities.getWindowAncestor(this), (String) exam.getSelectedItem()).setVisible(true);
                if (cur != null) loadStudent(cur);
            });
            rf.add(() -> { if (cur != null) loadStudent(cur); });
        }

        /** Finds the student and puts the cursor in the first marks box. */
        void findStudent() {
            loadStudent(reg.getText().trim());
            if (cur != null && !fs.isEmpty()) fs.get(0).requestFocusInWindow();
        }

        /** Back to the clean starting view. */
        void resetForm() {
            cur = null;
            reg.setText("");
            infoL.setText(" ");
            grid.removeAll(); fs.clear(); subs.clear();
            exam.setSelectedIndex(0);
            grid.revalidate(); grid.repaint();
            reg.requestFocusInWindow();
        }

        void loadStudent(String r) {
            try {
                List<Object[]> s = qry("SELECT name,cat1,cat2,cat3 FROM students WHERE reg_no=?", r);
                grid.removeAll(); fs.clear(); subs.clear();
                if (s.isEmpty()) {
                    cur = null; infoL.setText(" "); grid.revalidate(); grid.repaint();
                    bad(this, "මෙම ලියාපදිංචි අංකය සහිත සිසුවෙකු හමු නොවීය.");
                    return;
                }
                Object[] a = s.get(0);
                cur = r;
                subs.addAll(Arrays.asList(CORE));
                subs.add((String) a[1]); subs.add((String) a[2]); subs.add((String) a[3]);
                infoL.setText(r + "  -  " + a[0]);
                Map<Integer, Integer> got = new HashMap<>();
                for (Object[] x : qry("SELECT slot,marks FROM exam_results WHERE reg_no=? AND exam=?", r, exam.getSelectedItem()))
                    got.put(((Number) x[0]).intValue(), ((Number) x[1]).intValue());
                for (int i = 0; i < subs.size(); i++) {
                    JTextField f = tf(6);
                    if (got.containsKey(i)) f.setText(markText(got.get(i)));
                    fs.add(f);
                    grid.add(lbl(subs.get(i))); grid.add(f);
                }
                // Enter: next subject; Enter in the last subject saves the marks
                chain(this::doSave, fs.toArray(new JComponent[0]));
                grid.revalidate(); grid.repaint();
            } catch (Exception x) { err(this, x); }
        }

        void doSave() {
            if (cur == null) { bad(this, "මුලින් සිසුවා සොයන්න."); return; }
            try {
                int n = 0;
                for (int i = 0; i < subs.size(); i++) {
                    String v = fs.get(i).getText().trim();
                    if (v.isEmpty()) continue;
                    int mk = parseMark(v);   // 0-100, or AB (absent)
                    if (mk == -2) { bad(this, "'" + subs.get(i) + "' සඳහා ලකුණු 0 - 100 අතර අගයක් හෝ AB (විභාගයට පැමිණ නැත) විය යුතුය."); fs.get(i).requestFocusInWindow(); return; }
                    upd("INSERT INTO exam_results(reg_no,exam,slot,subject,marks) VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE marks=VALUES(marks), subject=VALUES(subject)",
                            cur, exam.getSelectedItem(), i, subs.get(i), mk);
                    n++;
                }
                String msg = "විෂය " + n + " ක ලකුණු සාර්ථකව දත්ත ගබඩාවේ සුරැකිණි." + (n < subs.size() ? "\n(සටහන: සියලු විෂය 9 සඳහා ලකුණු ඇතුළත් කර නැත.)" : "");
                resetForm();   // saved: leave this student's form at once (back to the clean starting view)
                info(this, msg);
                reg.requestFocusInWindow();
            } catch (Exception x) { err(this, x); }
        }

        /** Deletes the marks (and the saved summary) of EVERY student for one exam. Other exams are not touched. */
        void doWipeExam(String en) {
            try {
                int n = ((Number) qry("SELECT COUNT(DISTINCT reg_no) FROM exam_results WHERE exam=?", en).get(0)[0]).intValue();
                if (n == 0) { info(this, "'" + en + "' සඳහා මකා දැමීමට ලකුණු නොමැත."); return; }
                if (!ask(this, "'" + en + "' සඳහා සිසුන් " + n + " දෙනෙකුගේ සියලු ලකුණු මකන්නද?\n(අනෙක් විභාග වලට බලපාන්නේ නැත.)")) return;
                if (!ask(this, "අවසන් තහවුරු කිරීම!\n'" + en + "' ලකුණු සම්පූර්ණයෙන්ම මැකෙනු ඇත. මෙය ආපසු හැරවිය නොහැක.\nඉදිරියට යන්නද?")) return;
                upd("DELETE FROM exam_results WHERE exam=?", en);
                upd("DELETE FROM exam_summary WHERE exam=?", en);
                info(this, "'" + en + "' සඳහා සියලු ලකුණු මකා දමන ලදී.");
                if (cur != null) loadStudent(cur);
            } catch (Exception x) { err(this, x); }
        }

        void doDel() {
            if (cur == null) { bad(this, "මුලින් සිසුවා සොයන්න."); return; }
            if (!ask(this, cur + " ගේ '" + exam.getSelectedItem() + "' ලකුණු සියල්ල මකන්නද?")) return;
            try {
                upd("DELETE FROM exam_results WHERE reg_no=? AND exam=?", cur, exam.getSelectedItem());
                loadStudent(cur);
            } catch (Exception x) { err(this, x); }
        }
    }

    // ===================================================== STAFF: ENTER ALL STUDENTS' MARKS AT ONCE
    /**
     * One table with every student (rows) and the 9 subjects (columns) of the chosen exam.
     * Enter moves to the next box (to the right, then to the next student). Enter after the very last box
     * moves to the save button. An empty box means "no marks" (the old mark is removed when saving).
     * After "සියල්ල සුරකින්න" the window closes by itself.
     */
    static class BulkMarksDialog extends JDialog {
        final JComboBox<String> exb = new JComboBox<>(EXAMS);
        final List<String[]> cats = new ArrayList<>();   // each student's 1st / 2nd / 3rd category subject
        final JLabel hint = new JLabel(" ");
        final DefaultTableModel m;
        final JTable t;
        String prev;
        boolean loading = false, dirty = false;

        BulkMarksDialog(Window owner, String exam) {
            super(owner, "සියලු සිසුන්ගේ ලකුණු එකවර ඇතුළත් කිරීම", Dialog.ModalityType.APPLICATION_MODAL);
            setLayout(new BorderLayout());
            setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);

            JPanel head = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 10));
            head.setBackground(NAVY);
            JLabel hl = new JLabel("<html><span style='font-size:17px;color:#FFD100'><b>සියලු සිසුන්ගේ ලකුණු එකවර ඇතුළත් කිරීම</b></span><br>"
                    + "<span style='color:white'>Enter ඔබන විට ඊළඟ කොටුවට යයි. විභාගය තෝරා ලකුණු ඇතුළත් කර අවසානයේ 'සියල්ල සුරකින්න' ඔබන්න.</span></html>");
            ImageIcon ic = roundLogoIcon(72);
            if (ic != null) hl.setIcon(ic);
            hl.setIconTextGap(14);
            head.add(hl);

            String[] cols = new String[11];
            cols[0] = "ලියාපදිංචි අංකය"; cols[1] = "නම";
            System.arraycopy(CORE, 0, cols, 2, 6);
            cols[8] = GENERIC_CATS[0]; cols[9] = GENERIC_CATS[1]; cols[10] = GENERIC_CATS[2];
            m = new DefaultTableModel(cols, 0) {
                @Override public boolean isCellEditable(int r, int c) { return c >= 2; }
                @Override public void setValueAt(Object v, int r, int c) {
                    Object old = getValueAt(r, c);
                    if (!loading && !String.valueOf(old).equals(String.valueOf(v))) dirty = true;
                    super.setValueAt(v, r, c);
                }
            };
            t = new JTable(m) {
                @Override public String getToolTipText(MouseEvent e) {
                    int r = rowAtPoint(e.getPoint()), c = columnAtPoint(e.getPoint());
                    if (r >= 0 && c >= 8 && r < cats.size()) return cats.get(r)[c - 8];
                    return null;
                }
            };
            t.setRowHeight(30); t.setFont(font(Font.PLAIN, 14)); t.setFillsViewportHeight(true);
            t.setGridColor(new Color(0xD0D7E5));
            t.setSelectionBackground(new Color(0xFFF3B0)); t.setSelectionForeground(Color.BLACK);
            t.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
            t.getTableHeader().setDefaultRenderer(new HeadRenderer());
            t.getTableHeader().setPreferredSize(new Dimension(100, 44));
            t.getTableHeader().setReorderingAllowed(false);
            DefaultTableCellRenderer center = new DefaultTableCellRenderer();
            center.setHorizontalAlignment(SwingConstants.CENTER);
            for (int c = 0; c < 11; c++) {
                int w = c == 0 ? 120 : c == 1 ? 220 : c == 3 ? 210 : c >= 8 ? 150 : 130;
                t.getColumnModel().getColumn(c).setPreferredWidth(w);
                if (c >= 2) t.getColumnModel().getColumn(c).setCellRenderer(center);
            }

            Btn save = blue("සියල්ල සුරකින්න");
            Btn close = red("වසන්න");
            enterNext(t, () -> save.requestFocusInWindow());   // Enter after the last box goes to the save button
            ListSelectionListener ls = e -> updateHint();
            t.getSelectionModel().addListSelectionListener(ls);
            t.getColumnModel().getSelectionModel().addListSelectionListener(ls);

            exb.setSelectedItem(exam);
            prev = (String) exb.getSelectedItem();
            exb.addActionListener(e -> {
                if (loading) return;
                String sel = (String) exb.getSelectedItem();
                if (sel == null || sel.equals(prev)) return;
                if (t.isEditing()) t.getCellEditor().stopCellEditing();
                if (dirty && !ask(this, "සුරකා නැති වෙනස්කම් නැති වී යයි. විභාගය වෙනස් කරන්නද?")) {
                    loading = true; exb.setSelectedItem(prev); loading = false;
                    return;
                }
                prev = sel;
                load();
            });

            JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
            top.setBackground(Color.WHITE);
            top.add(lbl("විභාගය")); top.add(exb);
            Btn gdb = gold("ප්‍රතිඵල උපදෙස්");
            gdb.addActionListener(e -> showGuide(this));
            top.add(gdb);
            JPanel north = new JPanel(new BorderLayout());
            north.add(head, BorderLayout.NORTH);
            north.add(top, BorderLayout.CENTER);

            hint.setFont(font(Font.BOLD, 14)); hint.setForeground(NAVY);
            hint.setBorder(BorderFactory.createEmptyBorder(6, 14, 4, 14));
            JPanel btns = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 8));
            btns.setBackground(Color.WHITE);
            btns.add(save); btns.add(close);
            JPanel south = new JPanel(new BorderLayout());
            south.setBackground(Color.WHITE);
            south.setBorder(BorderFactory.createMatteBorder(3, 0, 0, 0, GOLD));
            south.add(hint, BorderLayout.NORTH);
            south.add(btns, BorderLayout.CENTER);

            add(north, BorderLayout.NORTH);
            add(new JScrollPane(t), BorderLayout.CENTER);
            add(south, BorderLayout.SOUTH);
            getRootPane().setDefaultButton(save);

            save.addActionListener(e -> save());
            close.addActionListener(e -> tryClose());
            addWindowListener(new WindowAdapter() {
                @Override public void windowClosing(WindowEvent e) { tryClose(); }
                @Override public void windowOpened(WindowEvent e) { if (t.getRowCount() > 0) goCell(t, 0, 2); }
            });

            setSize(1350, 720);
            setLocationRelativeTo(owner);
            load();
        }

        void tryClose() {
            if (t.isEditing()) t.getCellEditor().stopCellEditing();
            if (dirty && !ask(this, "සුරකා නැති වෙනස්කම් නැති වී යයි. වසන්නද?")) return;
            dispose();
        }

        void updateHint() {
            int r = t.getSelectedRow(), c = t.getSelectedColumn();
            if (r < 0 || r >= m.getRowCount()) { hint.setText(" "); return; }
            String sub = "";
            if (c >= 2 && c < 8) sub = CORE[c - 2];
            else if (c >= 8 && r < cats.size()) sub = cats.get(r)[c - 8];
            hint.setText(m.getValueAt(r, 0) + "  -  " + m.getValueAt(r, 1) + (sub.isEmpty() ? "" : "     |     විෂය: " + sub));
        }

        /** Loads every student and the marks already saved for the chosen exam. */
        void load() {
            loading = true;
            try {
                if (t.isEditing()) t.getCellEditor().stopCellEditing();
                m.setRowCount(0);
                cats.clear();
                String ex = (String) exb.getSelectedItem();
                Map<String, Integer[]> mk = new HashMap<>();
                for (Object[] x : qry("SELECT reg_no,slot,marks FROM exam_results WHERE exam=? AND slot BETWEEN 0 AND 8", ex))
                    mk.computeIfAbsent((String) x[0], k -> new Integer[9])[((Number) x[1]).intValue()] = ((Number) x[2]).intValue();
                for (Object[] s : qry("SELECT reg_no,name,cat1,cat2,cat3 FROM students ORDER BY reg_no")) {
                    Object[] row = new Object[11];
                    row[0] = s[0]; row[1] = s[1];
                    Integer[] a = mk.get((String) s[0]);
                    for (int i = 0; i < 9; i++) row[2 + i] = a == null || a[i] == null ? "" : markText(a[i]);
                    cats.add(new String[]{String.valueOf(s[2]), String.valueOf(s[3]), String.valueOf(s[4])});
                    m.addRow(row);
                }
            } catch (Exception x) {
                err(this, x);
            } finally {
                loading = false;
                dirty = false;
            }
            updateHint();
            if (isShowing() && t.getRowCount() > 0) goCell(t, 0, 2);
        }

        /** Checks every box, then saves all students' marks for the exam in one go (all or nothing). Closes the window when saved. */
        void save() {
            if (t.isEditing()) t.getCellEditor().stopCellEditing();
            int n = m.getRowCount();
            if (n == 0) { bad(this, "ලකුණු ඇතුළත් කිරීමට සිසුන් කිසිවෙක් නොමැත. මුලින් සිසුන් ඇතුළත් කරන්න."); return; }
            int[][] vals = new int[n][9];   // EMPTY = no marks, AB = absent
            for (int r = 0; r < n; r++)
                for (int i = 0; i < 9; i++) {
                    Object o = m.getValueAt(r, 2 + i);
                    String v = o == null ? "" : o.toString().trim();
                    if (v.isEmpty()) { vals[r][i] = EMPTY; continue; }
                    int mk = parseMark(v);
                    if (mk == -2) {
                        bad(this, "ලියාපදිංචි අංකය " + m.getValueAt(r, 0) + " - '" + (i < 6 ? CORE[i] : cats.get(r)[i - 6])
                                + "' සඳහා ලකුණු 0 - 100 අතර අගයක් හෝ AB (විභාගයට පැමිණ නැත) විය යුතුය.");
                        goCell(t, r, 2 + i);
                        return;
                    }
                    vals[r][i] = mk;
                }
            String ex = (String) exb.getSelectedItem();
            try {
                int saved = 0;
                con.setAutoCommit(false);
                try {
                    for (int r = 0; r < n; r++) {
                        String reg = String.valueOf(m.getValueAt(r, 0));
                        for (int i = 0; i < 9; i++) {
                            if (vals[r][i] == EMPTY) {
                                upd("DELETE FROM exam_results WHERE reg_no=? AND exam=? AND slot=?", reg, ex, i);
                            } else {
                                String subj = i < 6 ? CORE[i] : cats.get(r)[i - 6];
                                upd("INSERT INTO exam_results(reg_no,exam,slot,subject,marks) VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE marks=VALUES(marks), subject=VALUES(subject)",
                                        reg, ex, i, subj, vals[r][i]);
                                saved++;
                            }
                        }
                    }
                    con.commit();
                } catch (SQLException x) {
                    con.rollback();
                    throw x;
                } finally {
                    con.setAutoCommit(true);
                }
                // saved: leave this form at once, then tell the person on the main window
                String msg = "සිසුන් " + n + " දෙනෙකුගේ ලකුණු (" + saved + ") '" + ex + "' සඳහා සාර්ථකව සුරැකිණි.";
                Window ow = getOwner();
                dirty = false;
                dispose();
                info(ow, msg);
            } catch (Exception x) { err(this, x); }
        }
    }

    // ===================================================== VIEW ALL STUDENTS
    static class ViewPanel extends JPanel {
        // NEW: first column = serial number (අංකය) 1, 2, 3 ... (added automatically by fill())
        DefaultTableModel m = model(SNO, "ලියාපදිංචි අංකය", "නම", "ස්ත්‍රී/පුරුෂ", "ශ්‍රේණිය", "1 වන කාණ්ඩය", "2 වන කාණ්ඩය", "3 වන කාණ්ඩය");
        JTable t = table(m);

        ViewPanel(List<Runnable> rf) {
            setLayout(new BorderLayout(10, 10));
            setBorder(pad(12)); setBackground(BG);
            JPanel top = card();
            GridBagConstraints g = new GridBagConstraints();
            g.insets = new Insets(4, 6, 4, 6);
            Btn all = blue("සියලු සිසුන් පෙන්වන්න");
            Btn dl = blue("ගොනුවක් ලෙස බාගන්න");
            top.add(all, g); top.add(dl, g);
            JLabel infoL = new JLabel("<html><b style='font-size:15px'>සියලු සිසුන්ගේ විස්තර (11 ශ්‍රේණිය)</b></html>");
            infoL.setIcon(logoIcon(72)); infoL.setIconTextGap(14);
            JPanel north = new JPanel(new BorderLayout(0, 10)); north.setOpaque(false);
            JPanel ip = card(); ip.add(infoL);
            north.add(top, BorderLayout.NORTH); north.add(ip, BorderLayout.CENTER);
            add(north, BorderLayout.NORTH);
            add(new JScrollPane(t), BorderLayout.CENTER);
            // serial no column is narrow
            t.getColumnModel().getColumn(0).setPreferredWidth(60);
            t.getColumnModel().getColumn(0).setMaxWidth(90);
            all.addActionListener(e -> load());
            dl.addActionListener(e -> export(t, this, "සියලු_සිසුන්",
                    new String[]{"සියලු සිසුන්ගේ විස්තර (11 ශ්‍රේණිය)", "සිසුන් ගණන: " + m.getRowCount()}, null));
            rf.add(this::load);
            load();
        }

        void load() {
            try { fill(m, qry("SELECT reg_no,name,gender,grade,cat1,cat2,cat3 FROM students ORDER BY reg_no")); } catch (Exception x) { err(this, x); }
        }
    }

    // ===================================================== STUDENT MARKS: ONE STUDENT / ALL STUDENTS
    static class StudentReportPanel extends JPanel {
        DefaultTableModel m = model("");
        JTable t = table(m);
        JTextField reg = tf(12);
        JComboBox<String> ex;
        JCheckBox byRank = rankBox();
        JLabel infoL = new JLabel(" "), sumL = new JLabel(" ");
        String cur = null;                  // reg no (single-student view)
        String mode = null;                 // "ONE" or "ALL"
        String[] titles = new String[0];    // headings used in the downloaded file
        String[][] summ = null;             // summary table used in the downloaded file (all students only)

        StudentReportPanel(List<Runnable> rf) {
            setLayout(new BorderLayout(10, 10));
            setBorder(pad(12)); setBackground(BG);
            String[] items = new String[EXAMS.length + 1];
            items[0] = ALL;
            System.arraycopy(EXAMS, 0, items, 1, EXAMS.length);
            ex = new JComboBox<>(items);

            JPanel top = card();
            GridBagConstraints g = new GridBagConstraints();
            g.insets = new Insets(4, 6, 4, 6); g.gridy = 0;
            top.add(lbl("ලියාපදිංචි අංකය"), g); top.add(reg, g);
            top.add(lbl("විභාගය"), g); top.add(ex, g);
            top.add(byRank, g);
            Btn one = blue("එක් සිසුවෙකුගේ ලකුණු බලන්න");
            Btn all = blue("සියලු සිසුන්ගේ ලකුණු බලන්න");
            Btn dl = blue("ගොනුවක් ලෙස බාගන්න (A4)");
            Btn clr = blue("හිස් කරන්න");
            JPanel bp = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0)); bp.setOpaque(false);
            Btn gds = gold("ප්‍රතිඵල උපදෙස්");
            gds.addActionListener(e -> showGuide(this));
            bp.add(one); bp.add(all); bp.add(dl); bp.add(clr); bp.add(gds);
            GridBagConstraints g2 = new GridBagConstraints();
            g2.gridx = 0; g2.gridy = 1; g2.gridwidth = 5; g2.anchor = GridBagConstraints.WEST; g2.insets = new Insets(8, 2, 2, 2);
            top.add(bp, g2);

            infoL.setIconTextGap(14);
            JPanel ip = card();
            GridBagConstraints c = new GridBagConstraints();
            c.gridx = 0; c.gridy = 0; c.anchor = GridBagConstraints.WEST; c.insets = new Insets(0, 0, 8, 0);
            ip.add(infoL, c);
            c.gridy = 1; ip.add(sumL, c);
            JPanel north = new JPanel(new BorderLayout(0, 10)); north.setOpaque(false);
            north.add(top, BorderLayout.NORTH); north.add(ip, BorderLayout.CENTER);
            add(north, BorderLayout.NORTH);
            add(new JScrollPane(t), BorderLayout.CENTER);

            Runnable showOne = () -> {
                String r = reg.getText().trim();
                if (r.isEmpty()) { bad(this, "ලියාපදිංචි අංකය ඇතුළත් කරන්න."); return; }
                buildOne(r);
            };
            one.addActionListener(e -> showOne.run());
            onEnter(reg, showOne);   // Enter in the reg no box shows that student's marks
            all.addActionListener(e -> buildAll());
            ex.addActionListener(e -> reload());
            byRank.addActionListener(e -> { if ("ALL".equals(mode)) buildAll(); });
            dl.addActionListener(e -> {
                if (mode == null) { bad(this, "මුලින් වාර්තාවක් බලන්න (එක් සිසුවෙකුගේ හෝ සියලු සිසුන්ගේ)."); return; }
                String base = "ONE".equals(mode) ? "සිසුවා_" + safe(cur) : "සියලු_සිසුන්ගේ_ලකුණු";
                String fn = base + "_" + safe((String) ex.getSelectedItem());
                if ("ALL".equals(mode)) {
                    // all students: the Excel file can carry everything in ONE sheet (All_In_One) and/or as separate sheets
                    final String exam = (String) ex.getSelectedItem();
                    export(t, this, fn, titles, summ, () -> extraSheets(exam));
                } else {
                    export(t, this, fn, titles, summ);
                }
            });
            clr.addActionListener(e -> clear());
            rf.add(this::reload);
        }

        void reload() {
            if ("ONE".equals(mode) && cur != null) buildOne(cur);
            else if ("ALL".equals(mode)) buildAll();
        }

        void clear() {
            cur = null; mode = null; titles = new String[0]; summ = null;
            reg.setText(""); infoL.setIcon(null); infoL.setText(" "); sumL.setText(" ");
            m.setRowCount(0); m.setColumnIdentifiers(new Object[]{""});
            reg.requestFocusInWindow();
        }

        // ---------- ONE STUDENT ----------
        void buildOne(String r) {
            try {
                List<Object[]> s = qry("SELECT name,gender,grade,cat1,cat2,cat3 FROM students WHERE reg_no=?", r);
                if (s.isEmpty()) { bad(this, "මෙම ලියාපදිංචි අංකය සහිත සිසුවෙකු හමු නොවීය."); return; }
                cur = r; mode = "ONE"; summ = null;
                Object[] a = s.get(0);
                String name = (String) a[0];
                infoL.setIcon(logoIcon(88));
                infoL.setText("<html><b style='font-size:15px'>" + a[0] + "</b><br>ලියාපදිංචි අංකය: " + r + "  |  " + a[1] + "  |  ශ්‍රේණිය " + a[2]
                        + "<br>" + a[3] + ", " + a[4] + ", " + a[5] + "</html>");
                String sel = (String) ex.getSelectedItem();
                List<String> exams = ALL.equals(sel) ? Arrays.asList(EXAMS) : Collections.singletonList(sel);
                Map<String, Integer> mk = new HashMap<>();
                for (Object[] x : qry("SELECT exam,slot,marks FROM exam_results WHERE reg_no=?", r))
                    mk.put(x[0] + "|" + x[1], ((Number) x[2]).intValue());

                // columns: විභාගය, then the common result columns (which start with the serial no "අංකය")
                String[] mc = mainCols((String) a[3], (String) a[4], (String) a[5]);
                Object[] cols = new Object[mc.length + 1];
                cols[0] = "විභාගය";
                System.arraycopy(mc, 0, cols, 1, mc.length);
                m.setRowCount(0);
                m.setColumnIdentifiers(cols);
                fit(t, 1);

                StringBuilder sb = new StringBuilder("<html>");
                for (String en : exams) {
                    Integer[] marks = new Integer[9];
                    for (int i = 0; i < 9; i++) marks[i] = mk.get(en + "|" + i);
                    Map<String, Integer> rk = ranks(en);
                    Integer rank = rk.get(r);
                    Object[] rr = withNo(m.getRowCount() + 1, resRow(r, name, marks, rank));   // serial no first
                    Object[] row = new Object[rr.length + 1];
                    row[0] = en;
                    System.arraycopy(rr, 0, row, 1, rr.length);
                    m.addRow(row);
                    int[] tl = tally(marks);
                    sb.append("<b>").append(en).append(":</b>  A ").append(tl[0]).append(",  B ").append(tl[1])
                      .append(",  C ").append(tl[2]).append(",  S ").append(tl[3]).append(",  W ").append(tl[4])
                      .append("   &rarr;   <b>").append(status(tl)).append("</b>");
                    if (ST_FAIL.equals(status(tl)) || ST_MID.equals(status(tl))) sb.append("  (උනන්දු විය යුතුය)");
                    sb.append("   |   <b>ස්ථානය: ").append(rank == null ? "-" : rank + " / " + rk.size()).append("</b>");
                    sb.append("<br>");
                }
                sumL.setText(sb.append("</html>").toString());
                titles = new String[]{"සිසුවාගේ ලකුණු වාර්තාව",
                        "නම: " + a[0] + "   |   ලියාපදිංචි අංකය: " + r + "   |   " + a[1] + "   |   ශ්‍රේණිය " + a[2],
                        "විභාගය: " + sel};
            } catch (Exception x) { err(this, x); }
        }

        // ---------- ALL STUDENTS ----------
        void buildAll() {
            String sel = (String) ex.getSelectedItem();
            if (ALL.equals(sel)) { bad(this, "සියලු සිසුන්ගේ ලකුණු බැලීමට 'විභාගය' ලෙස එක් විභාගයක් තෝරන්න."); return; }
            try {
                mode = "ALL"; cur = null;
                List<Object[]> stu = qry("SELECT reg_no,name FROM students ORDER BY reg_no");
                Map<String, Integer> rk = ranks(sel);
                if (byRank.isSelected())
                    stu.sort(Comparator.comparingInt((Object[] s0) -> rk.getOrDefault((String) s0[0], Integer.MAX_VALUE)));
                Map<String, Integer[]> mk = new HashMap<>();
                for (Object[] x : qry("SELECT reg_no,slot,marks FROM exam_results WHERE exam=?", sel)) {
                    int slot = ((Number) x[1]).intValue();
                    if (slot < 0 || slot > 8) continue;
                    mk.computeIfAbsent((String) x[0], k -> new Integer[9])[slot] = ((Number) x[2]).intValue();
                }
                m.setRowCount(0);
                m.setColumnIdentifiers((Object[]) mainCols(GENERIC_CATS[0], GENERIC_CATS[1], GENERIC_CATS[2]));
                fit(t, 0);
                int pass = 0, mid = 0, warn = 0, fail = 0, other = 0;
                for (Object[] s : stu) {
                    String id = (String) s[0];
                    Integer[] a = mk.getOrDefault(id, new Integer[9]);
                    String st = status(tally(a));
                    if (ST_PASS.equals(st)) pass++; else if (ST_MID.equals(st)) mid++; else if (ST_WARN.equals(st)) warn++; else if (ST_FAIL.equals(st)) fail++; else other++;
                    m.addRow(withNo(m.getRowCount() + 1, resRow(id, (String) s[1], a, rk.get(id))));   // serial no 1, 2, 3 ...
                }
                infoL.setIcon(logoIcon(88));
                infoL.setText("<html><b style='font-size:15px'>සියලු සිසුන්ගේ ලකුණු</b><br>විභාගය: " + sel
                        + "</html>");
                sumL.setText("<html>සිසුන් <b>" + stu.size() + "</b>  |  සමත් <b>" + pass + "</b>  |  මධ්‍යස්ථ <b>" + mid + "</b>  |  අසමත් <b>" + fail
                        + "</b>  |  උනන්දු විය යුතු <b>" + (warn + mid + fail) + "</b> (මධ්‍යස්ථ සහ අසමත් ඇතුළුව)  |  ලකුණු අසම්පූර්ණ / නැත <b>" + other
                        + "</b>  |  ස්ථානගත සිසුන් <b>" + rk.size() + "</b></html>");
                summ = summaryOf(stu.size(), pass, mid, fail, warn, other);
                titles = new String[]{"සියලු සිසුන්ගේ ලකුණු වාර්තාව (11 ශ්‍රේණිය)", "විභාගය: " + sel};
            } catch (Exception x) { err(this, x); }
        }
    }

    // ===================================================== RESULT REPORTS
    // බටන් කොටස් 6කට වෙන් කර, සෑම පේළියකම බටන් සමාන පළලින් පිළිවෙලට පෙන්වයි:
    //   1) සියලු සිසුන් + 9A..9W
    //   2) ප්‍රතිඵල වර්ගය: සමත් / මධ්‍යස්ථ / අසමත් / උනන්දු විය යුතු / A,B,C පමණක් / S,W ඇති
    //   3) ශ්‍රේණි සංයෝජන පමණක්: BC / CS / CSW (අලුත්) / AB / BCS / BCSW / ABCS
    //   4) එක් ශ්‍රේණියක් පමණක්: A / B / C / S / W
    //   5) සමත් + සම්මාන සාමාර්ථ (C) බටන් 5 (ගණිතය / සිංහල සමඟ)
    //   6) (අලුත්) ලකුණු ඇතුළත් කර නැති සිසුන් - තෝරාගත් විභාගයට විෂයක් සඳහාවත් ලකුණු නැති සිසුන්
    // බටන් කුඩා කර (compact) ඇත. බටනයක් ඔබූ විට අදාළ සිසුන් බටන් වලට පහළින් ඇති වගුවේ පෙන්වයි.
    // නීතිරීති පෙන්වන්නේ "ප්‍රතිඵල උපදෙස්" බටනය ඔබූ විට (වෙනම කවුළුවක්).
    // Excel බාගැනීමේදී: All_In_One (සියල්ල එකම පත්‍රයක) + Summary / Percentages / Credits / Grades / Results පත්‍ර වෙන වෙනම තෝරා ගත හැක.
    static class ReportPanel extends JPanel {
        static final String K_ABC = "ABC_ONLY", K_SW = "SW_ANY";
        static final String K_NONE = "NO_MARKS";   // NEW: students with NO marks entered at all for the chosen exam
        static final String P = "ONLY_";   // prefix of the "only these grades" filters
        static final String CR = "CR_";    // prefix of the "passes + credits (maths / sinhala)" filters
        static final String[] KEYS = {"ALL", "9A", "9B", "9C", "9S", "9W", ST_PASS, ST_MID, ST_FAIL, ST_WARN, K_ABC, K_SW,
                P + "BC", P + "CS", P + "CSW", P + "AB", P + "BCS", P + "BCSW", P + "ABCS", P + "A", P + "B", P + "C", P + "S", P + "W",
                CR + "1", CR + "2", CR + "3", CR + "4", CR + "5", K_NONE};
        static final String[] NAMES = {"සියලු සිසුන්", "9A", "9B", "9C", "9S", "9W", "සමත් වූවන්", "මධ්‍යස්ථ", "අසමත් වූවන්", "උනන්දු විය යුතු (මධ්‍යස්ථ සහ අසමත් ඇතුළුව)",
                "A, B, C පමණක් ඇති සිසුන්", "S, W ඇති සිසුන්",
                "BC පමණක්", "CS පමණක්", "CSW පමණක්", "AB පමණක්", "BCS පමණක්", "BCSW පමණක්", "ABCS පමණක්", "A පමණක්", "B පමණක්", "C පමණක්", "S පමණක්", "W පමණක්",
                "සමත් 6 | C 3 | ගණිතය හෝ සිංහල",
                "සමත් 6 | C 3 | ගණිතය සහ සිංහල",
                "සමත් 6 | C 2 | ගණිතය හෝ සිංහල",
                "සමත් 5 | C 3 | ගණිතය සහ සිංහල",
                "සමත් 5 | C 3 | ගණිතය හෝ සිංහල",
                "ලකුණු ඇතුළත් කර නැති සිසුන්"};
        static final int FIRST_SMALL = 12;   // buttons from this index on are the "only" buttons
        static final int FIRST_CR = 24;      // buttons from this index on are the "passes + credits" buttons
        // button groups: KEYS[GROUP_FROM[g] .. GROUP_FROM[g+1]-1] form group g (one neat row each)
        static final int[] GROUP_FROM = {0, 6, 12, 19, 24, 29, 30};
        static final String[] GROUP_TITLES = {"සියලු සිසුන් / 9ම එකම ශ්‍රේණිය", "ප්‍රතිඵල වර්ගය", "ශ්‍රේණි සංයෝජන පමණක්",
                "එක් ශ්‍රේණියක් පමණක්", "සමත් + C (සම්මාන)", "ලකුණු නැති සිසුන්"};

        /** Compact button text: the short name and the student count on ONE line (the long "(...)" part of a name is left out). */
        static String btnText(int i, int count) {
            String n = NAMES[i];
            int p = n.indexOf(" (");
            if (p > 0) n = n.substring(0, p);
            return "<html><center>" + n + " <b>(" + count + ")</b></center></html>";
        }

        // row = {0 reg, 1 name, 2 A, 3 B, 4 C, 5 S, 6 W, 7 subjects, 8 total, 9 average, 10 status, 11 Integer[] marks}
        // (the table itself has the serial no "අංකය" as its first column - added in showRows())
        DefaultTableModel m = model(mainCols(GENERIC_CATS[0], GENERIC_CATS[1], GENERIC_CATS[2]));
        JTable t = table(m);
        JComboBox<String> ex = new JComboBox<>(EXAMS);
        JCheckBox byRank = rankBox();
        JLabel shownL = new JLabel(" ");      // "how many students are shown below" label
        List<Object[]> rows = new ArrayList<>();      // students who have at least one mark in the chosen exam
        List<Object[]> missing = new ArrayList<>();   // NEW: students with NO marks at all in the chosen exam
        Map<String, Integer> rk = new HashMap<>();
        String filter = "ALL";
        Btn[] bs = new Btn[KEYS.length];
        String[][] summ = null;

        ReportPanel(List<Runnable> rf) {
            setLayout(new BorderLayout(6, 6));
            setBorder(pad(8)); setBackground(BG);
            fit(t, 0);

            Btn save = blue("දත්ත ගබඩාවේ සුරකින්න");
            Btn dl = blue("ගොනුවක් ලෙස බාගන්න (A4)");
            Btn guide = gold("ප්‍රතිඵල උපදෙස්");   // opens the rules / help window
            Btn stats = blue("ප්‍රතිඵල සටහන් (ප්‍රතිශත)");   // percentage table of the 4 exams
            // the top row buttons are a little smaller too
            for (Btn b : new Btn[]{save, dl, guide, stats}) {
                b.setFont(font(Font.BOLD, 12));
                b.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
            }

            JPanel top = new JPanel();
            top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
            top.setBackground(Color.WHITE);
            top.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0xD0D7E5)), pad(4)));

            // ----- row 1: exam, rank order, save, download, statistics, guide -----
            JPanel r1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
            r1.setBackground(Color.WHITE);
            r1.add(lbl("විභාගය")); r1.add(ex); r1.add(byRank); r1.add(save); r1.add(dl); r1.add(stats); r1.add(guide);
            r1.setAlignmentX(Component.LEFT_ALIGNMENT);
            top.add(r1);

            // ----- the filter buttons: every group on its own thin row, small buttons of equal width -----
            for (int g = 0; g < GROUP_TITLES.length; g++) {
                int from = GROUP_FROM[g], to = GROUP_FROM[g + 1];
                JPanel line = new JPanel(new BorderLayout(6, 0));
                line.setBackground(Color.WHITE);
                line.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(0xE3E8F3)),
                        BorderFactory.createEmptyBorder(3, 4, 3, 4)));
                JLabel gl = lbl(GROUP_TITLES[g]);
                gl.setFont(font(Font.BOLD, 11));
                gl.setPreferredSize(new Dimension(170, 10));
                JPanel grid = new JPanel(new GridLayout(1, Math.max(to - from, 4), 4, 0));   // min 4 cells so a single button keeps a normal width
                grid.setBackground(Color.WHITE);
                for (int i = from; i < to; i++) {
                    final String k = KEYS[i];
                    bs[i] = blue(NAMES[i]);
                    bs[i].setFont(font(Font.BOLD, 11));                                   // smaller text
                    bs[i].setBorder(BorderFactory.createEmptyBorder(3, 3, 3, 3));         // thinner buttons
                    bs[i].addActionListener(e -> { filter = k; showRows(); });
                    grid.add(bs[i]);
                }
                for (int k2 = to - from; k2 < 4; k2++) {   // empty cells for short rows (the new "no marks" button row)
                    JLabel filler = new JLabel();
                    filler.setOpaque(false);
                    grid.add(filler);
                }
                line.add(gl, BorderLayout.WEST);
                line.add(grid, BorderLayout.CENTER);
                line.setAlignmentX(Component.LEFT_ALIGNMENT);
                top.add(line);
            }

            // ----- the students of the chosen button are shown BELOW the buttons -----
            shownL.setFont(font(Font.BOLD, 13));
            shownL.setForeground(NAVY);
            shownL.setBorder(BorderFactory.createEmptyBorder(2, 4, 2, 4));
            JScrollPane sp = new JScrollPane(t);
            sp.setPreferredSize(new Dimension(400, 300));
            sp.getVerticalScrollBar().setUnitIncrement(16);
            JPanel tablePart = new JPanel(new BorderLayout(0, 4));
            tablePart.setOpaque(false);
            tablePart.add(shownL, BorderLayout.NORTH);
            tablePart.add(sp, BorderLayout.CENTER);

            add(top, BorderLayout.NORTH);
            add(tablePart, BorderLayout.CENTER);
            // (the long rules note that used to sit under the table is now shown by the "ප්‍රතිඵල උපදෙස්" button)
            ex.addActionListener(e -> compute());
            byRank.addActionListener(e -> showRows());
            save.addActionListener(e -> doSave());
            guide.addActionListener(e -> showGuide(this));
            stats.addActionListener(e -> showStats(this));
            dl.addActionListener(e -> {
                int idx = Arrays.asList(KEYS).indexOf(filter);
                String fn = NAMES[idx < 0 ? 0 : idx];
                final String exam = (String) ex.getSelectedItem();
                // Excel: everything in ONE sheet (All_In_One) and/or separate sheets (Summary, Percentages, Credits, Grades, Results)
                export(t, this, "ප්‍රතිඵල_වාර්තාව_" + safe(exam) + "_" + safe(fn),
                        new String[]{"ප්‍රතිඵල වාර්තාව (11 ශ්‍රේණිය)", "විභාගය: " + exam,
                                "පෙරහන: " + fn + "   |   පෙන්වන සිසුන් ගණන: " + m.getRowCount()}, summ,
                        () -> extraSheets(exam));
            });
            rf.add(this::compute);
            compute();
        }

        /**
         * Passes + credits filter. All 9 subjects must have marks.
         * passes  = subjects with 35+ marks (A+B+C+S);  credits = subjects with 50+ marks (A+B+C).
         * Sinhala = slot 1, Maths = slot 2 (a credit there means 50+ marks).
         * exactPasses / exactCredits: true = exactly that number, false = that number or more.
         * both: true = Maths AND Sinhala must both be credits; false = at least one of them (Maths OR Sinhala).
         * (change the true / false values in matches() below if you want a different meaning)
         */
        static boolean crit(Object[] r, int passes, boolean exactPasses, int credits, boolean exactCredits, boolean both) {
            if ((Integer) r[7] != 9) return false;
            int p = (Integer) r[2] + (Integer) r[3] + (Integer) r[4] + (Integer) r[5];
            int c = (Integer) r[2] + (Integer) r[3] + (Integer) r[4];
            if (exactPasses ? p != passes : p < passes) return false;
            if (exactCredits ? c != credits : c < credits) return false;
            Integer[] mk = (Integer[]) r[11];
            boolean si = mk[1] != null && mk[1] >= 50;
            boolean ma = mk[2] != null && mk[2] >= 50;
            return both ? (si && ma) : (si || ma);
        }

        static boolean matches(Object[] r, String f) {
            if (f.equals("ALL")) return true;
            if (f.equals(K_NONE)) return (Integer) r[7] == 0;   // NEW: no subject has marks (only used for the "missing" list)
            if (f.equals(K_ABC)) return (Integer) r[7] == 9 && (Integer) r[5] == 0 && (Integer) r[6] == 0;
            if (f.equals(K_SW)) return (Integer) r[5] + (Integer) r[6] > 0;
            // "passes + credits" filters
            if (f.startsWith(CR)) {
                switch (f.substring(CR.length())) {
                    case "1": return crit(r, 6, false, 3, false, false);   // 6+ passes, 3+ credits, Maths OR Sinhala
                    case "2": return crit(r, 6, false, 3, false, true);    // 6+ passes, 3+ credits, Maths AND Sinhala
                    case "3": return crit(r, 6, false, 2, true, false);    // 6+ passes, exactly 2 credits, Maths OR Sinhala
                    case "4": return crit(r, 5, true, 3, false, true);     // exactly 5 passes, 3+ credits, Maths AND Sinhala
                    case "5": return crit(r, 5, true, 3, false, false);    // exactly 5 passes, 3+ credits, Maths OR Sinhala
                    default: return false;
                }
            }
            // "only" filters: only the listed grades (each listed grade at least once, no other grade), all 9 subjects entered
            // (works for any letters, e.g. BC, CS, CSW, AB, BCS, BCSW, ABCS, A, B, C, S, W)
            if (f.startsWith(P)) {
                String letters = f.substring(P.length());
                if ((Integer) r[7] != 9) return false;
                for (int i = 0; i < 5; i++) {
                    int cnt = (Integer) r[2 + i];
                    boolean wanted = letters.indexOf("ABCSW".charAt(i)) >= 0;
                    if (wanted ? cnt == 0 : cnt != 0) return false;
                }
                return true;
            }
            if (f.length() == 2 && f.charAt(0) == '9') {
                int idx = "ABCSW".indexOf(f.charAt(1));
                return (Integer) r[7] == 9 && (Integer) r[2 + idx] == 9;
            }
            // "උනන්දු විය යුතු" includes the moderate (මධ්‍යස්ථ) and failed students too
            if (f.equals(ST_WARN)) return ST_WARN.equals(r[10]) || ST_MID.equals(r[10]) || ST_FAIL.equals(r[10]);
            return f.equals(r[10]);
        }

        void compute() {
            try {
                rows.clear();
                missing.clear();
                rk = ranks((String) ex.getSelectedItem());
                Map<String, Integer[]> st = new LinkedHashMap<>();
                Map<String, String> nm = new HashMap<>();
                for (Object[] x : qry("SELECT s.reg_no,s.name,r.slot,r.marks FROM students s JOIN exam_results r ON r.reg_no=s.reg_no WHERE r.exam=? ORDER BY s.reg_no", ex.getSelectedItem())) {
                    String id = (String) x[0];
                    nm.put(id, (String) x[1]);
                    Integer[] a = st.computeIfAbsent(id, k -> new Integer[9]);
                    int slot = ((Number) x[2]).intValue();
                    if (slot >= 0 && slot < 9) a[slot] = ((Number) x[3]).intValue();
                }
                int pass = 0, mid = 0, warn = 0, fail = 0, other = 0;
                for (Map.Entry<String, Integer[]> e : st.entrySet()) {
                    int[] a = tally(e.getValue());
                    int sum = 0;
                    for (Integer v : e.getValue()) if (v != null) sum += Math.max(0, v);
                    String s = status(a);
                    if (ST_PASS.equals(s)) pass++; else if (ST_MID.equals(s)) mid++; else if (ST_WARN.equals(s)) warn++; else if (ST_FAIL.equals(s)) fail++; else other++;
                    rows.add(new Object[]{e.getKey(), nm.get(e.getKey()), a[0], a[1], a[2], a[3], a[4], a[5],
                            sum, a[5] == 0 ? "-" : String.format(Locale.ROOT, "%.1f", (double) sum / a[5]), s, e.getValue()});
                }
                // NEW: students that exist in the system but have NO marks at all for this exam
                for (Object[] s : qry("SELECT reg_no,name FROM students ORDER BY reg_no")) {
                    String id = (String) s[0];
                    if (st.containsKey(id)) continue;
                    Integer[] none = new Integer[9];
                    int[] a = tally(none);
                    missing.add(new Object[]{id, s[1], a[0], a[1], a[2], a[3], a[4], a[5], 0, "-", status(a), none});
                }
                summ = summaryOf(rows.size(), pass, mid, fail, warn, other);
                for (int i = 0; i < KEYS.length; i++) {
                    int c = 0;
                    if (K_NONE.equals(KEYS[i])) c = missing.size();
                    else for (Object[] r : rows) if (matches(r, KEYS[i])) c++;
                    bs[i].setText(btnText(i, c));
                }
                showRows();
            } catch (Exception x) { err(this, x); }
        }

        /** Shows the students of the chosen button in the table BELOW the buttons. The first column is the serial no (1, 2, 3 ...). */
        void showRows() {
            for (int i = 0; i < KEYS.length; i++) bs[i].mark(KEYS[i].equals(filter));   // the chosen button is shown in dark blue / gold
            m.setRowCount(0);
            List<Object[]> l = new ArrayList<>();
            List<Object[]> src = K_NONE.equals(filter) ? missing : rows;   // NEW: the "no marks" button reads the missing list
            for (Object[] r : src) if (matches(r, filter)) l.add(r);
            if (byRank.isSelected())
                l.sort(Comparator.comparingInt((Object[] x) -> rk.getOrDefault((String) x[0], Integer.MAX_VALUE)));
            for (Object[] r : l)
                m.addRow(withNo(m.getRowCount() + 1, resRow((String) r[0], (String) r[1], (Integer[]) r[11], rk.get((String) r[0]))));

            int idx = Arrays.asList(KEYS).indexOf(filter);
            String nameShown = NAMES[idx < 0 ? 0 : idx];
            int p = nameShown.indexOf(" (");
            if (p > 0) nameShown = nameShown.substring(0, p);
            shownL.setText("පෙරහන: " + nameShown + "     |     පෙන්වන සිසුන් ගණන: " + l.size());

            // go back to the top of the table so the first student is visible straight away
            t.clearSelection();
            SwingUtilities.invokeLater(() -> t.scrollRectToVisible(new Rectangle(0, 0, 1, 1)));
        }

        void doSave() {
            if (rows.isEmpty()) { bad(this, "සුරැකීමට දත්ත නොමැත."); return; }
            try {
                for (Object[] r : rows)
                    upd("REPLACE INTO exam_summary(reg_no,exam,a_count,b_count,c_count,s_count,w_count,status) VALUES(?,?,?,?,?,?,?,?)",
                            r[0], ex.getSelectedItem(), r[2], r[3], r[4], r[5], r[6], r[10]);
                info(this, "ප්‍රතිඵල වාර්තාව දත්ත ගබඩාවේ සාර්ථකව සුරැකිණි.");
            } catch (Exception x) { err(this, x); }
        }
    }
}