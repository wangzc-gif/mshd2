package com.mshd2.service;

import com.mshd2.common.ApiException;
import com.mshd2.model.DecodedCode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

@Service
public class CodecService {
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final DateTimeFormatter DISPLAY_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbc;

    public CodecService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public DecodedCode decode(String rawId) {
        String id = rawId == null ? "" : rawId.trim();
        if (!id.matches("\\d{36}")) {
            throw new ApiException(400, "一体化编码必须是 36 位阿拉伯数字");
        }

        String eventCode = id.substring(0, 26);
        String sourceCode = id.substring(26, 29);
        String carrierCode = id.substring(29, 30);
        String disasterCode = id.substring(30, 36);
        String geoCode = eventCode.substring(0, 12);
        String timeCode = eventCode.substring(12, 26);
        String categoryCode = disasterCode.substring(0, 3);
        String indicatorCode = disasterCode.substring(3, 6);

        LocalDateTime eventTime;
        try {
            eventTime = LocalDateTime.parse(timeCode, TIME_FORMAT);
        } catch (DateTimeParseException e) {
            throw new ApiException(400, "震情码中的时间段不是有效的 yyyyMMddHHmmss 时间");
        }

        SourceInfo source = findSource(sourceCode);
        CarrierInfo carrier = findCarrier(carrierCode);
        CategoryInfo category = findCategory(categoryCode);
        IndicatorInfo indicator = findIndicator(categoryCode, indicatorCode);
        GeoInfo geo = decodeGeo(geoCode);

        List<String> warnings = new ArrayList<>();
        if (source == null) {
            warnings.add("来源码 " + sourceCode + " 未在来源字典中登记");
        }
        if (carrier == null) {
            warnings.add("载体码 " + carrierCode + " 未在载体字典中登记");
        }
        if (category == null) {
            warnings.add("灾情大类/子类代码 " + categoryCode + " 未在灾情分类字典中登记");
        }
        if (indicator == null) {
            warnings.add("灾情指标代码 " + indicatorCode + " 在该灾情分类下未登记");
        }

        return new DecodedCode(
                id,
                eventCode,
                geoCode,
                eventTime,
                sourceCode,
                sourceCode.substring(0, 1),
                source == null ? null : source.majorName(),
                sourceCode.substring(1, 3),
                source == null ? null : source.subName(),
                carrierCode,
                carrier == null ? null : carrier.name(),
                disasterCode,
                categoryCode,
                disasterCode.substring(0, 1),
                category == null ? null : category.majorName(),
                disasterCode.substring(1, 3),
                category == null ? null : category.subName(),
                indicatorCode,
                indicator == null ? null : indicator.name(),
                indicator == null ? null : indicator.unit(),
                geo.provinceCode(),
                geo.provinceName(),
                geo.text(),
                List.copyOf(warnings)
        );
    }

    public DecodedCode encode(String geoCode, LocalDateTime eventTime, String sourceCode,
                              String carrierCode, String disasterCode) {
        validateDigits(geoCode, 12, "12 位地理信息码");
        validateDigits(sourceCode, 3, "3 位来源码");
        validateDigits(carrierCode, 1, "1 位载体码");
        validateDigits(disasterCode, 6, "6 位灾情码");
        if (eventTime == null) {
            throw new ApiException(400, "地震发生时间不能为空");
        }

        String id = geoCode + eventTime.format(TIME_FORMAT) + sourceCode + carrierCode + disasterCode;
        DecodedCode decoded = decode(id);
        if (!decoded.warnings().isEmpty()) {
            throw new ApiException(400, String.join("；", decoded.warnings()));
        }
        return decoded;
    }

    public GeoInfo decodeGeo(String geoCode) {
        if (geoCode == null || !geoCode.matches("\\d{12}")) {
            throw new ApiException(400, "地理信息码必须是 12 位数字");
        }
        String provinceCode = geoCode.substring(0, 2);
        String cityCode = geoCode.substring(0, 4);
        String countyCode = geoCode.substring(0, 6);
        String townCode = geoCode.substring(0, 9);
        String villageCode = geoCode.substring(0, 12);

        String provinceName = lookupGeo(provinceCode, "PROVINCE");
        String cityName = lookupGeo(cityCode, "CITY");
        String countyName = lookupGeo(countyCode, "COUNTY");
        String townName = lookupGeo(townCode, "TOWNSHIP");
        String villageName = lookupGeo(villageCode, "VILLAGE");

        List<String> parts = new ArrayList<>();
        parts.add(provinceName == null ? "省码" + provinceCode : provinceName);
        parts.add(cityName == null ? "地市" + cityCode : cityName);
        parts.add(countyName == null ? "区县" + countyCode : countyName);
        parts.add(townName == null ? "乡镇" + townCode.substring(6, 9) : townName);
        parts.add(villageName == null ? "村/社区" + villageCode.substring(9, 12) : villageName);

        return new GeoInfo(
                provinceCode,
                provinceName == null ? "未知省份" : provinceName,
                String.join(" ", parts)
        );
    }

    public String describeSource(String sourceCode) {
        SourceInfo info = findSource(sourceCode);
        if (info == null) {
            return "未登记来源";
        }
        return info.majorName() + " / " + info.subName();
    }

    public String describeCarrier(String carrierCode) {
        CarrierInfo info = findCarrier(carrierCode);
        return info == null ? "未知载体" : info.name();
    }

    public String describeCategory(String categoryCode) {
        CategoryInfo info = findCategory(categoryCode);
        return info == null ? "未知分类" : info.majorName() + " / " + info.subName();
    }

    public String describeIndicator(String categoryCode, String indicatorCode) {
        IndicatorInfo info = findIndicator(categoryCode, indicatorCode);
        return info == null ? "未知指标" : info.name();
    }

    public String formatTime(LocalDateTime value) {
        return value == null ? null : value.format(DISPLAY_TIME_FORMAT);
    }

    private void validateDigits(String value, int length, String label) {
        if (value == null || !value.matches("\\d{" + length + "}")) {
            throw new ApiException(400, label + "必须是 " + length + " 位阿拉伯数字");
        }
    }

    private String lookupGeo(String code, String level) {
        List<String> rows = jdbc.query(
                "SELECT name FROM geo_dict WHERE code = ? AND level = ?",
                (rs, rowNum) -> rs.getString(1),
                code, level
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    private SourceInfo findSource(String code) {
        List<SourceInfo> rows = jdbc.query(
                "SELECT major_name, sub_name FROM source_dict WHERE code = ?",
                (rs, rowNum) -> new SourceInfo(rs.getString(1), rs.getString(2)),
                code
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    private CarrierInfo findCarrier(String code) {
        List<CarrierInfo> rows = jdbc.query(
                "SELECT name FROM carrier_dict WHERE code = ?",
                (rs, rowNum) -> new CarrierInfo(rs.getString(1)),
                code
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    private CategoryInfo findCategory(String code) {
        List<CategoryInfo> rows = jdbc.query(
                "SELECT major_name, sub_name FROM disaster_category WHERE code = ?",
                (rs, rowNum) -> new CategoryInfo(rs.getString(1), rs.getString(2)),
                code
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    private IndicatorInfo findIndicator(String categoryCode, String indicatorCode) {
        List<IndicatorInfo> rows = jdbc.query(
                "SELECT name, unit FROM disaster_indicator WHERE category_code = ? AND indicator_code = ?",
                (rs, rowNum) -> new IndicatorInfo(rs.getString(1), rs.getString(2)),
                categoryCode, indicatorCode
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    public record GeoInfo(String provinceCode, String provinceName, String text) {
    }

    private record SourceInfo(String majorName, String subName) {
    }

    private record CarrierInfo(String name) {
    }

    private record CategoryInfo(String majorName, String subName) {
    }

    private record IndicatorInfo(String name, String unit) {
    }
}
