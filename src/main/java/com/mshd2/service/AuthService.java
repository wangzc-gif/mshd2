package com.mshd2.service;

import com.mshd2.common.ApiException;
import com.mshd2.model.SessionUser;
import com.mshd2.model.UserView;
import jakarta.servlet.http.HttpSession;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Service
public class AuthService {
    public static final String SESSION_USER = "mshd2.session.user";
    public static final List<String> ROLES = List.of("ADMIN", "DATA_ADMIN", "ANALYST", "PROVIDER", "REQUESTER");

    private final JdbcTemplate jdbc;

    public AuthService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public SessionUser login(String username, String password) {
        String name = username == null ? "" : username.trim();
        if (name.isEmpty() || password == null || password.isEmpty()) {
            throw new ApiException(400, "用户名和密码不能为空");
        }
        List<UserRow> rows = jdbc.query(
                "SELECT id, username, password_hash, display_name, role, enabled, api_key FROM users WHERE username = ?",
                (rs, rowNum) -> new UserRow(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("password_hash"),
                        rs.getString("display_name"),
                        rs.getString("role"),
                        rs.getBoolean("enabled"),
                        rs.getString("api_key")
                ),
                name
        );
        if (rows.isEmpty()) {
            throw new ApiException(401, "用户名或密码错误");
        }
        UserRow row = rows.get(0);
        if (!row.enabled()) {
            throw new ApiException(403, "账号已停用，请联系系统管理员");
        }
        if (!PasswordService.verify(password, row.passwordHash())) {
            throw new ApiException(401, "用户名或密码错误");
        }
        return new SessionUser(row.id(), row.username(), row.displayName(), row.role(), row.apiKey());
    }

    public SessionUser findByApiKey(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            return null;
        }
        List<SessionUser> rows = jdbc.query(
                "SELECT id, username, display_name, role, api_key FROM users WHERE api_key = ? AND enabled = TRUE",
                (rs, rowNum) -> new SessionUser(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("display_name"),
                        rs.getString("role"),
                        rs.getString("api_key")
                ),
                apiKey.trim()
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    public SessionUser current(HttpSession session) {
        if (session == null) {
            return null;
        }
        Object value = session.getAttribute(SESSION_USER);
        return value instanceof SessionUser user ? user : null;
    }

    public SessionUser requireUser(HttpSession session) {
        SessionUser user = current(session);
        if (user == null) {
            throw new ApiException(401, "未登录或登录已过期");
        }
        return user;
    }

    public SessionUser requireRole(HttpSession session, String... roles) {
        SessionUser user = requireUser(session);
        if (!Arrays.asList(roles).contains(user.role())) {
            throw new ApiException(403, "当前角色没有执行该操作的权限");
        }
        return user;
    }

    public List<UserView> listUsers() {
        return jdbc.query(
                "SELECT id, username, display_name, role, enabled, api_key, created_at FROM users ORDER BY id",
                (rs, rowNum) -> new UserView(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("display_name"),
                        rs.getString("role"),
                        rs.getBoolean("enabled"),
                        rs.getString("api_key"),
                        rs.getTimestamp("created_at").toLocalDateTime()
                )
        );
    }

    public UserView createUser(String username, String password, String displayName, String role) {
        String name = username == null ? "" : username.trim();
        if (!name.matches("[a-zA-Z0-9_]{3,32}")) {
            throw new ApiException(400, "用户名需为 3-32 位字母、数字或下划线");
        }
        if (password == null || password.length() < 6) {
            throw new ApiException(400, "初始密码至少 6 位");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new ApiException(400, "显示名称不能为空");
        }
        if (!ROLES.contains(role)) {
            throw new ApiException(400, "角色不合法");
        }
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE username = ?", Integer.class, name);
        if (count != null && count > 0) {
            throw new ApiException(409, "用户名已存在");
        }
        String apiKey = generateApiKey();
        jdbc.update(
                "INSERT INTO users(username, password_hash, display_name, role, enabled, api_key) VALUES (?, ?, ?, ?, TRUE, ?)",
                name, PasswordService.hash(password), displayName.trim(), role, apiKey
        );
        return jdbc.queryForObject(
                "SELECT id, username, display_name, role, enabled, api_key, created_at FROM users WHERE username = ?",
                (rs, rowNum) -> new UserView(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("display_name"),
                        rs.getString("role"),
                        rs.getBoolean("enabled"),
                        rs.getString("api_key"),
                        rs.getTimestamp("created_at").toLocalDateTime()
                ),
                name
        );
    }

    public UserView updateUser(Long id, String displayName, String role, Boolean enabled) {
        UserRow old = findById(id);
        if (old == null) {
            throw new ApiException(404, "用户不存在");
        }
        String newDisplayName = displayName == null || displayName.isBlank() ? old.displayName() : displayName.trim();
        String newRole = role == null || role.isBlank() ? old.role() : role;
        if (!ROLES.contains(newRole)) {
            throw new ApiException(400, "角色不合法");
        }
        if ("ADMIN".equals(old.role()) && !"ADMIN".equals(newRole) && old.enabled()) {
            Integer admins = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM users WHERE role = 'ADMIN' AND enabled = TRUE", Integer.class);
            if (admins != null && admins <= 1) {
                throw new ApiException(400, "系统至少需要保留一个启用的管理员");
            }
        }
        boolean newEnabled = enabled == null ? old.enabled() : enabled;
        if ("ADMIN".equals(old.role()) && !newEnabled) {
            Integer admins = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM users WHERE role = 'ADMIN' AND enabled = TRUE", Integer.class);
            if (admins != null && admins <= 1) {
                throw new ApiException(400, "系统至少需要保留一个启用的管理员");
            }
        }
        jdbc.update(
                "UPDATE users SET display_name = ?, role = ?, enabled = ? WHERE id = ?",
                newDisplayName, newRole, newEnabled, id
        );
        return toView(findById(id));
    }

    public void resetPassword(Long id, String password) {
        if (password == null || password.length() < 6) {
            throw new ApiException(400, "新密码至少 6 位");
        }
        int rows = jdbc.update("UPDATE users SET password_hash = ? WHERE id = ?", PasswordService.hash(password), id);
        if (rows == 0) {
            throw new ApiException(404, "用户不存在");
        }
    }

    public UserView regenerateApiKey(Long id) {
        UserRow old = findById(id);
        if (old == null) {
            throw new ApiException(404, "用户不存在");
        }
        jdbc.update("UPDATE users SET api_key = ? WHERE id = ?", generateApiKey(), id);
        return toView(findById(id));
    }

    private String generateApiKey() {
        return "mshd2_" + UUID.randomUUID().toString().replace("-", "");
    }

    private UserRow findById(Long id) {
        List<UserRow> rows = jdbc.query(
                "SELECT id, username, password_hash, display_name, role, enabled, api_key FROM users WHERE id = ?",
                (rs, rowNum) -> new UserRow(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("password_hash"),
                        rs.getString("display_name"),
                        rs.getString("role"),
                        rs.getBoolean("enabled"),
                        rs.getString("api_key")
                ),
                id
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    private UserView toView(UserRow row) {
        return new UserView(
                row.id(), row.username(), row.displayName(), row.role(), row.enabled(), row.apiKey(),
                jdbc.queryForObject(
                        "SELECT created_at FROM users WHERE id = ?",
                        (rs, rowNum) -> rs.getTimestamp(1).toLocalDateTime(), row.id()
                )
        );
    }

    private record UserRow(Long id, String username, String passwordHash, String displayName,
                           String role, boolean enabled, String apiKey) {
    }
}
