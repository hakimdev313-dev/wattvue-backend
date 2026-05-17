package com.wattvue.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "reports")
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class Report {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    private String title;
    private String period;   // e.g. "Nov 2025"
    private String fileSize;

    /** generated | downloaded | emailed */
    @Builder.Default
    private String status = "generated";

    /** PENDING | SENT | FAILED */
    @Builder.Default
    private String emailStatus = "PENDING";

    @Column(columnDefinition = "TEXT")
    private String pdfPath;   // local or S3 path

    @Column(nullable = false, updatable = false)
    @Builder.Default
    private LocalDateTime generatedAt = LocalDateTime.now();

    private LocalDateTime emailedAt;
}
