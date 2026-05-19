package cvscanner.repository;

import cvscanner.entity.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByUsername(String username);

    Optional<AppUser> findByEmail(String email);


    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    @Modifying
    @Transactional
    @Query("UPDATE AppUser u SET u.failedLoginAttempts = u.failedLoginAttempts + 1 WHERE u.username = :username")
    void incrementFailedAttempts(@Param("username") String username);

    @Modifying
    @Transactional
    @Query("UPDATE AppUser u SET u.failedLoginAttempts = 0, u.lastLoginAt = CURRENT_TIMESTAMP WHERE u.username = :username")
    void resetFailedAttempts(@Param("username") String username);


    @Modifying
    @Transactional
    @Query("UPDATE AppUser u SET u.accountNonLocked = false WHERE u.username = :username")
    void lockAccount(@Param("username") String username);
}