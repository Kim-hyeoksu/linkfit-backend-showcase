package com.linkfit.linkfit_web.matching.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TrainerTraineeMatchingRepository extends JpaRepository<TrainerTraineeMatching, Long> {

    @Query("SELECT m FROM TrainerTraineeMatching m JOIN FETCH m.trainee WHERE m.trainer.id = :trainerId AND m.status = :status")
    List<TrainerTraineeMatching> findAllByTrainerIdAndStatus(@Param("trainerId") Long trainerId, @Param("status") MatchingStatus status);

    @Query("SELECT m FROM TrainerTraineeMatching m JOIN FETCH m.trainer WHERE m.trainee.id = :traineeId AND m.status = :status")
    List<TrainerTraineeMatching> findAllByTraineeIdAndStatus(@Param("traineeId") Long traineeId, @Param("status") MatchingStatus status);

    Optional<TrainerTraineeMatching> findByTrainerIdAndTraineeIdAndStatus(Long trainerId, Long traineeId, MatchingStatus status);

    Optional<TrainerTraineeMatching> findFirstByTrainerIdAndTraineeIdOrderByCreatedAtDesc(Long trainerId, Long traineeId);

    List<TrainerTraineeMatching> findAllByTrainerId(Long trainerId);

    List<TrainerTraineeMatching> findAllByTraineeId(Long traineeId);

    boolean existsByTrainerIdAndTraineeIdAndStatus(Long trainerId, Long traineeId, MatchingStatus status);
}
