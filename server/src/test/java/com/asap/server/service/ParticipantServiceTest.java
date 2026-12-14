package com.asap.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import com.asap.server.domain.CodeBattleContest;
import com.asap.server.domain.CodeBattleParticipant;
import com.asap.server.domain.Profile;
import com.asap.server.domain.Users;
import com.asap.server.dto.request.CodeSubmitRequest;
import com.asap.server.dto.request.TestSubmitRequest;
import com.asap.server.dto.response.ContestParticipantResponse;
import com.asap.server.global.type.ContestStatus;
import com.asap.server.global.type.Language;
import com.asap.server.repository.CodeBattleContestRepository;
import com.asap.server.repository.CodeBattleParticipantRepository;
import com.asap.server.repository.usersRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("ParticipantService 단위 테스트")
class ParticipantServiceTest {

    @Mock private CodeBattleParticipantRepository participantRepository;
    @Mock private CodeBattleContestRepository contestRepository;
    @Mock private usersRepository userRepository;
    @Mock private CodeService codeService;
    @Mock private ProfileService profileService;

    @InjectMocks
    private ParticipantService participantService;

    private Users testUser;
    private CodeBattleContest testContest;

    @BeforeEach
    void setUp() {
        testUser = Users.builder()
                .id(2L)
                .email("user@test.com")
                .password("encodedPassword")
                .build();
        testContest = CodeBattleContest.create(
                "Test Contest", "Description", ContestStatus.TEST,
                false, 3, 256, "judge code", Language.CPP, 10,
                null, null, null, null, testUser);
    }

    @Test
    @DisplayName("대회 참가 신청 성공")
    void joinContest_success() {
        when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
        when(userRepository.findById(2L)).thenReturn(Optional.of(testUser));
        when(participantRepository.existsByUserIdAndContestId(2L, 1L)).thenReturn(false);
        when(participantRepository.countByContestId(1L)).thenReturn(5L);

        participantService.joinContest(1L, 2L);

        ArgumentCaptor<CodeBattleParticipant> captor = ArgumentCaptor.forClass(CodeBattleParticipant.class);
        verify(participantRepository).save(captor.capture());
        assertThat(captor.getValue().getUser()).isSameAs(testUser);
        assertThat(captor.getValue().getContest()).isSameAs(testContest);
        assertThat(captor.getValue().getScore()).isZero();
    }

    @Test
    @DisplayName("대회 참가 - 대회가 없으면 예외")
    void joinContest_contestNotFound() {
        when(contestRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> participantService.joinContest(99L, 2L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("해당 ID의 대회를 찾을 수 없습니다");
    }

    @Test
    @DisplayName("대회 참가 - 사용자가 없으면 예외")
    void joinContest_userNotFound() {
        when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> participantService.joinContest(1L, 99L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("사용자를 찾을 수 없습니다.");
    }

    @Test
    @DisplayName("대회 참가 - 이미 참가했으면 예외")
    void joinContest_alreadyJoined() {
        when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
        when(userRepository.findById(2L)).thenReturn(Optional.of(testUser));
        when(participantRepository.existsByUserIdAndContestId(2L, 1L)).thenReturn(true);

        assertThatThrownBy(() -> participantService.joinContest(1L, 2L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이미 참가 신청한 대회입니다.");
    }

    @Test
    @DisplayName("대회 참가 - 최대 참가자 수를 초과하면 예외")
    void joinContest_maxParticipantsExceeded() {
        when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
        when(userRepository.findById(2L)).thenReturn(Optional.of(testUser));
        when(participantRepository.existsByUserIdAndContestId(2L, 1L)).thenReturn(false);
        when(participantRepository.countByContestId(1L)).thenReturn(10L);

        assertThatThrownBy(() -> participantService.joinContest(1L, 2L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("대회 최대 참가자 수를 초과했습니다.");
    }

    @Test
    @DisplayName("종료된 대회에는 참가할 수 없음")
    void joinContest_endedContest() {
        CodeBattleContest endedContest = createContest(ContestStatus.END);
        when(contestRepository.findById(1L)).thenReturn(Optional.of(endedContest));

        assertThatThrownBy(() -> participantService.joinContest(1L, 2L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("종료되거나 취소된 대회에는 참가할 수 없습니다.");
    }

    @Test
    @DisplayName("취소된 대회에는 참가할 수 없음")
    void joinContest_canceledContest() {
        CodeBattleContest canceledContest = createContest(ContestStatus.CANCELED);
        when(contestRepository.findById(1L)).thenReturn(Optional.of(canceledContest));

        assertThatThrownBy(() -> participantService.joinContest(1L, 2L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("종료되거나 취소된 대회에는 참가할 수 없습니다.");
    }

    @Test
    @DisplayName("대회 참가 취소 성공")
    void cancelJoinContest_success() {
        CodeBattleParticipant participant = new CodeBattleParticipant(testUser, testContest, 0, null);
        when(participantRepository.findByUserIdAndContestId(2L, 1L)).thenReturn(Optional.of(participant));

        participantService.cancelJoinContest(1L, 2L);

        verify(participantRepository).delete(participant);
    }

    @Test
    @DisplayName("대회 참가 취소 - 대회가 존재하지만 참가 내역이 없으면 예외")
    void cancelJoinContest_noParticipation() {
        when(participantRepository.findByUserIdAndContestId(2L, 1L)).thenReturn(Optional.empty());
        when(contestRepository.existsById(1L)).thenReturn(true);

        assertThatThrownBy(() -> participantService.cancelJoinContest(1L, 2L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("참가 내역이 없습니다.");
    }

    @Test
    @DisplayName("대회 참가 취소 - 대회가 없으면 예외")
    void cancelJoinContest_contestNotFound() {
        when(participantRepository.findByUserIdAndContestId(2L, 99L)).thenReturn(Optional.empty());
        when(contestRepository.existsById(99L)).thenReturn(false);

        assertThatThrownBy(() -> participantService.cancelJoinContest(99L, 2L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("해당 대회를 찾을 수 없습니다: 99");
    }

    @Test
    @DisplayName("대회 참가자 목록 조회 성공")
    void getContestParticipants_success() {
        Page<CodeBattleParticipant> participants = new PageImpl<>(List.of());
        when(contestRepository.existsById(1L)).thenReturn(true);
        when(participantRepository.findAllByContestId(eq(1L), any(Pageable.class))).thenReturn(participants);

        Page<ContestParticipantResponse> result =
                participantService.getContestParticipants(1L, Pageable.unpaged());

        assertThat(result).isEmpty();
        verify(participantRepository).findAllByContestId(1L, Pageable.unpaged());
    }

    @Test
    @DisplayName("대회 참가자 목록 조회 - 대회가 없으면 예외")
    void getContestParticipants_contestNotFound() {
        when(contestRepository.existsById(99L)).thenReturn(false);

        assertThatThrownBy(() -> participantService.getContestParticipants(99L, Pageable.unpaged()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("해당 대회를 찾을 수 없습니다: 99");
    }

    @Test
    @DisplayName("테스트 코드 제출 - 관리자가 아니면 예외")
    void testerCodesSubmit_notAdmin() {
        assertThatThrownBy(() -> participantService.testerCodesSubmit(2L, 1L, buildTestSubmitRequest(1, 1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("테스트 코드 제출은 관리자만 수행할 수 있습니다.");
    }

    @Test
    @DisplayName("테스트 코드 제출 - 범위가 잘못되면 예외")
    void testerCodesSubmit_invalidRange() {
        assertThatThrownBy(() -> participantService.testerCodesSubmit(1L, 1L, buildTestSubmitRequest(0, 1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("1~50 사이의 숫자를 입력해주세요. (from <= to)");
    }

    @Test
    @DisplayName("테스트 코드 제출 - 대회가 없으면 예외")
    void testerCodesSubmit_contestNotFound() {
        when(contestRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> participantService.testerCodesSubmit(1L, 99L, buildTestSubmitRequest(1, 1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("해당 ID의 대회를 찾을 수 없습니다: 99");
    }

    @Test
    @DisplayName("테스트 코드 제출 - 기존 테스트 계정으로 제출")
    void testerCodesSubmit_existingUser() {
        TestSubmitRequest request = buildTestSubmitRequest(1, 1);
        when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
        when(userRepository.findByEmail("test_01@test.com")).thenReturn(Optional.of(testUser));
        when(participantRepository.findByUserIdAndContestId(2L, 1L))
                .thenReturn(Optional.of(new CodeBattleParticipant(testUser, testContest, 0, null)));

        String result = participantService.testerCodesSubmit(1L, 1L, request);

        assertThat(result).isEqualTo("1~1번 유저 코드 제출 완료");
        ArgumentCaptor<CodeSubmitRequest> captor = ArgumentCaptor.forClass(CodeSubmitRequest.class);
        verify(codeService).submitCode(eq(2L), captor.capture());
        assertThat(captor.getValue().getContestId()).isEqualTo(1L);
        assertThat(captor.getValue().getLanguage()).isEqualTo(Language.CPP);
        assertThat(captor.getValue().getSourceCode()).isEqualTo("int main(){}");
    }

    @Test
    @DisplayName("테스트 코드 제출 - 계정과 참가 정보를 생성한 후 제출")
    void testerCodesSubmit_createsUserAndParticipant() {
        TestSubmitRequest request = buildTestSubmitRequest(1, 1);
        Profile profile = org.mockito.Mockito.mock(Profile.class);
        when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
        when(userRepository.findByEmail("test_01@test.com")).thenReturn(Optional.empty());
        when(profileService.createProfile(any(Users.class), eq("test_01"))).thenReturn(profile);
        when(userRepository.save(any(Users.class))).thenAnswer(invocation -> {
            Users user = invocation.getArgument(0);
            ReflectionTestUtils.setField(user, "id", 3L);
            return user;
        });
        when(participantRepository.findByUserIdAndContestId(3L, 1L)).thenReturn(Optional.empty());

        String result = participantService.testerCodesSubmit(1L, 1L, request);

        assertThat(result).isEqualTo("1~1번 유저 코드 제출 완료");
        verify(userRepository).save(any(Users.class));
        verify(participantRepository).save(any(CodeBattleParticipant.class));
        verify(codeService).submitCode(eq(3L), any(CodeSubmitRequest.class));
    }

    private CodeBattleContest createContest(ContestStatus status) {
        return CodeBattleContest.create(
                "Test Contest", "Description", status,
                false, 3, 256, "judge code", Language.CPP, 10,
                null, null, null, null, testUser);
    }

    private TestSubmitRequest buildTestSubmitRequest(int from, int to) {
        TestSubmitRequest request = new TestSubmitRequest();
        request.setFrom(from);
        request.setTo(to);
        request.setLanguage(Language.CPP);
        request.setSourceCode("int main(){}");
        return request;
    }
}
