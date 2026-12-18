package com.mshd2.web;

import com.mshd2.common.ApiException;
import com.mshd2.model.CleanupResult;
import com.mshd2.model.SessionUser;
import com.mshd2.service.AuditService;
import com.mshd2.service.AuthService;
import com.mshd2.service.RetentionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/retention")
public class RetentionController {
    private final RetentionService retentionService;
    private final AuthService authService;
    private final AuditService auditService;

    public RetentionController(RetentionService retentionService, AuthService authService, AuditService auditService) {
        this.retentionService = retentionService;
        this.authService = authService;
        this.auditService = auditService;
    }

    @GetMapping
    public Map<String, Object> config(HttpSession session) {
        authService.requireRole(session, "ADMIN", "DATA_ADMIN", "ANALYST");
        return retentionService.config();
    }

    @PutMapping
    public Map<String, Object> update(@RequestBody Map<String, Object> body, HttpSession session,
                                      HttpServletRequest request) {
        SessionUser user = authService.requireRole(session, "ADMIN", "DATA_ADMIN");
        Boolean enabled = toBoolean(body.get("enabled"));
        Integer retentionDays = toInt(body.get("retentionDays"), "retentionDays");
        Integer maxRecords = toInt(body.get("maxRecords"), "maxRecords");
        String timeBasis = body.get("timeBasis") == null ? null : String.valueOf(body.get("timeBasis"));
        Map<String, Object> updated = retentionService.update(enabled, retentionDays, maxRecords, timeBasis, user.username());
        auditService.log(user, "UPDATE_RETENTION",
                "enabled=" + enabled + ", days=" + retentionDays + ", max=" + maxRecords + ", basis=" + timeBasis, request);
        return updated;
    }

    @PostMapping("/cleanup")
    public CleanupResult cleanup(@RequestBody(required = false) Map<String, Object> body, HttpSession session) {
        SessionUser user = authService.requireRole(session, "ADMIN", "DATA_ADMIN");
        String reason = body == null || body.get("reason") == null ? "手动清理" : String.valueOf(body.get("reason"));
        return retentionService.cleanup(user.username(), reason);
    }

    @GetMapping("/logs")
    public Map<String, Object> logs(HttpSession session) {
        authService.requireRole(session, "ADMIN", "DATA_ADMIN");
        return Map.of("items", retentionService.logs());
    }

    private Boolean toBoolean(Object value) {
        if (value == null) {
            throw new ApiException(400, "enabled 不能为空");
        }
        if (value instanceof Boolean b) {
            return b;
        }
        return "true".equalsIgnoreCase(String.valueOf(value));
    }

    private Integer toInt(Object value, String field) {
        if (value == null) {
            throw new ApiException(400, field + " 不能为空");
        }
        if (value instanceof Number n) {
            return n.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException e) {
            throw new ApiException(400, field + " 必须是整数");
        }
    }
}
