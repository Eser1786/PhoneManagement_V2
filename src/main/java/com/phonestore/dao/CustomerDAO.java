package com.phonestore.dao;

import com.phonestore.config.DBConnection;
import com.phonestore.dto.CustomerDTO;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class CustomerDAO {

    private CustomerDTO mapRow(ResultSet rs) throws SQLException {
        CustomerDTO c = new CustomerDTO();
        c.setCustomerId(rs.getInt("customer_id"));
        int uid = rs.getInt("user_id");
        c.setUserId(rs.wasNull() ? null : uid);
        c.setFullName(rs.getString("full_name"));
        c.setPhone(rs.getString("phone"));
        c.setEmail(rs.getString("email"));
        c.setAddress(rs.getString("address"));
        c.setCity(rs.getString("city"));
        c.setMembershipLevel(rs.getString("membership_level"));
        c.setTotalSpent(rs.getBigDecimal("total_spent"));
        Timestamp ts = rs.getTimestamp("created_at");
        c.setCreatedAt(ts != null ? ts.toLocalDateTime() : null);
        return c;
    }

    public List<CustomerDTO> findAll() {
        List<CustomerDTO> list = new ArrayList<>();
        String sql = "SELECT * FROM Customers ORDER BY customer_id DESC";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public CustomerDTO findById(int customerId) {
        String sql = "SELECT * FROM Customers WHERE customer_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapRow(rs);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public CustomerDTO findByUserId(int userId) {
        String sql = "SELECT * FROM Customers WHERE user_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapRow(rs);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public List<CustomerDTO> search(String keyword) {
        List<CustomerDTO> list = new ArrayList<>();
        String sql = "SELECT * FROM Customers WHERE full_name LIKE ? OR phone LIKE ? OR email LIKE ? OR city LIKE ? ORDER BY customer_id DESC";
        String kw = "%" + keyword + "%";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, kw);
            ps.setString(2, kw);
            ps.setString(3, kw);
            ps.setString(4, kw);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public boolean insert(CustomerDTO c) {
        String sql = "INSERT INTO Customers (user_id, full_name, phone, email, address, city, membership_level, total_spent) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            if (c.getUserId() != null) ps.setInt(1, c.getUserId());
            else ps.setNull(1, Types.INTEGER);
            ps.setString(2, c.getFullName());
            ps.setString(3, c.getPhone());
            ps.setString(4, c.getEmail());
            ps.setString(5, c.getAddress() != null ? c.getAddress() : "");
            ps.setString(6, c.getCity() != null ? c.getCity() : "");
            ps.setString(7, c.getMembershipLevel() != null ? c.getMembershipLevel() : "Bronze");
            ps.setBigDecimal(8, c.getTotalSpent() != null ? c.getTotalSpent() : java.math.BigDecimal.ZERO);

            if (ps.executeUpdate() > 0) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) c.setCustomerId(keys.getInt(1));
                }
                return true;
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return false;
    }

    public boolean update(CustomerDTO c) {
        String sql = "UPDATE Customers SET full_name = ?, phone = ?, email = ?, address = ?, city = ?, "
                + "membership_level = ?, total_spent = ? WHERE customer_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, c.getFullName());
            ps.setString(2, c.getPhone());
            ps.setString(3, c.getEmail());
            ps.setString(4, c.getAddress());
            ps.setString(5, c.getCity());
            ps.setString(6, c.getMembershipLevel());
            ps.setBigDecimal(7, c.getTotalSpent());
            ps.setInt(8, c.getCustomerId());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return false;
    }

    public boolean updateSpentAndMembership(int customerId, java.math.BigDecimal totalSpent, String membershipLevel) {
        String sql = "UPDATE Customers SET total_spent = ?, membership_level = ? WHERE customer_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBigDecimal(1, totalSpent);
            ps.setString(2, membershipLevel);
            ps.setInt(3, customerId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return false;
    }

    public boolean delete(int customerId) {
        String sql = "DELETE FROM Customers WHERE customer_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return false;
    }
}