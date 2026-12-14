package com.asap.server.controller;

import org.checkerframework.checker.units.qual.A;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.asap.server.dto.request.TestSubmitRequest;
import com.asap.server.dto.response.ContestParticipantResponse;
import com.asap.server.service.ParticipantService;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/contests")
@RequiredArgsConstructor
public class ParticipantController {

  private final ParticipantService participantService;

  @PostMapping("/{contestId}/join")
  @Operation(summary = "대회 참가 신청")
  public ResponseEntity<String> joinContest(
      @PathVariable Long contestId,
      @AuthenticationPrincipal Long userId) {
    participantService.joinContest(contestId, userId);
    return ResponseEntity.ok("대회 참가 신청이 완료되었습니다.");
  }

  @DeleteMapping("/{contestId}/join")
  @Operation(summary = "대회 참가 취소")
  public ResponseEntity<String> cancelJoinContest(
      @PathVariable Long contestId,
      @AuthenticationPrincipal Long userId) {
    participantService.cancelJoinContest(contestId, userId);
    return ResponseEntity.ok("대회 참가 취소가 완료되었습니다.");
  }

  @GetMapping("/{contestId}/participants")
  @Operation(summary = "대회 참가자 목록 조회")
  public ResponseEntity<Page<ContestParticipantResponse>> getContestParticipants(
      @PathVariable Long contestId,
      @ParameterObject @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
    return ResponseEntity.ok(participantService.getContestParticipants(contestId, pageable));
  }

  @PostMapping("/{contestId}/tester/submit")
  @Operation(summary = "테스트 코드 자동 제출", description = "test_01@test.com 형식의 유저들이 자동으로 코드를 제출합니다.")
  public ResponseEntity<String> testerCodesSubmit(
      @PathVariable Long contestId,
      @RequestBody TestSubmitRequest req,
      @AuthenticationPrincipal Long userId) {
    return ResponseEntity.ok(participantService.testerCodesSubmit(userId, contestId, req));
  }
}
