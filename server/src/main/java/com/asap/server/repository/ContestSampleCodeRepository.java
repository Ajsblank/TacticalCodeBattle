package com.asap.server.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.asap.server.domain.ContestSampleCode;

public interface ContestSampleCodeRepository extends JpaRepository<ContestSampleCode, Long> {
  List<ContestSampleCode> findByContestIdOrderBySampleOrderAsc(Long contestId);

  List<ContestSampleCode> findByContestId(Long contestId);
  void deleteByContestId(Long contestId);
}