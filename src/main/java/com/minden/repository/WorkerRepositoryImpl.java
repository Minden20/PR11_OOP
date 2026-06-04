package com.minden.repository;

import com.minden.entity.ConnectionPool;
import com.minden.entity.Worker;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class WorkerRepositoryImpl implements WorkerRepository {

    private final ConnectionPool connectionPool;

    public WorkerRepositoryImpl(ConnectionPool connectionPool) {
        this.connectionPool = connectionPool;
    }

    @Override
    public void saveAll(List<Worker> workers) {
        String sql = "INSERT INTO worker (first_name, last_name, gender, education, salary, birth_date, hire_date, hours_worked, work_date) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = connectionPool.getConnection()) {
            boolean autoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                int count = 0;
                for (Worker w : workers) {
                    stmt.setString(1, w.getFirstName());
                    stmt.setString(2, w.getLastName());
                    stmt.setString(3, w.getGender());
                    stmt.setString(4, w.getEducation());
                    stmt.setDouble(5, w.getSalary());
                    stmt.setDate(6, java.sql.Date.valueOf(w.getBirthDate()));
                    stmt.setDate(7, java.sql.Date.valueOf(w.getHireDate()));
                    stmt.setInt(8, w.getHoursWorked());
                    stmt.setDate(9, java.sql.Date.valueOf(w.getWorkDate()));
                    stmt.addBatch();
                    
                    if (++count % 10000 == 0) {
                        stmt.executeBatch();
                    }
                }
                stmt.executeBatch();
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(autoCommit);
            }
        } catch (Exception e) {
            throw new RuntimeException("Error executing batch save", e);
        }
    }

    @Override
    public List<Worker> fetchRange(long startId, long endId) {
        List<Worker> result = new ArrayList<>((int)(endId - startId + 1));
        String sql = "SELECT * FROM worker WHERE id BETWEEN ? AND ?";
        try (Connection conn = connectionPool.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, startId);
            stmt.setLong(2, endId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    result.add(Worker.builder()
                            .id(rs.getLong("id"))
                            .firstName(rs.getString("first_name"))
                            .lastName(rs.getString("last_name"))
                            .gender(rs.getString("gender"))
                            .education(rs.getString("education"))
                            .salary(rs.getDouble("salary"))
                            .birthDate(rs.getDate("birth_date").toLocalDate())
                            .hireDate(rs.getDate("hire_date").toLocalDate())
                            .hoursWorked(rs.getInt("hours_worked"))
                            .workDate(rs.getDate("work_date").toLocalDate())
                            .build());
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Error fetching worker range", e);
        }
        return result;
    }

    @Override
    public long count() {
        String sql = "SELECT COUNT(*) FROM worker";
        try (Connection conn = connectionPool.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                return rs.getLong(1);
            }
        } catch (Exception e) {
            throw new RuntimeException("Error counting workers", e);
        }
        return 0;
    }

    @Override
    public long getMaxId() {
        String sql = "SELECT MAX(id) FROM worker";
        try (Connection conn = connectionPool.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                return rs.getLong(1);
            }
        } catch (Exception e) {
            throw new RuntimeException("Error getting max worker ID", e);
        }
        return 0;
    }

    @Override
    public void clearTable() {
        String sql = "TRUNCATE TABLE worker";
        try (Connection conn = connectionPool.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(sql);
        } catch (Exception e) {
            throw new RuntimeException("Error clearing worker table", e);
        }
    }
}
