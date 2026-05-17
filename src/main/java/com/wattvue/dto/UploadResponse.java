package com.wattvue.dto;

import com.wattvue.model.Upload;
import lombok.Data;
import java.time.LocalDateTime;

@Data
public class UploadResponse {
    private Long          id;
    private Long          customerId;
    private String        customerName;
    private String        originalFilename;
    private String        status;
    private Integer       rowsProcessed;
    private String        errorMessage;
    private LocalDateTime uploadedAt;

    public static UploadResponse from(Upload u) {
        UploadResponse r = new UploadResponse();
        r.setId(u.getId());
        r.setCustomerId(u.getCustomer().getId());
        r.setCustomerName(u.getCustomer().getName());
        r.setOriginalFilename(u.getOriginalFilename());
        r.setStatus(u.getStatus());
        r.setRowsProcessed(u.getRowsProcessed());
        r.setErrorMessage(u.getErrorMessage());
        r.setUploadedAt(u.getUploadedAt());
        return r;
    }
}
