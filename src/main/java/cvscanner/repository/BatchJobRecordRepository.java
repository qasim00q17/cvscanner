package cvscanner.repository;

import cvscanner.entity.BatchJobRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BatchJobRecordRepository extends JpaRepository<BatchJobRecord, Long> {

    Optional<BatchJobRecord> findBySpringBatchJobId(Long springBatchJobId);

    List<BatchJobRecord> findByStatus(BatchJobRecord.JobStatus status);

    @Query("SELECT r FROM BatchJobRecord r ORDER BY r.id DESC LIMIT 10")
    List<BatchJobRecord> findLatestJobs();

    List<BatchJobRecord> findByStatusAndNotificationSent(
            BatchJobRecord.JobStatus status,
            Boolean notificationSent
    );
}