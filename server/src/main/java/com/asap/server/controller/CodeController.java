package com.asap.server.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.asap.server.dto.request.CodeBattleTestRequest;
import com.asap.server.dto.request.CodeSubmitRequest;
import com.asap.server.dto.request.ManualSubmissionRequest;
import com.asap.server.dto.response.CodeSubmitResponse;
import com.asap.server.service.CodeService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/code")
@RequiredArgsConstructor
public class CodeController {

    private final CodeService codeService;

    @PostMapping("/submit/codebattle")
    @Operation(summary = "코드 제출", description = "language는 eunm 타입입니다. (CPP,PYTHON,JAVA,C)")
    public ResponseEntity<CodeSubmitResponse> submitCode(
            @Valid @RequestBody CodeSubmitRequest request,
            @AuthenticationPrincipal Long userId) {
        return ResponseEntity.status(200).body(codeService.submitCode(userId, request));
    }

    @GetMapping("/submission/{submissionId}")
    @Operation(summary = "자신의 제출 코드 조회", description = "submissionId로 본인이 제출한 코드 내용을 조회합니다. 본인 제출만 조회 가능합니다.")
    public ResponseEntity<String> getSubmissionCode(
            @PathVariable Long submissionId,
            @AuthenticationPrincipal Long userId) {
        return ResponseEntity.ok(codeService.getSubmissionCode(submissionId, userId));

    }

    // 현재 CPP만 지원
    @PostMapping("/submit/verify")
    @Operation(summary = "검증 코드 제출", description = "language는 현재 CPP만 지원합니다.")
    public ResponseEntity<String> submitCodeBattleVerify(@Valid @RequestBody CodeBattleTestRequest request,
            @AuthenticationPrincipal Long userId) {
        return ResponseEntity.ok(codeService.submitCodeBattleVerify(request, userId));
    }

    @PostMapping("/submit/codebattle/{contestId}/codeSelect")
    @Operation(summary = "자신의 제출 코드 선택", description = "MANUAL 모드로 전환하고 지정한 제출 코드를 최종 코드로 저장합니다.")
    public ResponseEntity<CodeSubmitResponse> manualSelectSubmission(
            @PathVariable Long contestId,
            @AuthenticationPrincipal Long userId,
            @Valid @RequestBody ManualSubmissionRequest request) {
        return ResponseEntity.ok(codeService.manualSelectSubmission(contestId, userId, request));
    }

    @GetMapping("/submit/{contestId}/getMySelect")
    @Operation(summary = "자신의 최종 제출 코드 조회")
    public ResponseEntity<Long> getParticipantSubmission(
            @PathVariable Long contestId,
            @AuthenticationPrincipal Long userId) {
        return ResponseEntity.ok(codeService.getParticipantSubmission(contestId, userId));
    }
}