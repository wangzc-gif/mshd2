package com.mshd2.web;

import com.mshd2.model.SessionUser;
import com.mshd2.service.AuditService;
import com.mshd2.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final AuditService auditService;

    public AuthController(AuthService authService, AuditService auditService) {
        this.authService = authService;
        this.auditService = auditService;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, String> body, HttpServletRequest request) {
        SessionUser user = authService.login(body.get("username"), body.get("password"));
        request.getSession(true).setAttribute(AuthService.SESSION_USER, user);
        auditService.log(user, "LOGIN", "登录成功", request);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("user", user);
        return result;
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        SessionUser user = authService.current(session);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("user", user);
        return result;
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        SessionUser user = authService.current(session);
        if (user != null) {
            auditService.log(user, "LOGOUT", "退出登录", request);
        }
        if (session != null) {
            session.invalidate();
        }
        return Map.of("ok", true);
    }
}
