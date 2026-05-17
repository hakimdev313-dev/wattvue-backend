package com.wattvue.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class CustomerRequest {
    @NotBlank(message = "Name is required")
    private String name;

    @NotBlank @Email(message = "Valid email required")
    private String email;

    private String phone;
    private String address;
    private String city;
    private Double systemSizeKw;
    private String status;           // active | pending | inactive
    private String installationDate; // ISO date string "2023-03-15"
    private String notes;
}
