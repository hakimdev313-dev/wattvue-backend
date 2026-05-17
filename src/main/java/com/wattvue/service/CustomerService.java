package com.wattvue.service;

import com.wattvue.dto.CustomerRequest;
import com.wattvue.dto.CustomerResponse;
import com.wattvue.exception.BadRequestException;
import com.wattvue.exception.ResourceNotFoundException;
import com.wattvue.model.Customer;
import com.wattvue.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CustomerService {

    private final CustomerRepository customerRepository;

    public List<CustomerResponse> getAll() {
        return customerRepository.findAll().stream()
                .map(CustomerResponse::from)
                .collect(Collectors.toList());
    }

    public CustomerResponse getById(Long id) {
        return CustomerResponse.from(findOrThrow(id));
    }

    public List<CustomerResponse> search(String query) {
        return customerRepository.search(query).stream()
                .map(CustomerResponse::from)
                .collect(Collectors.toList());
    }

    public CustomerResponse create(CustomerRequest req) {
        // Validate unique email
        customerRepository.findAll().stream()
                .filter(c -> c.getEmail().equalsIgnoreCase(req.getEmail()))
                .findFirst()
                .ifPresent(c -> { throw new BadRequestException("Email already exists"); });

        Customer customer = Customer.builder()
                .name(req.getName())
                .email(req.getEmail())
                .phone(req.getPhone())
                .address(req.getAddress())
                .city(req.getCity())
                .systemSizeKw(req.getSystemSizeKw())
                .status(req.getStatus() != null ? req.getStatus() : "active")
                .installationDate(parseDate(req.getInstallationDate()))
                .notes(req.getNotes())
                .build();

        return CustomerResponse.from(customerRepository.save(customer));
    }

    public CustomerResponse update(Long id, CustomerRequest req) {
        Customer customer = findOrThrow(id);
        customer.setName(req.getName());
        customer.setEmail(req.getEmail());
        customer.setPhone(req.getPhone());
        customer.setAddress(req.getAddress());
        customer.setCity(req.getCity());
        customer.setSystemSizeKw(req.getSystemSizeKw());
        if (req.getStatus() != null) customer.setStatus(req.getStatus());
        customer.setInstallationDate(parseDate(req.getInstallationDate()));
        customer.setNotes(req.getNotes());
        return CustomerResponse.from(customerRepository.save(customer));
    }

    public void delete(Long id) {
        findOrThrow(id);
        customerRepository.deleteById(id);
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private Customer findOrThrow(Long id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + id));
    }

    private LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        try { return LocalDate.parse(s); } catch (Exception e) { return null; }
    }
}
