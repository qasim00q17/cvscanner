package cvscanner.config;

import cvscanner.entity.AppUser;
import cvscanner.repository.AppUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        createDefaultAdminIfNotExists();
        createDefaultHrUserIfNotExists();
    }

    private void createDefaultAdminIfNotExists() {
        if (appUserRepository.existsByUsername("admin")) {
            log.debug("Default admin user already exists, skipping creation");
            return;
        }

        AppUser adminUser = AppUser.builder()
                .username("admin")
                .password(passwordEncoder.encode("admin123"))
                .email("admin@cvscanner.com")
                .fullName("System Administrator")
                .role(AppUser.UserRole.ADMIN)
                .enabled(true)
                .accountNonLocked(true)
                .build();

        appUserRepository.save(adminUser);
        log.info("✅ Default ADMIN user created. Username: admin | Password: admin123");
        log.warn("⚠️  CHANGE THE DEFAULT ADMIN PASSWORD IN PRODUCTION!");
    }

    private void createDefaultHrUserIfNotExists() {
        if (appUserRepository.existsByUsername("hr_user")) {
            log.debug("Default HR user already exists, skipping creation");
            return;
        }

        AppUser hrUser = AppUser.builder()
                .username("hr_user")
                .password(passwordEncoder.encode("hr123456"))
                .email("hr@cvscanner.com")
                .fullName("HR Manager")
                .role(AppUser.UserRole.HR)
                .enabled(true)
                .accountNonLocked(true)
                .build();

        appUserRepository.save(hrUser);
        log.info("✅ Default HR user created. Username: hr_user | Password: hr123456");
    }
}