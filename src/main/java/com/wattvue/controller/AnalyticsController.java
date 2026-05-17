package com.wattvue.controller;

import com.wattvue.dto.ApiResponse;
import com.wattvue.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class AnalyticsController {
    private final AnalyticsService analyticsService;

    @GetMapping("/dashboard-kpis")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDashboardKPIs() {
        return ResponseEntity.ok(ApiResponse.success("Dashboard KPIs", analyticsService.getDashboardKPIs()));
    }

    @GetMapping("/roi/{customerId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getROI(@PathVariable Long customerId) {
        return ResponseEntity.ok(ApiResponse.success("ROI analysis", analyticsService.getROIAnalysis(customerId)));
    }

    @GetMapping("/variance/{customerId}")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getVariance(@PathVariable Long customerId) {
        return ResponseEntity.ok(ApiResponse.success("Variance analysis", analyticsService.getVarianceAnalysis(customerId)));
    }

    @GetMapping("/loss/{customerId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSystemLoss(
            @PathVariable Long customerId,
            @RequestParam String start,
            @RequestParam String end) {
        return ResponseEntity.ok(ApiResponse.success("System loss",
                analyticsService.calculateSystemLoss(customerId, start, end)));
    }
}
