package com.asap.server.service;

import com.asap.server.repository.ContestSwissRoundRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.asap.server.global.type.QueueStatus;
import com.asap.server.repository.CodeBattleMatchRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MatchQueueStatusService {
    private final CodeBattleMatchRepository matchRepository;
    private final ContestSwissRoundRepository swissRoundRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markQueued(Long matchId) {
        if (matchRepository.updatePendingStatus(matchId, QueueStatus.PENDING, QueueStatus.QUEUED) != 1) {
            throw new IllegalStateException("PENDING 상태의 매치를 찾을 수 없습니다: " + matchId);
        }
    }
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markSwissQueued(Long roundId) {
        swissRoundRepository.updateQueueStatus(roundId, QueueStatus.QUEUED); // @Modifying update 쿼리
    }
}
