package com.asap.server.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;

import com.asap.server.domain.CodeBattleContest;
import com.asap.server.domain.CodeBattleExampleAI;
import com.asap.server.domain.CodeBattleParticipant;
import com.asap.server.domain.Users;
import com.asap.server.dto.request.CodeSubmitRequest;
import com.asap.server.dto.response.CodeSubmitResponse;
import com.asap.server.global.type.ContestStatus;
import com.asap.server.global.type.Language;
import com.asap.server.repository.CodeBattleContestRepository;
import com.asap.server.repository.CodeBattleExampleAIRepository;
import com.asap.server.repository.CodeBattleMatchRepository;
import com.asap.server.repository.CodeBattleParticipantRepository;
import com.asap.server.repository.CodeBattleSubmissionRepository;
import com.asap.server.repository.usersRepository;
import com.asap.server.service.CodeService;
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
    private CodeBattleExampleAIRepository exampleAIRepository;
    @Mock
    private CodeBattleMatchRepository matchRepository;
    @Mock
    private CodeBattleContestRepository contestRepository;
    @Mock
    private CodeBattleSubmissionRepository submissionRepository;
    @Mock
    private CodeBattleParticipantRepository participantRepository;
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
                .judgeCode("int main(){return 0;}").judgeLanguage(Language.CPP).maxParticipants(10)
                .creator(testUser).build();
    }

    // ─────────────────────────────────────────────────────────────
    // submitBattle
    // ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("코드 제출 성공 - 응답 반환 및 채점 큐에 등록")
    void submitBattle_success() {
        CodeBattleExampleAI ai = new CodeBattleExampleAI(testContest, 1L, "AI description", "int main(){return 1;}",Language.CPP);
        Users aiUser = Users.builder().id(1L).email("ai@system.com").password("").build();

        when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
        when(userRepository.findById(2L)).thenReturn(Optional.of(testUser));
        when(exampleAIRepository.findByContestIdOrderByExampleOrderAsc(any())).thenReturn(List.of(ai));
        when(userRepository.getReferenceById(1L)).thenReturn(aiUser);
        when(participantRepository.findByUserIdAndContestId(anyLong(), any()))
                .thenReturn(Optional.of(
                        new CodeBattleParticipant(testUser, testContest, 0, null)));

        CodeSubmitRequest request = buildSubmitRequest(1L, Language.CPP, "int main(){return 0;}");

        CodeSubmitResponse response = codeService.submitCode(2L, request);

        assertThat(response.isSuccess()).isTrue();
        assertThat(response.getMessage()).contains("코드 배틀 제출 완료");
        verify(submissionRepository).save(any());
        verify(matchRepository).save(any());
        verify(redisTemplate.opsForList()).leftPush(anyString(), anyString());
    }

    @Test
    @DisplayName("코드 제출 - 존재하지 않는 대회면 예외 발생")
    void submitBattle_contestNotFound() {
        when(contestRepository.findById(999L)).thenReturn(Optional.empty());

        CodeSubmitRequest request = buildSubmitRequest(999L, Language.CPP, "int main(){return 0;}");

        assertThatThrownBy(() -> codeService.submitCode(2L, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("존재하지 않는 대회입니다.");
    }

    @Test
    @DisplayName("코드 제출 - 존재하지 않는 유저면 예외 발생")
    void submitBattle_userNotFound() {
        when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
        when(userRepository.findById(999L)).thenReturn(Optional.empty());

        CodeSubmitRequest request = buildSubmitRequest(1L, Language.CPP, "int main(){return 0;}");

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

        CodeSubmitRequest request = buildSubmitRequest(1L, Language.CPP, "int main(){return 0;}");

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
                        new CodeBattleParticipant(testUser, testContest, 0, null)));
        when(exampleAIRepository.findByContestIdOrderByExampleOrderAsc(any())).thenReturn(List.of());

        CodeSubmitRequest request = buildSubmitRequest(1L, Language.CPP, "int main(){return 0;}");

        assertThatThrownBy(() -> codeService.submitCode(2L, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("대회에 등록된 예시 AI가 없어 채점을 시작할 수 없습니다.");
    }

    // ─────────────────────────────────────────────────────────────
    // Helper
    // ─────────────────────────────────────────────────────────────

    private CodeSubmitRequest buildSubmitRequest(
            Long contestId, Language language, String sourceCode) {
        CodeSubmitRequest req = new CodeSubmitRequest();
        req.setContestId(contestId);
        req.setLanguage(language);
        req.setSourceCode(sourceCode);
        return req;
    }
}
