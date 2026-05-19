package cvscanner.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "cvscanner")
public class CvScannerProperties {

    private Upload upload = new Upload();
    private Batch batch = new Batch();
    private Notification notification = new Notification();
    private Security security = new Security();

    @Getter
    @Setter
    public static class Upload {
        private String tempDir = "uploads/temp";
    }

    @Getter
    @Setter
    public static class Batch {
        private int chunkSize = 10;

        private int skipLimit = 100;
    }

    @Getter
    @Setter
    public static class Notification {
        private boolean enabled = false;

        private String hrEmail = "hr@company.com";
    }

    @Getter
    @Setter
    public static class Security {
        private Jwt jwt = new Jwt();

        @Getter
        @Setter
        public static class Jwt {
            private String secret;

            private long expiration = 86400000L;
        }
    }
}
