package com.asap.server.service;

import java.util.List;
import java.util.stream.Collectors;

import com.asap.server.dto.record.EnqueueMatchRequest;
import com.asap.server.global.type.ResultType;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.asap.server.global.type.ContestStatus;
import com.asap.server.domain.CodeBattleContest;
import com.asap.server.domain.CodeBattleMatch;
import com.asap.server.domain.CodeBattleSubmission;
import com.asap.server.domain.FullLeagueResult;
import com.asap.server.dto.record.FinalResult;
import com.asap.server.dto.record.Standing;
import com.asap.server.dto.response.CodeBattleMatchResult;
import com.asap.server.dto.response.FinalResultResponse;
import com.asap.server.repository.CodeBattleContestRepository;
import com.asap.server.repository.CodeBattleMatchRepository;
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
    private final CodeBattleMatchRepository matchRepository;
    private final StringRedisTemplate redisTemplate;
    private final SseService sseService;
    private final LeagueService leagueService;
    private final ObjectMapper objectMapper;
    private static final String CODE_BATTLE_FULL_LEAGUE_QUEUE_KEY = "code_battle_full_league_queue";
    private final CommonService commonService;

    public void fullLeagueGrading(Long contestId) {
        CodeBattleContest contest = contestRepository.findById(contestId)
                .orElseThrow(() -> new IllegalArgumentException("대회를 찾을 수 없습니다. ID: " + contestId));

        List<CodeBattleMatch> matches;
        // 취소 상태일 때 기존 매치 불러오는 로직 추후 추가
        if (contest.getStatus() == ContestStatus.CANCELED) {
            log.info("[풀리그] 대회 ID {} 는 취소 상태(CANCELED)라 FullLeagueGrading을 스킵합니다.", contestId);
            throw new IllegalStateException("대회 ID " + contestId + " 는 취소 상태(CANCELED)입니다.");
        } else
            matches = leagueService.createFullLeagueMatches(contest);
        contest.setStatus(ContestStatus.RUNNING);
        contestRepository.save(contest);

        int expected = matches.size();
        int enqueued = 0;
        redisTemplate.opsForValue().set("contest:total:" + contestId, String.valueOf(expected));
        redisTemplate.opsForValue().set("contest:done:" + contestId, "0");
        for (CodeBattleMatch match : matches) {
            CodeBattleSubmission s1 = match.getUser1Submission();
            CodeBattleSubmission s2 = match.getUser2Submission();
            try {

                // 매치 ID Redis에 누적
                redisTemplate.opsForList().leftPush("contest:matchIds:" + contestId,
                        String.valueOf(match.getId()));
                // 큐에 적재
                EnqueueMatchRequest request = EnqueueMatchRequest.builder()
                        .matchId(match.getId())
                        .timeLimitSec(contest.getTimeLimitSec())
                        .memoryLimitMB(contest.getMemoryLimitMB())
                        .judgeCode(contest.getJudgeCode())
                        .judgeLanguage(contest.getJudgeLanguage())
                        .user1Language(s1.getLanguage())
                        .user2Language(s2.getLanguage())
                        .user1Code(s1.getCode())
                        .user2Code(s2.getCode())
                        .competitionType("풀리그")
                        .queueKey(CODE_BATTLE_FULL_LEAGUE_QUEUE_KEY)
                        .build();
                leagueService.enqueueMatchToGradingQueue(request);
                enqueued++;

            } catch (Exception e) {
                log.error("[풀리그] 큐 적재 실패로 전체 중단. s1={}, s2={}, 원인={}",
                        s1.getId(), s2.getId(), e.getMessage());
                // Redis 카운터 정리
                contest.setStatus(ContestStatus.CANCELED);
                contestRepository.save(contest);
                throw new RuntimeException("풀리그 큐 적재 실패로 전체 중단", e);
            }
        }
        log.info(
                "[풀리그] 대회 ID {} 매칭 완료. expected={}, enqueued={}",
                contestId, expected, enqueued);
    }

    @Transactional
    // 풀리그 집계 함수
    public void aggregateAndSave(Long contestId) {
        CodeBattleContest contest = contestRepository.findById(contestId)
                .orElseThrow(() -> new RuntimeException("대회를 찾을 수 없습니다. contestId=" + contestId));
        log.info("[풀리그] contestId={} 최종 집계 시작", contestId);
        // 이번 채점 매치 ID만 조회
        List<String> matchIdStrs = redisTemplate.opsForList()
                .range("contest:matchIds:" + contestId, 0, -1);

        List<Long> matchIds = matchIdStrs.stream()
                .map(Long::parseLong)
                .collect(Collectors.toList());

        // 해당 매치만 DB에서 조회
        List<CodeBattleMatch> allMatches = matchRepository.findAllById(matchIds);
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
    public void processNormalFullResult(String rawData) throws JsonProcessingException {
        CodeBattleMatchResult result = objectMapper.readValue(rawData, CodeBattleMatchResult.class);
        CodeBattleMatch match = matchRepository.findById(result.getMatchId())
                .orElseThrow(() -> new RuntimeException("매치를 찾을 수 없습니다. 매치 ID: " + result.getMatchId()));

        int comp = result.getWinner();
        if (comp == 1) {
            match.setWinner(match.getUser1());
            match.setResult(ResultType.WIN1);
        } else if (comp == 2) {
            match.setWinner(match.getUser2());
            match.setResult(ResultType.WIN2);
        } else if (comp == 0) {
            match.setWinner(null);
            match.setResult(ResultType.DRAW);
        }
        match.setLog(result.getLog());
        matchRepository.save(match);

        sseService.sendToUser(match.getUser1().getId(), result);
        sseService.sendToUser(match.getUser2().getId(), result);

        Long contestId = match.getContest().getId();
        // 제안 코드 — Redis 카운터로 완료 감지 ✅
        Long done = redisTemplate.opsForValue().increment("contest:done:" + contestId);
        String totalStr = redisTemplate.opsForValue().get("contest:total:" + contestId);
        if (totalStr == null) {
            log.warn("[풀리그] contest:total 키 없음. contestId={}", contestId);
            return;
        }
        Long total = Long.parseLong(totalStr);
        log.info("[풀리그] contestId={} {}/{}", contestId, done, total);
        if (done.equals(total)) {
            log.info("[풀리그] contestId={} 최종 집계 처리", contestId);
            aggregateAndSave(contestId);
        }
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
        CodeBattleMatch match = matchRepository.findById(matchId)
                .orElseThrow(() -> new EntityNotFoundException("매치가 존재하지 않습니다 : " + matchId));
        if (!match.getContest().getId().equals(contestId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "요청한 매치가 해당 대회에 존재하지 않습니다.");
        }
        return match.getLog();
    }
}