package com.asap.server.service;

import java.util.ArrayList;
import java.util.List;

import com.asap.server.global.type.ResultType;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronization;

import com.asap.server.domain.CodeBattleContest;
import com.asap.server.domain.CodeBattleExampleAI;
import com.asap.server.domain.CodeBattleMatch;
import com.asap.server.domain.CodeBattleParticipant;
import com.asap.server.domain.CodeBattleSubmission;
import com.asap.server.domain.Users;
import com.asap.server.dto.request.CodeBattleTestRequest;
import com.asap.server.dto.request.CodeSubmitRequest;
import com.asap.server.dto.request.ManualSubmissionRequest;
import com.asap.server.dto.response.CodeSubmitResponse;
import com.asap.server.repository.CodeBattleContestRepository;
import com.asap.server.repository.CodeBattleExampleAIRepository;
import com.asap.server.repository.CodeBattleMatchRepository;
import com.asap.server.repository.CodeBattleParticipantRepository;
import com.asap.server.repository.CodeBattleSubmissionRepository;
import com.asap.server.repository.usersRepository;
import com.fasterxml.jackson.databind.node.ObjectNode;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class CodeService {
    private final usersRepository userRepository;
    private final CodeBattleExampleAIRepository exampleAIRepository;
    private final CodeBattleMatchRepository matchRepository;
    private final CodeBattleContestRepository contestRepository;
    private final CodeBattleSubmissionRepository submissionRepository;
    private final CodeBattleParticipantRepository participantRepository;
    private final MatchQueueStatusService matchQueueStatusService;
    private static final String CODE_BATTLE_AI_QUEUE_KEY = "code_battle_ai_queue";
    private static final String CODE_BATTLE_TEST_QUEUE_KEY = "code_battle_test_queue";
    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper objectMapper;

    private record Payload(Long matchId, String json) {
    }

    @Transactional
    public CodeSubmitResponse submitCode(Long userId, CodeSubmitRequest request) {
        Long contestId = request.getContestId();

        CodeBattleContest contest = contestRepository.findById(contestId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 대회입니다."));

        Users user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 유저입니다."));

        CodeBattleParticipant participant = participantRepository
                .findByUserIdAndContestId(userId, contestId)
                .orElseThrow(() -> new IllegalArgumentException("참가 이력이 없는 유저입니다."));

        List<CodeBattleExampleAI> aiList = exampleAIRepository
                .findByContestIdOrderByExampleOrderAsc(contest.getId());
        if (aiList.isEmpty()) {
            throw new IllegalArgumentException("대회에 등록된 예시 AI가 없어 채점을 시작할 수 없습니다.");
        }

        CodeBattleSubmission submission = new CodeBattleSubmission(
                user,
                contest,
                request.getLanguage(),
                request.getSourceCode(),
                "PENDING");
        submissionRepository.save(submission);

        // AUTO 모드면 최신 제출로 갱신, MANUAL 모드는 사용자 선택 유지
        if (!participant.isManual()) {
            log.info("최신 제출 코드를 저장");
            participant.setSubmission(submission);
            participantRepository.save(participant);
        } else if (participant.getSubmission() == null) {
            log.info("MANUAL 모드이나 기존 제출 없음 - 최초 제출 코드 저장");
            participant.setSubmission(submission);
            participantRepository.save(participant);
        } else {
            log.info("MANUAL 모드 - 최신 제출 코드 저장 스킵 (기존 선택 유지)");
        }

        List<Payload> payloads = new ArrayList<>();
        for (CodeBattleExampleAI ai : aiList) {
            Users aiUser = userRepository.getReferenceById(1L);
            Users submitter = user;

            CodeBattleMatch aiMatch = CodeBattleMatch.builder()
                    .contest(contest)
                    .user1(submitter)
                    .user2(aiUser)
                    .user1Submission(submission)
                    .winner(null)
                    .log(null)
                    .result(ResultType.PENDING)
                    .aiOrder(ai.getExampleOrder())
                    .build();
            matchRepository.save(aiMatch);

            ObjectNode rootNode = objectMapper.createObjectNode();
            rootNode.put("matchId", aiMatch.getId());
            rootNode.put("timeLimitSec", contest.getTimeLimitSec());
            rootNode.put("memoryLimitMb", contest.getMemoryLimitMB());
            rootNode.put("aiOrder", ai.getExampleOrder());

            ObjectNode codesNode = rootNode.putObject("codes");
            codesNode.put("judge", contest.getJudgeCode());
            codesNode.put("player1", request.getSourceCode());
            codesNode.put("player2", ai.getCode());

            ObjectNode languagesNode = rootNode.putObject("languages");
            languagesNode.put("judge", contest.getJudgeLanguage().name().toLowerCase());
            languagesNode.put("player1", request.getLanguage().name().toLowerCase());
            languagesNode.put("player2", ai.getLanguage().name().toLowerCase());
            try {
                payloads.add(new Payload(aiMatch.getId(), objectMapper.writeValueAsString(rootNode)));

            } catch (Exception e) {
                log.error("JSON 변환 실패 - matchId: {}", aiMatch.getId(), e);
                throw new RuntimeException("JSON 변환 중 오류가 발생했습니다.", e);
            }
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                for (Payload payload : payloads) {
                    try {
                        matchQueueStatusService.markQueued(payload.matchId());
                    } catch (Exception e) {
                        log.error("Failed to mark match as QUEUED; payload was not sent - matchId: {}", payload.matchId(), e);
                        continue;
                    }
                    try {
                        redisTemplate.opsForList().leftPush(CODE_BATTLE_AI_QUEUE_KEY, payload.json());
                        log.info("Payload pushed to Redis - matchId: {}", payload.matchId());
                    } catch (Exception e) {
                        log.error("Failed to confirm Redis payload delivery; match remains QUEUED and requires investigation - matchId: {}",
                                payload.matchId(), e);
                    }
                }
            }
        });

        return new CodeSubmitResponse(true, "코드 배틀 제출 완료 (ID: " + submission.getId() + ")", submission.getId());
    }

    public String getSubmitCode(Long submissionId, Long userId) {
        CodeBattleSubmission submission = submissionRepository.findById(submissionId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 제출입니다."));

        if (!submission.getUser().getId().equals(userId))
            throw new IllegalArgumentException("본인의 제출만 조회할 수 있습니다.");

        return submission.getCode();
    }

    public String submitCodeVerify(CodeBattleTestRequest request, Long userId) {
        CodeBattleContest contest = contestRepository.findById(request.getContestId())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 대회입니다."));
        Users verifyUser = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 사용자입니다."));
        CodeBattleMatch verifyMatch = CodeBattleMatch.builder()
                .contest(contest)
                .user1(verifyUser)
                .user2(verifyUser)
                .winner(null)
                .log(null)
                .result(ResultType.PENDING)
                .build();
        matchRepository.save(verifyMatch);

        ObjectNode rootNode = objectMapper.createObjectNode();
        rootNode.put("matchId", verifyMatch.getId());
        rootNode.put("timeLimitSec", contest.getTimeLimitSec());
        rootNode.put("memoryLimitMb", contest.getMemoryLimitMB());
        rootNode.put("userId", userId);

        // 검증 큐는 현재 다른 큐와 형식 불일치
        rootNode.put("judge", contest.getJudgeCode());
        rootNode.put("player1", request.getSourceCode1());
        rootNode.put("player2", request.getSourceCode2());

        ObjectNode languagesNode = rootNode.putObject("languages");
        languagesNode.put("judge", request.getJudgeLanguage().name().toLowerCase());
        languagesNode.put("player1", request.getLanguage1().name().toLowerCase());
        languagesNode.put("player2", request.getLanguage2().name().toLowerCase());
        try {
            String jsonPayload = objectMapper.writeValueAsString(rootNode);
            redisTemplate.opsForList().leftPush(CODE_BATTLE_TEST_QUEUE_KEY, jsonPayload);
        } catch (Exception e) {
            log.error("Redis 큐에 검증 코드 등록 실패 - contestId: {}", contest.getId(), e);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "검증 코드 등록에 실패했습니다. 잠시 후 다시 시도해주세요.");
        }
        return "채점 대기열에 등록되었습니다.";
    }

    @Transactional
    public CodeSubmitResponse manualSelectSubmission(Long contestId, Long userId,
            ManualSubmissionRequest request) {
        CodeBattleSubmission submission = submissionRepository.findById(request.getSubmissionId())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 제출입니다."));

        if (!contestId.equals(submission.getContest().getId())) {
            throw new IllegalArgumentException("해당 대회의 제출이 아닙니다.");
        }
        // 본인 submissionId인지 확인
        if (!userId.equals(submission.getUser().getId())) {
            throw new IllegalArgumentException("본인의 제출만 선택할 수 있습니다.");
        }
        CodeBattleParticipant participant = participantRepository
                .findByUserIdAndContestId(userId, contestId)
                .orElseThrow(() -> new IllegalArgumentException("대회 참가 이력이 없습니다."));

        // MANUAL 모드로 전환 + 선택한 제출 저장
        participant.setManual(true);
        participant.setSubmission(submission);
        participantRepository.save(participant);

        log.info("MANUAL 모드 전환 및 제출 코드 저장 - userId: {}, submissionId: {}", userId, request.getSubmissionId());

        return new CodeSubmitResponse(true,
                "수동 제출 설정 완료 (submissionId: " + request.getSubmissionId() + ")");
    }

    public Long getParticipantSubmission(Long contestId, Long userId) {
        if (!contestRepository.existsById(contestId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "존재하지 않는 대회입니다.");
        }
        CodeBattleParticipant participant = participantRepository
                .findByUserIdAndContestId(userId, contestId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "참가 이력이 없는 유저입니다."));

        if (participant.getSubmission() == null)
            return null;

        return participant.getSubmission().getId();
    }
}
