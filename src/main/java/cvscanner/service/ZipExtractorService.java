package cvscanner.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Slf4j
@Service
public class ZipExtractorService {

    @Value("${cvscanner.upload.temp-dir:uploads/temp}")
    private String tempDir;

    private static final long MAX_FILE_SIZE = 500L * 1024 * 1024;

    public List<Path> extractZip(MultipartFile zipFile) throws IOException {

        String sessionId = UUID.randomUUID().toString();
        Path sessionDir = Paths.get(tempDir, sessionId);
        Files.createDirectories(sessionDir);

        log.info("Starting ZIP extraction. Session: {}, File: {}, Size: {} bytes",
                sessionId, zipFile.getOriginalFilename(), zipFile.getSize());

        List<Path> extractedFiles = new ArrayList<>();

        try (ZipInputStream zipInputStream = new ZipInputStream(zipFile.getInputStream())) {

            ZipEntry entry;

            while ((entry = zipInputStream.getNextEntry()) != null) {

                if (entry.isDirectory()) {
                    log.debug("Skipping directory entry: {}", entry.getName());
                    continue;
                }

                if (!isSupportedCvFormat(entry.getName())) {
                    log.debug("Skipping unsupported file format: {}", entry.getName());
                    continue;
                }

                Path targetPath = sessionDir.resolve(sanitizeFileName(entry.getName())).normalize();
                if (!targetPath.startsWith(sessionDir)) {
                    log.warn("ZIP Slip attack attempt detected! Entry: {}", entry.getName());
                    continue;
                }

                Files.createDirectories(targetPath.getParent());

                writeToDisk(zipInputStream, targetPath);

                extractedFiles.add(targetPath);
                log.debug("Extracted: {}", targetPath.getFileName());

                zipInputStream.closeEntry();
            }
        }

        log.info("ZIP extraction completed. Session: {}, Extracted {} CV files", sessionId, extractedFiles.size());
        return extractedFiles;
    }

    private boolean isSupportedCvFormat(String fileName) {
        String lowerName = fileName.toLowerCase();
        return lowerName.endsWith(".pdf")
                || lowerName.endsWith(".docx")
                || lowerName.endsWith(".doc");
    }

    private String sanitizeFileName(String fileName) {
        return Paths.get(fileName).getFileName().toString();
    }

    private void writeToDisk(ZipInputStream zipInputStream, Path targetPath) throws IOException {
        byte[] buffer = new byte[8192];
        int bytesRead;
        long totalBytes = 0;

        try (FileOutputStream fileOutputStream = new FileOutputStream(targetPath.toFile())) {
            while ((bytesRead = zipInputStream.read(buffer)) != -1) {
                totalBytes += bytesRead;

                if (totalBytes > MAX_FILE_SIZE) {
                    throw new IOException("File too large after decompression: " + targetPath.getFileName());
                }

                fileOutputStream.write(buffer, 0, bytesRead);
            }
        }
    }

    public void cleanupSession(Path sessionDir) {
        try {
            if (Files.exists(sessionDir)) {
                Files.walk(sessionDir)
                        .sorted(java.util.Comparator.reverseOrder())
                        .map(Path::toFile)
                        .forEach(File::delete);
                log.info("Cleaned up temp directory: {}", sessionDir);
            }
        } catch (IOException e) {
            log.warn("Failed to cleanup temp directory: {}. Error: {}", sessionDir, e.getMessage());
        }
    }
}