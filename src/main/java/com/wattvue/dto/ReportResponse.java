package com.wattvue.dto;

import com.wattvue.model.Report;
import lombok.Data;
import java.time.LocalDateTime;

@Data
public class ReportResponse {
    private Long          id;
    private Long          customerId;
    private String        customerName;
    private String        customerEmail;
    private String        title;
    private String        period;
    private String        fileSize;
    private String        status;
    private String        emailStatus;
    private LocalDateTime generatedAt;
    private LocalDateTime emailedAt;

    public static ReportResponse from(Report r) {
        ReportResponse res = new ReportResponse();
        res.setId(r.getId());
        res.setCustomerId(r.getCustomer().getId());
        res.setCustomerName(r.getCustomer().getName());
        res.setCustomerEmail(r.getCustomer().getEmail());
        res.setTitle(r.getTitle());
        res.setPeriod(r.getPeriod());
        res.setFileSize(r.getFileSize());
        res.setStatus(r.getStatus());
        res.setEmailStatus(r.getEmailStatus());
        res.setGeneratedAt(r.getGeneratedAt());
        res.setEmailedAt(r.getEmailedAt());
        return res;
    }
}
