package cvscanner.service;

import cvscanner.entity.Candidate;
import lombok.extern.slf4j.Slf4j;
import org.apache.tika.Tika;
import org.apache.tika.exception.TikaException;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class CvParserService {

    private final Tika tika = new Tika();

    private static final List<String> TECH_SKILLS = List.of(
            "Java", "Python", "JavaScript", "TypeScript", "C++", "C#", "Go", "Rust", "Kotlin", "Swift",
            "PHP", "Ruby", "Scala", "R", "MATLAB",

            "Spring Boot", "Spring Batch", "Spring MVC", "Spring Security",
            "React", "Angular", "Vue.js", "Node.js", "Express.js",
            "Django", "Flask", "FastAPI", "Laravel", "Ruby on Rails",
            "Hibernate", "MyBatis", "JPA",

            "PostgreSQL", "MySQL", "Oracle", "SQL Server", "MongoDB", "Redis",
            "Cassandra", "Elasticsearch", "DynamoDB", "SQLite",

            "AWS", "Azure", "GCP", "Google Cloud", "Docker", "Kubernetes",
            "Terraform", "Ansible", "Jenkins", "GitLab CI", "GitHub Actions",
            "CI/CD", "Linux", "Bash",

            "REST API", "GraphQL", "Kafka", "RabbitMQ", "Microservices",
            "Git", "Maven", "Gradle", "Agile", "Scrum", "Jira",
            "Machine Learning", "Deep Learning", "TensorFlow", "PyTorch",
            "Apache Spark", "Hadoop", "Airflow"
    );

    private static final List<String> LOCATION_KEYWORDS = List.of(
            "Remote", "Hybrid", "On-site", "Onsite", "Berlin", "London", "New York",
            "San Francisco", "Amsterdam", "Barcelona", "Toronto", "Dubai", "Baku",
            "Istanbul", "Prague", "Warsaw", "Vienna", "Zurich"
    );

    private static final List<String> JOB_TYPE_KEYWORDS = List.of(
            "Full-time", "Full time", "Part-time", "Part time",
            "Freelance", "Contract", "Internship", "Permanent"
    );

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "[\\w.+-]+@[\\w-]+\\.[a-zA-Z]{2,}",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern PHONE_PATTERN = Pattern.compile(
            "\\+?[\\d\\s().+-]{7,15}",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern EXPERIENCE_PATTERN = Pattern.compile(
            "(\\d+)[+]?\\s*(?:year|yr)s?\\s*(?:of\\s+)?(?:experience|exp)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern NAME_PATTERN = Pattern.compile(
            "(?:full\\s+)?name\\s*:\\s*([A-Z][a-z]+(?:\\s[A-Z][a-z]+)+)",
            Pattern.CASE_INSENSITIVE
    );

    public String extractText(Path filePath) throws IOException, TikaException {
        log.debug("Extracting text from: {}", filePath.getFileName());
        String text = tika.parseToString(filePath.toFile());
        log.debug("Extracted {} characters from: {}", text.length(), filePath.getFileName());
        return text;
    }

    public Candidate parseCandidate(String rawText, String fileName) {
        log.info("Parsing candidate data from file: {}", fileName);

        return Candidate.builder()
                .fileName(fileName)
                .rawText(rawText)
                .fullName(extractName(rawText, fileName))
                .email(extractEmail(rawText))
                .phone(extractPhone(rawText))
                .skills(extractSkills(rawText))
                .yearsOfExperience(extractExperience(rawText))
                .preferredLocation(extractLocation(rawText))
                .jobType(extractJobType(rawText))
                .status(Candidate.ProcessingStatus.PROCESSED)
                .build();
    }

    private String extractName(String text, String fileName) {
        // 1. Regex ilə axtarış
        Matcher matcher = NAME_PATTERN.matcher(text);
        if (matcher.find()) {
            return matcher.group(1).trim();
        }

        return extractNameFromFileName(fileName);
    }

    private String extractNameFromFileName(String fileName) {
        String nameWithoutExt = fileName.replaceAll("\\.[^.]+$", "");
        String cleaned = nameWithoutExt
                .replaceAll("(?i)_?cv_?|_?resume_?", "")
                .replaceAll("[_\\-]+", " ")
                .trim();

        StringBuilder result = new StringBuilder();
        for (String word : cleaned.split("\\s+")) {
            if (!word.isEmpty()) {
                result.append(Character.toUpperCase(word.charAt(0)))
                        .append(word.substring(1).toLowerCase())
                        .append(" ");
            }
        }
        return result.toString().trim();
    }

    private String extractEmail(String text) {
        Matcher matcher = EMAIL_PATTERN.matcher(text);
        if (matcher.find()) {
            return matcher.group().toLowerCase().trim();
        }
        return null;
    }

    private String extractPhone(String text) {
        Matcher matcher = PHONE_PATTERN.matcher(text);
        while (matcher.find()) {
            String phone = matcher.group().trim();
            String digits = phone.replaceAll("[\\s().+-]", "");
            if (digits.length() >= 7 && digits.length() <= 15) {
                return phone;
            }
        }
        return null;
    }

    private String extractSkills(String text) {
        List<String> foundSkills = new ArrayList<>();

        for (String skill : TECH_SKILLS) {
            String regex = "(?i)\\b" + Pattern.quote(skill) + "\\b";
            if (Pattern.compile(regex).matcher(text).find()) {
                foundSkills.add(skill);
            }
        }

        return foundSkills.isEmpty() ? null : String.join(", ", foundSkills);
    }

    private Integer extractExperience(String text) {
        Matcher matcher = EXPERIENCE_PATTERN.matcher(text);
        int maxYears = 0;

        while (matcher.find()) {
            try {
                int years = Integer.parseInt(matcher.group(1));
                if (years > maxYears && years <= 50) {
                    maxYears = years;
                }
            } catch (NumberFormatException e) {
                log.debug("Could not parse experience number: {}", matcher.group(1));
            }
        }

        return maxYears > 0 ? maxYears : null;
    }

    private String extractLocation(String text) {
        String lowerText = text.toLowerCase();

        if (lowerText.contains("remote")) return "Remote";
        if (lowerText.contains("hybrid")) return "Hybrid";

        for (String location : LOCATION_KEYWORDS) {
            if (lowerText.contains(location.toLowerCase())) {
                return location;
            }
        }
        return null;
    }
    private String extractJobType(String text) {
        String lowerText = text.toLowerCase();

        for (String jobType : JOB_TYPE_KEYWORDS) {
            if (lowerText.contains(jobType.toLowerCase())) {
                return jobType;
            }
        }
        return "Full-time";
    }
}
