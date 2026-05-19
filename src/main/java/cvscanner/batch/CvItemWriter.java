package cvscanner.batch;

import cvscanner.entity.Candidate;
import cvscanner.repository.CandidateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.item.Chunk;
import org.springframework.batch.item.ItemWriter;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class CvItemWriter implements ItemWriter<Candidate> {

    private final CandidateRepository candidateRepository;

    @Override
    public void write(Chunk<? extends Candidate> chunk) {
        var candidates = chunk.getItems();

        log.info("Writing chunk of {} candidates to database", candidates.size());

        long processedCount = candidates.stream()
                .filter(c -> c.getStatus() == Candidate.ProcessingStatus.PROCESSED)
                .count();
        long failedCount = candidates.stream()
                .filter(c -> c.getStatus() == Candidate.ProcessingStatus.FAILED)
                .count();

        candidateRepository.saveAll(candidates);

        log.info("Chunk written successfully. Processed: {}, Failed: {}",
                processedCount, failedCount);
    }
}