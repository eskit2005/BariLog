package com.barilog.services;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Shared pure-Java PDF 1.4 text renderer and formatting helpers.
 */
final class SimplePdfWriter {

    private SimplePdfWriter() {
    }

    static byte[] render(List<String> lines) {
        final int linesPerPage = 48;
        List<List<String>> pages = new ArrayList<>();
        for (int i = 0; i < lines.size(); i += linesPerPage) {
            pages.add(lines.subList(i, Math.min(i + linesPerPage, lines.size())));
        }
        if (pages.isEmpty()) {
            pages.add(List.of("No data"));
        }

        int fontObjId = 3;
        int totalObjects = 3 + pages.size() * 2;
        List<byte[]> objects = new ArrayList<>(totalObjects + 1);
        objects.add(new byte[0]);

        StringBuilder kidsRef = new StringBuilder();
        for (int i = 0; i < pages.size(); i++) {
            int pageObjId = 5 + i * 2;
            kidsRef.append(pageObjId).append(" 0 R ");
        }

        objects.add("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n".getBytes(StandardCharsets.US_ASCII));
        objects.add(("2 0 obj\n<< /Type /Pages /Kids [ " + kidsRef + "] /Count " + pages.size() + " >>\nendobj\n")
                .getBytes(StandardCharsets.US_ASCII));
        objects.add("3 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>\nendobj\n"
                .getBytes(StandardCharsets.US_ASCII));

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

    static String formatMoney(BigDecimal val) {
        BigDecimal safe = val != null ? val : BigDecimal.ZERO;
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.US);
        nf.setMinimumFractionDigits(2);
        nf.setMaximumFractionDigits(2);
        return nf.format(safe);
    }

    static String pdfEscape(String value) {
        return value.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
    }

    static String safeAscii(String value) {
        if (value == null) return "";
        return value.replaceAll("[^\\x20-\\x7E]", "?");
    }

    static String truncate(String value, int max) {
        if (value.length() <= max) return value;
        return value.substring(0, max - 3) + "...";
    }
}
