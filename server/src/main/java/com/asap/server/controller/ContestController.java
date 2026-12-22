package com.asap.server.controller;

import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.asap.server.dto.request.CreateCertifiedContestRequest;
import com.asap.server.dto.request.CreateUncertifiedContestRequest;
import com.asap.server.dto.request.UpdateContestRequest;
import com.asap.server.dto.request.ValidateContestRequest;
import com.asap.server.dto.response.CodeBattleMySubmissionResponse;
import com.asap.server.dto.response.ContestCreateResponse;
import com.asap.server.dto.response.ContestDetailResponse;
import com.asap.server.dto.response.ContestListResponse;
import com.asap.server.dto.response.ContestDetailAdminResponse;
import com.asap.server.global.type.ContestStatus;
import com.asap.server.service.ContestService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/contests")
@RequiredArgsConstructor
public class ContestController {

    private final ContestService contestService;

    @Operation(summary = "비인증 대회 생성")
    @PostMapping(value = "/create/uncertified")
    public ResponseEntity<ContestCreateResponse> createContest(
            @Valid @RequestBody CreateUncertifiedContestRequest request,
            @AuthenticationPrincipal Long userId) {
        return ResponseEntity.ok(contestService.createUncertifiedContest(userId, request));
    }

    @Operation(summary = "인증 대회 생성")
    @PostMapping(value = "/create/certified")
    public ResponseEntity<ContestCreateResponse> createCertifiedContest(
            @Valid @RequestBody CreateCertifiedContestRequest request,
            @AuthenticationPrincipal Long userId) {
        return ResponseEntity.ok(contestService.createCertifiedContest(userId, request));
    }

    @GetMapping("/list")
    @Operation(summary = "대회 목록 조회", description = "status로 필터링하고 page, size, sort로 페이징/정렬 조회합니다. status를 지정하지 않으면 전체 조회합니다.")
    public ResponseEntity<Page<ContestListResponse>> getContestList(
            @RequestParam(required = false) ContestStatus status,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<ContestListResponse> responses = contestService.getContestList(status, pageable);
        return ResponseEntity.ok(responses);
    }

    @Operation(summary = "대회 상세 조회")
    @GetMapping("/{contestId}")
    public ResponseEntity<ContestDetailResponse> getContestDetail(@PathVariable Long contestId) {
        return ResponseEntity.ok(contestService.getContestDetail(contestId));
    }

    @Operation(summary = "대회 리소스 전체 조회", description = "저지 코드를 포함해서 조회")
    @GetMapping("/{contestId}/admin")
    public ResponseEntity<ContestDetailAdminResponse> getContestDetailAdmin(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long contestId) {
        return ResponseEntity.ok(contestService.getContestDetailResponse(userId, contestId));
    }

    @Operation(summary = "대회 수정")
    @PatchMapping("/{contestId}/modify")
    public ResponseEntity<ContestDetailResponse> updateContestCertified(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long contestId,
            @Valid @RequestBody UpdateContestRequest request) {
        return ResponseEntity.ok(contestService.updateContest(userId, contestId, request));
    }

    @GetMapping("/{contestId}/mySubmission")
    @Operation(summary = "내 제출 및 AI 결과 조회", description = "제출별 언어, 제출 시각과 AI 매치 결과를 조회합니다. 코드 본문은 포함하지 않습니다.")
    public ResponseEntity<List<CodeBattleMySubmissionResponse>> getMySubmissionWithAi(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long contestId) {
        return ResponseEntity.ok(contestService.getMySubmissionsWithAi(userId, contestId));
    }

    @DeleteMapping("/{contestId}/deleteContest")
    @Operation(summary = "대회 강제 삭제 (연관 테이블 포함)", description = "참가자, 제출, 스위스 리그, 검증 관련 모든 연관 테이블을 삭제합니다. (하위 재귀 삭제)")
    public ResponseEntity<Void> deleteContest(
            @PathVariable Long contestId,
            @AuthenticationPrincipal Long userId) {
        contestService.deleteContest(userId, contestId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "대회 코드 유효성 검증", description = "Judge/Sample/ExampleAI 코드를 채점 서버에서 실행해 검증합니다. 결과는 SSE(event: test_result)로 수신합니다.")
    @PostMapping("/validate")
    public ResponseEntity<?> validateContestCodes(
            @AuthenticationPrincipal Long userId,
            @Valid @RequestBody ValidateContestRequest request) {
        contestService.validateContestCodes(userId, request);
        return ResponseEntity.accepted()
                .body(Map.of("message", "검증 요청이 접수되었습니다. SSE(validate_result)로 결과를 수신하세요."));
    }

}
