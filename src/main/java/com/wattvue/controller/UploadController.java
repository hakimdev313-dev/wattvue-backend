package com.wattvue.controller;

import com.wattvue.dto.*;
import com.wattvue.service.UploadService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/uploads")
@RequiredArgsConstructor
public class UploadController {
    private final UploadService uploadService;

    @PostMapping("/excel")
    public ResponseEntity<ApiResponse<Map<String, Object>>> uploadExcel(
            @RequestParam("file") MultipartFile file,
            @RequestParam("customerId") Long customerId) {

        if (file.isEmpty())
            return ResponseEntity.badRequest().body(ApiResponse.error("Please select a file to upload"));

        String fn = file.getOriginalFilename();
        if (fn == null || (!fn.endsWith(".xlsx") && !fn.endsWith(".xlsm") && !fn.endsWith(".xls")))
            return ResponseEntity.badRequest().body(ApiResponse.error("Only Excel files are accepted"));

        return ResponseEntity.ok(ApiResponse.success("File processed successfully",
                uploadService.processExcelUpload(file, customerId)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<UploadResponse>>> getUploads(@RequestParam Long customerId) {
        return ResponseEntity.ok(ApiResponse.success("Uploads retrieved",
                uploadService.getUploadsForCustomer(customerId)));
    }
}
