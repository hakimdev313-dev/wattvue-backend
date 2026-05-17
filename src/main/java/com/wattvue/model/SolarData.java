package com.wattvue.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "solar_data",
       indexes = @Index(name = "idx_solar_customer", columnList = "customer_id"))
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class SolarData {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "upload_id")
    private Upload upload;

    /** Date label, e.g. "1-Nov", "15-Nov" */
    private String month;

    private Double actualKwh;
    private Double estimatedKwh;
    private Double varianceKwh;
    private Double variancePct;

    @Column(nullable = false, updatable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();
}
