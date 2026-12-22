package com.asap.server.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.asap.server.global.type.MatchStatus;
import com.asap.server.repository.CodeBattleMatchRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MatchQueueStatusService {
    private final CodeBattleMatchRepository matchRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markQueued(Long matchId) {
        if (matchRepository.updatePendingStatus(matchId, MatchStatus.PENDING, MatchStatus.QUEUED) != 1) {
            throw new IllegalStateException("PENDING 상태의 매치를 찾을 수 없습니다: " + matchId);
        }
    }
}
