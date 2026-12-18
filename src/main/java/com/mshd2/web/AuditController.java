package com.mshd2.web;

import com.mshd2.service.AuditService;
import com.mshd2.service.AuthService;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/audit")
public class AuditController {
    private final AuditService auditService;
    private final AuthService authService;

    public AuditController(AuditService auditService, AuthService authService) {
        this.auditService = auditService;
        this.authService = authService;
    }

    @GetMapping
    public Map<String, Object> list(@RequestParam(required = false) String username,
                                    @RequestParam(required = false) String action,
                                    @RequestParam(defaultValue = "100") int limit,
                                    HttpSession session) {
        authService.requireRole(session, "ADMIN", "DATA_ADMIN");
        return Map.of("items", auditService.list(username, action, limit));
    }
}
