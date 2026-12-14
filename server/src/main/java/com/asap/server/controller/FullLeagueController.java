package com.asap.server.controller;

import java.util.stream.Collectors;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.asap.server.domain.CodeBattleMatch;
import com.asap.server.service.ContestService;
import com.asap.server.service.FullLeagueService;
import com.asap.server.repository.CodeBattleMatchRepository;
import com.asap.server.repository.ProfileRepository;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.persistence.EntityNotFoundException;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/fullLeague")
@RequiredArgsConstructor
public class FullLeagueController {
    private final ContestService contestService;
    private final FullLeagueService fullLeagueService;
    private final CodeBattleMatchRepository matchRepository;
    private final ProfileRepository profileRepository;
    @GetMapping("/{contestId}/fullLeagueResult")
    @Operation(summary = "풀리그 결과 조회", description = "대회 종료 처리 후 기록된 풀리그 결과를 Json 형식으로 반환합니다.")
    public ResponseEntity<?> getFullLeagueResult(@PathVariable Long contestId) {
        return ResponseEntity.ok(fullLeagueService.getFinalResult(contestId));
    }
    
    @GetMapping("/{contestId}/fullLeague/viewMatchLog/{matchId}")
    @Operation(summary = "풀리그 매치 로그 조회", description = "매치 Id를 통해 로그를 조회합니다.")
    public String getContestMatchLog(
            @PathVariable Long contestId,
            @PathVariable Long matchId) {
        CodeBattleMatch match = matchRepository.findById(matchId)
                .orElseThrow(() -> new EntityNotFoundException("매치가 존재하지 않습니다 : " + matchId));
        if (!match.getContest().getId().equals(contestId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "요청한 매치가 해당 대회에 존재하지 않습니다.");
        }
        return match.getLog();
    }
      @PostMapping("/{contestId}/finalTest")
    public ResponseEntity<String> testFullLeagueGrading(@PathVariable Long contestId) {
        try {
            fullLeagueService.fullLeagueGrading(contestId);
            return ResponseEntity.ok("풀리그 채점 대기열에 등록되었습니다.");
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
    
    private Map<Long, String> getNicknameTagMap(List<Long> userIds) {
        return profileRepository.findByUserIdIn(userIds).stream()
                .collect(Collectors.toMap(
                        p -> p.getUser().getId(),
                        p -> p.getNickname() + "-" + String.format("%04d", p.getTag())));
    }
}
