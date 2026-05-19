package cvscanner.controller;

import cvscanner.entity.AppUser;
import cvscanner.repository.AppUserRepository;
import cvscanner.security.JwtService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Login, register and user info endpoints")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    private static final int MAX_FAILED_ATTEMPTS = 5;

    @PostMapping("/login")
    @Operation(
            summary = "Login and get JWT token",
            description = "Authenticate with username and password. Returns a JWT token for subsequent requests."
    )
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        log.info("Login attempt for username: {}", request.getUsername());

        AppUser user = appUserRepository.findByUsername(request.getUsername())
                .orElse(null);

        if (user == null) {
            log.warn("Login failed - user not found: {}", request.getUsername());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid username or password"));
        }

        if (!user.isAccountNonLocked()) {
            log.warn("Login attempt on locked account: {}", request.getUsername());
            return ResponseEntity.status(HttpStatus.LOCKED)
                    .body(Map.of("error", "Account is locked due to too many failed attempts. Contact admin."));
        }

        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            request.getUsername(),
                            request.getPassword()
                    )
            );

            if (user.getFailedLoginAttempts() > 0) {
                appUserRepository.resetFailedAttempts(user.getUsername());
            }

            AppUser authenticatedUser = (AppUser) authentication.getPrincipal();

            String token = jwtService.generateToken(authenticatedUser);

            log.info("Login successful for user: {} with role: {}",
                    authenticatedUser.getUsername(), authenticatedUser.getRole());

            return ResponseEntity.ok(Map.of(
                    "token", token,
                    "tokenType", "Bearer",
                    "username", authenticatedUser.getUsername(),
                    "fullName", authenticatedUser.getFullName(),
                    "role", authenticatedUser.getRole().name(),
                    "expiresIn", 86400000,
                    "message", "Login successful"
            ));

        } catch (BadCredentialsException e) {
            log.warn("Invalid credentials for username: {}", request.getUsername());
            appUserRepository.incrementFailedAttempts(request.getUsername());

            user = appUserRepository.findByUsername(request.getUsername()).orElseThrow();
            if (user.getFailedLoginAttempts() >= MAX_FAILED_ATTEMPTS) {
                appUserRepository.lockAccount(request.getUsername());
                log.warn("Account locked after {} failed attempts: {}",
                        MAX_FAILED_ATTEMPTS, request.getUsername());
                return ResponseEntity.status(HttpStatus.LOCKED)
                        .body(Map.of("error", "Account locked after too many failed attempts"));
            }

            int remainingAttempts = MAX_FAILED_ATTEMPTS - user.getFailedLoginAttempts();
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of(
                            "error", "Invalid username or password",
                            "remainingAttempts", remainingAttempts
                    ));

        } catch (LockedException e) {
            return ResponseEntity.status(HttpStatus.LOCKED)
                    .body(Map.of("error", "Account is locked. Contact administrator."));
        }
    }

    @PostMapping("/register")
    @Operation(
            summary = "Register a new user",
            description = "Create a new system user. In production, restrict this to ADMIN role only."
    )
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest request) {
        log.info("Registration attempt for username: {}", request.getUsername());

        if (appUserRepository.existsByUsername(request.getUsername())) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Username already exists: " + request.getUsername()));
        }

        if (appUserRepository.existsByEmail(request.getEmail())) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Email already in use: " + request.getEmail()));
        }

        String hashedPassword = passwordEncoder.encode(request.getPassword());


        AppUser newUser = AppUser.builder()
                .username(request.getUsername())
                .password(hashedPassword)
                .email(request.getEmail())
                .fullName(request.getFullName())
                .role(request.getRole())
                .enabled(true)
                .accountNonLocked(true)
                .failedLoginAttempts(0)
                .build();

        AppUser savedUser = appUserRepository.save(newUser);
        log.info("New user registered: {} with role: {}", savedUser.getUsername(), savedUser.getRole());

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of(
                        "message", "User registered successfully",
                        "userId", savedUser.getId(),
                        "username", savedUser.getUsername(),
                        "role", savedUser.getRole().name()
                ));
    }

    @GetMapping("/me")
    @Operation(
            summary = "Get current user info",
            description = "Returns info about the currently authenticated user based on their JWT token."
    )
    public ResponseEntity<?> getCurrentUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Not authenticated"));
        }

        AppUser user = (AppUser) authentication.getPrincipal();

        return ResponseEntity.ok(Map.of(
                "userId", user.getId(),
                "username", user.getUsername(),
                "email", user.getEmail(),
                "fullName", user.getFullName(),
                "role", user.getRole().name(),
                "lastLoginAt", user.getLastLoginAt() != null ? user.getLastLoginAt().toString() : "N/A"
        ));
    }

    @Data
    public static class LoginRequest {

        @NotBlank(message = "Username is required")
        private String username;

        @NotBlank(message = "Password is required")
        @Size(min = 6, message = "Password must be at least 6 characters")
        private String password;
    }

    @Data
    public static class RegisterRequest {

        @NotBlank(message = "Username is required")
        @Size(min = 3, max = 50, message = "Username must be between 3 and 50 characters")
        private String username;

        @NotBlank(message = "Password is required")
        @Size(min = 8, message = "Password must be at least 8 characters")
        private String password;

        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email format")
        private String email;

        @NotBlank(message = "Full name is required")
        private String fullName;

        private AppUser.UserRole role = AppUser.UserRole.HR;
    }
}