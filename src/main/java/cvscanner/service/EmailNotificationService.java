package cvscanner.service;

import cvscanner.config.CvScannerProperties;
import cvscanner.entity.BatchJobRecord;
import cvscanner.repository.BatchJobRecordRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailNotificationService {

    private final JavaMailSender mailSender;

    private final CvScannerProperties cvScannerProperties;

    private final BatchJobRecordRepository batchJobRecordRepository;

    @Async
    public void sendJobCompletionNotification(BatchJobRecord jobRecord) {

        if (!cvScannerProperties.getNotification().isEnabled()) {
            log.debug("Email notification is disabled. Skipping for job ID: {}", jobRecord.getId());
            return;
        }

        if (Boolean.TRUE.equals(jobRecord.getNotificationSent())) {
            log.debug("Notification already sent for job ID: {}", jobRecord.getId());
            return;
        }

        try {
            String subject = buildSubject(jobRecord);
            String body    = buildBody(jobRecord);
            String hrEmail = cvScannerProperties.getNotification().getHrEmail();

            sendEmail(hrEmail, subject, body);

            jobRecord.setNotificationSent(true);
            batchJobRecordRepository.save(jobRecord);

            log.info("Job completion email sent to: {} for job ID: {}", hrEmail, jobRecord.getId());

        } catch (MailException e) {
            log.error("Failed to send email notification for job ID: {}. Error: {}",
                    jobRecord.getId(), e.getMessage());
        }
    }

    @Async
    public void sendJobFailureAlert(BatchJobRecord jobRecord, String errorDetails) {

        if (!cvScannerProperties.getNotification().isEnabled()) {
            return;
        }

        try {
            String hrEmail = cvScannerProperties.getNotification().getHrEmail();
            String subject = "⚠️ CVScanner CRITICAL: Batch Job Failed — " + jobRecord.getZipFileName();
            String body = String.format("""
                    CRITICAL ALERT — CVScanner Batch Job Failed
                    ============================================
                    
                    Job ID      : %d
                    ZIP File    : %s
                    Started At  : %s
                    Failed At   : %s
                    
                    Error Details:
                    %s
                    
                    Please check the application logs for more information.
                    Log file: logs/cvscanner.log
                    
                    — CVScanner System
                    """,
                    jobRecord.getId(),
                    jobRecord.getZipFileName(),
                    jobRecord.getStartedAt(),
                    jobRecord.getCompletedAt(),
                    errorDetails
            );

            sendEmail(hrEmail, subject, body);
            log.warn("Job failure alert sent to: {} for job ID: {}", hrEmail, jobRecord.getId());

        } catch (MailException e) {
            log.error("Failed to send failure alert email. Error: {}", e.getMessage());
        }
    }

    @Async
    public void sendPendingNotifications() {
        List<BatchJobRecord> pendingJobs = batchJobRecordRepository
                .findByStatusAndNotificationSent(
                        BatchJobRecord.JobStatus.COMPLETED,
                        false
                );

        if (pendingJobs.isEmpty()) {
            log.debug("No pending email notifications found");
            return;
        }

        log.info("Found {} jobs with pending notifications", pendingJobs.size());
        pendingJobs.forEach(this::sendJobCompletionNotification);
    }

    private void sendEmail(String to, String subject, String text) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(cvScannerProperties.getNotification().getHrEmail());
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        mailSender.send(message);
    }

    private String buildSubject(BatchJobRecord jobRecord) {
        String status = jobRecord.getStatus() == BatchJobRecord.JobStatus.COMPLETED
                ? "✅ Completed" : "⚠️ Completed with errors";

        return String.format("CVScanner Job %s — %s (%d files processed)",
                status,
                jobRecord.getZipFileName(),
                jobRecord.getProcessedCount() != null ? jobRecord.getProcessedCount() : 0
        );
    }

    private String buildBody(BatchJobRecord jobRecord) {
        int processed = jobRecord.getProcessedCount() != null ? jobRecord.getProcessedCount() : 0;
        int failed    = jobRecord.getFailedCount()    != null ? jobRecord.getFailedCount()    : 0;
        int total     = jobRecord.getTotalFiles()     != null ? jobRecord.getTotalFiles()     : 0;

        double successRate = total > 0 ? (double) processed / total * 100 : 0;

        return String.format("""
                CVScanner — Batch Processing Report
                =====================================
                
                Job Summary:
                  Job ID         : %d
                  ZIP File       : %s
                  Status         : %s
                  
                Statistics:
                  Total Files    : %d
                  Processed      : %d
                  Failed         : %d
                  Success Rate   : %.1f%%
                  Duration       : %s seconds
                  
                Timeline:
                  Started At     : %s
                  Completed At   : %s
                
                %s
                
                You can view detailed results at:
                  GET /api/candidates?batchJobId=%d
                  GET /api/jobs/%d/statistics
                  GET /api/candidates/export/csv
                
                — CVScanner System
                """,
                jobRecord.getId(),
                jobRecord.getZipFileName(),
                jobRecord.getStatus(),
                total,
                processed,
                failed,
                successRate,
                jobRecord.getDurationSeconds() != null ? jobRecord.getDurationSeconds() : "N/A",
                jobRecord.getStartedAt()    != null ? jobRecord.getStartedAt().toString()    : "N/A",
                jobRecord.getCompletedAt()  != null ? jobRecord.getCompletedAt().toString()  : "N/A",
                failed > 0
                        ? "Some files failed to process. Check /api/jobs/" + jobRecord.getId() + "/statistics for details."
                        : "All files processed successfully.",
                jobRecord.getId(),
                jobRecord.getId(),
                jobRecord.getId()
        );
    }
}