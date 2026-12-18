package com.mshd2.web;

import com.mshd2.common.ApiException;
import com.mshd2.model.SessionUser;
import com.mshd2.service.AuditService;
import com.mshd2.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class DictController {
    private final JdbcTemplate jdbc;
    private final AuthService authService;
    private final AuditService auditService;

    public DictController(JdbcTemplate jdbc, AuthService authService, AuditService auditService) {
        this.jdbc = jdbc;
        this.authService = authService;
        this.auditService = auditService;
    }

    @GetMapping("/dicts")
    public Map<String, Object> dicts() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sources", sourceList());
        result.put("carriers", carrierList());
        result.put("categories", categoryList());
        result.put("indicators", indicatorList());
        result.put("provinces", provinceList());
        result.put("regions", regionList());
        return result;
    }

    @GetMapping("/sources")
    public Map<String, Object> sources() {
        return Map.of("items", sourceList());
    }

    @PostMapping("/sources")
    public Map<String, Object> createSource(@RequestBody Map<String, Object> body, HttpSession session,
                                            HttpServletRequest request) {
        SessionUser user = authService.requireRole(session, "ADMIN", "DATA_ADMIN");
        String majorCode = text(body.get("majorCode"));
        String majorName = text(body.get("majorName"));
        String subCode = text(body.get("subCode"));
        String subName = text(body.get("subName"));
        if (!majorCode.matches("\\d")) {
            throw new ApiException(400, "大类代码必须是 1 位数字");
        }
        if (!subCode.matches("\\d{2}")) {
            throw new ApiException(400, "子类代码必须是 2 位数字");
        }
        if (majorName.isBlank() || subName.isBlank()) {
            throw new ApiException(400, "大类名称和子类名称不能为空");
        }
        String code = majorCode + subCode;
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM source_dict WHERE code = ?", Integer.class, code);
        if (exists != null && exists > 0) {
            throw new ApiException(409, "来源码 " + code + " 已存在");
        }
        List<String> existingMajor = jdbc.queryForList(
                "SELECT major_name FROM source_dict WHERE major_code = ? ORDER BY code LIMIT 1",
                String.class, majorCode);
        if (!existingMajor.isEmpty() && !existingMajor.get(0).equals(majorName)) {
            throw new ApiException(400, "大类代码 " + majorCode + " 已存在，名称为“" + existingMajor.get(0) + "”");
        }
        Integer next = jdbc.queryForObject("SELECT COALESCE(MAX(sort_order), 0) + 1 FROM source_dict", Integer.class);
        jdbc.update("INSERT INTO source_dict(code, major_code, major_name, sub_code, sub_name, enabled, sort_order) VALUES (?, ?, ?, ?, ?, TRUE, ?)",
                code, majorCode, majorName, subCode, subName, next);
        auditService.log(user, "CREATE_SOURCE", code + " " + majorName + " / " + subName, request);
        return Map.of("code", code);
    }

    @PutMapping("/sources/{code}")
    public Map<String, Object> updateSource(@PathVariable String code, @RequestBody Map<String, Object> body,
                                             HttpSession session, HttpServletRequest request) {
        SessionUser user = authService.requireRole(session, "ADMIN", "DATA_ADMIN");
        List<Map<String, Object>> rows = jdbc.query(
                "SELECT major_code, major_name, sub_code, sub_name, enabled FROM source_dict WHERE code = ?",
                (rs, rowNum) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("majorCode", rs.getString("major_code"));
                    row.put("majorName", rs.getString("major_name"));
                    row.put("subCode", rs.getString("sub_code"));
                    row.put("subName", rs.getString("sub_name"));
                    row.put("enabled", rs.getBoolean("enabled"));
                    return row;
                }, code);
        if (rows.isEmpty()) {
            throw new ApiException(404, "来源码不存在");
        }
        Map<String, Object> old = rows.get(0);
        String majorName = body.get("majorName") == null ? (String) old.get("majorName") : text(body.get("majorName"));
        String subName = body.get("subName") == null ? (String) old.get("subName") : text(body.get("subName"));
        boolean enabled = body.get("enabled") == null ? (Boolean) old.get("enabled") : toBoolean(body.get("enabled"));
        if (majorName.isBlank() || subName.isBlank()) {
            throw new ApiException(400, "大类名称和子类名称不能为空");
        }
        jdbc.update("UPDATE source_dict SET major_name = ? WHERE major_code = ?",
                majorName, old.get("majorCode"));
        jdbc.update("UPDATE source_dict SET sub_name = ?, enabled = ? WHERE code = ?",
                subName, enabled, code);
        auditService.log(user, "UPDATE_SOURCE", code + " enabled=" + enabled, request);
        return Map.of("ok", true);
    }

    private List<Map<String, Object>> sourceList() {
        return jdbc.query("""
                SELECT code, major_code, major_name, sub_code, sub_name, enabled, sort_order
                FROM source_dict ORDER BY sort_order, code
                """, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", rs.getString("code"));
            row.put("majorCode", rs.getString("major_code"));
            row.put("majorName", rs.getString("major_name"));
            row.put("subCode", rs.getString("sub_code"));
            row.put("subName", rs.getString("sub_name"));
            row.put("enabled", rs.getBoolean("enabled"));
            row.put("sortOrder", rs.getInt("sort_order"));
            return row;
        });
    }

    private List<Map<String, Object>> carrierList() {
        return jdbc.query("SELECT code, name FROM carrier_dict ORDER BY code", (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", rs.getString("code"));
            row.put("name", rs.getString("name"));
            return row;
        });
    }

    private List<Map<String, Object>> categoryList() {
        return jdbc.query("""
                SELECT code, major_code, major_name, sub_code, sub_name, sort_order
                FROM disaster_category ORDER BY sort_order, code
                """, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", rs.getString("code"));
            row.put("majorCode", rs.getString("major_code"));
            row.put("majorName", rs.getString("major_name"));
            row.put("subCode", rs.getString("sub_code"));
            row.put("subName", rs.getString("sub_name"));
            row.put("sortOrder", rs.getInt("sort_order"));
            return row;
        });
    }

    private List<Map<String, Object>> indicatorList() {
        return jdbc.query("""
                SELECT category_code, indicator_code, name, unit, sort_order
                FROM disaster_indicator ORDER BY category_code, sort_order, indicator_code
                """, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("categoryCode", rs.getString("category_code"));
            row.put("indicatorCode", rs.getString("indicator_code"));
            row.put("name", rs.getString("name"));
            row.put("unit", rs.getString("unit"));
            row.put("sortOrder", rs.getInt("sort_order"));
            return row;
        });
    }

    private List<Map<String, Object>> provinceList() {
        return jdbc.query("SELECT code, name FROM geo_dict WHERE level = 'PROVINCE' ORDER BY code", (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", rs.getString("code"));
            row.put("name", rs.getString("name"));
            return row;
        });
    }

    private List<Map<String, Object>> regionList() {
        return jdbc.query("SELECT code, level, name, parent_code FROM geo_dict ORDER BY LENGTH(code), code", (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", rs.getString("code"));
            row.put("level", rs.getString("level"));
            row.put("name", rs.getString("name"));
            row.put("parentCode", rs.getString("parent_code"));
            return row;
        });
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private boolean toBoolean(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        return "true".equalsIgnoreCase(String.valueOf(value));
    }
}
