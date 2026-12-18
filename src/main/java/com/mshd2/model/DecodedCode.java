package com.mshd2.model;

import java.time.LocalDateTime;
import java.util.List;

public record DecodedCode(
        String id,
        String eventCode,
        String geoCode,
        LocalDateTime eventTime,
        String sourceCode,
        String sourceMajorCode,
        String sourceMajorName,
        String sourceSubCode,
        String sourceSubName,
        String carrierCode,
        String carrierName,
        String disasterCode,
        String categoryCode,
        String disasterMajorCode,
        String disasterMajorName,
        String disasterSubCode,
        String disasterSubName,
        String indicatorCode,
        String indicatorName,
        String indicatorUnit,
        String provinceCode,
        String provinceName,
        String geoText,
        List<String> warnings
) {
    public String sourceFullName() {
        if (sourceMajorName == null && sourceSubName == null) {
            return "未知来源";
        }
        return (sourceMajorName == null ? "未知大类" : sourceMajorName)
                + " / "
                + (sourceSubName == null ? "未知子类" : sourceSubName);
    }

    public String categoryFullName() {
        if (disasterMajorName == null && disasterSubName == null) {
            return "未知灾情分类";
        }
        return (disasterMajorName == null ? "未知大类" : disasterMajorName)
                + " / "
                + (disasterSubName == null ? "未知子类" : disasterSubName);
    }
}
