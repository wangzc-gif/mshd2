package com.mshd2.web;

import com.mshd2.common.ApiException;
import com.mshd2.model.DecodedCode;
import com.mshd2.service.CodecService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;

@RestController
@RequestMapping("/api/codec")
public class CodecController {
    private static final DateTimeFormatter DISPLAY_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter COMPACT_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final CodecService codecService;

    public CodecController(CodecService codecService) {
        this.codecService = codecService;
    }

    @PostMapping("/decode")
    public DecodedCode decode(@RequestBody Map<String, String> body) {
        return codecService.decode(body.get("id"));
    }

    @PostMapping("/encode")
    public DecodedCode encode(@RequestBody Map<String, String> body) {
        LocalDateTime eventTime = parseTime(body.get("eventTime"));
        return codecService.encode(
                body.get("geoCode"),
                eventTime,
                body.get("sourceCode"),
                body.get("carrierCode"),
                body.get("disasterCode")
        );
    }

    private LocalDateTime parseTime(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.trim();
        try {
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException ignored) {
        }
        try {
            return LocalDateTime.parse(text, DISPLAY_FORMAT);
        } catch (DateTimeParseException ignored) {
        }
        try {
            return LocalDateTime.parse(text, COMPACT_FORMAT);
        } catch (DateTimeParseException ignored) {
        }
        throw new ApiException(400, "时间格式应为 yyyy-MM-dd HH:mm:ss 或 2021-05-22T02:04");
    }
}
