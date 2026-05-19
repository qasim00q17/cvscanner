package cvscanner.controller;

import cvscanner.entity.BatchJobRecord;
import cvscanner.repository.BatchJobRecordRepository;
import cvscanner.repository.CandidateRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/jobs")
@RequiredArgsConstructor
@Tag(name = "Batch Job Monitoring", description = "APIs for tracking batch job status and statistics")
public class BatchStatusController {

    private final BatchJobRecordRepository batchJobRecordRepository;
    private final CandidateRepository candidateRepository;

    @GetMapping("/{id}/status")
    @Operation(
            summary = "Get batch job status",
            description = "Returns the current status and progress of a specific batch job"
    )
    public ResponseEntity<Map<String, Object>> getJobStatus(@PathVariable Long id) {
        log.debug("Getting status for job ID: {}", id);

        return batchJobRecordRepository.findById(id)
                .map(record -> {
                    double progressPercent = 0.0;
                    if (record.getTotalFiles() != null && record.getTotalFiles() > 0) {
                        int processed = (record.getProcessedCount() != null ? record.getProcessedCount() : 0)
                                + (record.getFailedCount() != null ? record.getFailedCount() : 0);
                        progressPercent = (double) processed / record.getTotalFiles() * 100;
                    }

                    Map<String, Object> response = Map.of(
                            "batchJobId", record.getId(),
                            "status", record.getStatus(),
                            "zipFileName", record.getZipFileName() != null ? record.getZipFileName() : "",
                            "totalFiles", record.getTotalFiles() != null ? record.getTotalFiles() : 0,
                            "processedCount", record.getProcessedCount() != null ? record.getProcessedCount() : 0,
                            "failedCount", record.getFailedCount() != null ? record.getFailedCount() : 0,
                            "progressPercent", String.format("%.1f%%", progressPercent),
                            "startedAt", record.getStartedAt() != null ? record.getStartedAt().toString() : "",
                            "completedAt", record.getCompletedAt() != null ? record.getCompletedAt().toString() : "N/A",
                            "durationSeconds", record.getDurationSeconds() != null ? record.getDurationSeconds() : 0
                    );

                    return ResponseEntity.ok(response);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping
    @Operation(
            summary = "List recent batch jobs",
            description = "Returns the 10 most recent batch job records"
    )
    public ResponseEntity<List<BatchJobRecord>> getRecentJobs() {
        List<BatchJobRecord> jobs = batchJobRecordRepository.findLatestJobs();
        return ResponseEntity.ok(jobs);
    }

    @GetMapping("/{id}/statistics")
    @Operation(
            summary = "Get detailed statistics for a batch job",
            description = "Returns candidate counts by status and top skills found in this job"
    )
    public ResponseEntity<Map<String, Object>> getJobStatistics(@PathVariable Long id) {
        log.debug("Getting statistics for job ID: {}", id);

        return batchJobRecordRepository.findById(id)
                .map(record -> {
                    List<Object[]> statusCounts = candidateRepository.countByStatusForJob(id);

                    Map<String, Long> statusMap = new java.util.HashMap<>();
                    for (Object[] row : statusCounts) {
                        statusMap.put(row[0].toString(), (Long) row[1]);
                    }

                    Map<String, Long> skillStats = new java.util.LinkedHashMap<>();
                    List<String> topSkillsToCheck = List.of(
                            "Java", "Python", "JavaScript", "Spring Boot", "React",
                            "Docker", "AWS", "PostgreSQL", "Kubernetes", "TypeScript"
                    );
                    for (String skill : topSkillsToCheck) {
                        Long count = candidateRepository.countBySkill(skill);
                        if (count > 0) skillStats.put(skill, count);
                    }

                    Map<String, Object> response = new java.util.HashMap<>();
                    response.put("batchJobId", id);
                    response.put("jobStatus", record.getStatus());
                    response.put("totalFiles", record.getTotalFiles());
                    response.put("statusBreakdown", statusMap);
                    response.put("durationSeconds", record.getDurationSeconds());
                    response.put("topSkillsFound", skillStats);

                    return ResponseEntity.ok(response);
                })
                .orElse(ResponseEntity.notFound().build());
    }
}
