package com.asap.server.controller;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.asap.server.domain.ContestSwissSession;
import com.asap.server.dto.response.ContestSessionListResponse;
import com.asap.server.dto.response.SwissLeaderBoardResponse;
import com.asap.server.dto.response.SwissResultResponse;
import com.asap.server.service.SwissLeagueService;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/swiss")
@RequiredArgsConstructor
public class SwissLeagureController {
    private final SwissLeagueService swissService;

    @Operation(summary = "스위스 세션 목록 조회", description = "세션 번호별 최신 세션 하나씩 반환합니다.")
    @GetMapping("/{contestId}/sessionList")
    public ResponseEntity<List<ContestSessionListResponse>> getSessionList(@PathVariable Long contestId) {
        return ResponseEntity.ok(swissService.getSessionList(contestId));
    }

    @GetMapping("/{contestId}/sessionResult/{sessionNumber}")
    @Operation(summary = "세션 결과 조회", description = "세션 종료 후 기록된 스위스리그 결과를 Json 형식으로 반환합니다.")
    public ResponseEntity<SwissResultResponse> getSessionResult(@PathVariable Long contestId,
            @PathVariable int sessionNumber) {
        return ResponseEntity.ok(swissService.getSessionResult(contestId, sessionNumber));
    }

    @GetMapping("/{contestId}/sessionLeaderBoard/{sessionNumber}")
    @Operation(summary = "세션 리더보드 조회", description = "세션 번호로 세션을 조회합니다. 0일 경우 최신 세션을 조회합니다.")
    public ResponseEntity<SwissLeaderBoardResponse> getSessionLeaderBoard(@PathVariable Long contestId,
            @PathVariable int sessionNumber) {
        return ResponseEntity.ok(swissService.getSessionLeaderBoard(contestId, sessionNumber));
    }

    @GetMapping("/{contestId}/{sessionNumber}/{userId}")
    @Operation(summary = "세션 매치 조회", description = "최근 종료된 중간 대회의 매치를 조회합니다.")
    public ResponseEntity<?> getMiddleRanking(@PathVariable Long contestId,
            @PathVariable int sessionNumber,
            @PathVariable Long userId) {
        return ResponseEntity.ok(swissService.getMiddleRanking(contestId, sessionNumber, userId));
    }

    @GetMapping("/{contestId}/swiss/viewMatchLog/{matchId}")
    @Operation(summary = "스위스 대회 매치 로그 조회", description = "매치 Id를 통해 로그를 조회합니다.")
    public ResponseEntity<String> getSwissMatchLog(
            @PathVariable Long contestId,
            @PathVariable Long matchId) {
        return ResponseEntity.ok(swissService.getSwissMatchLog(contestId, matchId));
    }

    @PostMapping("/{contestId}/scheduleSwissLeague")
    @Operation(summary = "스위스 리그를 예약합니다.", description = "스케줄을 받아 스위스 세션을 예약합니다.")
    public ResponseEntity<Map<String, List<ContestSwissSession>>> createSwissSession(
            @PathVariable Long contestId,
            @RequestBody List<LocalDateTime> scheduledTimes) {

        return ResponseEntity.ok(swissService.createSwissSession(contestId, scheduledTimes));
    }

    @PostMapping("/{contestId}/{sessionNumber}/runSwissSession")
    @Operation(summary = "스위스 세션을 실행합니다. (구현중)", description = "예약된 세션을 찾아 실행하고 완료 처리합니다.")
    public ResponseEntity<String> runSwissSession(
            @PathVariable Long contestId,
            @PathVariable int sessionNumber) {
        return ResponseEntity.ok(swissService.runSwissSession(contestId, sessionNumber));
    }

    @PostMapping("/{contestId}/swissRoundAggregateTest")
    public ResponseEntity<String> testSwissRoundAggregate(
            @PathVariable Long contestId,
            @RequestParam Long roundId) {
        return ResponseEntity.ok(swissService.testSwissRoundAggregate(contestId, roundId));
    }

    @PostMapping("/{contestId}/swissSessionAggregateTest")
    public ResponseEntity<String> testSwissSessionAggregate(
            @PathVariable Long contestId,
            @RequestParam int sessionNumber) {
        return ResponseEntity.ok(swissService.testSwissSessionAggregate(contestId, sessionNumber));
    }
}
