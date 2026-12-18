package com.mshd2.service;

import com.mshd2.model.SessionUser;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AuditService {
    private final JdbcTemplate jdbc;

    public AuditService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void log(String username, String action, String detail, String ip) {
        jdbc.update(
                "INSERT INTO audit_log(username, action, detail, ip) VALUES (?, ?, ?, ?)",
                username, action, detail, ip
        );
    }

    public void log(SessionUser user, String action, String detail, HttpServletRequest request) {
        log(user == null ? "system" : user.username(), action, detail, clientIp(request));
    }

    public List<Map<String, Object>> list(String username, String action, int limit) {
        StringBuilder sql = new StringBuilder(
                "SELECT id, username, action, detail, ip, created_at FROM audit_log WHERE 1=1");
        java.util.List<Object> args = new java.util.ArrayList<>();
        if (username != null && !username.isBlank()) {
            sql.append(" AND username LIKE ?");
            args.add("%" + username.trim() + "%");
        }
        if (action != null && !action.isBlank()) {
            sql.append(" AND action = ?");
            args.add(action.trim());
        }
        sql.append(" ORDER BY created_at DESC, id DESC LIMIT ?");
        args.add(Math.min(Math.max(limit, 1), 500));
        return jdbc.query(sql.toString(), (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", rs.getLong("id"));
            row.put("username", rs.getString("username"));
            row.put("action", rs.getString("action"));
            row.put("detail", rs.getString("detail"));
            row.put("ip", rs.getString("ip"));
            row.put("createdAt", rs.getTimestamp("created_at").toLocalDateTime());
            return row;
        }, args.toArray());
    }

    public static String clientIp(HttpServletRequest request) {
        if (request == null) {
            return "system";
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
