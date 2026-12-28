package com.asap.server.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.asap.server.domain.ContestParticipant;

public interface ContestParticipantRepository extends JpaRepository<ContestParticipant, Long> {

    boolean existsByUserIdAndContestId(Long userId, Long contestId);

    long countByContestId(Long contestId);

    Optional<ContestParticipant> findByUserIdAndContestId(Long userId, Long contestId);

    Page<ContestParticipant> findAllByContestId(Long contestId, Pageable pageable);
    List<ContestParticipant> findAllByContestId(Long contestId);
    List<ContestParticipant> findByContestId(Long contestId);

    List<ContestParticipant> findByContestIdAndSubmissionIsNotNull(Long contestId);

    ContestParticipant findByContestIdAndUserId(Long contestId, Long userId);

    @Query("select distinct p.contest.id from ContestParticipant p where p.user.id = :userId order by p.contest.id desc")
    List<Long> findContestIdsByUserId(@Param("userId") Long userId);
}
