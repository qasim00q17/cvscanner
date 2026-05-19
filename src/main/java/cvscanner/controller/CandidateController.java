package cvscanner.controller;

import cvscanner.entity.Candidate;
import cvscanner.repository.CandidateRepository;
import cvscanner.service.ExportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/candidates")
@RequiredArgsConstructor
@Tag(name = "Candidates", description = "APIs for searching and exporting candidate data")
public class CandidateController {

    private final CandidateRepository candidateRepository;
    private final ExportService exportService;

    @GetMapping
    @Operation(
            summary = "Search candidates with filters",
            description = "Filter candidates by skill, minimum years of experience, and preferred location. " +
                    "All filters are optional and can be combined. Example: ?skill=Java&minExperience=3&location=Remote"
    )
    public ResponseEntity<Map<String, Object>> getCandidates(
            @Parameter(description = "Filter by skill (e.g., Java, Python, React)")
            @RequestParam(required = false) String skill,

            @Parameter(description = "Minimum years of experience")
            @RequestParam(required = false) Integer minExperience,

            @Parameter(description = "Preferred work location (e.g., Remote, Berlin)")
            @RequestParam(required = false) String location
    ) {
        log.info("Candidate search - skill: {}, minExp: {}, location: {}", skill, minExperience, location);

        List<Candidate> candidates = candidateRepository.findByFilters(skill, minExperience, location);

        return ResponseEntity.ok(Map.of(
                "totalFound", candidates.size(),
                "filters", Map.of(
                        "skill", skill != null ? skill : "any",
                        "minExperience", minExperience != null ? minExperience : "any",
                        "location", location != null ? location : "any"
                ),
                "candidates", candidates
        ));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a candidate by ID")
    public ResponseEntity<Candidate> getCandidateById(@PathVariable Long id) {
        return candidateRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/export/csv")
    @Operation(
            summary = "Export all candidates as CSV",
            description = "Downloads all successfully processed candidates as a CSV file"
    )
    public ResponseEntity<byte[]> exportCsv() throws IOException {
        log.info("Exporting candidates as CSV");

        byte[] csvData = exportService.exportToCsv();

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"candidates.csv\"")
                .body(csvData);
    }

    @GetMapping("/export/excel")
    @Operation(
            summary = "Export all candidates as Excel",
            description = "Downloads all successfully processed candidates as an Excel (.xlsx) file"
    )
    public ResponseEntity<byte[]> exportExcel() throws IOException {
        log.info("Exporting candidates as Excel");

        byte[] excelData = exportService.exportToExcel();

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"candidates.xlsx\"")
                .body(excelData);
    }

    @GetMapping("/stats")
    @Operation(
            summary = "Get overall candidate statistics",
            description = "Returns counts by status and top skills across all processed CVs"
    )
    public ResponseEntity<Map<String, Object>> getStats() {
        long totalProcessed = candidateRepository.findByStatus(Candidate.ProcessingStatus.PROCESSED).size();
        long totalFailed = candidateRepository.findByStatus(Candidate.ProcessingStatus.FAILED).size();
        long totalAll = candidateRepository.count();

        Map<String, Long> skillCounts = new java.util.LinkedHashMap<>();
        List<String> skills = List.of("Java", "Python", "JavaScript", "Spring Boot", "React",
                "Docker", "AWS", "PostgreSQL", "Angular", "Kubernetes");
        for (String skill : skills) {
            Long count = candidateRepository.countBySkill(skill);
            skillCounts.put(skill, count);
        }

        return ResponseEntity.ok(Map.of(
                "totalCandidates", totalAll,
                "processedSuccessfully", totalProcessed,
                "failedProcessing", totalFailed,
                "successRate", totalAll > 0
                        ? String.format("%.1f%%", (double) totalProcessed / totalAll * 100)
                        : "0%",
                "skillDistribution", skillCounts
        ));
    }
}
