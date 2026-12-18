package com.mshd2.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mshd2.common.ApiException;
import com.mshd2.model.CleanupResult;
import com.mshd2.model.DecodedCode;
import com.mshd2.model.ImportError;
import com.mshd2.model.ImportReport;
import com.mshd2.model.RecordView;
import com.mshd2.model.SessionUser;
import com.mshd2.model.UpsertResult;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class RecordService {
    private static final Set<String> IMAGE_EXT = Set.of("jpg", "jpeg", "png", "gif", "webp", "bmp");
    private static final Set<String> AUDIO_EXT = Set.of("mp3", "wav", "ogg", "m4a", "aac");
    private static final Set<String> VIDEO_EXT = Set.of("mp4", "webm", "mov", "m4v", "ogv");
    private static final Set<String> OTHER_EXT = Set.of("txt", "pdf", "doc", "docx", "xls", "xlsx", "zip", "json", "xml", "csv");

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final CodecService codec;
    private final ImportParser importParser;
    private final ObjectMapper objectMapper;
    private final Path mediaDir;

    public RecordService(JdbcTemplate jdbc,
                         NamedParameterJdbcTemplate named,
                         CodecService codec,
                         ImportParser importParser,
                         ObjectMapper objectMapper,
                         @Value("${app.media-dir}") String mediaDir) {
        this.jdbc = jdbc;
        this.named = named;
        this.codec = codec;
        this.importParser = importParser;
        this.objectMapper = objectMapper;
        this.mediaDir = Path.of(mediaDir).toAbsolutePath().normalize();
    }

    @PostConstruct
    public void init() throws IOException {
        Files.createDirectories(mediaDir);
    }

    private static final String BASE_FROM = """
            FROM disaster_record r
            LEFT JOIN source_dict s ON r.source_code = s.code
            LEFT JOIN carrier_dict c ON r.carrier_code = c.code
            LEFT JOIN disaster_category dc ON r.category_code = dc.code
            LEFT JOIN disaster_indicator di ON r.category_code = di.category_code AND r.indicator_code = di.indicator_code
            """;

    private static final String SELECT_VIEW = """
            SELECT r.id, r.event_code, r.geo_code, r.event_time, r.source_code, r.carrier_code,
                   r.disaster_code, r.category_code, r.indicator_code, r.province_code, r.province_name,
                   r.geo_text, r.description, r.media_path, r.media_name, r.media_size, r.media_mime,
                   r.version, r.created_at, r.updated_at, r.created_by, r.updated_by, r.deleted,
                   s.major_code AS source_major_code, s.major_name AS source_major_name,
                   s.sub_code AS source_sub_code, s.sub_name AS source_sub_name,
                   c.name AS carrier_name,
                   dc.major_code AS disaster_major_code, dc.major_name AS disaster_major_name,
                   dc.sub_code AS disaster_sub_code, dc.sub_name AS disaster_sub_name,
                   di.name AS indicator_name, di.unit AS indicator_unit
            """ + BASE_FROM;

    public Map<String, Object> search(String keyword, String source, String carrier, String category,
                                      String province, LocalDate fromDate, LocalDate toDate, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 200);
        MapSqlParameterSource params = new MapSqlParameterSource();
        StringBuilder where = new StringBuilder(" WHERE r.deleted = FALSE");
        if (keyword != null && !keyword.isBlank()) {
            where.append("""
                     AND ( LOWER(r.id) LIKE :kw OR LOWER(COALESCE(r.description, '')) LIKE :kw
                           OR LOWER(COALESCE(r.geo_text, '')) LIKE :kw
                           OR LOWER(COALESCE(s.sub_name, '')) LIKE :kw
                           OR LOWER(COALESCE(dc.sub_name, '')) LIKE :kw
                           OR LOWER(COALESCE(di.name, '')) LIKE :kw )
                    """);
            params.addValue("kw", "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%");
        }
        if (source != null && !source.isBlank()) {
            where.append(" AND r.source_code = :source");
            params.addValue("source", source.trim());
        }
        if (carrier != null && !carrier.isBlank()) {
            where.append(" AND r.carrier_code = :carrier");
            params.addValue("carrier", carrier.trim());
        }
        if (category != null && !category.isBlank()) {
            where.append(" AND r.category_code = :category");
            params.addValue("category", category.trim());
        }
        if (province != null && !province.isBlank()) {
            where.append(" AND r.province_code = :province");
            params.addValue("province", province.trim());
        }
        if (fromDate != null) {
            where.append(" AND r.event_time >= :fromDate");
            params.addValue("fromDate", Timestamp.valueOf(fromDate.atStartOfDay()));
        }
        if (toDate != null) {
            where.append(" AND r.event_time <= :toDate");
            params.addValue("toDate", Timestamp.valueOf(toDate.atTime(23, 59, 59)));
        }

        Long total = named.queryForObject("SELECT COUNT(*) " + BASE_FROM + where, params, Long.class);
        params.addValue("limit", safeSize);
        params.addValue("offset", (safePage - 1) * safeSize);
        List<RecordView> items = named.query(
                SELECT_VIEW + where + " ORDER BY r.event_time DESC, r.updated_at DESC LIMIT :limit OFFSET :offset",
                params, this::mapRow
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", total == null ? 0 : total);
        result.put("page", safePage);
        result.put("size", safeSize);
        result.put("items", items);
        return result;
    }

    public RecordView get(String id) {
        RecordView view = findRecord(id, false);
        if (view == null) {
            throw new ApiException(404, "灾情记录不存在");
        }
        return view;
    }

    public RecordView findRecord(String id, boolean includeDeleted) {
        String sql = SELECT_VIEW + " WHERE r.id = :id" + (includeDeleted ? "" : " AND r.deleted = FALSE");
        List<RecordView> rows = named.query(sql, new MapSqlParameterSource("id", id), this::mapRow);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public List<Map<String, Object>> history(String id) {
        return jdbc.query(
                "SELECT id, record_id, action, snapshot, operator, created_at FROM record_history WHERE record_id = ? ORDER BY created_at DESC, id DESC",
                (rs, rowNum) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("recordId", rs.getString("record_id"));
                    row.put("action", rs.getString("action"));
                    row.put("snapshot", rs.getString("snapshot"));
                    row.put("operator", rs.getString("operator"));
                    row.put("createdAt", rs.getTimestamp("created_at").toLocalDateTime());
                    return row;
                },
                id
        );
    }

    public UpsertResult saveDecoded(DecodedCode decoded, String description, String mediaPath, String mediaName,
                                    long mediaSize, String mediaMime, SessionUser user,
                                    LocalDateTime createdAtOverride) {
        RecordView old = findRecord(decoded.id(), true);
        String operator = user == null ? "system" : user.username();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime createdAt = old != null ? old.createdAt() : (createdAtOverride == null ? now : createdAtOverride);
        LocalDateTime updatedAt = createdAtOverride == null ? now : createdAtOverride;
        int version = old == null ? 1 : old.version() + 1;

        if (old != null) {
            insertHistory(decoded.id(), "UPDATE", old, operator);
            if (old.mediaPath() != null && !old.mediaPath().equals(mediaPath)) {
                deleteMediaFile(old.mediaPath());
            }
            jdbc.update("""
                            UPDATE disaster_record SET event_code = ?, geo_code = ?, event_time = ?,
                                source_code = ?, carrier_code = ?, disaster_code = ?, category_code = ?, indicator_code = ?,
                                province_code = ?, province_name = ?, geo_text = ?, description = ?,
                                media_path = ?, media_name = ?, media_size = ?, media_mime = ?,
                                version = ?, updated_at = ?, updated_by = ?, deleted = FALSE
                            WHERE id = ?
                            """,
                    decoded.eventCode(), decoded.geoCode(), Timestamp.valueOf(decoded.eventTime()),
                    decoded.sourceCode(), decoded.carrierCode(), decoded.disasterCode(),
                    decoded.categoryCode(), decoded.indicatorCode(),
                    decoded.provinceCode(), decoded.provinceName(), decoded.geoText(), description,
                    mediaPath, mediaName, mediaSize, mediaMime,
                    version, Timestamp.valueOf(updatedAt), operator, decoded.id()
            );
        } else {
            jdbc.update("""
                            INSERT INTO disaster_record (
                                id, event_code, geo_code, event_time, source_code, carrier_code, disaster_code,
                                category_code, indicator_code, province_code, province_name, geo_text, description,
                                media_path, media_name, media_size, media_mime, version, created_at, updated_at,
                                created_by, updated_by, deleted
                            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, FALSE)
                            """,
                    decoded.id(), decoded.eventCode(), decoded.geoCode(), Timestamp.valueOf(decoded.eventTime()),
                    decoded.sourceCode(), decoded.carrierCode(), decoded.disasterCode(),
                    decoded.categoryCode(), decoded.indicatorCode(),
                    decoded.provinceCode(), decoded.provinceName(), decoded.geoText(), description,
                    mediaPath, mediaName, mediaSize, mediaMime, version,
                    Timestamp.valueOf(createdAt), Timestamp.valueOf(updatedAt), operator, operator
            );
        }

        RecordView current = findRecord(decoded.id(), true);
        if (old == null && current != null) {
            insertHistory(decoded.id(), "CREATE", current, operator);
        }
        return new UpsertResult(decoded.id(), old == null ? "CREATED" : "UPDATED",
                old == null ? "已新增记录" : "已更新记录，版本 " + version);
    }

    public ImportReport importText(MultipartFile file, SessionUser user) {
        List<ImportParser.ImportRow> rows;
        try {
            rows = importParser.parse(file);
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(400, "文件解析失败：" + e.getMessage());
        }
        if (rows.isEmpty()) {
            return new ImportReport(0, 0, 0, 0, List.of());
        }
        int created = 0;
        int updated = 0;
        List<ImportError> errors = new ArrayList<>();
        for (ImportParser.ImportRow row : rows) {
            String id = row.id() == null ? "" : row.id().trim();
            if (id.isBlank()) {
                errors.add(new ImportError(row.rowNumber(), id, "ID 不能为空"));
                continue;
            }
            try {
                DecodedCode decoded = codec.decode(id);
                if (!decoded.warnings().isEmpty()) {
                    errors.add(new ImportError(row.rowNumber(), id, String.join("；", decoded.warnings())));
                    continue;
                }
                if (!"0".equals(decoded.carrierCode())) {
                    errors.add(new ImportError(row.rowNumber(), id, "文本导入仅支持文字载体（载体码 0），该编码载体码为 " + decoded.carrierCode()));
                    continue;
                }
                UpsertResult result = saveDecoded(decoded, row.description(), null, null, 0, null, user, null);
                if ("CREATED".equals(result.action())) {
                    created++;
                } else {
                    updated++;
                }
            } catch (ApiException e) {
                errors.add(new ImportError(row.rowNumber(), id, e.getMessage()));
            } catch (Exception e) {
                errors.add(new ImportError(row.rowNumber(), id, "导入失败：" + e.getMessage()));
            }
        }
        return new ImportReport(rows.size(), created, updated, errors.size(), errors);
    }

    public ImportReport importMedia(MultipartFile[] files, String description, SessionUser user) {
        if (files == null || files.length == 0) {
            throw new ApiException(400, "请选择要上传的媒体文件");
        }
        int created = 0;
        int updated = 0;
        List<ImportError> errors = new ArrayList<>();
        for (int i = 0; i < files.length; i++) {
            MultipartFile file = files[i];
            if (file == null || file.isEmpty()) {
                errors.add(new ImportError(i + 1, "", "文件为空"));
                continue;
            }
            String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
            original = original.replace('\\', '/');
            original = original.substring(original.lastIndexOf('/') + 1);
            int dot = original.lastIndexOf('.');
            if (dot <= 0) {
                errors.add(new ImportError(i + 1, original, "文件名必须为 36 位编码 + 扩展名"));
                continue;
            }
            String id = original.substring(0, dot).trim();
            String ext = original.substring(dot + 1).toLowerCase(Locale.ROOT);
            try {
                DecodedCode decoded = codec.decode(id);
                if (!decoded.warnings().isEmpty()) {
                    errors.add(new ImportError(i + 1, id, String.join("；", decoded.warnings())));
                    continue;
                }
                String carrier = decoded.carrierCode();
                if ("0".equals(carrier) || !extensionMatches(carrier, ext)) {
                    errors.add(new ImportError(i + 1, id,
                            "载体码 " + carrier + " 与文件扩展名 ." + ext + " 不匹配"));
                    continue;
                }
                String safeFileName = id + "." + ext;
                Path target = mediaDir.resolve(safeFileName).normalize();
                if (!target.startsWith(mediaDir)) {
                    errors.add(new ImportError(i + 1, id, "非法文件名"));
                    continue;
                }
                Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);
                String desc = description == null || description.isBlank() ? original : description.trim();
                UpsertResult result = saveDecoded(decoded, desc, safeFileName, original,
                        file.getSize(), mimeFor(ext), user, null);
                if ("CREATED".equals(result.action())) {
                    created++;
                } else {
                    updated++;
                }
            } catch (ApiException e) {
                errors.add(new ImportError(i + 1, id, e.getMessage()));
            } catch (Exception e) {
                errors.add(new ImportError(i + 1, id, "导入失败：" + e.getMessage()));
            }
        }
        return new ImportReport(files.length, created, updated, errors.size(), errors);
    }

    public void delete(String id, SessionUser user) {
        RecordView old = findRecord(id, true);
        if (old == null) {
            throw new ApiException(404, "灾情记录不存在");
        }
        String operator = user == null ? "system" : user.username();
        insertHistory(id, "DELETE", old, operator);
        jdbc.update("DELETE FROM disaster_record WHERE id = ?", id);
        if (old.mediaPath() != null) {
            deleteMediaFile(old.mediaPath());
        }
    }

    public CleanupResult cleanup(String operator, String reason) {
        Map<String, Object> config = jdbc.queryForMap(
                "SELECT enabled, retention_days, max_records, time_basis FROM retention_config WHERE id = 1");
        boolean enabled = Boolean.TRUE.equals(config.get("ENABLED"));
        if (!enabled) {
            return new CleanupResult(0, "DISABLED", "自动清理已关闭");
        }
        int retentionDays = ((Number) config.get("RETENTION_DAYS")).intValue();
        int maxRecords = ((Number) config.get("MAX_RECORDS")).intValue();
        String timeBasis = String.valueOf(config.get("TIME_BASIS"));

        List<String> ids = new ArrayList<>();
        LocalDateTime cutoff = LocalDateTime.now().minusDays(Math.max(retentionDays, 0));
        String timeColumn = "EVENT_TIME".equalsIgnoreCase(timeBasis) ? "event_time" : "created_at";
        ids.addAll(jdbc.queryForList(
                "SELECT id FROM disaster_record WHERE deleted = FALSE AND " + timeColumn + " < ?",
                String.class, Timestamp.valueOf(cutoff)));

        Integer remaining = jdbc.queryForObject("SELECT COUNT(*) FROM disaster_record WHERE deleted = FALSE", Integer.class);
        if (remaining != null && remaining > maxRecords) {
            int excess = remaining - maxRecords;
            ids.addAll(jdbc.queryForList(
                    "SELECT id FROM disaster_record WHERE deleted = FALSE ORDER BY created_at ASC, id ASC LIMIT ?",
                    String.class, excess));
        }

        LinkedHashSet<String> uniqueIds = new LinkedHashSet<>(ids);
        int deleted = 0;
        for (String id : uniqueIds) {
            RecordView old = findRecord(id, true);
            if (old == null) {
                continue;
            }
            insertHistory(id, "EVICT", old, operator);
            jdbc.update("DELETE FROM disaster_record WHERE id = ?", id);
            if (old.mediaPath() != null) {
                deleteMediaFile(old.mediaPath());
            }
            deleted++;
        }
        String cleanReason = reason == null || reason.isBlank() ? "定时/手动清理" : reason;
        jdbc.update("INSERT INTO cleanup_log(deleted_count, reason, operator) VALUES (?, ?, ?)",
                deleted, cleanReason, operator);
        return new CleanupResult(deleted, cleanReason,
                deleted == 0 ? "没有需要淘汰的数据" : "已淘汰 " + deleted + " 条旧数据");
    }

    public void clearAllForDemo() {
        jdbc.update("DELETE FROM record_history");
        jdbc.update("DELETE FROM disaster_record");
        jdbc.update("DELETE FROM cleanup_log");
        jdbc.update("DELETE FROM audit_log");
        try (java.util.stream.Stream<Path> files = Files.list(mediaDir)) {
            files.filter(Files::isRegularFile).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    public Map<String, Object> stats() {
        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put("records", count("SELECT COUNT(*) FROM disaster_record WHERE deleted = FALSE"));
        totals.put("events", count("SELECT COUNT(DISTINCT event_code) FROM disaster_record WHERE deleted = FALSE"));
        totals.put("sources", count("SELECT COUNT(DISTINCT source_code) FROM disaster_record WHERE deleted = FALSE"));
        totals.put("carriers", count("SELECT COUNT(DISTINCT carrier_code) FROM disaster_record WHERE deleted = FALSE"));
        totals.put("media", count("SELECT COUNT(*) FROM disaster_record WHERE deleted = FALSE AND media_path IS NOT NULL"));
        totals.put("provinces", count("SELECT COUNT(DISTINCT province_code) FROM disaster_record WHERE deleted = FALSE"));
        totals.put("storageBytes", scalarLong(
                "SELECT COALESCE(SUM(media_size), 0) FROM disaster_record WHERE deleted = FALSE"));
        Timestamp latest = jdbc.queryForObject(
                "SELECT MAX(updated_at) FROM disaster_record WHERE deleted = FALSE", Timestamp.class);
        totals.put("latestAt", latest == null ? null : latest.toLocalDateTime());

        List<Map<String, Object>> byCategory = jdbc.query("""
                SELECT dc.major_code AS code, dc.major_name AS name, COUNT(*) AS cnt
                FROM disaster_record r
                LEFT JOIN disaster_category dc ON r.category_code = dc.code
                WHERE r.deleted = FALSE
                GROUP BY dc.major_code, dc.major_name
                ORDER BY cnt DESC, dc.major_code
                """, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", rs.getString("code"));
            row.put("name", rs.getString("name") == null ? "未知分类" : rs.getString("name"));
            row.put("count", rs.getLong("cnt"));
            return row;
        });

        List<Map<String, Object>> bySource = jdbc.query("""
                SELECT s.major_code AS code, s.major_name AS name, COUNT(*) AS cnt
                FROM disaster_record r
                LEFT JOIN source_dict s ON r.source_code = s.code
                WHERE r.deleted = FALSE
                GROUP BY s.major_code, s.major_name
                ORDER BY cnt DESC, s.major_code
                """, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", rs.getString("code"));
            row.put("name", rs.getString("name") == null ? "未知来源" : rs.getString("name"));
            row.put("count", rs.getLong("cnt"));
            return row;
        });

        List<Map<String, Object>> byCarrier = jdbc.query("""
                SELECT c.code AS code, c.name AS name, COUNT(*) AS cnt
                FROM disaster_record r
                LEFT JOIN carrier_dict c ON r.carrier_code = c.code
                WHERE r.deleted = FALSE
                GROUP BY c.code, c.name
                ORDER BY cnt DESC, c.code
                """, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", rs.getString("code"));
            row.put("name", rs.getString("name") == null ? "未知载体" : rs.getString("name"));
            row.put("count", rs.getLong("cnt"));
            return row;
        });

        List<Map<String, Object>> byProvince = jdbc.query("""
                SELECT COALESCE(r.province_code, '00') AS code, COALESCE(r.province_name, '未知省份') AS name,
                       COUNT(*) AS cnt
                FROM disaster_record r
                WHERE r.deleted = FALSE
                GROUP BY r.province_code, r.province_name
                ORDER BY cnt DESC
                """, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", rs.getString("code"));
            row.put("name", rs.getString("name"));
            row.put("count", rs.getLong("cnt"));
            return row;
        });

        List<Map<String, Object>> trend = jdbc.query("""
                SELECT FORMATDATETIME(event_time, 'yyyy-MM') AS month_key, COUNT(*) AS cnt
                FROM disaster_record
                WHERE deleted = FALSE
                GROUP BY FORMATDATETIME(event_time, 'yyyy-MM')
                ORDER BY month_key
                """, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("month", rs.getString("month_key"));
            row.put("count", rs.getLong("cnt"));
            return row;
        });

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totals", totals);
        result.put("byCategory", byCategory);
        result.put("bySource", bySource);
        result.put("byCarrier", byCarrier);
        result.put("byProvince", byProvince);
        result.put("trend", trend);
        result.put("recent", search(null, null, null, null, null, null, null, 1, 6).get("items"));
        return result;
    }

    public List<DecodedCode> allDecoded() {
        return jdbc.query("SELECT id FROM disaster_record WHERE deleted = FALSE ORDER BY created_at",
                (rs, rowNum) -> codec.decode(rs.getString(1)));
    }

    public Map<String, Object> cleanupLogs() {
        return Map.of("items", jdbc.query(
                "SELECT id, run_at, deleted_count, reason, operator FROM cleanup_log ORDER BY run_at DESC, id DESC LIMIT 50",
                (rs, rowNum) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("runAt", rs.getTimestamp("run_at").toLocalDateTime());
                    row.put("deletedCount", rs.getInt("deleted_count"));
                    row.put("reason", rs.getString("reason"));
                    row.put("operator", rs.getString("operator"));
                    return row;
                }
        ));
    }

    private long count(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }

    private long scalarLong(String sql) {
        Number value = jdbc.queryForObject(sql, Number.class);
        return value == null ? 0 : value.longValue();
    }

    private RecordView mapRow(ResultSet rs, int rowNum) throws SQLException {
        String mediaPath = rs.getString("media_path");
        String mediaUrl = mediaPath == null || mediaPath.isBlank() ? null : "/media/" + mediaPath;
        return new RecordView(
                rs.getString("id"),
                rs.getString("event_code"),
                rs.getString("geo_code"),
                rs.getTimestamp("event_time").toLocalDateTime(),
                rs.getString("source_code"),
                rs.getString("source_major_code"),
                rs.getString("source_major_name"),
                rs.getString("source_sub_code"),
                rs.getString("source_sub_name"),
                rs.getString("carrier_code"),
                rs.getString("carrier_name"),
                rs.getString("disaster_code"),
                rs.getString("category_code"),
                rs.getString("disaster_major_code"),
                rs.getString("disaster_major_name"),
                rs.getString("disaster_sub_code"),
                rs.getString("disaster_sub_name"),
                rs.getString("indicator_code"),
                rs.getString("indicator_name"),
                rs.getString("indicator_unit"),
                rs.getString("province_code"),
                rs.getString("province_name"),
                rs.getString("geo_text"),
                rs.getString("description"),
                mediaPath,
                mediaUrl,
                rs.getString("media_name"),
                rs.getLong("media_size"),
                rs.getString("media_mime"),
                rs.getInt("version"),
                rs.getTimestamp("created_at").toLocalDateTime(),
                rs.getTimestamp("updated_at").toLocalDateTime(),
                rs.getString("created_by"),
                rs.getString("updated_by"),
                rs.getBoolean("deleted")
        );
    }

    private void insertHistory(String recordId, String action, RecordView view, String operator) {
        try {
            jdbc.update("INSERT INTO record_history(record_id, action, snapshot, operator) VALUES (?, ?, ?, ?)",
                    recordId, action, objectMapper.writeValueAsString(view), operator);
        } catch (Exception ignored) {
        }
    }

    private boolean extensionMatches(String carrier, String ext) {
        return switch (carrier) {
            case "1" -> IMAGE_EXT.contains(ext);
            case "2" -> AUDIO_EXT.contains(ext);
            case "3" -> VIDEO_EXT.contains(ext);
            case "4" -> OTHER_EXT.contains(ext);
            default -> false;
        };
    }

    private String mimeFor(String ext) {
        String type = URLConnection.guessContentTypeFromName("file." + ext);
        if (type != null && !type.isBlank()) {
            return type;
        }
        return switch (ext) {
            case "mp4", "m4v" -> "video/mp4";
            case "webm" -> "video/webm";
            case "mp3" -> "audio/mpeg";
            case "wav" -> "audio/wav";
            case "ogg" -> "audio/ogg";
            case "m4a" -> "audio/mp4";
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            case "pdf" -> "application/pdf";
            case "txt" -> "text/plain";
            default -> "application/octet-stream";
        };
    }

    private void deleteMediaFile(String filename) {
        try {
            Path target = mediaDir.resolve(filename).normalize();
            if (target.startsWith(mediaDir)) {
                Files.deleteIfExists(target);
            }
        } catch (IOException ignored) {
        }
    }
}
