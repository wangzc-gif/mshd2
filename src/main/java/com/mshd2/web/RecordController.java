package com.mshd2.web;

import com.mshd2.common.ApiException;
import com.mshd2.model.DecodedCode;
import com.mshd2.model.RecordView;
import com.mshd2.model.SessionUser;
import com.mshd2.model.UpsertResult;
import com.mshd2.service.AuditService;
import com.mshd2.service.AuthService;
import com.mshd2.service.CodecService;
import com.mshd2.service.RecordService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;

@RestController
@RequestMapping("/api/records")
public class RecordController {
    private final RecordService recordService;
    private final CodecService codecService;
    private final AuthService authService;
    private final AuditService auditService;

    public RecordController(RecordService recordService, CodecService codecService,
                            AuthService authService, AuditService auditService) {
        this.recordService = recordService;
        this.codecService = codecService;
        this.authService = authService;
        this.auditService = auditService;
    }

    @GetMapping
    public Map<String, Object> list(@RequestParam(required = false) String keyword,
                                    @RequestParam(required = false) String source,
                                    @RequestParam(required = false) String carrier,
                                    @RequestParam(required = false) String category,
                                    @RequestParam(required = false) String province,
                                    @RequestParam(required = false) String from,
                                    @RequestParam(required = false) String to,
                                    @RequestParam(defaultValue = "1") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        LocalDate fromDate = parseDate(from, "from");
        LocalDate toDate = parseDate(to, "to");
        return recordService.search(keyword, source, carrier, category, province, fromDate, toDate, page, size);
    }

    @GetMapping("/{id}")
    public RecordView get(@PathVariable String id) {
        return recordService.get(id);
    }

    @GetMapping("/{id}/history")
    public Map<String, Object> history(@PathVariable String id) {
        recordService.get(id);
        return Map.of("items", recordService.history(id));
    }

    @PostMapping
    public UpsertResult create(@RequestBody Map<String, String> body, HttpSession session, HttpServletRequest request) {
        SessionUser user = authService.requireRole(session, "ADMIN", "DATA_ADMIN", "PROVIDER");
        String id = body.get("id");
        if (id == null || id.isBlank()) {
            throw new ApiException(400, "编码不能为空");
        }
        DecodedCode decoded = codecService.decode(id);
        if (!decoded.warnings().isEmpty()) {
            throw new ApiException(400, String.join("；", decoded.warnings()));
        }
        if (!"0".equals(decoded.carrierCode())) {
            throw new ApiException(400, "媒体记录请通过“导入”页上传对应文件");
        }
        UpsertResult result = recordService.saveDecoded(decoded, body.get("description"),
                null, null, 0, null, user, null);
        auditService.log(user, "CREATE_RECORD", id, request);
        return result;
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable String id, HttpSession session, HttpServletRequest request) {
        SessionUser user = authService.requireRole(session, "ADMIN", "DATA_ADMIN");
        recordService.delete(id, user);
        auditService.log(user, "DELETE_RECORD", id, request);
        return Map.of("ok", true);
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
