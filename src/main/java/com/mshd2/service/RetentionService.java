package com.mshd2.service;

import com.mshd2.common.ApiException;
import com.mshd2.model.CleanupResult;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class RetentionService {
    private final JdbcTemplate jdbc;
    private final RecordService recordService;
    private final AuditService auditService;

    public RetentionService(JdbcTemplate jdbc, RecordService recordService, AuditService auditService) {
        this.jdbc = jdbc;
        this.recordService = recordService;
        this.auditService = auditService;
    }

    public Map<String, Object> config() {
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT enabled, retention_days, max_records, time_basis, updated_at, updated_by FROM retention_config WHERE id = 1");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("enabled", row.get("ENABLED"));
        result.put("retentionDays", row.get("RETENTION_DAYS"));
        result.put("maxRecords", row.get("MAX_RECORDS"));
        result.put("timeBasis", row.get("TIME_BASIS"));
        result.put("updatedAt", row.get("UPDATED_AT"));
        result.put("updatedBy", row.get("UPDATED_BY"));
        return result;
    }

    public Map<String, Object> update(Boolean enabled, Integer retentionDays, Integer maxRecords,
                                      String timeBasis, String operator) {
        if (enabled == null) {
            throw new ApiException(400, "enabled 不能为空");
        }
        if (retentionDays == null || retentionDays < 0 || retentionDays > 3650) {
            throw new ApiException(400, "保留天数需为 0-3650 的整数");
        }
        if (maxRecords == null || maxRecords < 1 || maxRecords > 100_000) {
            throw new ApiException(400, "最大记录数需为 1-100000 的整数");
        }
        String basis = "EVENT_TIME".equalsIgnoreCase(timeBasis) ? "EVENT_TIME" : "INGEST_TIME";
        jdbc.update("""
                UPDATE retention_config SET enabled = ?, retention_days = ?, max_records = ?,
                    time_basis = ?, updated_at = CURRENT_TIMESTAMP, updated_by = ? WHERE id = 1
                """, enabled, retentionDays, maxRecords, basis, operator);
        return config();
    }

    public CleanupResult cleanup(String operator, String reason) {
        CleanupResult result = recordService.cleanup(operator, reason);
        auditService.log(operator, "RETENTION_CLEANUP",
                "淘汰 " + result.deleted() + " 条；原因：" + result.reason(), "system");
        return result;
    }

    public List<Map<String, Object>> logs() {
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) recordService.cleanupLogs().get("items");
        return items;
    }

    @Scheduled(cron = "${app.retention.cron:0 0 3 * * *}")
    public void scheduledCleanup() {
        try {
            cleanup("scheduler", "每日定时清理");
        } catch (Exception ignored) {
        }
    }
}
