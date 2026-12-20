package com.asap.server.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.asap.server.service.FullLeagueService;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/fullLeague")
@RequiredArgsConstructor
public class FullLeagueController {
    private final FullLeagueService fullLeagueService;

    @GetMapping("/{contestId}/Result")
    @Operation(summary = "풀리그 결과 조회", description = "대회 종료 처리 후 기록된 풀리그 결과를 Json 형식으로 반환합니다.")
    public ResponseEntity<?> getFullLeagueResult(@PathVariable Long contestId) {
        return ResponseEntity.ok(fullLeagueService.getFullLeagueResult(contestId));
    }

    @GetMapping("/{contestId}/viewMatchLog/{matchId}")
    @Operation(summary = "풀리그 매치 로그 조회", description = "매치 Id를 통해 로그를 조회합니다.")
    public String getContestMatchLog(
            @PathVariable Long contestId,
            @PathVariable Long matchId) {
        return fullLeagueService.getContestMatchLog(contestId, matchId);
    }

    @PostMapping("/{contestId}/fullLeagueTest")
    @Operation(summary = "풀리그 채점 테스트", description = "풀리그 채점을 시작합니다.")
    public ResponseEntity<String> testFullLeagueGrading(@PathVariable Long contestId) {
        try {
            fullLeagueService.fullLeagueGrading(contestId);
            return ResponseEntity.ok("풀리그 채점 대기열에 등록되었습니다.");
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
