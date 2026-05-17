package com.wattvue.controller;

import com.wattvue.dto.*;
import com.wattvue.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {
    private final ReportService reportService;

    @PostMapping("/generate/{customerId}")
    public ResponseEntity<ApiResponse<ReportResponse>> generate(@PathVariable Long customerId) {
        return ResponseEntity.ok(ApiResponse.success("Report generated", reportService.generateReport(customerId)));
    }

    @GetMapping("/history/{customerId}")
    public ResponseEntity<ApiResponse<List<ReportResponse>>> getHistory(@PathVariable Long customerId) {
        return ResponseEntity.ok(ApiResponse.success("Report history", reportService.getHistory(customerId)));
    }

    @PostMapping("/email/{reportId}")
    public ResponseEntity<ApiResponse<ReportResponse>> email(@PathVariable Long reportId) {
        return ResponseEntity.ok(ApiResponse.success("Report emailed", reportService.emailReport(reportId)));
    }

    @GetMapping("/download/{reportId}")
    public ResponseEntity<byte[]> download(@PathVariable Long reportId) {
        byte[] pdf = reportService.downloadReport(reportId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"report-" + reportId + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
