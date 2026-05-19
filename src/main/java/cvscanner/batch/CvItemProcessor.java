package cvscanner.batch;

import cvscanner.entity.Candidate;
import cvscanner.service.CvParserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.tika.exception.TikaException;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.annotation.BeforeStep;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Path;

@Slf4j
@Component
@RequiredArgsConstructor
public class CvItemProcessor implements ItemProcessor<Path, Candidate> {

    private final CvParserService cvParserService;

    private Long batchJobId;

    @BeforeStep
    public void beforeStep(StepExecution stepExecution) {
        this.batchJobId = stepExecution.getJobParameters().getLong("batchJobId");
        log.info("CvItemProcessor initialized for batch job ID: {}", batchJobId);
    }

    @Override
    public Candidate process(Path filePath) {
        String fileName = filePath.getFileName().toString();
        log.info("Processing CV file: {}", fileName);

        try {
            String rawText = cvParserService.extractText(filePath);

            if (rawText == null || rawText.isBlank()) {
                log.warn("Empty text extracted from file: {}", fileName);
                return buildFailedCandidate(fileName, "No readable text found in the document");
            }

            Candidate candidate = cvParserService.parseCandidate(rawText, fileName);

            candidate.setBatchJobId(batchJobId);

            log.info("Successfully processed: {} | Name: {} | Skills: {} | Experience: {} years",
                    fileName,
                    candidate.getFullName(),
                    candidate.getSkills(),
                    candidate.getYearsOfExperience());

            return candidate;

        } catch (IOException e) {
            log.error("IO error while reading file: {}. Error: {}", fileName, e.getMessage());
            return buildFailedCandidate(fileName, "IO Error: " + e.getMessage());

        } catch (TikaException e) {
            log.error("Tika parsing error for file: {}. Error: {}", fileName, e.getMessage());
            return buildFailedCandidate(fileName, "Parse Error: " + e.getMessage());

        } catch (Exception e) {
            log.error("Unexpected error processing file: {}. Error: {}", fileName, e.getMessage(), e);
            return buildFailedCandidate(fileName, "Unexpected Error: " + e.getMessage());
        }
    }

    private Candidate buildFailedCandidate(String fileName, String errorMessage) {
        return Candidate.builder()
                .fileName(fileName)
                .status(Candidate.ProcessingStatus.FAILED)
                .errorMessage(errorMessage)
                .batchJobId(batchJobId)
                .build();
    }
}