package org.example.service;

import org.example.db.Database;
import org.example.model.Transaction;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class TransactionService {

    public List<Integer> getYears() {
        return Database.listYears();
    }

    private String tn(int year) {
        return Database.tableName(year);
    }

    public List<Transaction> getAll(int year) {
        List<Transaction> list = new ArrayList<>();
        String sql = "SELECT * FROM " + tn(year) + " ORDER BY date, id";
        try (Connection conn = Database.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(new Transaction(
                        rs.getInt("id"),
                        rs.getString("date"),
                        rs.getString("description"),
                        rs.getDouble("amount"),
                        rs.getString("type")
                ));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public List<Transaction> getFiltered(int year, String from, String to, String type,
                                         String descLike, Double minAmount, Double maxAmount) {
        List<Transaction> list = new ArrayList<>();
        StringBuilder sb = new StringBuilder("SELECT * FROM ").append(tn(year)).append(" WHERE 1=1");
        List<Object> params = new ArrayList<>();

        if (from != null && !from.isBlank()) { sb.append(" AND date >= ?"); params.add(from); }
        if (to   != null && !to.isBlank())   { sb.append(" AND date <= ?"); params.add(to); }
        if (type != null && !type.isBlank()) { sb.append(" AND type = ?");   params.add(type); }
        if (descLike != null && !descLike.isBlank()) { sb.append(" AND description LIKE ?"); params.add("%"+descLike+"%"); }
        if (minAmount != null) { sb.append(" AND amount >= ?"); params.add(minAmount); }
        if (maxAmount != null) { sb.append(" AND amount <= ?"); params.add(maxAmount); }

        sb.append(" ORDER BY date, id");

        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sb.toString())) {
            for (int i = 0; i < params.size(); i++) {
                Object p = params.get(i);
                if (p instanceof String s) ps.setString(i+1, s);
                else if (p instanceof Double d) ps.setDouble(i+1, d);
                else if (p instanceof Integer n) ps.setInt(i+1, n);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new Transaction(
                            rs.getInt("id"),
                            rs.getString("date"),
                            rs.getString("description"),
                            rs.getDouble("amount"),
                            rs.getString("type")
                    ));
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public void add(int year, Transaction t) {
        Database.ensureYearTable(year);
        String sql = "INSERT INTO " + tn(year) + " (date,description,amount,type) VALUES(?,?,?,?)";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, t.getDate());
            ps.setString(2, t.getDescription());
            ps.setDouble(3, t.getAmount());
            ps.setString(4, t.getType());
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void delete(int year, int id) {
        String sql = "DELETE FROM " + tn(year) + " WHERE id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void update(int year, Transaction t) {
        String sql = "UPDATE " + tn(year) + " SET date=?, description=?, amount=?, type=? WHERE id=?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, t.getDate());
            ps.setString(2, t.getDescription());
            ps.setDouble(3, t.getAmount());
            ps.setString(4, t.getType());
            ps.setInt(5, t.getId());
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void clearYear(int year) {
        Database.dropYearTable(year);
    }

    public double getBalance(int year) {
        String sql = "SELECT COALESCE(SUM(CASE WHEN type='INCOME' THEN amount ELSE -amount END), 0) AS bal FROM " + tn(year);
        try (Connection conn = Database.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getDouble("bal") : 0.0;
        } catch (SQLException e) {
            e.printStackTrace();
            return 0.0;
        }
    }

    public double getTotalBalance() {
        double sum = 0;
        for (int y : getYears()) sum += getBalance(y);
        return sum;
    }
}
