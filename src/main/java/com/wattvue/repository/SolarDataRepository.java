package com.wattvue.repository;

import com.wattvue.model.SolarData;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;

public interface SolarDataRepository extends JpaRepository<SolarData, Long> {

    List<SolarData> findByCustomerIdOrderByMonthAsc(Long customerId);

    void deleteByCustomerId(Long customerId);

    @Query("SELECT AVG(s.variancePct) FROM SolarData s")
    Double avgVariancePct();

    @Query("SELECT AVG(s.variancePct) FROM SolarData s WHERE s.customer.id = :customerId")
    Double avgVariancePctByCustomer(Long customerId);
}
