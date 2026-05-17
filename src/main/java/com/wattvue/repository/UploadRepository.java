package com.wattvue.repository;

import com.wattvue.model.Upload;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface UploadRepository extends JpaRepository<Upload, Long> {
    List<Upload> findByCustomerIdOrderByUploadedAtDesc(Long customerId);
    long countByCustomerId(Long customerId);
}
