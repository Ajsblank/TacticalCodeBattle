package com.asap.server.controller;

import java.util.LinkedHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.asap.server.domain.CodeBattleParticipant;
import com.asap.server.domain.ContestSwissSession;
import com.asap.server.service.SseService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/subscribe")
@RequiredArgsConstructor
public class SseController {

    private final SseService sseService;

    @GetMapping(value = "/{userId}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter subscribe(@PathVariable Long userId) {
        return sseService.subscribe(userId);
    }
    @GetMapping(value = "/{contestId}/{sessionNumber}/subscribe", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "세션 정보 SSE 구독 API", description = "sessionNumber로 최신 세션을 찾아 SSE 구독합니다.")
    public SseEmitter subscribeSession(
            @PathVariable Long contestId,
            @PathVariable int sessionNumber,
            HttpServletResponse response) {

        ContestSwissSession session = sessionRepository
                .findTopByContestIdAndSessionNumberOrderByIdDesc(contestId, sessionNumber)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "세션을 찾을 수 없습니다."));

        log.info("[SSE 세션 구독 요청] contestId={} sessionNumber={} sessionId={} status={}",
                contestId, sessionNumber, session.getId(), session.getStatus());
        // nginx sse 버퍼링 방지
        response.setHeader("Cache-Control", "no-cache");
        // 브라우저 캐시 방지
        response.setHeader("X-Accel-Buffering", "no");
        return switch (session.getStatus()) {
            case RUNNING -> {
                // 캐시 없으면 DB에서 복원
                if (sseService.getSessionState(contestId, session.getId()) == null) {
                    swissService.restoreSessionState(contestId, session.getId());
                }
                log.info("[SSE 세션 구독] contestId={} sessionNumber={} sessionId={}",
                        contestId, sessionNumber, session.getId());
                yield sseService.subscribeSession(contestId, session.getId());
            }
            case END -> {
                // 종료된 세션: DB에서 최종 결과를 가져와 단발성 SSE로 전달 후 즉시 close
                SseEmitter emitter = new SseEmitter(0L);
                try {
                    try {
                        ContestSwissSession latestSession = sessionRepository
                                .findTopByContestIdAndSessionNumberOrderByIdDesc(contestId, sessionNumber)
                                .orElseThrow(() -> new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "세션을 찾을 수 없습니다."));
                        // DTO에 없는 필드를 Map으로 보완
                        Map<String, Object> response_ = new LinkedHashMap<>();
                        response_.put("session_number", latestSession.getSessionNumber());
                        response_.put("status", latestSession.getStatus().name());
                        response_.put("total_rounds", latestSession.getTotalRounds());
                        // participants 추가
                        List<CodeBattleParticipant> participants = participantRepository.findAllByContestId(contestId);
                        response_.put("participants", getNicknameTagMap(
                                participants.stream().map(CodeBattleParticipant::getUser).map(u -> u.getId())
                                        .toList()));
                        response_.put("rounds", latestSession.getCurrentRound());
                        emitter.send(SseEmitter.event().name("init").data(response_));
                    } catch (Exception e) {
                        log.error("[스위스리그] 종료된 세션 SSE 구독 중 오류 발생. contestId={} sessionNumber={}", contestId,
                                sessionNumber, e);
                        Map<String, Object> emptyResp = new LinkedHashMap<>();
                        emptyResp.put("status", "END");
                        emptyResp.put("total_rounds", 0);
                        emptyResp.put("participants", Map.of());
                        emptyResp.put("rounds", List.of());
                        emptyResp.put("message", "아직 집계 중이거나 데이터가 존재하지 않습니다.");
                        emitter.send(SseEmitter.event().name("init").data(emptyResp));
                    }
                    emitter.complete();
                } catch (IOException e) {
                    emitter.completeWithError(e);
                }
                yield emitter;
            }
            case PLANNED -> {
                // 시작 전 세션: 캐싱된 상태가 있으면 사용, 없으면 WAITING 응답
                Object initData = sseService.getSessionState(contestId, session.getId());
                if (initData == null) {
                    initData = Map.of(
                            "sessionNumber", sessionNumber,
                            "status", "PLANNED",
                            "total_rounds", 0,
                            "rounds", List.of());
                }
                SseEmitter emitter = new SseEmitter(0L);
                try {
                    emitter.send(SseEmitter.event().name("init").data(initData));
                    emitter.complete();
                } catch (IOException e) {
                    emitter.completeWithError(e);
                }
                yield emitter;
            }
            default -> throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "지원하지 않는 세션 상태: " + session.getStatus());
        };
    }
}