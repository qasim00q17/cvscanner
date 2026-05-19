package cvscanner.controller;

import cvscanner.batch.CvBatchConfig;
import cvscanner.entity.BatchJobRecord;
import cvscanner.repository.BatchJobRecordRepository;
import cvscanner.service.ZipExtractorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/upload")
@Tag(name = "CV Upload", description = "APIs for uploading ZIP files containing CVs")
public class UploadController {

    private final JobLauncher jobLauncher;
    private final Job cvProcessingJob;
    private final ZipExtractorService zipExtractorService;
    private final BatchJobRecordRepository batchJobRecordRepository;

    public UploadController(
            @Qualifier("asyncJobLauncher") JobLauncher jobLauncher,
            @Qualifier("cvProcessingJob")  Job cvProcessingJob,
            ZipExtractorService zipExtractorService,
            BatchJobRecordRepository batchJobRecordRepository
    ) {
        this.jobLauncher              = jobLauncher;
        this.cvProcessingJob          = cvProcessingJob;
        this.zipExtractorService      = zipExtractorService;
        this.batchJobRecordRepository = batchJobRecordRepository;
    }

    @PostMapping(value = "/zip", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Upload a ZIP file containing CVs",
            description = "Accepts a .zip file with PDF/DOCX CVs and starts a batch processing job. " +
                    "Returns the job ID for tracking progress via GET /api/jobs/{id}/status"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Job started successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid file format or empty file"),
            @ApiResponse(responseCode = "403", description = "Access denied — ADMIN role required"),
            @ApiResponse(responseCode = "500", description = "Internal server error")
    })
    public ResponseEntity<Map<String, Object>> uploadZip(
            @Parameter(description = "ZIP file containing CV documents (PDF/DOCX)")
            @RequestParam("file") MultipartFile file
    ) {
        log.info("Received ZIP upload request. File: {}, Size: {} bytes",
                file.getOriginalFilename(), file.getSize());


        if (file.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Uploaded file is empty"));
        }

        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || !originalFilename.toLowerCase().endsWith(".zip")) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Only .zip files are accepted"));
        }

        if (file.getSize() > 500L * 1024 * 1024) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "File size exceeds 500MB limit"));
        }

        try {
            BatchJobRecord jobRecord = BatchJobRecord.builder()
                    .jobName("cvProcessingJob")
                    .zipFileName(originalFilename)
                    .status(BatchJobRecord.JobStatus.STARTED)
                    .startedAt(LocalDateTime.now())
                    .processedCount(0)
                    .failedCount(0)
                    .skippedCount(0)
                    .build();
            jobRecord = batchJobRecordRepository.save(jobRecord);
            final Long batchJobId = jobRecord.getId();
            log.info("Created BatchJobRecord ID: {}", batchJobId);

            List<Path> cvFiles = zipExtractorService.extractZip(file);

            if (cvFiles.isEmpty()) {
                jobRecord.setStatus(BatchJobRecord.JobStatus.FAILED);
                jobRecord.setErrorMessage("No valid CV files (PDF/DOCX) found in the ZIP");
                jobRecord.setCompletedAt(LocalDateTime.now());
                batchJobRecordRepository.save(jobRecord);
                return ResponseEntity.badRequest()
                        .body(Map.of(
                                "error", "No valid CV files found in ZIP",
                                "batchJobId", batchJobId
                        ));
            }

            jobRecord.setTotalFiles(cvFiles.size());
            batchJobRecordRepository.save(jobRecord);

            CvBatchConfig.setCvFiles(cvFiles);

            JobParameters jobParameters = new JobParametersBuilder()
                    .addLong("batchJobId", batchJobId)
                    .addLong("timestamp", System.currentTimeMillis())
                    .toJobParameters();

            JobExecution jobExecution = jobLauncher.run(cvProcessingJob, jobParameters);

            log.info("Batch job launched. springJobId={}, batchJobId={}, files={}",
                    jobExecution.getJobId(), batchJobId, cvFiles.size());

            return ResponseEntity.accepted()
                    .body(Map.of(
                            "message", "CV processing job started successfully",
                            "batchJobId", batchJobId,
                            "springBatchJobId", jobExecution.getJobId(),
                            "totalFiles", cvFiles.size(),
                            "status", "STARTED",
                            "trackingUrl", "/api/jobs/" + batchJobId + "/status"
                    ));

        } catch (Exception e) {
            CvBatchConfig.clearCvFiles();
            log.error("Failed to start batch job for file: {}. Error: {}", originalFilename, e.getMessage(), e);
            return ResponseEntity.internalServerError()
                    .body(Map.of(
                            "error", "Failed to start processing job",
                            "details", e.getMessage()
                    ));
        }
    }
}