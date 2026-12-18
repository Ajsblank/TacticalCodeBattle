package com.asap.server.controller;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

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
    @GetMapping(value = "/{contestId}/subscribe/{sessionNumber}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "세션 정보 SSE 구독 API", description = "sessionNumber로 최신 세션을 찾아 SSE 구독합니다.")
    public SseEmitter subscribeSession(
            @PathVariable Long contestId,
            @PathVariable int sessionNumber,
            HttpServletResponse response) {
        return sseService.subscribeSession(contestId, sessionNumber, response);
    }
}