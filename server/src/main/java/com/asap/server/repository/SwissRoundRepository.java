package com.asap.server.repository;

import java.util.List;

import com.asap.server.global.type.QueueStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import com.asap.server.domain.SwissRound;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SwissRoundRepository extends JpaRepository<SwissRound, Long> {
    List<SwissRound> findBySessionId(Long sessionId);

    List<SwissRound> findBySessionIdOrderByRoundNumber(Long sessionId);
}