package com.asap.server.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.asap.server.domain.*;
import com.asap.server.dto.record.Standing;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;
import com.asap.server.dto.response.CodeBattleMatchResult;
import com.asap.server.dto.response.ContestSessionListResponse;
import com.asap.server.dto.response.SwissLeaderBoardResponse;
import com.asap.server.dto.response.SwissMiddleRankResponse;
import com.asap.server.dto.response.SwissResultResponse;
import com.asap.server.global.type.ContestStatus;
import com.asap.server.global.type.QueueStatus;
import com.asap.server.global.type.ResultType;
import com.asap.server.repository.CodeBattleContestRepository;
import com.asap.server.repository.CodeBattleParticipantRepository;
import com.asap.server.repository.ContestResultRepository;
import com.asap.server.repository.ContestSwissMatchRepository;
import com.asap.server.repository.ContestSwissRoundRepository;
import com.asap.server.repository.ContestSwissSessionRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class SwissLeagueService {
    private final ContestResultRepository contestResultRepository;
    private final CodeBattleContestRepository contestRepository;
    private final CodeBattleParticipantRepository participantRepository;
    private final ContestSwissSessionRepository swissSessionRepository;
    private final ContestSwissRoundRepository swissRoundRepository;
    private final ContestSwissMatchRepository swissMatchRepository;
    private final ContestSwissSessionRepository sessionRepository;
    private final CommonService commonService;
    private final ObjectMapper objectMapper;
    private final LeagueService leagueService;
    private final SseService sseService;
    private final StringRedisTemplate redisTemplate;

    @Transactional
    public void proceedSwissSession(Long contestId, Long sessionId) {
        CodeBattleContest contest = contestRepository.findById(contestId)
                .orElseThrow(() -> new IllegalArgumentException("대회를 찾을 수 없습니다. id=" + contestId));

        ContestSwissSession session = swissSessionRepository.findById(sessionId)
                .orElseThrow(() -> new EntityNotFoundException("세션을 찾을 수 없습니다. id=" + sessionId));

        int sessionNumber = session.getSessionNumber();
        if (contest.getStatus() != ContestStatus.RUNNING) {
            log.info("[스위스리그] contestId={} 대회가 진행중이 아니므로 중간 대회를 취소합니다. contestId={}. 현재={}",
                    contestId, sessionNumber, contest.getStatus());
            session.setStatus(ContestStatus.CANCELED);
            return;
        }
        if (session.getStatus() == ContestStatus.ENDED) {
            log.info("이미 종료된 세션이므로 스킵합니다. contestId={} sessionNumber={}", contestId, sessionNumber);
            return;
        }
        log.info("[스위스리그] contestId={} 세션 {} 시작", contestId, sessionNumber);

        List<ContestSwissRound> rounds = swissRoundRepository.findBySessionIdOrderByRoundNumber(sessionId);
        List<CodeBattleParticipant> participants;
        int size;
        int log2Ceil;
        int roundsPerSession;
        if (rounds.isEmpty()) {
            List<SwissParticipantsSnapshot> snapshots = participantRepository
                    .findByContestIdAndSubmissionIsNotNull(contestId)
                    .stream()
                    .map(participant -> new SwissParticipantsSnapshot(
                            participant.getSubmission().getId(),
                            participant.getUser().getId(),
                            0)).toList();
            if (snapshots.isEmpty()) {
                log.info("[스위스리그] contestId={} 세션 {} 참가자 혹은 제출이 없으므로 중간 대회를 취소합니다.", contestId, sessionNumber);
                session.setStatus(ContestStatus.CANCELED);
                session.setFinishedAt(LocalDateTime.now());
                swissSessionRepository.save(session);
                return;
            }
            size = snapshots.size();
            log2Ceil = 32 - Integer.numberOfLeadingZeros(size - 1);
            roundsPerSession = log2Ceil + 1;

            for (int i = 0; i < roundsPerSession; i++) {
                ContestSwissRound round = ContestSwissRound.builder()
                        .session(session)
                        .status(ContestStatus.PLANNED)
                        .roundNumber(i + 1)
                        .build();
                rounds.add(round);
            }
            session.setStatus(ContestStatus.RUNNING);
            session.setTotalRounds(roundsPerSession);
            session.setStartedAt(LocalDateTime.now());
            swissSessionRepository.save(session);
        }
        // 라운드 참가자 불러오기
        else {
            return;
        }
        sseService.updateSessionState(contestId, session.getId(), session);

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                log.info("[스위스리그] contestId={} session Id={} SessionNumber={} 세션 커밋 완료, 라운드 실행 시작", contestId, sessionId, sessionNumber);
                for (int i = 0; i < roundsPerSession; i++) {
                    leagueService.proceedSwissRound(rounds.get(i));
                }
                log.info("[스위스리그] contestId={} sessionId={} SessionNumber={} 라운드 실행 완료",
                        contestId, sessionId, sessionNumber);
            }
        });
    }

    @Transactional
    public void aggregateSwissRound(Long roundId) {
        log.info("[스위스리그] roundId={} 집계 시작", roundId);
        ContestSwissRound round = swissRoundRepository.findById(roundId)
                .orElseThrow(() -> new IllegalArgumentException("라운드를 찾을 수 없습니다. id=" + roundId));
        ContestSwissSession session = round.getSession();
        Long contestId = session.getContest().getId();
        List<ContestSwissMatch> allMatches = swissMatchRepository.findByRoundId(roundId);

        Map<Long, Double> pointsMap = session.getParticipantsSnapshot().stream()
                .collect(Collectors.toMap(SwissParticipantsSnapshot::userId, SwissParticipantsSnapshot::point));

        List<CodeBattleParticipant> toSave = new ArrayList<>();
        for (ContestSwissMatch m : allMatches) {
            Long user1Id = m.getUser1().getId();
            if (m.getResult() == ResultType.BYE) {
                pointsMap.merge(user1Id, 1.0, Double::sum);
                continue;
            }
            Long user2Id = m.getUser2().getId();
            if (m.getResult() == ResultType.WIN1) {
                pointsMap.merge(user1Id, 1.0, Double::sum);
                pointsMap.merge(user2Id, -1.0, Double::sum);
            } else if (m.getResult() == ResultType.WIN2) {
                pointsMap.merge(user1Id, -1.0, Double::sum);
                pointsMap.merge(user2Id, 1.0, Double::sum);
            }
        }
        List<SwissParticipantsSnapshot> updatedSnapshots = session.getParticipantsSnapshot().stream()
                .map(s -> new SwissParticipantsSnapshot(s.submissionId(), s.userId(), pointsMap.getOrDefault(s.userId(), 0.0)))
                .toList();
        // 라운드 완료 처리
        round.setFinishedAt(LocalDateTime.now());
        round.setQueueStatus(QueueStatus.DONE);
        round.setStatus(ContestStatus.ENDED);
        swissRoundRepository.save(round);

        sseService.updateRoundStatus(contestId, session.getId(), round.getRoundNumber(), "FINISHED");
        if (session.getTotalRounds().equals(round.getRoundNumber())) {
            log.info("[스위스리그] sessionId={} 모든 라운드 완료 → 세션 집계", session.getId());
            aggregateSwissSession(session.getId());
        }
    }

    @Transactional
    public void aggregateSwissSession(Long sessionId) {
        log.info("[스위스리그] sessionId={} 집계 시작", sessionId);

        ContestSwissSession session = swissSessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("세션 없음: " + sessionId));
        Long contestId = session.getContest().getId();

        // 매치 목록 DB 조회
        List<ContestSwissMatch> allMatches = swissMatchRepository
                .findByRound_Session_IdAndRound_Status(sessionId, QueueStatus.DONE);
        List<Standing> standings = leagueService.configStandings(allMatches);

        Map<Long, Double> pointsMap = session.getParticipantsSnapshot().stream()
                .collect(Collectors.toMap(SwissParticipantsSnapshot::userId, SwissParticipantsSnapshot::point));
        List<Long> userIds = pointsMap.entrySet().stream()
                .sorted(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .toList();

        // 라운드별 매치 결과 저장
        List<ContestSwissRound> allRounds = swissRoundRepository.findBySessionIdOrderByRoundNumber(sessionId);
        List<Map<String, Object>> roundList = new ArrayList<>();
        Map<Long, List<ContestSwissMatch>> matchesByRound = allMatches.stream()
                .collect(Collectors.groupingBy(m -> m.getRound().getId()));
        for (ContestSwissRound round : allRounds) {
            List<Map<String, Object>> matchList = new ArrayList<>();
            for (ContestSwissMatch m : matchesByRound.getOrDefault(round.getId(), List.of())) {
                Map<String, Object> matchMap = new LinkedHashMap<>();
                matchMap.put("match_id", m.getId());
                matchMap.put("user1_id", m.getUser1().getId());
                matchMap.put("user2_id", m.getUser2() != null ? m.getUser2().getId() : null);
                matchMap.put("winner", m.getWinner() != null
                        ? (m.getWinner().getId().equals(m.getUser1().getId()) ? (Integer) 1 : (Integer) 2)
                        : (m.getResult() == ResultType.DRAW ? (Integer) 0 : null));
                matchMap.put("result", m.getResult() != null ? m.getResult().name() : null);
                matchList.add(matchMap);
            }
            Map<String, Object> roundMap = new LinkedHashMap<>();
            roundMap.put("round_number", round.getRoundNumber());
            roundMap.put("status", round.getStatus());
            roundMap.put("matches", matchList);
            roundList.add(roundMap);
        }

        // 세션 결과 구성
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("session_number", session.getSessionNumber());
        result.put("total_participants", userIds.size());
        result.put("total_rounds", allRounds.size());
        result.put("final_standings", standings);
        result.put("rounds", roundList);

        // 결과 저장
        ContestResult saved = contestResultRepository.findBySession_Id(sessionId)
                .orElseGet(() -> ContestResult.of(session));
        saved.updateResult(result);
        contestResultRepository.save(saved);
        log.info("[스위스리그] sessionId={} 결과 DB 저장 완료", sessionId);

        // 세션 완료 처리
        session.setFinishedAt(LocalDateTime.now());
        session.setStatus(ContestStatus.ENDED);
        swissSessionRepository.save(session);

        // 세션 status END 갱신, 전송 후 메모리 정리
        sseService.updateSessionStatus(contestId, sessionId, "END");
        sseService.clearSession(contestId, sessionId);
    }

    @Transactional
    public void processSwissResult(String rawData) throws JsonProcessingException {
        CodeBattleMatchResult result = objectMapper.readValue(rawData, CodeBattleMatchResult.class);
        ContestSwissMatch match = swissMatchRepository.findById(result.getMatchId())
                .orElseThrow(() -> new RuntimeException("해당 매치가 DB에 존재하지 않습니다 (ID: " + result.getMatchId() + ")"));

        if (match.getResult() != ResultType.BYE) {
            int comp = result.getWinner();
            if (comp == 1) {
                match.setWinner(match.getUser1());
                match.setResult(ResultType.WIN1);
            } else if (comp == 2) {
                match.setWinner(match.getUser2());
                match.setResult(ResultType.WIN2);

            } else if (comp == 0 || comp == -1)
            // 타임아웃 임시 무승부 처리
            {
                match.setWinner(null);
                match.setResult(ResultType.DRAW);
            }
            match.setLog(result.getLog());
            swissMatchRepository.save(match);

            Long contestId = match.getRound().getSession().getContest().getId();
            Long sessionId = match.getRound().getSession().getId();
            sseService.updateMatchResult(
                    contestId, sessionId,
                    match.getRound().getRoundNumber(),
                    match.getId(),
                    result.getWinner(),
                    match.getResult());

        } else {
            sseService.sendToUser(match.getUser1().getId(), result);
        }

        // 라운드 종료 시 라운드 집계

    }

    public void restoreSessionState(Long contestId, Long sessionId) {
        if (sseService.getSessionState(contestId, sessionId) != null) {
            log.info("[스위스리그] sessionId={} 이미 상태 존재, 복원 스킵", sessionId);
            return;
        }

        ContestSwissSession session = swissSessionRepository.findById(sessionId).orElse(null);
        if (session == null) {
            log.warn("[스위스리그] sessionId={} 세션 없음, 상태 복원 스킵", sessionId);
            return;

        }

        List<ContestSwissRound> rounds = swissRoundRepository.findBySessionId(sessionId);
        rounds.sort(Comparator.comparing(ContestSwissRound::getRoundNumber));

        int totalRounds = session.getTotalRounds();

        Map<String, Object> state = new LinkedHashMap<>();
        state.put("session_number", session.getSessionNumber());
        state.put("status", session.getStatus().name());
        state.put("total_rounds", totalRounds);
        state.put("participants", buildParticipantMap(participantRepository.findByContestId(contestId)));
        List<Map<String, Object>> roundsList = new ArrayList<>();
        for (ContestSwissRound round : rounds) {
            Map<String, Object> roundState = new LinkedHashMap<>();
            roundState.put("round_number", round.getRoundNumber());
            roundState.put("status", round.getStatus().name());

            List<ContestSwissMatch> matches = swissMatchRepository.findByRoundId(round.getId());
            List<Map<String, Object>> matchList = new ArrayList<>();
            for (ContestSwissMatch match : matches) {
                Map<String, Object> matchInfo = new LinkedHashMap<>();
                matchInfo.put("match_id", match.getId());
                matchInfo.put("user1_id", match.getUser1().getId());
                matchInfo.put("user2_id", match.getUser2() != null ? match.getUser2().getId() : null);

                if (match.getResult() == ResultType.BYE) {
                    matchInfo.put("winner", 1);
                    matchInfo.put("result", ResultType.BYE);
                } else if (match.getResult() != null) {
                    Integer winnerNum = null;
                    if (match.getWinner() != null) {
                        winnerNum = match.getWinner().getId().equals(match.getUser1().getId()) ? 1 : 2;
                    }
                    matchInfo.put("winner", winnerNum);
                    matchInfo.put("result", match.getResult());
                } else {
                    matchInfo.put("winner", null);
                    matchInfo.put("result", null);
                }
                matchList.add(matchInfo);
            }
            roundState.put("matches", matchList);
            roundsList.add(roundState);
        }
        state.put("rounds", roundsList);

        sseService.updateSessionState(contestId, sessionId, session);
        log.info("[스위스리그] sessionId={} DB에서 상태 복원 완료. rounds={}", sessionId, rounds.size());
    }

    private Map<Long, String> buildParticipantMap(List<CodeBattleParticipant> participants) {
        Map<Long, String> map = new LinkedHashMap<>();
        for (CodeBattleParticipant p : participants) {
            Profile profile = p.getUser().getProfile();
            if (profile == null)
                continue;
            String nameTag = profile.getNickname() + "-" + String.format("%04d", profile.getTag());
            map.put(p.getUser().getId(), nameTag);
        }
        return map;
    }

    @Transactional
    public List<ContestSessionListResponse> getSessionList(Long contestId) {
        return sessionRepository.findByContestId(contestId)
                .stream()
                .filter(s -> s.getSessionNumber() != null)
                .collect(Collectors.toMap(
                        ContestSwissSession::getSessionNumber,
                        s -> s,
                        (a, b) -> b.getId() > a.getId() ? b : a))
                .values()
                .stream()
                .sorted(Comparator.comparing(ContestSwissSession::getSessionNumber))
                .map(ContestSessionListResponse::from)
                .collect(Collectors.toList());
    }

    public SwissResultResponse getSessionResult(Long contestId,
                                                int sessionNumber) {
        ContestSwissSession session = sessionRepository
                .findTopByContestIdAndSessionNumberOrderByIdDesc(contestId, sessionNumber)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "세션을 찾을 수 없습니다."));

        if (session.getStatus() != ContestStatus.ENDED) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "아직 종료되지 않은 세션입니다.");
        }
        try {
            String json = null;
            SwissResultResponse response = objectMapper.readValue(json, SwissResultResponse.class);
            Map<Long, String> nicknameTagMap = commonService.getNicknameTagMap(

                    response.getFinalStandings().stream().map(SwissResultResponse.StandingDto::getUserId).toList());
            response.getFinalStandings()
                    .forEach(s -> s.setNicknameTag(nicknameTagMap.getOrDefault(s.getUserId(), "")));

            return response;
        } catch (JsonProcessingException e) {
            log.error("[스위스리그] JSON 파싱 실패. key={}", e);
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "결과 데이터 파싱 중 오류가 발생했습니다.");
        }
    }

    // 수정 필요
    public SwissLeaderBoardResponse getSessionLeaderBoard(Long contestId, int sessionNumber) {
        if (sessionNumber == 0) {
            ContestSwissSession session = sessionRepository.findByContestId(contestId)
                    .stream()
                    .filter(s -> s.getSessionNumber() != null)
                    .filter(s -> s.getStatus() == ContestStatus.ENDED)
                    .max(Comparator.comparing(ContestSwissSession::getSessionNumber))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "종료된 세션이 없습니다."));
            String json = null;
        } else {
            ContestSwissSession session = sessionRepository.findByContestIdAndSessionNumber(contestId, sessionNumber)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "세션을 찾을 수 없습니다."));
        }
        String json = null;
        try {
            SwissLeaderBoardResponse response = objectMapper.readValue(json, SwissLeaderBoardResponse.class);
            Map<Long, String> nicknameTagMap = commonService.getNicknameTagMap(
                    response.getFinalStandings().stream().map(SwissLeaderBoardResponse.StandingDto::getUserId)
                            .toList());
            response.getFinalStandings()
                    .forEach(s -> s.setNicknameTag(nicknameTagMap.getOrDefault(s.getUserId(), "")));
            return response;
        } catch (JsonProcessingException e) {
            log.error("[스위스리그] JSON 파싱 실패. key={}", e);
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "결과 데이터 파싱 중 오류가 발생했습니다.");
        }
    }

    // 수정 필요
    public List<SwissMiddleRankResponse.MatchDto> getMiddleRanking(Long contestId, int sessionNumber,
                                                                   Long userId) {
        String json = null;
        try {
            SwissResultResponse full = objectMapper.readValue(json, SwissResultResponse.class);
            List<SwissMiddleRankResponse.MatchDto> myMatches = full.getRounds().stream()
                    .flatMap(round -> round.getMatches().stream()
                            .filter(m -> userId.equals(m.getUser1Id()) || userId.equals(m.getUser2Id()))
                            .map(m -> SwissMiddleRankResponse.MatchDto.builder()
                                    .matchId(m.getMatchId())
                                    .roundNumber(round.getRoundNumber())
                                    .user1Id(m.getUser1Id())
                                    .user2Id(m.getUser2Id())
                                    .winner(m.getWinner())
                                    .result(m.getResult())
                                    .build()))
                    .collect(Collectors.toList());
            return myMatches;
        } catch (JsonProcessingException e) {
            log.error("[스위스리그] JSON 파싱 실패. key={}", e);
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "결과 데이터 파싱 중 오류가 발생했습니다.");
        }
    }

    public String getSwissMatchLog(Long contestId, Long matchId) {

        ContestSwissMatch match = swissMatchRepository.findById(matchId)
                .orElseThrow(() -> new EntityNotFoundException("매치가 존재하지 않습니다 : " + matchId));
        if (!match.getRound().getSession().getContest().getId().equals(contestId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "요청한 매치가 해당 대회에 존재하지 않습니다.");
        }
        return match.getLog();
    }

    public Map<String, List<ContestSwissSession>> createSwissSession(Long contestId, List<LocalDateTime> scheduledTimes) {

        CodeBattleContest contest = contestRepository.findById(contestId)
                .orElseThrow(() -> new EntityNotFoundException("대회를 찾을 수 없습니다 : " + contestId));
        if (contest.getStatus() == ContestStatus.CANCELED || contest.getStatus() == ContestStatus.ENDED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "종료되거나 취소된 대회는 세션을 예약할 수 없습니다. contestId=" + contestId);
        }
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Seoul"));
        List<ContestSwissSession> sessions = new ArrayList<>();
        List<LocalDateTime> sorted = scheduledTimes.stream()
                .sorted()
                .toList();
        for (LocalDateTime time : sorted) {
            if (!time.isAfter(now)) {
                log.info("[스위스 리그 예약] 현재 시각 이전 세션 스킵. contestId={}, scheduledAt={}", contestId, time);
                continue;
            }
            ContestSwissSession session = new ContestSwissSession();
            session.setContest(contest);
            session.setScheduledAt(time);
            session.setStatus(ContestStatus.PLANNED);
            sessions.add(session);
        }
        sessionRepository.saveAll(sessions);
        List<ContestSwissSession> allSessions = sessionRepository.findByContestId(contestId);
        // RUNNING·END 세션의 sessionNumber는 히스토리/S3 키/SSE 구독에 연결되므로 절대 변경 금지.
        // PLANNED 세션만 scheduledAt 순으로 재번호 부여 (잠긴 번호 다음부터 시작).
        int maxLockedNumber = allSessions.stream()
                .filter(s -> s.getStatus() != ContestStatus.PLANNED)
                .mapToInt(s -> s.getSessionNumber() != null ? s.getSessionNumber() : 0)
                .max()
                .orElse(0);
        List<ContestSwissSession> plannedSessions = allSessions.stream()
                .filter(s -> s.getStatus() == ContestStatus.PLANNED)
                .sorted(Comparator.comparing(ContestSwissSession::getScheduledAt))
                .collect(Collectors.toList());
        int nextNumber = maxLockedNumber + 1;
        for (ContestSwissSession s : plannedSessions) {
            s.setSessionNumber(nextNumber++);
        }
        sessionRepository.saveAll(plannedSessions);
        for (ContestSwissSession session : sessions) {
            // contestRunService.registSwissContest(contest, session);
            log.info("[스위스 리그 예약] contestId={}, sessionId={}, 시작 시간={}", contestId, session.getId(),
                    session.getScheduledAt());
        }
        return Map.of("scheduledSessions", sessions);
    }

    public String runSwissSession(Long contestId,
                                  int sessionNumber) {
        ContestSwissSession session = sessionRepository
                .findTopByContestIdAndSessionNumberOrderByIdDesc(contestId, sessionNumber)
                .orElseThrow(() -> new EntityNotFoundException(
                        "세션을 찾을 수 없습니다. contestId=" + contestId + ", sessionNumber=" + sessionNumber));

        proceedSwissSession(contestId, session.getId());

        return "스위스 세션 " + sessionNumber + " 실행 완료. sessionId=" + session.getId();
    }

    public String testSwissRoundAggregate(Long contestId,
                                          Long roundId) {
        try {
            aggregateSwissRound(roundId);
            return "라운드 " + roundId + " 집계 완료";
        } catch (Exception e) {
            log.error("[스위스 라운드 집계 테스트] 예외 발생", e);
            throw new RuntimeException(e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        }
    }

    public String testSwissSessionAggregate(
            Long contestId, int sessionNumber) {
        ContestSwissSession session = sessionRepository
                .findByContestIdAndSessionNumber(contestId, sessionNumber)
                .orElseThrow(() -> new IllegalArgumentException("세션 없음"));
        try {
            aggregateSwissSession(session.getId());
            return "세션 " + session.getId() + " 집계 완료";
        } catch (Exception e) {
            log.error("[스위스 세션 집계 테스트] 예외 발생", e);
            throw new RuntimeException(e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        }
    }
}