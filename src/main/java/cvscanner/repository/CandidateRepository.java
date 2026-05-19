package cvscanner.repository;

import cvscanner.entity.Candidate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CandidateRepository extends JpaRepository<Candidate, Long> {

    Optional<Candidate> findByFileName(String fileName);


    List<Candidate> findByBatchJobId(Long batchJobId);

    List<Candidate> findByStatus(Candidate.ProcessingStatus status);

    @Query("""
            SELECT c FROM Candidate c
            WHERE (:skill IS NULL OR LOWER(c.skills) LIKE LOWER(CONCAT('%', :skill, '%')))
              AND (:minExperience IS NULL OR c.yearsOfExperience >= :minExperience)
              AND (:location IS NULL OR LOWER(c.preferredLocation) LIKE LOWER(CONCAT('%', :location, '%')))
              AND c.status = 'PROCESSED'
            """)
    List<Candidate> findByFilters(
            @Param("skill") String skill,
            @Param("minExperience") Integer minExperience,
            @Param("location") String location
    );

    @Query("""
            SELECT c.status, COUNT(c)
            FROM Candidate c
            WHERE c.batchJobId = :jobId
            GROUP BY c.status
            """)
    List<Object[]> countByStatusForJob(@Param("jobId") Long jobId);

    @Query("""
            SELECT COUNT(c) FROM Candidate c
            WHERE LOWER(c.skills) LIKE LOWER(CONCAT('%', :skill, '%'))
            AND c.status = 'PROCESSED'
            """)
    Long countBySkill(@Param("skill") String skill);
}
