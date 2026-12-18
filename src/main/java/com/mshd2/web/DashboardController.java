package com.mshd2.web;

import com.mshd2.service.RecordService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {
    private final RecordService recordService;

    public DashboardController(RecordService recordService) {
        this.recordService = recordService;
    }

    @GetMapping
    public Map<String, Object> dashboard() {
        return recordService.stats();
    }
}
