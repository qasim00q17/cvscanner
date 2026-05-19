package cvscanner.batch;

import cvscanner.entity.BatchJobRecord;
import cvscanner.entity.Candidate;
import cvscanner.repository.BatchJobRecordRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.*;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.launch.support.RunIdIncrementer;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.core.step.skip.SkipPolicy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class CvBatchConfig {

    private final JobRepository jobRepository;
    private final PlatformTransactionManager transactionManager;
    private final CvItemProcessor cvItemProcessor;
    private final CvItemWriter cvItemWriter;
    private final BatchJobRecordRepository batchJobRecordRepository;

    private static final ThreadLocal<List<Path>> CV_FILES_HOLDER = new ThreadLocal<>();

    public static void setCvFiles(List<Path> files) {
        CV_FILES_HOLDER.set(files);
    }

    public static void clearCvFiles() {
        CV_FILES_HOLDER.remove();
    }

    @Bean("cvProcessingJob")
    public Job cvProcessingJob() {
        return new JobBuilder("cvProcessingJob", jobRepository)
                .incrementer(new RunIdIncrementer())
                .listener(jobExecutionListener())
                .start(cvProcessingStep())
                .build();
    }

    @Bean
    public Step cvProcessingStep() {
        return new StepBuilder("cvProcessingStep", jobRepository)
                .<Path, Candidate>chunk(10, transactionManager)
                .reader(cvItemReader())
                .processor(cvItemProcessor)
                .writer(cvItemWriter)
                .faultTolerant()
                .skipPolicy(cvSkipPolicy())
                .retryLimit(3)
                .retry(Exception.class)
                .build();
    }

    @Bean
    @StepScope
    public CvItemReader cvItemReader() {
        List<Path> cvFiles = CV_FILES_HOLDER.get();
        if (cvFiles == null || cvFiles.isEmpty()) {
            log.warn("CvItemReader: No CV files found in holder. Reader will return empty.");
            return new CvItemReader(List.of());
        }
        log.info("CvItemReader initialized with {} files from holder", cvFiles.size());
        return new CvItemReader(cvFiles);
    }

    @Bean
    public SkipPolicy cvSkipPolicy() {
        return (Throwable t, long skipCount) -> {
            if (t instanceof OutOfMemoryError || t instanceof StackOverflowError) {
                log.error("Critical JVM error, cannot skip: {}", t.getMessage());
                return false;
            }
            if (skipCount < 100) {
                log.warn("Skipping item (skip #{}/100): {}", skipCount + 1, t.getMessage());
                return true;
            }
            log.error("Skip limit reached ({}), stopping the job", skipCount);
            return false;
        };
    }

    @Bean
    public JobExecutionListener jobExecutionListener() {
        return new JobExecutionListener() {

            @Override
            public void beforeJob(JobExecution jobExecution) {
                Long batchJobId = jobExecution.getJobParameters().getLong("batchJobId");
                log.info("Batch job started. batchJobId={}, springJobId={}",
                        batchJobId, jobExecution.getJobId());

                batchJobRecordRepository.findById(batchJobId).ifPresent(record -> {
                    record.setStatus(BatchJobRecord.JobStatus.RUNNING);
                    record.setSpringBatchJobId(jobExecution.getJobId());
                    batchJobRecordRepository.save(record);
                });
            }

            @Override
            public void afterJob(JobExecution jobExecution) {
                Long batchJobId = jobExecution.getJobParameters().getLong("batchJobId");

                BatchJobRecord.JobStatus finalStatus =
                        jobExecution.getStatus() == BatchStatus.COMPLETED
                                ? BatchJobRecord.JobStatus.COMPLETED
                                : BatchJobRecord.JobStatus.FAILED;

                log.info("Batch job finished. batchJobId={}, status={}", batchJobId, finalStatus);

                clearCvFiles();

                batchJobRecordRepository.findById(batchJobId).ifPresent(record -> {
                    record.setStatus(finalStatus);
                    record.setCompletedAt(LocalDateTime.now());

                    if (record.getStartedAt() != null) {
                        long durationSeconds = java.time.Duration.between(
                                record.getStartedAt(), record.getCompletedAt()
                        ).getSeconds();
                        record.setDurationSeconds(durationSeconds);
                    }

                    jobExecution.getStepExecutions().forEach(stepExecution -> {
                        record.setProcessedCount((int) stepExecution.getWriteCount());
                        record.setFailedCount((int) stepExecution.getSkipCount());
                    });

                    if (!jobExecution.getAllFailureExceptions().isEmpty()) {
                        String errorMsg = jobExecution.getAllFailureExceptions().get(0).getMessage();
                        record.setErrorMessage(errorMsg);
                    }

                    batchJobRecordRepository.save(record);
                });
            }
        };
    }
}