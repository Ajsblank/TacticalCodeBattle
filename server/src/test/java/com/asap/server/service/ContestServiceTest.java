package com.asap.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.asap.server.domain.CodeBattleContest;
import com.asap.server.domain.ContestReviewer;
import com.asap.server.domain.Users;
import com.asap.server.dto.request.CreateCertifiedContestRequest;
import com.asap.server.dto.request.CreateUncertifiedContestRequest;
import com.asap.server.dto.request.ExampleAiRequest;
import com.asap.server.dto.request.SampleCodeRequest;
import com.asap.server.dto.request.UpdateContestRequest;
import com.asap.server.dto.response.ContestDetailResponse;
import com.asap.server.dto.response.ContestDetailAdminResponse;
import com.asap.server.dto.response.ContestCreateResponse;
import com.asap.server.dto.response.CodeBattleMySubmissionResponse;
import com.asap.server.global.type.ContestStatus;
import com.asap.server.global.type.CodeLanguage;
import com.asap.server.global.type.QueueStatus;
import com.asap.server.repository.CodeBattleContestRepository;
import com.asap.server.repository.CodeBattleExampleAIRepository;
import com.asap.server.repository.CodeBattleMatchRepository;
import com.asap.server.repository.CodeBattleSampleCodeRepository;
import com.asap.server.repository.CodeBattleSubmissionRepository;
import com.asap.server.repository.ContestReviewerRepository;
import com.asap.server.repository.usersRepository;

import jakarta.validation.Validation;

@ExtendWith(MockitoExtension.class)
@DisplayName("ContestService 단위 테스트")
class ContestServiceTest {

        @Mock
        private CodeBattleContestRepository contestRepository;
        @Mock
        private CodeBattleExampleAIRepository exampleAIRepository;
        @Mock
        private ContestReviewerRepository reviewerRepository;
        @Mock
        private usersRepository userRepository;
        @Mock
        private ContestRunService contestRun;
        @Mock
        private CodeBattleMatchRepository matchRepository;
        @Mock
        private CodeBattleSampleCodeRepository sampleCodeRepository;
        @Mock
        private CodeBattleSubmissionRepository submissionRepository;

        @InjectMocks
        private ContestService contestService;

        private Users testUser;
        private CodeBattleContest testContest;

        @BeforeEach
        void setUp() {
                testUser = Users.builder()
                                .id(1L)
                                .email("creator@test.com")
                                .password("encodedPassword")
                                .build();

                testContest = CodeBattleContest.builder().title("Test Contest").description("Description")
                                .status(ContestStatus.TEST).isCertified(false).timeLimitSec(3).memoryLimitMB(256)
                                .judgeCode("judge code").judgeLanguage(CodeLanguage.CPP).maxParticipants(10)
                                .creator(testUser).build();
                ReflectionTestUtils.setField(testContest, "id", 1L);
                TransactionSynchronizationManager.initSynchronization();
        }

        @AfterEach
        void tearDown() {
                TransactionSynchronizationManager.clearSynchronization();
        }

        @Test
        void mySubmissions_includeEmptyAndPendingMatches() {
                var first = mock(CodeBattleSubmissionRepository.SubmissionSummary.class);
                var second = mock(CodeBattleSubmissionRepository.SubmissionSummary.class);
                var completed = mock(CodeBattleMatchRepository.SubmissionMatch.class);
                var pending = mock(CodeBattleMatchRepository.SubmissionMatch.class);
                when(first.getSubmissionId()).thenReturn(10L);
                when(first.getLanguage()).thenReturn(CodeLanguage.CPP);
                when(second.getSubmissionId()).thenReturn(11L);
                when(second.getLanguage()).thenReturn(CodeLanguage.JAVA);
                when(completed.getSubmissionId()).thenReturn(10L);
                when(completed.getMatchId()).thenReturn(20L);
                when(completed.getAiId()).thenReturn(1L);
                when(completed.getMatchStatus()).thenReturn(QueueStatus.DONE);
                when(completed.getWinnerId()).thenReturn(2L);
                when(completed.getLog()).thenReturn("WIN LOSE");
                when(pending.getSubmissionId()).thenReturn(10L);
                when(pending.getMatchId()).thenReturn(21L);
                when(pending.getAiId()).thenReturn(2L);
                when(pending.getMatchStatus()).thenReturn(QueueStatus.QUEUED);
                when(submissionRepository.findSummaries(5L, 2L)).thenReturn(List.of(first, second));
                when(matchRepository.findAiMatchesForSubmissions(List.of(10L, 11L), 5L, 2L, 1L))
                                .thenReturn(List.of(completed, pending));

                List<CodeBattleMySubmissionResponse> result = contestService.getMySubmissionsWithAi(2L, 5L);

                assertThat(result).hasSize(2);
                assertThat(result.get(0).results()).extracting(CodeBattleMySubmissionResponse.MatchResult::status)
                                .containsExactly("WIN", "PENDING");
                assertThat(result.get(0).results().get(0).log()).isEqualTo("WIN LOSE");
                assertThat(result.get(1).results()).isEmpty();
        }

        @Test
        void mySubmissions_emptyDoesNotQueryMatches() {
                when(submissionRepository.findSummaries(5L, 2L)).thenReturn(List.of());
                assertThat(contestService.getMySubmissionsWithAi(2L, 5L)).isEmpty();
                verifyNoInteractions(matchRepository);
        }
        // ─────────────────────────────────────────────────────────────
        // createUncertifiedContest
        // ─────────────────────────────────────────────────────────────

        @Test
        @DisplayName("비인증 대회 생성 성공 (TEST 상태 - 날짜 없음)")
        void createUncertifiedContest_success_testStatus() throws IOException {
                when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
                when(contestRepository.save(any(CodeBattleContest.class))).thenReturn(testContest);

                ContestCreateResponse response = contestService.createUncertifiedContest(1L,
                                buildUncertifiedRequest(ContestStatus.TEST, null, null));

                assertThat(response.id()).isEqualTo(1L);
                verify(contestRepository).save(any(CodeBattleContest.class));
                verifyNoInteractions(contestRun);
                TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit());
                verify(contestRun).initSwissContest(1L);
                verify(contestRun).registerContest(1L);
        }

        @Test
        @DisplayName("비인증 대회 생성 성공 (PLANNED 상태 - 미래 날짜)")
        void createUncertifiedContest_success_plannedStatus() throws IOException {
                LocalDateTime start = LocalDateTime.now().plusDays(1);
                LocalDateTime end = LocalDateTime.now().plusDays(2);

                when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
                when(contestRepository.save(any(CodeBattleContest.class))).thenReturn(testContest);

                ContestCreateResponse response = contestService.createUncertifiedContest(1L,
                                buildUncertifiedRequest(ContestStatus.PLANNED, start, end));

                assertThat(response.id()).isEqualTo(1L);
                ArgumentCaptor<CodeBattleContest> captor = ArgumentCaptor.forClass(CodeBattleContest.class);
                verify(contestRepository).save(captor.capture());
                assertThat(captor.getValue().getStatus()).isEqualTo(ContestStatus.PLANNED);
                assertThat(captor.getValue().getStartDate()).isEqualTo(start);
                assertThat(captor.getValue().getEndDate()).isEqualTo(end);
                assertThat(captor.getValue().getIsCertified()).isFalse();
        }

        @Test
        @DisplayName("비인증 대회 생성 - 사용자 없으면 예외")
        void createUncertifiedContest_userNotFound() {
                when(userRepository.findById(99L)).thenReturn(Optional.empty());

                assertThatThrownBy(() -> contestService.createUncertifiedContest(99L,
                                buildUncertifiedRequest(ContestStatus.TEST, null, null)))
                                .isInstanceOf(IllegalArgumentException.class)
                                .hasMessageContaining("사용자를 찾을 수 없습니다.");
        }

        @Test
        @DisplayName("비인증 대회 생성 - 샘플 코드 누락 시 예외")
        void createUncertifiedContest_missingRequiredCodes() {
                when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));

                CreateUncertifiedContestRequest request = buildUncertifiedRequest(ContestStatus.TEST, null, null);
                request.setSampleCodes(null);

                assertThatThrownBy(() -> contestService.createUncertifiedContest(1L, request))
                                .isInstanceOf(IllegalArgumentException.class)
                                .hasMessageContaining("sampleCode");
        }

        @Test
        void createUncertifiedContest_missingJudgeCode() {
                when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
                var request = buildUncertifiedRequest(ContestStatus.TEST, null, null);
                request.setJudgeCode(" ");

                assertThatThrownBy(() -> contestService.createUncertifiedContest(1L, request))
                                .isInstanceOf(IllegalArgumentException.class)
                                .hasMessageContaining("judgeCode");
        }

        // ─────────────────────────────────────────────────────────────
        // createCertifiedContest
        // ─────────────────────────────────────────────────────────────

        @Test
        @DisplayName("인증 대회 생성 성공 (TEST 상태)")
        void createCertifiedContest_success_testStatus() throws IOException {
                testContest.setIsCertified(true);

                when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
                when(contestRepository.save(any(CodeBattleContest.class))).thenReturn(testContest);

                ContestCreateResponse response = contestService.createCertifiedContest(1L,
                                buildCertifiedRequest(ContestStatus.TEST, null, null));

                assertThat(response.id()).isEqualTo(1L);
                ArgumentCaptor<CodeBattleContest> captor = ArgumentCaptor.forClass(CodeBattleContest.class);
                verify(contestRepository).save(captor.capture());
                assertThat(captor.getValue().getIsCertified()).isTrue();
                ArgumentCaptor<ContestReviewer> reviewerCaptor = ArgumentCaptor.forClass(ContestReviewer.class);
                verify(reviewerRepository).save(reviewerCaptor.capture());
                assertThat(reviewerCaptor.getValue().getContest()).isSameAs(testContest);
                assertThat(reviewerCaptor.getValue().getReviewerEmail()).isEqualTo("reviewer@test.com");
                verifyNoInteractions(contestRun);
                TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit());
                verify(contestRun).initSwissContest(1L);
                verify(contestRun).registerContest(1L);
        }

        @Test
        @DisplayName("인증 대회 생성 - exampleAiCodes 누락 시 예외")
        void createCertifiedContest_missingExampleAiCodes() {
                when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));

                CreateCertifiedContestRequest request = buildCertifiedRequest(ContestStatus.TEST, null, null);
                request.setExampleAiCodes(null);

                assertThatThrownBy(() -> contestService.createCertifiedContest(1L, request))
                                .isInstanceOf(IllegalArgumentException.class)
                                .hasMessageContaining("exampleAiCodes");
        }

        @Test
        void certifiedRequest_requiresVisualizationHtml() {
                var request = buildCertifiedRequest(ContestStatus.TEST, null, null);
                request.setVisualizationHtml(null);
                try (var factory = Validation.buildDefaultValidatorFactory()) {
                        assertThat(factory.getValidator().validate(request))
                                        .anyMatch(violation -> violation.getPropertyPath().toString()
                                                        .equals("visualizationHtml"));
                }
        }

        // ─────────────────────────────────────────────────────────────
        // getContestById
        // ─────────────────────────────────────────────────────────────

        @Test
        @DisplayName("대회 조회 - 없는 대회 예외")
        void getContestById_notFound() {
                when(contestRepository.findById(99L)).thenReturn(Optional.empty());

                assertThatThrownBy(() -> contestService.getContestById(99L))
                                .isInstanceOf(IllegalArgumentException.class)
                                .hasMessageContaining("해당 ID의 대회를 찾을 수 없습니다");
        }

        // ─────────────────────────────────────────────────────────────
        // updateContest
        // ─────────────────────────────────────────────────────────────

        @Test
        @DisplayName("비인증 대회 수정 성공 - 날짜 변경 없음")
        void updateContest_uncertified_noDateChange() {
                when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
                when(exampleAIRepository.findByContestIdOrderByExampleOrderAsc(any())).thenReturn(List.of());
                when(sampleCodeRepository.findByContestIdOrderBySampleOrderAsc(any())).thenReturn(List.of());

                UpdateContestRequest request = new UpdateContestRequest();
                request.setTitle("Updated Title");
                request.setExampleAiCodes(List.of());
                request.setSampleCodes(List.of());

                ContestDetailResponse response = contestService.updateContest(1L, 1L, request);

                assertThat(response.getTitle()).isEqualTo("Updated Title");
        }

        @Test
        @DisplayName("대회 수정 - 대회 없음 예외")
        void updateContest_contestNotFound() {
                when(contestRepository.findById(99L)).thenReturn(Optional.empty());

                assertThatThrownBy(() -> contestService.updateContest(1L, 99L, new UpdateContestRequest()))
                                .isInstanceOf(IllegalArgumentException.class)
                                .hasMessageContaining("대회를 찾을 수 없습니다");
        }

        @Test
        void updateContest_notCreator() {
                when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
                assertThatThrownBy(() -> contestService.updateContest(2L, 1L, new UpdateContestRequest()))
                                .isInstanceOf(IllegalArgumentException.class)
                                .hasMessageContaining("대회 개최자");
        }

        // ─────────────────────────────────────────────────────────────
        // deleteContest
        // ─────────────────────────────────────────────────────────────

        @Test
        @DisplayName("대회 삭제 성공")
        void deleteContest_success() {
                when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
                contestService.deleteContest(1L, 1L);

                verify(contestRepository).delete(testContest);
        }

        @Test
        void deleteContest_notCreatorOrAdmin() {
                when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
                assertThatThrownBy(() -> contestService.deleteContest(2L, 1L))
                                .isInstanceOf(IllegalArgumentException.class)
                                .hasMessageContaining("대회 개최자");
                verify(contestRepository, org.mockito.Mockito.never()).delete(any());
        }

        // ─────────────────────────────────────────────────────────────
        // getContestPage
        // ─────────────────────────────────────────────────────────────

        @Test
        @DisplayName("상태 필터로 대회 목록 조회")
        void getContestPage_withStatus() {
                Page<CodeBattleContestRepository.ContestListProjection> emptyPage = new PageImpl<>(List.of());
                when(contestRepository.findByStatusAndDeletedAtIsNull(any(), any())).thenReturn(emptyPage);

                Page<?> result = contestService.getContestList(ContestStatus.TEST, Pageable.unpaged());

                assertThat(result).isNotNull();
        }

        @Test
        @DisplayName("전체 대회 목록 조회 - 상태 필터 없음")
        void getContestPage_noStatus() {
                Page<CodeBattleContestRepository.ContestListProjection> emptyPage = new PageImpl<>(List.of());
                when(contestRepository.findAllByDeletedAtIsNull(any())).thenReturn(emptyPage);

                Page<?> result = contestService.getContestList(null, Pageable.unpaged());

                assertThat(result).isNotNull();
        }

        // ─────────────────────────────────────────────────────────────
        // getContestResponse / getContestDetailResponse
        // ─────────────────────────────────────────────────────────────

        @Test
        @DisplayName("대회 응답 조회 성공")
        void getContestResponse_success() {
                when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
                when(exampleAIRepository.findByContestIdOrderByExampleOrderAsc(any())).thenReturn(List.of());
                when(sampleCodeRepository.findByContestIdOrderBySampleOrderAsc(any())).thenReturn(List.of());

                ContestDetailResponse response = contestService.getContestDetail(1L);

                assertThat(response).isNotNull();
        }

        @Test
        @DisplayName("대회 상세 응답 조회 성공")
        void getContestDetailResponse_success() {
                when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
                when(exampleAIRepository.findByContestIdOrderByExampleOrderAsc(any())).thenReturn(List.of());
                when(sampleCodeRepository.findByContestIdOrderBySampleOrderAsc(any())).thenReturn(List.of());

                ContestDetailAdminResponse response = contestService.getContestDetailResponse(1L, 1L);

                assertThat(response).isNotNull();
        }

        @Test
        void getContestDetailResponse_notCreator() {
                when(contestRepository.findById(1L)).thenReturn(Optional.of(testContest));
                assertThatThrownBy(() -> contestService.getContestDetailResponse(2L, 1L))
                                .isInstanceOf(IllegalArgumentException.class)
                                .hasMessageContaining("대회 개최자");
        }

        // ─────────────────────────────────────────────────────────────
        // Helper
        // ─────────────────────────────────────────────────────────────

        private CreateUncertifiedContestRequest buildUncertifiedRequest(
                        ContestStatus status, LocalDateTime start, LocalDateTime end) {

                ExampleAiRequest ai = new ExampleAiRequest();
                ai.setCode("int main() { return 0; }");
                ai.setDescription("test AI");

                SampleCodeRequest sample = new SampleCodeRequest();
                sample.setCode("int main() { return 0; }");
                sample.setLanguage(CodeLanguage.CPP);

                CreateUncertifiedContestRequest req = new CreateUncertifiedContestRequest();
                req.setTitle("Test Contest");
                req.setDescription("Description");
                req.setTimeLimitSec(3);
                req.setMemoryLimitMb(256);
                req.setMaxParticipants(10);
                req.setStatus(status);
                req.setStartDate(start);
                req.setEndDate(end);
                req.setJudgeCode("int main() { return 0; }");
                req.setSampleCodes(List.of(sample));
                req.setExampleAiCodes(List.of(ai));
                return req;
        }

        private CreateCertifiedContestRequest buildCertifiedRequest(
                        ContestStatus status, LocalDateTime start, LocalDateTime end) {

                ExampleAiRequest ai = new ExampleAiRequest();
                ai.setCode("int main() { return 0; }");
                ai.setDescription("test AI");

                SampleCodeRequest sample = new SampleCodeRequest();
                sample.setCode("int main() { return 0; }");
                sample.setLanguage(CodeLanguage.CPP);

                CreateCertifiedContestRequest req = new CreateCertifiedContestRequest();
                req.setTitle("Certified Contest");
                req.setDescription("Description");
                req.setTimeLimitSec(3);
                req.setMemoryLimitMb(256);
                req.setMaxParticipants(10);
                req.setStatus(status);
                req.setStartDate(start);
                req.setEndDate(end);
                req.setJudgeCode("int main() { return 0; }");
                req.setSampleCodes(List.of(sample));
                req.setExampleAiCodes(List.of(ai));
                req.setReviewerEmails(List.of("reviewer@test.com"));
                req.setVisualizationHtml("<html>viz</html>");
                req.setSoloPlayHtml("<html>solo</html>");
                return req;
        }
}
