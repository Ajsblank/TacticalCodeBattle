package com.asap.server.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.asap.server.domain.CodeBattleContest;
import com.asap.server.domain.ContestExampleAi;
import com.asap.server.domain.ContestParticipant;
import com.asap.server.domain.CodeMatch;
import com.asap.server.domain.ContestSubmission;
import com.asap.server.domain.Users;
import com.asap.server.dto.request.CodeSubmitRequest;
import com.asap.server.dto.response.CodeSubmitResponse;
import com.asap.server.global.type.ContestStatus;
import com.asap.server.global.type.CodeLanguage;
import com.asap.server.repository.CodeBattleContestRepository;
import com.asap.server.repository.ContestExampleAIRepository;
import com.asap.server.repository.ContestMatchRepository;
import com.asap.server.repository.ContestParticipantRepository;
import com.asap.server.repository.ContestSubmissionRepository;
import com.asap.server.repository.usersRepository;
import com.asap.server.service.CodeService;
import com.asap.server.service.MatchQueueStatusService;
import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
@DisplayName("CodeController 코드 제출 단위 테스트")
class CodeControllerTest {

    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private RedisTemplate<String, String> redisTemplate;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private usersRepository userRepository;
    @Mock
    private ContestExampleAIRepository exampleAIRepository;
    @Mock
    private ContestMatchRepository matchRepository;
    @Mock
    private CodeBattleContestRepository contestRepository;
    @Mock
    private ContestSubmissionRepository submissionRepository;
    @Mock
    private ContestParticipantRepository participantRepository;
    @Mock
    private MatchQueueStatusService matchQueueStatusService;
    @InjectMocks
    private CodeService codeService;

    private Users testUser;
    private CodeBattleContest testContest;

    @BeforeEach
    void setUp() {
        testUser = Users.builder()
                .id(2L)
                .email("user@test.com")
                .password("encodedPassword")
                .build();

        testContest = CodeBattleContest.builder().title("Test Contest").description("Description")
                .status(ContestStatus.TEST).isCertified(false).timeLimitSec(3).memoryLimitMB(256)
                .judgeCode("int main(){return 0;}").judgeLanguage(CodeLanguage.CPP).maxParticipants(10)
                .creator(testUser).build();
    }

    // ─────────────────────────────────────────────────────────────
    // submitBattle
    // ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("코드 제출 성공 - 생성된 AI 매치를 제출에 연결")
    void submitBattle_success() {
        ContestExampleAi ai = new ContestExampleAi(testContest, 1L, "AI description", "int main(){return 1;}", CodeLanguage.CPP);
        Users aiUser = Users.builder().id(1L).email("ai@system.com").password("").build();

        when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
        when(userRepository.findById(2L)).thenReturn(Optional.of(testUser));
        when(exampleAIRepository.findByContestIdOrderByExampleOrderAsc(any())).thenReturn(List.of(ai));
        when(userRepository.getReferenceById(1L)).thenReturn(aiUser);
        when(participantRepository.findByUserIdAndContestId(anyLong(), any()))
                .thenReturn(Optional.of(
                        new ContestParticipant(testUser, testContest, 0, null)));
        when(submissionRepository.save(any(ContestSubmission.class))).thenAnswer(invocation -> {
            ContestSubmission saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 42L);
            return saved;
        });
        CodeMatch[] savedMatch = new CodeMatch[1];
        when(matchRepository.save(any(CodeMatch.class))).thenAnswer(invocation -> {
            savedMatch[0] = invocation.getArgument(0);
            ReflectionTestUtils.setField(savedMatch[0], "id", 100L);
            return savedMatch[0];
        });

        CodeSubmitRequest request = buildSubmitRequest(1L, CodeLanguage.CPP, "int main(){return 0;}");

        TransactionSynchronizationManager.initSynchronization();
        CodeSubmitResponse response;
        try {
            response = codeService.submitCode(2L, request);
            TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        assertThat(response.isSuccess()).isTrue();
        assertThat(response.getSubmissionId()).isEqualTo(42L);
        assertThat(response.getMessage()).contains("코드 배틀 제출 완료");
        ArgumentCaptor<ContestSubmission> submission = ArgumentCaptor.forClass(ContestSubmission.class);
        ArgumentCaptor<CodeMatch> match = ArgumentCaptor.forClass(CodeMatch.class);
        verify(submissionRepository).save(submission.capture());
        verify(matchRepository).save(match.capture());
        assertThat(match.getValue().getUser1Submission()).isSameAs(submission.getValue());
        InOrder order = inOrder(matchQueueStatusService, redisTemplate.opsForList());
        order.verify(matchQueueStatusService).markQueued(100L);
        order.verify(redisTemplate.opsForList()).leftPush(anyString(), anyString());
    }

    @Test
    void submitBattle_skipsRedisForMatchWhoseStatusUpdateFails() {
        ContestExampleAi ai1 = new ContestExampleAi(testContest, 1L, "AI 1", "code", CodeLanguage.CPP);
        ContestExampleAi ai2 = new ContestExampleAi(testContest, 2L, "AI 2", "code", CodeLanguage.CPP);
        Users aiUser = Users.builder().id(1L).email("ai@system.com").password("").build();
        when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
        when(userRepository.findById(2L)).thenReturn(Optional.of(testUser));
        when(userRepository.getReferenceById(1L)).thenReturn(aiUser);
        when(exampleAIRepository.findByContestIdOrderByExampleOrderAsc(any())).thenReturn(List.of(ai1, ai2));
        when(participantRepository.findByUserIdAndContestId(anyLong(), any()))
                .thenReturn(Optional.of(new ContestParticipant(testUser, testContest, 0, null)));
        AtomicLong matchId = new AtomicLong(100L);
        when(matchRepository.save(any(CodeMatch.class))).thenAnswer(invocation -> {
            CodeMatch match = invocation.getArgument(0);
            ReflectionTestUtils.setField(match, "id", matchId.getAndIncrement());
            return match;
        });
        doThrow(new IllegalStateException("update failed")).when(matchQueueStatusService).markQueued(100L);

        TransactionSynchronizationManager.initSynchronization();
        try {
            codeService.submitCode(2L, buildSubmitRequest(1L, CodeLanguage.CPP, "code"));
            TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        InOrder order = inOrder(matchQueueStatusService, redisTemplate.opsForList());
        order.verify(matchQueueStatusService).markQueued(100L);
        order.verify(matchQueueStatusService).markQueued(101L);
        order.verify(redisTemplate.opsForList()).leftPush(anyString(), anyString());
        verify(redisTemplate.opsForList(), times(1)).leftPush(anyString(), anyString());
    }

    @Test
    @DisplayName("코드 제출 - 존재하지 않는 대회면 예외 발생")
    void submitBattle_contestNotFound() {
        when(contestRepository.findById(999L)).thenReturn(Optional.empty());

        CodeSubmitRequest request = buildSubmitRequest(999L, CodeLanguage.CPP, "int main(){return 0;}");

        assertThatThrownBy(() -> codeService.submitCode(2L, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("존재하지 않는 대회입니다.");
    }

    @Test
    @DisplayName("코드 제출 - 존재하지 않는 유저면 예외 발생")
    void submitBattle_userNotFound() {
        when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
        when(userRepository.findById(999L)).thenReturn(Optional.empty());

        CodeSubmitRequest request = buildSubmitRequest(1L, CodeLanguage.CPP, "int main(){return 0;}");

        assertThatThrownBy(() -> codeService.submitCode(999L, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("존재하지 않는 유저입니다.");
    }

    @Test
    @DisplayName("코드 제출 - 참가 이력이 없으면 예외 발생")
    void submitBattle_participantNotFound() {
        when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
        when(userRepository.findById(2L)).thenReturn(Optional.of(testUser));
        when(participantRepository.findByUserIdAndContestId(2L, 1L))
                .thenReturn(Optional.empty());

        CodeSubmitRequest request = buildSubmitRequest(1L, CodeLanguage.CPP, "int main(){return 0;}");

        assertThatThrownBy(() -> codeService.submitCode(2L, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("참가 이력이 없는 유저입니다.");
    }

    @Test
    @DisplayName("코드 제출 - 대회에 등록된 예시 AI가 없으면 예외 발생")
    void submitBattle_noExampleAi() {
        when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
        when(userRepository.findById(2L)).thenReturn(Optional.of(testUser));
        when(participantRepository.findByUserIdAndContestId(anyLong(), any()))
                .thenReturn(Optional.of(
                        new ContestParticipant(testUser, testContest, 0, null)));
        when(exampleAIRepository.findByContestIdOrderByExampleOrderAsc(any())).thenReturn(List.of());

        CodeSubmitRequest request = buildSubmitRequest(1L, CodeLanguage.CPP, "int main(){return 0;}");

        assertThatThrownBy(() -> codeService.submitCode(2L, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("대회에 등록된 예시 AI가 없어 채점을 시작할 수 없습니다.");
    }

    // ─────────────────────────────────────────────────────────────
    // Helper
    // ─────────────────────────────────────────────────────────────

    private CodeSubmitRequest buildSubmitRequest(
            Long contestId, CodeLanguage language, String sourceCode) {
        CodeSubmitRequest req = new CodeSubmitRequest();
        req.setContestId(contestId);
        req.setLanguage(language);
        req.setSourceCode(sourceCode);
        return req;
    }
}
