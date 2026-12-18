package com.mshd2.web;

import com.mshd2.common.ApiException;
import com.mshd2.model.SessionUser;
import com.mshd2.model.UserView;
import com.mshd2.service.AuditService;
import com.mshd2.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final AuthService authService;
    private final AuditService auditService;

    public UserController(AuthService authService, AuditService auditService) {
        this.authService = authService;
        this.auditService = auditService;
    }

    @GetMapping
    public Map<String, Object> list(HttpSession session) {
        authService.requireRole(session, "ADMIN");
        return Map.of("items", authService.listUsers());
    }

    @PostMapping
    public UserView create(@RequestBody Map<String, Object> body, HttpSession session, HttpServletRequest request) {
        SessionUser operator = authService.requireRole(session, "ADMIN");
        UserView created = authService.createUser(
                text(body.get("username")),
                text(body.get("password")),
                text(body.get("displayName")),
                text(body.get("role"))
        );
        auditService.log(operator, "CREATE_USER", created.username(), request);
        return created;
    }

    @PutMapping("/{id}")
    public UserView update(@PathVariable Long id, @RequestBody Map<String, Object> body,
                           HttpSession session, HttpServletRequest request) {
        SessionUser operator = authService.requireRole(session, "ADMIN");
        Boolean enabled = body.get("enabled") == null ? null : Boolean.parseBoolean(String.valueOf(body.get("enabled")));
        UserView updated = authService.updateUser(id,
                body.get("displayName") == null ? null : text(body.get("displayName")),
                body.get("role") == null ? null : text(body.get("role")),
                enabled);
        auditService.log(operator, "UPDATE_USER", updated.username(), request);
        return updated;
    }

    @PostMapping("/{id}/reset-password")
    public Map<String, Object> resetPassword(@PathVariable Long id, @RequestBody Map<String, Object> body,
                                             HttpSession session, HttpServletRequest request) {
        SessionUser operator = authService.requireRole(session, "ADMIN");
        String password = text(body.get("password"));
        if (password.length() < 6) {
            throw new ApiException(400, "新密码至少 6 位");
        }
        authService.resetPassword(id, password);
        auditService.log(operator, "RESET_PASSWORD", "用户 ID " + id, request);
        return Map.of("ok", true);
    }

    @PostMapping("/{id}/api-key")
    public UserView regenerateApiKey(@PathVariable Long id, HttpSession session, HttpServletRequest request) {
        SessionUser operator = authService.requireRole(session, "ADMIN");
        UserView updated = authService.regenerateApiKey(id);
        auditService.log(operator, "REGENERATE_API_KEY", updated.username(), request);
        return updated;
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }
}
