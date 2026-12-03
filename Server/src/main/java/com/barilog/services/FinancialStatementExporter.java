package com.barilog.services;

import com.barilog.dtos.response.FinancialRecordResponse;
import com.barilog.dtos.response.FinancialTransparencyResponse;
import com.barilog.dtos.response.FinancialTransparencyResponse.CategoryBreakdownItem;
import com.barilog.dtos.response.FinancialTransparencyResponse.MonthlyComparisonPoint;
import com.barilog.dtos.response.FinancialTransparencyResponse.MonthlyPendingAggregate;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class FinancialStatementExporter {

    private static final String CURRENCY_CSV = "BDT ";
    private static final String CURRENCY_PDF = "BDT ";

    public byte[] exportCsv(FinancialTransparencyResponse data) {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // UTF-8 BOM for Excel compatibility

        sb.append("BariLog Financial Transparency Statement\n");
        sb.append("Building,").append(csvEscape(data.buildingName())).append('\n');
        sb.append("Period Type,").append(csvEscape(data.period())).append('\n');
        sb.append("Period,").append(csvEscape(data.periodLabel())).append("\n\n");

        sb.append("SUMMARY METRICS\n");
        sb.append("Metric,Amount\n");
        sb.append("Approved Service Charge Income,").append(CURRENCY_CSV).append(fmt(data.summary().approvedServiceChargeIncome())).append('\n');
        sb.append("Approved Other Income,").append(CURRENCY_CSV).append(fmt(data.summary().approvedOtherIncome())).append('\n');
        sb.append("Total Approved Income,").append(CURRENCY_CSV).append(fmt(data.summary().totalApprovedIncome())).append('\n');
        sb.append("Total Approved Expense,").append(CURRENCY_CSV).append(fmt(data.summary().totalApprovedExpense())).append('\n');
        sb.append("Net Operating Balance,").append(CURRENCY_CSV).append(fmt(data.summary().netBalance())).append('\n');
        sb.append("Service Charge Collection Rate,").append(fmt(data.summary().collectionRatePercent())).append("%\n\n");

        sb.append("SINKING & RESERVE FUNDS\n");
        sb.append("Fund,Amount\n");
        sb.append("Sinking Fund Balance,").append(CURRENCY_CSV).append(fmt(data.reserveFunds().sinkingFundBalance())).append('\n');
        sb.append("General Reserve Fund Balance,").append(CURRENCY_CSV).append(fmt(data.reserveFunds().reserveFundBalance())).append('\n');
        sb.append("Total Building Reserves,").append(CURRENCY_CSV).append(fmt(data.reserveFunds().totalReserves())).append('\n');
        sb.append("Monthly Sinking Contribution,").append(CURRENCY_CSV).append(fmt(data.reserveFunds().monthlySinkingContribution())).append("\n\n");

        sb.append("AGGREGATE OUTSTANDING DUES (ANONYMIZED)\n");
        sb.append("Month,Pending Units,Total Pending Amount\n");
        for (MonthlyPendingAggregate row : data.outstandingDues().monthlyBreakdown()) {
            sb.append(csvEscape(row.label())).append(',')
              .append(row.pendingUnitsCount()).append(',')
              .append(CURRENCY_CSV).append(fmt(row.totalPendingAmount())).append('\n');
        }
        sb.append("Total Building Outstanding,").append(data.outstandingDues().pendingUnitsCount())
          .append(" units,").append(CURRENCY_CSV).append(fmt(data.outstandingDues().totalOutstandingAmount())).append("\n\n");

        sb.append("MONTHLY INCOME VS EXPENSE COMPARISON\n");
        sb.append("Month,Service Charge Income,Other Income,Total Income,Total Expense,Net Balance\n");
        for (MonthlyComparisonPoint pt : data.monthlyComparisons()) {
            sb.append(csvEscape(pt.label())).append(',')
              .append(fmt(pt.serviceChargeIncome())).append(',')
              .append(fmt(pt.otherIncome())).append(',')
              .append(fmt(pt.totalIncome())).append(',')
              .append(fmt(pt.totalExpense())).append(',')
              .append(fmt(pt.netBalance())).append('\n');
        }
        sb.append('\n');

        sb.append("APPROVED CATEGORY BREAKDOWN\n");
        sb.append("Type,Category,Amount,Share %\n");
        for (CategoryBreakdownItem item : data.categoryBreakdown()) {
            sb.append(item.entryType()).append(',')
              .append(csvEscape(item.category())).append(',')
              .append(fmt(item.totalAmount())).append(',')
              .append(fmt(item.percentage())).append("%\n");
        }
        sb.append('\n');

        sb.append("APPROVED LEDGER TRANSACTIONS\n");
        sb.append("Date,Type,Category,Title,Vendor/Source,Amount,Approved By\n");
        for (FinancialRecordResponse rec : data.approvedRecords()) {
            sb.append(rec.entryDate()).append(',')
              .append(rec.entryType()).append(',')
              .append(csvEscape(rec.category())).append(',')
              .append(csvEscape(rec.title())).append(',')
              .append(csvEscape(rec.vendorOrSource())).append(',')
              .append(fmt(rec.amount())).append(',')
              .append(csvEscape(rec.approvedByName())).append('\n');
        }

        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] exportPdf(FinancialTransparencyResponse data) {
        List<String> lines = buildPdfLines(data);
        return renderSimplePdf(lines);
    }

    private List<String> buildPdfLines(FinancialTransparencyResponse data) {
        List<String> lines = new ArrayList<>();
        lines.add("BARILOG - FINANCIAL TRANSPARENCY STATEMENT");
        lines.add("Building: " + safeAscii(data.buildingName()) + "   |   Period: " + safeAscii(data.periodLabel()) + " (" + data.period() + ")");
        lines.add("================================================================================");
        lines.add("");
        lines.add("1. APPROVED INCOME & EXPENDITURE SUMMARY");
        lines.add(String.format("   Approved Service Charge Income : %s%s", CURRENCY_PDF, fmt(data.summary().approvedServiceChargeIncome())));
        lines.add(String.format("   Approved Other Income          : %s%s", CURRENCY_PDF, fmt(data.summary().approvedOtherIncome())));
        lines.add(String.format("   Total Approved Income          : %s%s", CURRENCY_PDF, fmt(data.summary().totalApprovedIncome())));
        lines.add(String.format("   Total Approved Expenditure     : %s%s", CURRENCY_PDF, fmt(data.summary().totalApprovedExpense())));
        lines.add(String.format("   Net Operating Balance          : %s%s", CURRENCY_PDF, fmt(data.summary().netBalance())));
        lines.add(String.format("   Collection Rate                : %s%%", fmt(data.summary().collectionRatePercent())));
        lines.add("");
        lines.add("2. SINKING & RESERVE FUNDS");
        lines.add(String.format("   Sinking Fund Balance           : %s%s", CURRENCY_PDF, fmt(data.reserveFunds().sinkingFundBalance())));
        lines.add(String.format("   General Reserve Fund           : %s%s", CURRENCY_PDF, fmt(data.reserveFunds().reserveFundBalance())));
        lines.add(String.format("   Total Building Reserves        : %s%s", CURRENCY_PDF, fmt(data.reserveFunds().totalReserves())));
        lines.add(String.format("   Monthly Sinking Contribution   : %s%s", CURRENCY_PDF, fmt(data.reserveFunds().monthlySinkingContribution())));
        lines.add("");
        lines.add("3. AGGREGATE OUTSTANDING DUES (PRIVACY-PROTECTED)");
        lines.add(String.format("   Building Total Pending         : %s%s (%d bills across %d units)",
                CURRENCY_PDF,
                fmt(data.outstandingDues().totalOutstandingAmount()),
                data.outstandingDues().pendingBillsCount(),
                data.outstandingDues().pendingUnitsCount()));
        for (MonthlyPendingAggregate row : data.outstandingDues().monthlyBreakdown()) {
            lines.add(String.format("   - %-14s : %2d units pending | %s%s",
                    safeAscii(row.label()), row.pendingUnitsCount(), CURRENCY_PDF, fmt(row.totalPendingAmount())));
        }
        lines.add("");
        lines.add("4. MONTHLY INCOME VS EXPENSE COMPARISON");
        lines.add("   Month           | Income            | Expense           | Net Balance");
        lines.add("   ----------------+-------------------+-------------------+------------------");
        for (MonthlyComparisonPoint pt : data.monthlyComparisons()) {
            lines.add(String.format("   %-15s | %17s | %17s | %s",
                    safeAscii(pt.label()),
                    CURRENCY_PDF + fmt(pt.totalIncome()),
                    CURRENCY_PDF + fmt(pt.totalExpense()),
                    CURRENCY_PDF + fmt(pt.netBalance())));
        }
        lines.add("");
        lines.add("5. APPROVED LEDGER TRANSACTIONS");
        if (data.approvedRecords().isEmpty()) {
            lines.add("   No approved ledger transactions recorded for this period.");
        } else {
            for (FinancialRecordResponse rec : data.approvedRecords()) {
                String vendor = (rec.vendorOrSource() != null && !rec.vendorOrSource().isBlank())
                        ? " (" + safeAscii(rec.vendorOrSource()) + ")"
                        : "";
                lines.add(String.format("   %s | %-7s | %-16s | %s%s | %s%s",
                        rec.entryDate(),
                        rec.entryType(),
                        truncate(safeAscii(rec.category()), 16),
                        CURRENCY_PDF,
                        fmt(rec.amount()),
                        truncate(safeAscii(rec.title()) + vendor, 42),
                        ""));
            }
        }
        return lines;
    }

    /**
     * Generates a valid, multi-page PDF 1.4 document using standard Courier font
     * with exact xref offsets and zero external dependencies.
     */
    private byte[] renderSimplePdf(List<String> lines) {
        final int linesPerPage = 48;
        List<List<String>> pages = new ArrayList<>();
        for (int i = 0; i < lines.size(); i += linesPerPage) {
            pages.add(lines.subList(i, Math.min(i + linesPerPage, lines.size())));
        }
        if (pages.isEmpty()) {
            pages.add(List.of("No data"));
        }

        // Object numbering:
        // 1 = Catalog, 2 = Pages, 3 = Font (/F1 Courier)
        // For each page i: contentObj = 4 + 2*i, pageObj = 5 + 2*i
        int fontObjId = 3;
        int totalObjects = 3 + pages.size() * 2;
        List<byte[]> objects = new ArrayList<>(totalObjects + 1);
        objects.add(new byte[0]); // 0-index placeholder

        StringBuilder kidsRef = new StringBuilder();
        for (int i = 0; i < pages.size(); i++) {
            int pageObjId = 5 + i * 2;
            kidsRef.append(pageObjId).append(" 0 R ");
        }

        objects.add("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n".getBytes(StandardCharsets.US_ASCII));
        objects.add(("2 0 obj\n<< /Type /Pages /Kids [ " + kidsRef + "] /Count " + pages.size() + " >>\nendobj\n").getBytes(StandardCharsets.US_ASCII));
        objects.add("3 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>\nendobj\n".getBytes(StandardCharsets.US_ASCII));

        for (int i = 0; i < pages.size(); i++) {
            int contentObjId = 4 + i * 2;
            int pageObjId = 5 + i * 2;
            StringBuilder stream = new StringBuilder();
            stream.append("BT\n/F1 9 Tf\n40 755 Td\n14 TL\n");
            for (String line : pages.get(i)) {
                stream.append('(').append(pdfEscape(line)).append(") Tj T*\n");
            }
            stream.append("ET\n");
            byte[] streamBytes = stream.toString().getBytes(StandardCharsets.US_ASCII);

            String contentHeader = contentObjId + " 0 obj\n<< /Length " + streamBytes.length + " >>\nstream\n";
            String contentFooter = "\nendstream\nendobj\n";
            ByteArrayOutputStream contentOut = new ByteArrayOutputStream();
            contentOut.writeBytes(contentHeader.getBytes(StandardCharsets.US_ASCII));
            contentOut.writeBytes(streamBytes);
            contentOut.writeBytes(contentFooter.getBytes(StandardCharsets.US_ASCII));
            objects.add(contentOut.toByteArray());

            String pageDef = pageObjId + " 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] "
                    + "/Resources << /Font << /F1 " + fontObjId + " 0 R >> >> "
                    + "/Contents " + contentObjId + " 0 R >>\nendobj\n";
            objects.add(pageDef.getBytes(StandardCharsets.US_ASCII));
        }

        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        pdf.writeBytes("%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII));

        int[] offsets = new int[totalObjects + 1];
        for (int id = 1; id <= totalObjects; id++) {
            offsets[id] = pdf.size();
            pdf.writeBytes(objects.get(id));
        }

        int xrefStart = pdf.size();
        StringBuilder xref = new StringBuilder();
        xref.append("xref\n0 ").append(totalObjects + 1).append('\n');
        xref.append("0000000000 65535 f \n");
        for (int id = 1; id <= totalObjects; id++) {
            xref.append(String.format("%010d 00000 n \n", offsets[id]));
        }
        xref.append("trailer\n<< /Size ").append(totalObjects + 1).append(" /Root 1 0 R >>\n");
        xref.append("startxref\n").append(xrefStart).append("\n%%EOF\n");
        pdf.writeBytes(xref.toString().getBytes(StandardCharsets.US_ASCII));

        return pdf.toByteArray();
    }

    private String fmt(BigDecimal val) {
        BigDecimal safe = val != null ? val : BigDecimal.ZERO;
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.US);
        nf.setMinimumFractionDigits(2);
        nf.setMaximumFractionDigits(2);
        return nf.format(safe);
    }

    private String csvEscape(String value) {
        if (value == null) return "";
        String cleaned = value.replace("\r\n", " ").replace("\n", " ");
        if (cleaned.contains(",") || cleaned.contains("\"")) {
            return "\"" + cleaned.replace("\"", "\"\"") + "\"";
        }
        return cleaned;
    }

    private String pdfEscape(String value) {
        return value.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
    }

    private String safeAscii(String value) {
        if (value == null) return "";
        return value.replaceAll("[^\\x20-\\x7E]", "?");
    }

    private String truncate(String value, int max) {
        if (value.length() <= max) return value;
        return value.substring(0, max - 3) + "...";
    }
}
