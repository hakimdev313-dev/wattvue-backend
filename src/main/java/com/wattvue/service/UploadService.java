package com.wattvue.service;

import com.wattvue.dto.UploadResponse;
import com.wattvue.exception.ResourceNotFoundException;
import com.wattvue.model.*;
import com.wattvue.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class UploadService {

    private final UploadRepository    uploadRepository;
    private final CustomerRepository  customerRepository;
    private final SolarDataRepository solarDataRepository;

    // ── Process uploaded Excel file ───────────────────────────────────────────

    public Map<String, Object> processExcelUpload(MultipartFile file, Long customerId) {
        log.info("Processing upload for customer {}: {}", customerId, file.getOriginalFilename());

        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + customerId));

        Upload upload = uploadRepository.save(Upload.builder()
                .customer(customer)
                .originalFilename(file.getOriginalFilename())
                .s3Key("uploads/" + System.currentTimeMillis() + "_" + file.getOriginalFilename())
                .status("PROCESSING")
                .build());

        try {
            List<SolarData> rows = parseFile(file, customer, upload);

            // Replace previous solar data for this customer on re-upload
            solarDataRepository.deleteByCustomerId(customerId);
            solarDataRepository.saveAll(rows);

            upload.setStatus("SUCCESS");
            upload.setRowsProcessed(rows.size());
            uploadRepository.save(upload);

            log.info("SUCCESS: {} rows saved for customer {}", rows.size(), customerId);
            return Map.of(
                "success",       true,
                "message",       "File processed successfully",
                "rowsProcessed", rows.size(),
                "uploadId",      upload.getId()
            );

        } catch (Exception e) {
            upload.setStatus("FAILED");
            upload.setErrorMessage(e.getMessage());
            uploadRepository.save(upload);
            log.error("Upload FAILED for customer {}: {}", customerId, e.getMessage());
            throw new RuntimeException("File processing failed: " + e.getMessage());
        }
    }

    // ── Get uploads for a customer ────────────────────────────────────────────

    public List<UploadResponse> getUploadsForCustomer(Long customerId) {
        customerRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + customerId));
        return uploadRepository.findByCustomerIdOrderByUploadedAtDesc(customerId)
                .stream().map(UploadResponse::from).collect(Collectors.toList());
    }

    // ── Excel parsing (4 strategies — matches your xlsm format) ──────────────

    private List<SolarData> parseFile(MultipartFile file, Customer customer, Upload upload) throws Exception {
        try (InputStream is = file.getInputStream(); Workbook wb = new XSSFWorkbook(is)) {
            log.info("Sheets found: {}", getSheetNames(wb));

            Sheet dailySummary = findSheet(wb, "Daily Summary", "DailySummary");
            Sheet pvwattsRaw   = findSheet(wb, "PVWatts_Raw", "PVWatts", "pvwatts");
            Sheet actualRaw    = findSheet(wb, "Actual_Raw", "Actual");
            Sheet merged       = findSheet(wb, "Merged");

            if (dailySummary != null) {
                log.info("Strategy 1: Daily Summary");
                return parseDailySummary(dailySummary, pvwattsRaw, customer, upload);
            }
            if (merged != null) {
                log.info("Strategy 2: Merged sheet");
                return parseMergedSheet(merged, customer, upload);
            }
            if (actualRaw != null && pvwattsRaw != null) {
                log.info("Strategy 3: Raw sheets");
                return parseRawSheets(actualRaw, pvwattsRaw, customer, upload);
            }
            log.info("Strategy 4: Generic 3-column");
            return parseGenericFormat(wb.getSheetAt(0), customer, upload);
        }
    }

    private List<SolarData> parseDailySummary(Sheet sheet, Sheet pvwattsRaw,
                                               Customer customer, Upload upload) {
        Map<String, Double> pvwattsDaily = pvwattsRaw != null
                ? aggregateRawByDay(pvwattsRaw, 0, 1) : Collections.emptyMap();

        List<SolarData> result = new ArrayList<>();
        boolean headerSkipped = false;

        for (Row row : sheet) {
            if (!headerSkipped) { headerSkipped = true; continue; }
            String label  = getCellString(row.getCell(0));
            Double actual = getCellDouble(row.getCell(1));
            if (label == null || label.isBlank() || label.equalsIgnoreCase("Grand Total")) continue;
            if (actual == null || actual <= 0) continue;

            Double varianceKwh = row.getLastCellNum() > 2 ? getCellDouble(row.getCell(2)) : null;
            Double estimated   = pvwattsDaily.getOrDefault(label, null);
            if (estimated == null && varianceKwh != null) estimated = actual - varianceKwh;
            if (estimated == null) estimated = actual;

            double vKwh = actual - estimated;
            double vPct = estimated != 0 ? (vKwh / estimated) * 100.0 : 0.0;

            result.add(SolarData.builder()
                    .customer(customer).upload(upload).month(label)
                    .actualKwh(r2(actual)).estimatedKwh(r2(estimated))
                    .varianceKwh(r2(vKwh)).variancePct(r2(vPct)).build());
        }
        if (result.isEmpty()) throw new RuntimeException("No data rows in 'Daily Summary' sheet");
        return result;
    }

    private List<SolarData> parseMergedSheet(Sheet sheet, Customer customer, Upload upload) {
        Map<String, double[]> daily = new LinkedHashMap<>();
        boolean skip = false;
        for (Row row : sheet) {
            if (!skip) { skip = true; continue; }
            Double ts = getCellDouble(row.getCell(0)); Double actual = getCellDouble(row.getCell(1));
            Double pv = getCellDouble(row.getCell(2));
            if (ts == null || actual == null) continue;
            String label = excelSerialToLabel(ts);
            daily.computeIfAbsent(label, k -> new double[]{0.0, 0.0});
            daily.get(label)[0] += actual;
            daily.get(label)[1] += pv != null ? pv : 0.0;
        }
        return buildFromDailyMap(daily, customer, upload);
    }

    private List<SolarData> parseRawSheets(Sheet actualSheet, Sheet pvSheet,
                                            Customer customer, Upload upload) {
        Map<String, Double> actualDaily = aggregateRawByDay(actualSheet, 0, 1);
        Map<String, Double> pvDaily     = aggregateRawByDay(pvSheet, 0, 1);
        Map<String, double[]> daily = new LinkedHashMap<>();
        for (String day : actualDaily.keySet()) {
            daily.put(day, new double[]{actualDaily.getOrDefault(day, 0.0), pvDaily.getOrDefault(day, 0.0)});
        }
        return buildFromDailyMap(daily, customer, upload);
    }

    private List<SolarData> parseGenericFormat(Sheet sheet, Customer customer, Upload upload) {
        List<SolarData> result = new ArrayList<>();
        boolean skip = false;
        for (Row row : sheet) {
            if (!skip) { skip = true; continue; }
            if (isRowEmpty(row)) continue;
            String month = getCellString(row.getCell(0));
            Double estimated = getCellDouble(row.getCell(1));
            Double actual    = getCellDouble(row.getCell(2));
            if (month == null || actual == null || estimated == null) continue;
            double vKwh = actual - estimated;
            double vPct = estimated != 0 ? (vKwh / estimated) * 100.0 : 0.0;
            result.add(SolarData.builder().customer(customer).upload(upload).month(month)
                    .actualKwh(r2(actual)).estimatedKwh(r2(estimated))
                    .varianceKwh(r2(vKwh)).variancePct(r2(vPct)).build());
        }
        if (result.isEmpty()) throw new RuntimeException(
            "No valid data found. Expected: Column A=Month, B=Estimated kWh, C=Actual kWh");
        return result;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Map<String, Double> aggregateRawByDay(Sheet sheet, int tsCol, int valCol) {
        Map<String, Double> map = new LinkedHashMap<>();
        boolean header = false;
        for (Row row : sheet) {
            if (!header) { header = true; continue; }
            Double ts = getCellDouble(row.getCell(tsCol)); Double val = getCellDouble(row.getCell(valCol));
            if (ts == null || val == null) continue;
            map.merge(excelSerialToLabel(ts), val, Double::sum);
        }
        return map;
    }

    private List<SolarData> buildFromDailyMap(Map<String, double[]> daily, Customer customer, Upload upload) {
        if (daily.isEmpty()) throw new RuntimeException("No data could be aggregated");
        List<SolarData> result = new ArrayList<>();
        for (Map.Entry<String, double[]> e : daily.entrySet()) {
            double a = r2(e.getValue()[0]); double est = r2(e.getValue()[1]);
            double vK = r2(a - est); double vP = est != 0 ? r2((vK / est) * 100.0) : 0.0;
            result.add(SolarData.builder().customer(customer).upload(upload).month(e.getKey())
                    .actualKwh(a).estimatedKwh(est).varianceKwh(vK).variancePct(vP).build());
        }
        return result;
    }

    private String excelSerialToLabel(double serial) {
        long days = (long) serial;
        LocalDate date = LocalDate.of(1899, 12, 30).plusDays(days);
        return date.getDayOfMonth() + "-" + date.format(DateTimeFormatter.ofPattern("MMM"));
    }

    private Sheet findSheet(Workbook wb, String... candidates) {
        for (int i = 0; i < wb.getNumberOfSheets(); i++) {
            String name = wb.getSheetName(i);
            for (String c : candidates)
                if (name.equalsIgnoreCase(c) ||
                    name.replace(" ", "").equalsIgnoreCase(c.replace(" ", ""))) return wb.getSheetAt(i);
        }
        return null;
    }

    private List<String> getSheetNames(Workbook wb) {
        List<String> n = new ArrayList<>();
        for (int i = 0; i < wb.getNumberOfSheets(); i++) n.add(wb.getSheetName(i));
        return n;
    }

    private String getCellString(Cell cell) {
        if (cell == null) return null;
        return switch (cell.getCellType()) {
            case STRING  -> cell.getStringCellValue().trim();
            case NUMERIC -> String.valueOf((int) cell.getNumericCellValue());
            case FORMULA -> { try { yield cell.getStringCellValue().trim(); }
                              catch (Exception e) { yield String.valueOf(cell.getNumericCellValue()); } }
            default -> null;
        };
    }

    private Double getCellDouble(Cell cell) {
        if (cell == null) return null;
        return switch (cell.getCellType()) {
            case NUMERIC -> cell.getNumericCellValue();
            case STRING  -> { try { yield Double.parseDouble(cell.getStringCellValue().trim()); }
                              catch (NumberFormatException e) { yield null; } }
            case FORMULA -> { try { yield cell.getNumericCellValue(); } catch (Exception e) { yield null; } }
            default -> null;
        };
    }

    private boolean isRowEmpty(Row row) {
        if (row == null) return true;
        for (Cell c : row) if (c != null && c.getCellType() != CellType.BLANK) return false;
        return true;
    }

    private double r2(double v) { return Math.round(v * 100.0) / 100.0; }
}
