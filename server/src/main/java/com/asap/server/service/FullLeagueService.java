package com.asap.server.service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import com.asap.server.domain.*;
import com.asap.server.dto.record.EnqueueMatchRequest;
import com.asap.server.global.type.QueueStatus;
import com.asap.server.global.type.ResultType;
import com.asap.server.repository.FullLeagueMatchRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;
import com.asap.server.global.type.ContestStatus;
import com.asap.server.dto.record.FinalResult;
import com.asap.server.dto.record.Standing;
import com.asap.server.dto.response.CodeBattleMatchResult;
import com.asap.server.dto.response.FinalResultResponse;
import com.asap.server.repository.CodeBattleContestRepository;
import com.asap.server.repository.FullLeagueResultRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;


@Slf4j
@Service
@RequiredArgsConstructor
public class FullLeagueService {
    private final FullLeagueResultRepository fullLeagueResultRepository;
    private final CodeBattleContestRepository contestRepository;
    private final FullLeagueMatchRepository matchRepository;
    private final StringRedisTemplate redisTemplate;
    private final SseService sseService;
    private final LeagueService leagueService;
    private final ObjectMapper objectMapper;
    private static final String CODE_BATTLE_FULL_LEAGUE_QUEUE_KEY = "code_battle_full_league_queue";
    private final CommonService commonService;
    private final MatchQueueStatusService matchQueueStatusService;

    @Transactional
    public void fullLeagueGrading(Long contestId) {
        CodeBattleContest contest = contestRepository.findById(contestId)
                .orElseThrow(() -> new IllegalArgumentException("대회를 찾을 수 없습니다. ID: " + contestId));
        if (contest.getStatus() != ContestStatus.ENDED)
            throw new IllegalArgumentException("대회가 종료되지 않았습니다. ID: " + contestId);

        List<FullLeagueMatch> matches;
        matches = matchRepository.findAllByContestIdAndStatusIn(contestId, List.of(QueueStatus.PENDING, QueueStatus.QUEUED));
        if (matches.isEmpty()) {
            matches = leagueService.createFullLeagueMatches(contest);
        }

        int expected = matches.size();
        List<EnqueueMatchRequest> enqueueRequests = new ArrayList<>();
        for (FullLeagueMatch match : matches) {
            ContestSubmission s1 = match.getUser1Submission();
            ContestSubmission s2 = match.getUser2Submission();
            // 큐에 적재
            EnqueueMatchRequest request = EnqueueMatchRequest.builder()
                    .matchId(match.getId())
                    .timeLimitSec(contest.getTimeLimitSec())
                    .memoryLimitMB(contest.getMemoryLimitMB())
                    .codes(new EnqueueMatchRequest.Codes(
                            contest.getJudgeCode(),
                            s1.getCode(),
                            s2.getCode()
                    ))
                    .languages(new EnqueueMatchRequest.Languages(
                            contest.getJudgeLanguage(),
                            s1.getLanguage(),
                            s2.getLanguage()
                    ))
                    .build();
            enqueueRequests.add(request);
        }
        // 레디스 적재
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                redisTemplate.opsForList().leftPushAll(CODE_BATTLE_FULL_LEAGUE_QUEUE_KEY,
                        enqueueRequests.stream()
                                .map(req -> {
                                    try {
                                        return objectMapper.writeValueAsString(req);
                                    } catch (JsonProcessingException e) {
                                        log.error("[풀리그] contestId={} 매치 적재용 JSON 변환 실패", contestId, e);
                                        throw new RuntimeException(e);
                                    }
                                })
                                .toArray(String[]::new));
                matchQueueStatusService.markFullMatchQueued(contestId);
                log.info("[풀리그] contestId={} 매치 {}개 큐 적재 완료", contestId, expected);
            }
        });
    }

    @Transactional
    // 풀리그 집계 함수
    public void aggregateAndSave(Long contestId) {
        CodeBattleContest contest = contestRepository.findById(contestId)
                .orElseThrow(() -> new RuntimeException("대회를 찾을 수 없습니다. contestId=" + contestId));
        log.info("[풀리그] contestId={} 최종 집계 시작", contestId);

        List<FullLeagueMatch> allMatches = matchRepository.findAllByContestId(contestId);
        List<Standing> standings = leagueService.configStandings(allMatches);

        FinalResult finalResult = new FinalResult(standings.size(), standings);

        // 최종 결과 저장
        FullLeagueResult saved = fullLeagueResultRepository.findByContestId(contestId)
                .orElseGet(() -> FullLeagueResult.of(contestId));
        saved.update(finalResult);
        fullLeagueResultRepository.save(saved);
        log.info("[풀리그] contestId={} 결과 DB 저장 완료", contestId);
        contest.setStatus(ContestStatus.ENDED);
        contestRepository.save(contest);

        // SSE 전송
        try {
            String json = objectMapper.writeValueAsString(finalResult);
            for (Standing standing : standings) {
                Long userId = standing.userId();
                sseService.sendToUser(userId, json, "contest-end");
            }
            log.info("[풀리그] contestId={} SSE 전송 완료", contestId);
        } catch (JsonProcessingException e) {
            log.error("[풀리그] contestId={} SSE 전송용 JSON 변환 실패", contestId, e);
            return;
        }

    }

    @Transactional
    public Long processNormalFullResult(String rawData) throws JsonProcessingException {
        CodeBattleMatchResult result = objectMapper.readValue(rawData, CodeBattleMatchResult.class);
        FullLeagueMatch match = matchRepository.findById(result.getMatchId())
                .orElseThrow(() -> new RuntimeException("매치를 찾을 수 없습니다. 매치 ID: " + result.getMatchId()));
        if (match.getStatus() == QueueStatus.DONE) {
            log.warn("[풀리그] contestId={} matchId={} 이미 처리된 매치 결과입니다.", match.getContest().getId(), match.getId());
            return match.getContest().getId();
        }
        int comp = result.getWinner();
        switch (comp) {
            case 0 -> match.setResult(ResultType.DRAW);
            case 1 -> match.setResult(ResultType.WIN1);
            case 2 -> match.setResult(ResultType.WIN2);
            default -> throw new IllegalArgumentException("아직 미처리된 승자 값: " + comp);
        }
        match.setLog(result.getLog());
        match.setStatus(QueueStatus.DONE);
        FullLeagueMatch saved = matchRepository.save(match);

        sseService.sendToUser(saved.getUser1().getId(), result);
        sseService.sendToUser(saved.getUser2().getId(), result);

        return saved.getContest().getId();
    }

    @Transactional(readOnly = true)
    public FinalResultResponse getFullLeagueResult(Long contestId) {
        CodeBattleContest contest = contestRepository.findById(contestId)
                .orElseThrow(() -> new IllegalArgumentException("해당 ID의 대회를 찾을 수 없습니다: " + contestId));

        if (contest.getStatus() != ContestStatus.ENDED)
            throw new IllegalArgumentException("아직 종료되지 않은 대회입니다.");

        // 결과 조회
        FullLeagueResult result = fullLeagueResultRepository.findByContestId(contestId)
                .orElseThrow(() -> new IllegalArgumentException("풀리그 결과가 없습니다. contestId=" + contestId));
        FinalResult finalResult = result.getResult();
        List<Long> userIds = finalResult.standings().stream()
                .map(Standing::userId)
                .distinct()
                .toList();
        return new FinalResultResponse(
                finalResult.totalParticipants(),
                commonService.getNicknameTagMap(userIds),
                finalResult.standings());
    }

    @Transactional(readOnly = true)
    public String getContestMatchLog(
            Long contestId, Long matchId) {
        FullLeagueMatch match = matchRepository.findById(matchId)
                .orElseThrow(() -> new EntityNotFoundException("매치가 존재하지 않습니다 : " + matchId));
        if (!match.getContest().getId().equals(contestId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "요청한 매치가 해당 대회에 존재하지 않습니다.");
        }
        return match.getLog();
    }
}