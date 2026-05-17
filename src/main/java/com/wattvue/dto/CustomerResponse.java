package com.wattvue.dto;

import com.wattvue.model.Customer;
import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class CustomerResponse {
    private Long          id;
    private String        name;
    private String        email;
    private String        phone;
    private String        address;
    private String        city;
    private Double        systemSizeKw;
    private String        status;
    private LocalDate     installationDate;
    private String        notes;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static CustomerResponse from(Customer c) {
        CustomerResponse r = new CustomerResponse();
        r.setId(c.getId());
        r.setName(c.getName());
        r.setEmail(c.getEmail());
        r.setPhone(c.getPhone());
        r.setAddress(c.getAddress());
        r.setCity(c.getCity());
        r.setSystemSizeKw(c.getSystemSizeKw());
        r.setStatus(c.getStatus());
        r.setInstallationDate(c.getInstallationDate());
        r.setNotes(c.getNotes());
        r.setCreatedAt(c.getCreatedAt());
        r.setUpdatedAt(c.getUpdatedAt());
        return r;
    }
}
