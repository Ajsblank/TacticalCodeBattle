package com.asap.server.controller;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import com.asap.server.domain.CodeBattleContest;
import com.asap.server.domain.ContestSwissMatch;
import com.asap.server.domain.ContestSwissSession;
import com.asap.server.dto.response.ContestSessionListResponse;
import com.asap.server.dto.response.SwissLeaderBoardResponse;
import com.asap.server.dto.response.SwissMiddleRankResponse;
import com.asap.server.dto.response.SwissResultResponse;
import com.asap.server.global.type.ContestStatus;
import com.fasterxml.jackson.core.JsonProcessingException;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.persistence.EntityNotFoundException;

public class SwissLeagureController {
    @Operation(summary = "스위스 세션 목록 조회", description = "세션 번호별 최신 세션 하나씩 반환합니다.")
    @GetMapping("/{contestId}/sessionList")
    public ResponseEntity<List<ContestSessionListResponse>> getSessionList(@PathVariable Long contestId) {
        return ResponseEntity.ok(contestService.getSessionList(contestId));
    }
    @GetMapping("/{contestId}/{sessionNumber}/session-result")
    @Operation(summary = "세션 결과 조회", description = "세션 종료 후 기록된 스위스리그 결과를 Json 형식으로 반환합니다.")
    public ResponseEntity<?> getSessionResult(@PathVariable Long contestId,
            @PathVariable int sessionNumber) {
        try {
            ContestSwissSession session = sessionRepository
                    .findTopByContestIdAndSessionNumberOrderByIdDesc(contestId, sessionNumber)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "세션을 찾을 수 없습니다."));

            if (session.getStatus() != ContestStatus.END) {
                return ResponseEntity.badRequest()
                        .body(Map.of("message", "아직 종료되지 않은 대회입니다."));
            }
            try {
                String json = null;
                SwissResultResponse response = objectMapper.readValue(json, SwissResultResponse.class);
                Map<Long, String> nicknameTagMap = getNicknameTagMap(

                        response.getFinalStandings().stream().map(SwissResultResponse.StandingDto::getUserId).toList());
                response.getFinalStandings()
                        .forEach(s -> s.setNicknameTag(nicknameTagMap.getOrDefault(s.getUserId(), "")));

                return ResponseEntity.ok(response);
            } catch (JsonProcessingException e) {
                log.error("[스위스리그] JSON 파싱 실패. key={}", e);
                return ResponseEntity.internalServerError()
                        .body(Map.of("message", "결과 데이터 파싱 중 오류가 발생했습니다."));
            }
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(Map.of("message", e.getReason()));
        } catch (Exception e) {
            log.error("[스위스리그] 세션 결과 조회 실패. contestId={}, sessionNumber={}", contestId, sessionNumber, e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("message", "결과 조회 중 오류가 발생했습니다."));
        }
    }
    @GetMapping("/{contestId}/sessionLeaderBoard")
    @Operation(summary = "최신 세션 리더보드 조회", description = "종료된 세션 중 가장 높은 세션 번호를 가진 세션 리더보드를 조회합니다.")
    public ResponseEntity<?> getSessionLeaderBoard(@PathVariable Long contestId) {
        try {
            ContestSwissSession session = sessionRepository.findByContestId(contestId)
                    .stream()
                    .filter(s -> s.getSessionNumber() != null)
                    .filter(s -> s.getStatus() == ContestStatus.END)
                    .max(Comparator.comparing(ContestSwissSession::getSessionNumber))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "종료된 세션이 없습니다."));
            String json = null;
            try {
            } catch (Exception e) {
                // S3 파일 없음 = 종료는 됐지만 아직 집계 중
                return ResponseEntity.accepted()
                        .body(Map.of("message", "아직 집계 중이거나 데이터가 존재하지 않습니다."));
            }

            try {
                SwissLeaderBoardResponse response = objectMapper.readValue(json, SwissLeaderBoardResponse.class);
                Map<Long, String> nicknameTagMap = getNicknameTagMap(
                        response.getFinalStandings().stream().map(SwissLeaderBoardResponse.StandingDto::getUserId)
                                .toList());
                response.getFinalStandings()
                        .forEach(s -> s.setNicknameTag(nicknameTagMap.getOrDefault(s.getUserId(), "")));
                return ResponseEntity.ok(response);
            } catch (JsonProcessingException e) {
                log.error("[스위스리그] JSON 파싱 실패. key={}", e);
                return ResponseEntity.internalServerError()
                        .body(Map.of("message", "결과 데이터 파싱 중 오류가 발생했습니다."));
            }

        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(Map.of("message", e.getReason()));
        } catch (Exception e) {
            log.error("[스위스리그] 세션 결과 조회 실패. contestId={}", contestId, e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("message", "결과 조회 중 오류가 발생했습니다."));
        }
    }
     @GetMapping("/{contestId}/{sessionNumber}/sessionLeaderBoard")
    @Operation(summary = "세션 리더보드 조회", description = "세션 종료 후 기록된 스위스리그 결과를 Json 형식으로 반환합니다.")
    public ResponseEntity<?> getSessionLeaderBoardbySessionNumber(@PathVariable Long contestId,
            @PathVariable int sessionNumber) {
        try {
            ContestSwissSession session = sessionRepository
                    .findTopByContestIdAndSessionNumberOrderByIdDesc(contestId, sessionNumber)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "세션을 찾을 수 없습니다."));

            if (session.getStatus() != ContestStatus.END) {
                return ResponseEntity.badRequest()
                        .body(Map.of("message", "아직 종료되지 않은 세션입니다."));
            }

            String json = null;
            try {
            } catch (Exception e) {
                // S3 파일 없음 = 종료는 됐지만 아직 집계 중
                return ResponseEntity.accepted()
                        .body(Map.of("message", "아직 집계 중이거나 데이터가 존재하지 않습니다."));
            }

            try {
                SwissLeaderBoardResponse response = objectMapper.readValue(json, SwissLeaderBoardResponse.class);
                Map<Long, String> nicknameTagMap = getNicknameTagMap(
                        response.getFinalStandings().stream().map(SwissLeaderBoardResponse.StandingDto::getUserId)
                                .toList());
                response.getFinalStandings()
                        .forEach(s -> s.setNicknameTag(nicknameTagMap.getOrDefault(s.getUserId(), "")));
                return ResponseEntity.ok(response);
            } catch (JsonProcessingException e) {
                log.error("[스위스리그] JSON 파싱 실패. key={}", e);
                return ResponseEntity.internalServerError()
                        .body(Map.of("message", "결과 데이터 파싱 중 오류가 발생했습니다."));
            }

        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(Map.of("message", e.getReason()));
        } catch (Exception e) {
            log.error("[스위스리그] 세션 결과 조회 실패. contestId={}, sessionNumber={}", contestId, sessionNumber, e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("message", "결과 조회 중 오류가 발생했습니다."));
        }
    }
    
    @GetMapping("/{contestId}/{sessionNumber}/{userId}")
    @Operation(summary = "세션 매치 조회", description = "최근 종료된 중간 대회의 매치를 조회합니다.")
    public ResponseEntity<?> getMiddleRanking(@PathVariable Long contestId,
            @PathVariable int sessionNumber,
            @PathVariable Long userId) {
        try {
            String json = null;
            try {
            } catch (Exception e) {
                // S3 파일 없음 = 종료는 됐지만 아직 집계 중
                return ResponseEntity.accepted()
                        .body(Map.of("message", "아직 집계 중이거나 데이터가 존재하지 않습니다."));
            }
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

            return ResponseEntity.ok(myMatches);
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(Map.of("message", e.getReason()));
        } catch (Exception e) {
            log.error("[스위스리그] 나의 세션 랭킹 조회 실패. contestId={}", contestId, e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("message", "나의 결과 조회 중 오류가 발생했습니다."));
        }
    }

    @GetMapping("/{contestId}/swiss/viewMatchLog/{matchId}")
    @Operation(summary = "스위스 대회 매치 로그 조회", description = "매치 Id를 통해 로그를 조회합니다.")
    public String getSwissMatchLog(
            @PathVariable Long contestId,
            @PathVariable Long matchId) {

        ContestSwissMatch match = swissMatchRepository.findById(matchId)
                .orElseThrow(() -> new EntityNotFoundException("매치가 존재하지 않습니다 : " + matchId));
        if (!match.getRound().getSession().getContest().getId().equals(contestId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "요청한 매치가 해당 대회에 존재하지 않습니다.");
        }
        return match.getLog();
    }
    
    @PostMapping("/{contestId}/scheduleSwissLeague")
    @Operation(summary = "스위스 리그를 예약합니다.", description = "스케줄을 받아 스위스 세션을 예약합니다.")
    public ResponseEntity<?> createSwissSession(
            @PathVariable Long contestId,
            @RequestBody List<LocalDateTime> scheduledTimes) {

        CodeBattleContest contest = contestRepository.findById(contestId)
                .orElseThrow(() -> new EntityNotFoundException("대회를 찾을 수 없습니다 : " + contestId));
        if (contest.getStatus() == ContestStatus.CANCELED || contest.getStatus() == ContestStatus.END) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "종료되거나 취소된 대회는 세션을 예약할 수 없습니다. contestId=" + contestId));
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
            contestRunService.registSwissContest(contest, session);
            log.info("[스위스 리그 예약] contestId={}, sessionId={}, 시작 시간={}", contestId, session.getId(),
                    session.getScheduledAt());
        }
        return ResponseEntity.ok(Map.of("세션 리스트 생성됨", sessions.size()));
    }
    
    @PostMapping("/{contestId}/{sessionNumber}/runSwissSession")
    @Operation(summary = "스위스 세션을 실행합니다. (구현중)", description = "예약된 세션을 찾아 실행하고 완료 처리합니다.")
    public ResponseEntity<String> runSwissSession(
            @PathVariable Long contestId,
            @PathVariable int sessionNumber) {
        try {
            ContestSwissSession session = sessionRepository
                    .findTopByContestIdAndSessionNumberOrderByIdDesc(contestId, sessionNumber)
                    .orElseThrow(() -> new EntityNotFoundException(
                            "세션을 찾을 수 없습니다. contestId=" + contestId + ", sessionNumber=" + sessionNumber));

            swissService.generateSwissSession(contestId, session.getId());

            return ResponseEntity.ok("스위스 세션 " + sessionNumber + " 실행 완료. sessionId=" + session.getId());
        } catch (EntityNotFoundException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            log.error("[스위스 세션 실행] 예외 발생", e);
            return ResponseEntity.badRequest().body(e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

     @PostMapping("/{contestId}/swissRoundAggregateTest")
    public ResponseEntity<String> testSwissRoundAggregate(
            @PathVariable Long contestId,
            @RequestParam Long roundId) {
        try {
            swissService.aggregateSwissRound(roundId);
            return ResponseEntity.ok("라운드 " + roundId + " 집계 완료");
        } catch (Exception e) {
            log.error("[스위스 라운드 집계 테스트] 예외 발생", e);
            return ResponseEntity.badRequest().body(e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    @PostMapping("/{contestId}/swissSessionAggregateTest")
    public ResponseEntity<String> testSwissSessionAggregate(
            @PathVariable Long contestId,
            @RequestParam int sessionNumber) {
        try {
            ContestSwissSession session = sessionRepository
                    .findByContestIdAndSessionNumber(contestId, sessionNumber)
                    .orElseThrow(() -> new IllegalArgumentException("세션 없음"));
            swissService.aggregateSwissSession(session.getId());
            return ResponseEntity.ok("세션 " + session.getId() + " 집계 완료");
        } catch (Exception e) {
            log.error("[스위스 세션 집계 테스트] 예외 발생", e);
            return ResponseEntity.badRequest().body(e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }
}
