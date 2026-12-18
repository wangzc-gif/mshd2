package com.mshd2.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.mshd2.common.ApiException;
import com.mshd2.model.DecodedCode;
import com.mshd2.model.ImportError;
import com.mshd2.model.RecordView;
import com.mshd2.model.SessionUser;
import com.mshd2.model.UpsertResult;
import com.mshd2.service.AuditService;
import com.mshd2.service.AuthService;
import com.mshd2.service.CodecService;
import com.mshd2.service.RecordService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class ApiV1Controller {
    private final RecordService recordService;
    private final CodecService codecService;
    private final AuthService authService;
    private final AuditService auditService;

    public ApiV1Controller(RecordService recordService, CodecService codecService,
                           AuthService authService, AuditService auditService) {
        this.recordService = recordService;
        this.codecService = codecService;
        this.authService = authService;
        this.auditService = auditService;
    }

    @GetMapping("/records")
    public Map<String, Object> list(@RequestParam(required = false) String keyword,
                                    @RequestParam(required = false) String source,
                                    @RequestParam(required = false) String carrier,
                                    @RequestParam(required = false) String category,
                                    @RequestParam(required = false) String province,
                                    @RequestParam(required = false) String from,
                                    @RequestParam(required = false) String to,
                                    @RequestParam(defaultValue = "1") int page,
                                    @RequestParam(defaultValue = "50") int size) {
        return recordService.search(keyword, source, carrier, category, province,
                parseDate(from, "from"), parseDate(to, "to"), page, size);
    }

    @GetMapping("/records/{id}")
    public RecordView get(@PathVariable String id) {
        return recordService.get(id);
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        return recordService.stats();
    }

    @PostMapping("/records")
    public Map<String, Object> ingest(@RequestBody JsonNode body, HttpServletRequest request, HttpSession session) {
        SessionUser user = apiUser(request, session);
        if (!List.of("ADMIN", "DATA_ADMIN", "PROVIDER").contains(user.role())) {
            throw new ApiException(403, "当前 API Key 没有数据接入权限");
        }
        List<JsonNode> nodes = new ArrayList<>();
        if (body.isArray()) {
            body.forEach(nodes::add);
        } else if (body.has("records") && body.get("records").isArray()) {
            body.get("records").forEach(nodes::add);
        } else if (body.has("id")) {
            nodes.add(body);
        }
        if (nodes.isEmpty()) {
            throw new ApiException(400, "请求体应为单条记录、记录数组或 {records:[...]}");
        }

        int created = 0;
        int updated = 0;
        List<ImportError> errors = new ArrayList<>();
        for (int i = 0; i < nodes.size(); i++) {
            JsonNode node = nodes.get(i);
            String id = node.path("id").asText("");
            String description = node.has("description") ? node.path("description").asText("") : "";
            try {
                DecodedCode decoded = codecService.decode(id);
                if (!decoded.warnings().isEmpty()) {
                    errors.add(new ImportError(i + 1, id, String.join("；", decoded.warnings())));
                    continue;
                }
                if (!"0".equals(decoded.carrierCode())) {
                    errors.add(new ImportError(i + 1, id, "REST 接入仅支持文字记录；媒体请使用文件上传"));
                    continue;
                }
                UpsertResult result = recordService.saveDecoded(decoded, description, null, null, 0, null, user, null);
                if ("CREATED".equals(result.action())) {
                    created++;
                } else {
                    updated++;
                }
            } catch (ApiException e) {
                errors.add(new ImportError(i + 1, id, e.getMessage()));
            }
        }
        auditService.log(user, "API_INGEST",
                "总数 " + nodes.size() + "；新增 " + created + "；更新 " + updated + "；失败 " + errors.size(),
                request);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", nodes.size());
        result.put("created", created);
        result.put("updated", updated);
        result.put("failed", errors.size());
        result.put("errors", errors);
        return result;
    }

    private SessionUser apiUser(HttpServletRequest request, HttpSession session) {
        Object attr = request.getAttribute("apiUser");
        if (attr instanceof SessionUser user) {
            return user;
        }
        return authService.requireUser(session);
    }

    private LocalDate parseDate(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new ApiException(400, field + " 日期格式应为 yyyy-MM-dd");
        }
    }
}
