package com.mshd2.config;

import com.mshd2.model.SessionUser;
import com.mshd2.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AuthInterceptor implements HandlerInterceptor {
    private final AuthService authService;

    public AuthInterceptor(AuthService authService) {
        this.authService = authService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String uri = request.getRequestURI();
        if (uri.startsWith("/api/auth/")) {
            return true;
        }
        if (uri.startsWith("/api/v1/")) {
            String apiKey = request.getHeader("X-API-Key");
            if (apiKey != null && !apiKey.isBlank()) {
                SessionUser apiUser = authService.findByApiKey(apiKey);
                if (apiUser == null) {
                    unauthorized(response, "API Key 无效或已停用");
                    return false;
                }
                request.setAttribute("apiUser", apiUser);
                return true;
            }
            HttpSession session = request.getSession(false);
            if (session != null && authService.current(session) != null) {
                return true;
            }
            unauthorized(response, "请提供有效的 X-API-Key");
            return false;
        }
        if (uri.startsWith("/api/")) {
            HttpSession session = request.getSession(false);
            if (session == null || authService.current(session) == null) {
                unauthorized(response, "未登录或登录已过期");
                return false;
            }
        }
        return true;
    }

    private void unauthorized(HttpServletResponse response, String message) throws Exception {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"error\":\"" + message + "\",\"status\":401}");
    }
}
