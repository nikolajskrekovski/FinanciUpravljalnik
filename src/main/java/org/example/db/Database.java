package org.example.db;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class Database {
    private static final String URL = "jdbc:sqlite:finance.db";
    private static final String PREFIX = "transactions_";

    public static void initialize() {
        try (Connection conn = getConnection()) {
            ensureYearTable(conn, LocalDate.now().getYear());
            migrateLegacyTransactionsIfNeeded(conn);
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL);
    }

    public static String tableName(int year) {
        return PREFIX + year;
    }

    public static void ensureYearTable(int year) {
        try (Connection conn = getConnection()) {
            ensureYearTable(conn, year);
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private static void ensureYearTable(Connection conn, int year) throws SQLException {
        String sql = "CREATE TABLE IF NOT EXISTS " + tableName(year) + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "date TEXT, "
                + "description TEXT, "
                + "amount REAL, "
                + "type TEXT"
                + ")";
        try (Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        }
    }

    public static void dropYearTable(int year) {
        int current = LocalDate.now().getYear();
        try (Connection conn = getConnection(); Statement st = conn.createStatement()) {
            if (year == current) {
                st.executeUpdate("DELETE FROM " + tableName(year));
            } else {
                st.execute("DROP TABLE IF EXISTS " + tableName(year));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public static List<Integer> listYears() {
        List<Integer> years = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT name FROM sqlite_master WHERE type='table' AND name LIKE ?")) {
            ps.setString(1, PREFIX + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String name = rs.getString("name");
                    try {
                        int y = Integer.parseInt(name.substring(PREFIX.length()));
                        years.add(y);
                    } catch (NumberFormatException ignored) {}
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }

        int current = LocalDate.now().getYear();
        if (!years.contains(current)) {
            ensureYearTable(current);
            years.add(current);
        }
        years.sort((a, b) -> Integer.compare(b, a));
        return years;
    }

    private static void migrateLegacyTransactionsIfNeeded(Connection conn) {
        try (PreparedStatement check = conn.prepareStatement(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='transactions'");
             ResultSet rs = check.executeQuery()) {
            if (!rs.next()) return;
        } catch (SQLException e) {
            e.printStackTrace();
            return;
        }

        try (Statement st = conn.createStatement();
             ResultSet rows = st.executeQuery("SELECT date, description, amount, type FROM transactions")) {
            while (rows.next()) {
                String date = rows.getString("date");
                int year;
                try {
                    year = Integer.parseInt(date.substring(0, 4));
                } catch (Exception ex) {
                    year = LocalDate.now().getYear();
                }
                ensureYearTable(conn, year);
                String ins = "INSERT INTO " + tableName(year) + " (date, description, amount, type) VALUES (?,?,?,?)";
                try (PreparedStatement ps = conn.prepareStatement(ins)) {
                    ps.setString(1, date);
                    ps.setString(2, rows.getString("description"));
                    ps.setDouble(3, rows.getDouble("amount"));
                    ps.setString(4, rows.getString("type"));
                    ps.executeUpdate();
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }

        try (Statement drop = conn.createStatement()) {
            drop.execute("DROP TABLE IF EXISTS transactions");
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
}
