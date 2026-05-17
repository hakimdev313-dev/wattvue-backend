package com.wattvue.service;

import com.wattvue.model.SolarData;
import com.wattvue.repository.CustomerRepository;
import com.wattvue.repository.ReportRepository;
import com.wattvue.repository.SolarDataRepository;
import com.wattvue.repository.UploadRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Analytics engine matching the WattVue xlsm formulas:
 *
 *   Total Actual kWh    = SUM(Actual_Raw.Actual_kWh)
 *   Total Estimated kWh = SUM(PVWatts_Raw.PVWatts_kWh)
 *   Variance kWh        = Actual - Estimated
 *   Variance %          = (Variance / Estimated) × 100
 *   Performance %       = (Actual / Estimated) × 100
 */
@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final SolarDataRepository solarDataRepository;
    private final CustomerRepository  customerRepository;
    private final UploadRepository    uploadRepository;
    private final ReportRepository    reportRepository;

    @Value("${wattvue.electricity-rate-pkr:40.0}")
    private double electricityRatePkr;

    // ── Dashboard KPIs ────────────────────────────────────────────────────────

    public Map<String, Object> getDashboardKPIs() {
        Map<String, Object> kpis = new LinkedHashMap<>();
        kpis.put("totalCustomers",   customerRepository.count());
        kpis.put("activeCustomers",  customerRepository.countByStatus("active"));
        kpis.put("pendingCustomers", customerRepository.countByStatus("pending"));
        kpis.put("inactiveCustomers",customerRepository.countByStatus("inactive"));
        kpis.put("totalUploads",     uploadRepository.count());
        kpis.put("reportsSent",      reportRepository.countByEmailStatus("SENT"));
        kpis.put("reportsPending",   reportRepository.countByEmailStatus("PENDING"));

        Double avg = solarDataRepository.avgVariancePct();
        kpis.put("avgVariancePct",   avg != null ? r2(avg) : 0.0);

        return kpis;
    }

    // ── Full ROI Analysis ─────────────────────────────────────────────────────

    public Map<String, Object> getROIAnalysis(Long customerId) {
        List<SolarData> data = solarDataRepository.findByCustomerIdOrderByMonthAsc(customerId);
        Map<String, Object> result = new LinkedHashMap<>();

        if (data.isEmpty()) {
            result.put("hasData", false);
            result.put("message", "No solar data yet. Upload an Excel file for this customer first.");
            return result;
        }

        double totalActual    = data.stream().mapToDouble(d -> nvl(d.getActualKwh())).sum();
        double totalEstimated = data.stream().mapToDouble(d -> nvl(d.getEstimatedKwh())).sum();
        double totalVariance  = totalActual - totalEstimated;
        double variancePct    = totalEstimated != 0 ? (totalVariance / totalEstimated) * 100.0 : 0.0;
        double performancePct = totalEstimated != 0 ? (totalActual   / totalEstimated) * 100.0 : 0.0;

        double actualSavings   = totalActual    * electricityRatePkr;
        double expectedSavings = totalEstimated * electricityRatePkr;
        double lostSavings     = actualSavings  - expectedSavings;

        result.put("hasData",             true);
        result.put("totalActualKwh",      r2(totalActual));
        result.put("totalEstimatedKwh",   r2(totalEstimated));
        result.put("totalVarianceKwh",    r2(totalVariance));
        result.put("variancePct",         r2(variancePct));
        result.put("performancePct",      r2(performancePct));
        result.put("actualSavingsPKR",    r2(actualSavings));
        result.put("expectedSavingsPKR",  r2(expectedSavings));
        result.put("lostSavingsPKR",      r2(lostSavings));
        result.put("electricityRate",     electricityRatePkr);
        result.put("dataPoints",          data.size());
        result.put("dailyData",           buildDailyBreakdown(data));

        SolarData best  = data.stream().max(Comparator.comparingDouble(d -> nvl(d.getActualKwh()))).orElse(null);
        SolarData worst = data.stream().min(Comparator.comparingDouble(d -> nvl(d.getVariancePct()))).orElse(null);
        if (best  != null) result.put("bestDay",  Map.of("label", best.getMonth(),  "kwh", r2(nvl(best.getActualKwh()))));
        if (worst != null) result.put("worstDay", Map.of("label", worst.getMonth(), "pct", r2(nvl(worst.getVariancePct()))));

        return result;
    }

    // ── Variance (daily breakdown for chart) ──────────────────────────────────

    public List<Map<String, Object>> getVarianceAnalysis(Long customerId) {
        return buildDailyBreakdown(solarDataRepository.findByCustomerIdOrderByMonthAsc(customerId));
    }

    // ── System Loss Calculator ────────────────────────────────────────────────

    public Map<String, Object> calculateSystemLoss(Long customerId, String startLabel, String endLabel) {
        List<SolarData> data = solarDataRepository.findByCustomerIdOrderByMonthAsc(customerId);

        boolean inRange = false;
        List<SolarData> range = new ArrayList<>();
        for (SolarData row : data) {
            if (row.getMonth().equalsIgnoreCase(startLabel)) inRange = true;
            if (inRange) range.add(row);
            if (row.getMonth().equalsIgnoreCase(endLabel)) break;
        }

        if (range.isEmpty())
            return Map.of("error", "No data found for range: " + startLabel + " → " + endLabel);

        double actualInRange    = range.stream().mapToDouble(d -> nvl(d.getActualKwh())).sum();
        double estimatedInRange = range.stream().mapToDouble(d -> nvl(d.getEstimatedKwh())).sum();
        double lossKwh          = estimatedInRange - actualInRange;
        double costImpact       = lossKwh * electricityRatePkr;

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("startLabel",     startLabel);
        result.put("endLabel",       endLabel);
        result.put("daysInRange",    range.size());
        result.put("actualKwh",      r2(actualInRange));
        result.put("estimatedKwh",   r2(estimatedInRange));
        result.put("lossKwh",        r2(lossKwh));
        result.put("costImpactPKR",  r2(costImpact));
        result.put("performancePct", r2(estimatedInRange != 0 ? (actualInRange / estimatedInRange) * 100.0 : 0.0));
        result.put("dailyRows",      buildDailyBreakdown(range));
        return result;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private List<Map<String, Object>> buildDailyBreakdown(List<SolarData> data) {
        return data.stream().map(d -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("month",       d.getMonth());
            row.put("actual",      r2(nvl(d.getActualKwh())));
            row.put("estimated",   r2(nvl(d.getEstimatedKwh())));
            row.put("variance",    r2(nvl(d.getVarianceKwh())));
            row.put("variancePct", r2(nvl(d.getVariancePct())));
            row.put("savings",     r2(nvl(d.getActualKwh()) * electricityRatePkr));
            return row;
        }).collect(Collectors.toList());
    }

    private double nvl(Double v) { return v != null ? v : 0.0; }
    private double r2(double v)  { return Math.round(v * 100.0) / 100.0; }
}
