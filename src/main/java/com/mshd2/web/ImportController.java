package com.mshd2.web;

import com.mshd2.model.ImportReport;
import com.mshd2.model.SessionUser;
import com.mshd2.service.AuditService;
import com.mshd2.service.AuthService;
import com.mshd2.service.DemoService;
import com.mshd2.service.RecordService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ImportController {
    private final RecordService recordService;
    private final DemoService demoService;
    private final AuthService authService;
    private final AuditService auditService;

    public ImportController(RecordService recordService, DemoService demoService,
                            AuthService authService, AuditService auditService) {
        this.recordService = recordService;
        this.demoService = demoService;
        this.authService = authService;
        this.auditService = auditService;
    }

    @PostMapping("/import/text")
    public ImportReport importText(@RequestParam("file") MultipartFile file, HttpSession session,
                                   HttpServletRequest request) {
        SessionUser user = authService.requireRole(session, "ADMIN", "DATA_ADMIN", "PROVIDER");
        ImportReport report = recordService.importText(file, user);
        auditService.log(user, "IMPORT_TEXT",
                "文件：" + file.getOriginalFilename() + "；总数 " + report.total()
                        + "，新增 " + report.created() + "，更新 " + report.updated() + "，失败 " + report.failed(),
                request);
        return report;
    }

    @PostMapping("/import/media")
    public ImportReport importMedia(@RequestParam(value = "files", required = false) MultipartFile[] files,
                                    @RequestParam(value = "description", required = false) String description,
                                    HttpSession session, HttpServletRequest request) {
        SessionUser user = authService.requireRole(session, "ADMIN", "DATA_ADMIN", "PROVIDER");
        ImportReport report = recordService.importMedia(files, description, user);
        auditService.log(user, "IMPORT_MEDIA",
                "文件数 " + (files == null ? 0 : files.length) + "；新增 " + report.created()
                        + "，更新 " + report.updated() + "，失败 " + report.failed(),
                request);
        return report;
    }

    @PostMapping("/demo/reset")
    public Map<String, Object> resetDemo(HttpSession session, HttpServletRequest request) {
        SessionUser user = authService.requireRole(session, "ADMIN");
        Map<String, Object> stats = demoService.reset();
        auditService.log(user, "DEMO_RESET", "重置并重新载入演示数据", request);
        return stats;
    }

    @GetMapping("/import/template")
    public ResponseEntity<byte[]> template() {
        String csv = "\uFEFFid,description\n"
                + "632626200206202105220204001010302001,3200\n"
                + "130126200206202105220204001010203002,50\n"
                + "510104200206202401011200001010101003,5.8\n";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"mshd2-text-import-template.csv\"");
        return ResponseEntity.ok().headers(headers).body(csv.getBytes(StandardCharsets.UTF_8));
    }
}
