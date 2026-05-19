package cvscanner.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "batch_job_records")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BatchJobRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_name", nullable = false)
    private String jobName;

    @Column(name = "spring_batch_job_id")
    private Long springBatchJobId;

    @Column(name = "zip_file_name")
    private String zipFileName;

    @Column(name = "status", nullable = false)
    @Enumerated(EnumType.STRING)
    private JobStatus status;

    @Column(name = "total_files")
    private Integer totalFiles;

    @Column(name = "processed_count")
    private Integer processedCount;

    @Column(name = "failed_count")
    private Integer failedCount;

    @Column(name = "skipped_count")
    private Integer skippedCount;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "duration_seconds")
    private Long durationSeconds;

    @Column(name = "notification_sent")
    private Boolean notificationSent = false;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        if (notificationSent == null) notificationSent = false;
    }

    public enum JobStatus {
        STARTED,
        RUNNING,
        COMPLETED,
        FAILED
    }
}
