package com.wattvue.service;

import com.itextpdf.text.*;
import com.itextpdf.text.pdf.*;
import com.wattvue.dto.ReportResponse;
import com.wattvue.exception.ResourceNotFoundException;
import com.wattvue.model.*;
import com.wattvue.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import jakarta.mail.internet.MimeMessage;
import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReportService {

    private final ReportRepository    reportRepository;
    private final CustomerRepository  customerRepository;
    private final AnalyticsService    analyticsService;
    private final JavaMailSender      mailSender;

    @Value("${wattvue.mail.from}")
    private String mailFrom;

    private static final String REPORTS_DIR = "reports/";

    // ── Generate PDF report ───────────────────────────────────────────────────

    public ReportResponse generateReport(Long customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + customerId));

        Map<String, Object> roi = analyticsService.getROIAnalysis(customerId);

        String period    = LocalDate.now().format(DateTimeFormatter.ofPattern("MMM yyyy"));
        String title     = period + " — Solar Performance Report";
        String filename  = "report_" + customerId + "_" + System.currentTimeMillis() + ".pdf";
        String pdfPath   = REPORTS_DIR + filename;

        try {
            Files.createDirectories(Paths.get(REPORTS_DIR));
            byte[] pdfBytes = buildPdf(customer, roi, period);
            Files.write(Paths.get(pdfPath), pdfBytes);

            String fileSize = formatSize(pdfBytes.length);
            Report report = reportRepository.save(Report.builder()
                    .customer(customer)
                    .title(title)
                    .period(period)
                    .fileSize(fileSize)
                    .status("generated")
                    .emailStatus("PENDING")
                    .pdfPath(pdfPath)
                    .build());

            log.info("Report generated: {} for customer {}", filename, customerId);
            return ReportResponse.from(report);

        } catch (Exception e) {
            log.error("Report generation failed: {}", e.getMessage(), e);
            throw new RuntimeException("Report generation failed: " + e.getMessage());
        }
    }

    // ── Get report history for customer ───────────────────────────────────────

    public List<ReportResponse> getHistory(Long customerId) {
        customerRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + customerId));
        return reportRepository.findByCustomerIdOrderByGeneratedAtDesc(customerId)
                .stream().map(ReportResponse::from).collect(Collectors.toList());
    }

    // ── Email a report ────────────────────────────────────────────────────────

    public ReportResponse emailReport(Long reportId) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found: " + reportId));

        try {
            byte[] pdfBytes = Files.readAllBytes(Paths.get(report.getPdfPath()));

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true);
            helper.setFrom(mailFrom);
            helper.setTo(report.getCustomer().getEmail());
            helper.setSubject("WattVue — " + report.getTitle());
            helper.setText(buildEmailBody(report.getCustomer().getName(), report.getPeriod()), true);
            helper.addAttachment(report.getTitle() + ".pdf",
                    () -> new ByteArrayInputStream(pdfBytes), "application/pdf");

            mailSender.send(message);

            report.setStatus("emailed");
            report.setEmailStatus("SENT");
            report.setEmailedAt(LocalDateTime.now());
            reportRepository.save(report);

            log.info("Report emailed: reportId={} to {}", reportId, report.getCustomer().getEmail());
            return ReportResponse.from(report);

        } catch (Exception e) {
            report.setEmailStatus("FAILED");
            reportRepository.save(report);
            log.error("Email failed: {}", e.getMessage(), e);
            throw new RuntimeException("Email sending failed: " + e.getMessage());
        }
    }

    // ── Download report as bytes ──────────────────────────────────────────────

    public byte[] downloadReport(Long reportId) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found: " + reportId));

        try {
            byte[] bytes = Files.readAllBytes(Paths.get(report.getPdfPath()));
            report.setStatus("downloaded");
            reportRepository.save(report);
            return bytes;
        } catch (IOException e) {
            throw new RuntimeException("Could not read report file: " + e.getMessage());
        }
    }

    // ── PDF builder (iText 5) ─────────────────────────────────────────────────

    private byte[] buildPdf(Customer customer, Map<String, Object> roi, String period) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 50, 50, 60, 60);
        PdfWriter.getInstance(doc, bos);
        doc.open();

        // Colours
        BaseColor primary = new BaseColor(37,  161, 171);
        BaseColor green   = new BaseColor(84,  168, 119);
        BaseColor dark    = new BaseColor(15,  23,  42);
        BaseColor gray    = new BaseColor(100, 116, 139);

        // Fonts
        Font titleFont   = new Font(Font.FontFamily.HELVETICA, 20, Font.BOLD,   primary);
        Font headerFont  = new Font(Font.FontFamily.HELVETICA, 13, Font.BOLD,   dark);
        Font labelFont   = new Font(Font.FontFamily.HELVETICA, 10, Font.NORMAL, gray);
        Font valueFont   = new Font(Font.FontFamily.HELVETICA, 11, Font.BOLD,   dark);
        Font smallFont   = new Font(Font.FontFamily.HELVETICA, 9,  Font.NORMAL, gray);

        // Header
        doc.add(new Paragraph("WattVue Solar Analytics", titleFont));
        doc.add(new Paragraph(period + " — Solar Performance Report", headerFont));
        doc.add(new Paragraph("Generated: " + LocalDate.now().toString(), smallFont));
        doc.add(Chunk.NEWLINE);

        // Customer info
        doc.add(new Paragraph("Customer Details", headerFont));
        PdfPTable cTable = new PdfPTable(2);
        cTable.setWidthPercentage(100);
        addTableRow(cTable, "Name",               customer.getName(),                       labelFont, valueFont);
        addTableRow(cTable, "Email",              customer.getEmail(),                      labelFont, valueFont);
        addTableRow(cTable, "City",               nvl(customer.getCity()),                  labelFont, valueFont);
        addTableRow(cTable, "System Size",        nvl(customer.getSystemSizeKw()) + " kW",  labelFont, valueFont);
        addTableRow(cTable, "Installation Date",  nvlDate(customer.getInstallationDate()),  labelFont, valueFont);
        addTableRow(cTable, "Status",             customer.getStatus().toUpperCase(),       labelFont, valueFont);
        doc.add(cTable);
        doc.add(Chunk.NEWLINE);

        // KPI summary
        if (Boolean.TRUE.equals(roi.get("hasData"))) {
            doc.add(new Paragraph("Performance Summary", headerFont));
            PdfPTable kTable = new PdfPTable(2);
            kTable.setWidthPercentage(100);
            addTableRow(kTable, "Total Actual kWh",      roi.get("totalActualKwh")    + " kWh", labelFont, valueFont);
            addTableRow(kTable, "Total Estimated kWh",   roi.get("totalEstimatedKwh") + " kWh", labelFont, valueFont);
            addTableRow(kTable, "Variance kWh",          roi.get("totalVarianceKwh")  + " kWh", labelFont, valueFont);
            addTableRow(kTable, "Variance %",            roi.get("variancePct")       + " %",   labelFont, valueFont);
            addTableRow(kTable, "Performance %",         roi.get("performancePct")    + " %",   labelFont, valueFont);
            addTableRow(kTable, "Actual Savings (PKR)",  "PKR " + roi.get("actualSavingsPKR"),  labelFont, valueFont);
            addTableRow(kTable, "Expected Savings (PKR)","PKR " + roi.get("expectedSavingsPKR"),labelFont, valueFont);
            doc.add(kTable);
        } else {
            doc.add(new Paragraph("No solar data available for this reporting period.", smallFont));
        }

        doc.add(Chunk.NEWLINE);
        doc.add(new Paragraph("This report was automatically generated by WattVue.", smallFont));

        doc.close();
        return bos.toByteArray();
    }

    private void addTableRow(PdfPTable table, String label, String value, Font lf, Font vf) {
        PdfPCell lCell = new PdfPCell(new Phrase(label, lf));
        PdfPCell vCell = new PdfPCell(new Phrase(value, vf));
        lCell.setBorder(Rectangle.BOTTOM); lCell.setPadding(6);
        vCell.setBorder(Rectangle.BOTTOM); vCell.setPadding(6);
        table.addCell(lCell); table.addCell(vCell);
    }

    private String buildEmailBody(String name, String period) {
        return "<html><body style='font-family:sans-serif;color:#0f172a;'>"
             + "<h2 style='color:#25A1AB;'>WattVue Solar Analytics</h2>"
             + "<p>Dear <strong>" + name + "</strong>,</p>"
             + "<p>Please find attached your <strong>" + period + " Solar Performance Report</strong>.</p>"
             + "<p>The report includes your actual vs estimated energy production, "
             + "variance analysis, and savings breakdown in PKR.</p>"
             + "<br><p>Best regards,<br><strong>WattVue Team</strong></p>"
             + "</body></html>";
    }

    private String nvl(String s)     { return s != null ? s : "—"; }
    private String nvl(Double d)     { return d != null ? String.valueOf(d) : "—"; }
    private String nvlDate(LocalDate d) { return d != null ? d.toString() : "—"; }
    private String formatSize(int bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        return String.format("%.1f MB", bytes / (1024.0 * 1024));
    }
}
