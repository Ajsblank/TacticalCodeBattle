package com.asap.server.service;

import com.asap.server.repository.FullLeagueMatchRepository;
import com.asap.server.repository.SwissMatchRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.asap.server.global.type.QueueStatus;
import com.asap.server.repository.ContestMatchRepository;

import lombok.RequiredArgsConstructor;

import java.util.List;

@Service
@RequiredArgsConstructor
public class MatchQueueStatusService {
    private final ContestMatchRepository matchRepository;
    private final SwissMatchRepository swissMatchRepository;
    private final FullLeagueMatchRepository fullLeagueMatchRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markQueued(Long matchId) {
        if (matchRepository.updatePendingStatus(matchId, QueueStatus.PENDING, QueueStatus.QUEUED) != 1) {
            throw new IllegalStateException("PENDING 상태의 매치를 찾을 수 없습니다: " + matchId);
        }
    }
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markQueued(List<Long> matchIds) {
        if (matchRepository.updatePendingStatus(matchIds, QueueStatus.PENDING, QueueStatus.QUEUED) != matchIds.size()) {
            throw new IllegalStateException("PENDING 상태의 매치를 찾을 수 없습니다: " + matchIds);
        }
    }
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markSwissMatchQueued(Long roundId) {
        swissMatchRepository.updateQueueStatus(roundId, QueueStatus.PENDING, QueueStatus.QUEUED); // @Modifying update 쿼리
    }
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFullMatchQueued(Long contestId) {
        fullLeagueMatchRepository.updateStatusByContestIdAndStatus(
                contestId, QueueStatus.PENDING, QueueStatus.QUEUED);
    }
}
