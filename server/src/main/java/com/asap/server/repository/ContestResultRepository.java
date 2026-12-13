package com.asap.server.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.asap.server.domain.ContestResult;

public interface ContestResultRepository extends JpaRepository<ContestResult, Long> {
  Optional<ContestResult> findBySession_Id(Long sessionId);
}
