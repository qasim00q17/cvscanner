package cvscanner.batch;

import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.item.ItemReader;
import org.springframework.batch.item.NonTransientResourceException;
import org.springframework.batch.item.ParseException;
import org.springframework.batch.item.UnexpectedInputException;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
public class CvItemReader implements ItemReader<Path> {

    private final List<Path> cvFiles;

    private final AtomicInteger currentIndex = new AtomicInteger(0);

    public CvItemReader(List<Path> cvFiles) {
        this.cvFiles = cvFiles;
        log.info("CvItemReader initialized with {} files", cvFiles.size());
    }

    @Override
    public Path read() throws Exception,
            UnexpectedInputException, ParseException, NonTransientResourceException {

        int index = currentIndex.getAndIncrement();

        if (index >= cvFiles.size()) {
            log.debug("CvItemReader: All files have been read. Total: {}", cvFiles.size());
            return null;
        }

        Path file = cvFiles.get(index);
        log.debug("Reading file [{}/{}]: {}", index + 1, cvFiles.size(), file.getFileName());

        return file;
    }

    public int getReadCount() {
        return Math.min(currentIndex.get(), cvFiles.size());
    }

    public int getTotalCount() {
        return cvFiles.size();
    }
}
