package cvscanner.service;

import cvscanner.entity.Candidate;
import cvscanner.repository.CandidateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExportService {

    private final CandidateRepository candidateRepository;

    private static final String[] CSV_HEADERS = {
            "ID", "Full Name", "Email", "Phone", "Skills",
            "Years of Experience", "Preferred Location", "Job Type",
            "Status", "File Name", "Batch Job ID", "Created At"
    };

    public byte[] exportToCsv() throws IOException {
        List<Candidate> candidates = candidateRepository.findByStatus(Candidate.ProcessingStatus.PROCESSED);
        log.info("Exporting {} candidates to CSV", candidates.size());

        StringWriter stringWriter = new StringWriter();

        CSVFormat csvFormat = CSVFormat.DEFAULT.builder()
                .setHeader(CSV_HEADERS)
                .build();

        try (CSVPrinter csvPrinter = new CSVPrinter(stringWriter, csvFormat)) {
            for (Candidate candidate : candidates) {
                csvPrinter.printRecord(
                        candidate.getId(),
                        nullSafe(candidate.getFullName()),
                        nullSafe(candidate.getEmail()),
                        nullSafe(candidate.getPhone()),
                        nullSafe(candidate.getSkills()),
                        candidate.getYearsOfExperience() != null ? candidate.getYearsOfExperience() : "",
                        nullSafe(candidate.getPreferredLocation()),
                        nullSafe(candidate.getJobType()),
                        candidate.getStatus() != null ? candidate.getStatus().name() : "",
                        nullSafe(candidate.getFileName()),
                        candidate.getBatchJobId() != null ? candidate.getBatchJobId() : "",
                        candidate.getCreatedAt() != null ? candidate.getCreatedAt().toString() : ""
                );
            }
        }

        log.info("CSV export completed. {} rows written", candidates.size());
        return stringWriter.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    public byte[] exportToExcel() throws IOException {
        List<Candidate> candidates = candidateRepository.findByStatus(Candidate.ProcessingStatus.PROCESSED);
        log.info("Exporting {} candidates to Excel", candidates.size());

        try (XSSFWorkbook workbook = new XSSFWorkbook()) {

            Sheet sheet = workbook.createSheet("Candidates");

            CellStyle headerStyle = createHeaderStyle(workbook);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < CSV_HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(CSV_HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowIndex = 1;
            for (Candidate candidate : candidates) {
                Row row = sheet.createRow(rowIndex++);

                createCell(row, 0, candidate.getId() != null ? candidate.getId().toString() : "");
                createCell(row, 1, nullSafe(candidate.getFullName()));
                createCell(row, 2, nullSafe(candidate.getEmail()));
                createCell(row, 3, nullSafe(candidate.getPhone()));
                createCell(row, 4, nullSafe(candidate.getSkills()));
                createCell(row, 5, candidate.getYearsOfExperience() != null
                        ? candidate.getYearsOfExperience().toString() : "");
                createCell(row, 6, nullSafe(candidate.getPreferredLocation()));
                createCell(row, 7, nullSafe(candidate.getJobType()));
                createCell(row, 8, candidate.getStatus() != null ? candidate.getStatus().name() : "");
                createCell(row, 9, nullSafe(candidate.getFileName()));
                createCell(row, 10, candidate.getBatchJobId() != null
                        ? candidate.getBatchJobId().toString() : "");
                createCell(row, 11, candidate.getCreatedAt() != null
                        ? candidate.getCreatedAt().toString() : "");
            }

            for (int i = 0; i < CSV_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            workbook.write(outputStream);

            log.info("Excel export completed. {} rows written", candidates.size());
            return outputStream.toByteArray();
        }
    }

    private CellStyle createHeaderStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();

        Font font = workbook.createFont();
        font.setBold(true);
        font.setFontHeightInPoints((short) 11);
        style.setFont(font);

        style.setFillForegroundColor(IndexedColors.LIGHT_CORNFLOWER_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);

        style.setAlignment(HorizontalAlignment.CENTER);

        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);

        return style;
    }

    private void createCell(Row row, int column, String value) {
        row.createCell(column).setCellValue(value != null ? value : "");
    }

    private String nullSafe(String value) {
        return value != null ? value : "";
    }
}
