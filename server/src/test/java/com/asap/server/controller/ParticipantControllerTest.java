package com.asap.server.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.asap.server.dto.request.TestSubmitRequest;
import com.asap.server.dto.response.ContestParticipantResponse;
import com.asap.server.service.ParticipantService;

@ExtendWith(MockitoExtension.class)
@DisplayName("ParticipantController 단위 테스트")
class ParticipantControllerTest {

    @Mock
    private ParticipantService participantService;

    @InjectMocks
    private ParticipantController participantController;

    @Test
    @DisplayName("대회 참가 신청을 서비스에 위임")
    void joinContest_success() {
        ResponseEntity<String> result = participantController.joinContest(1L, 2L);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).contains("참가 신청이 완료되었습니다");
        verify(participantService).joinContest(1L, 2L);
    }

    @Test
    @DisplayName("대회 참가 취소를 서비스에 위임")
    void cancelJoinContest_success() {
        ResponseEntity<String> result = participantController.cancelJoinContest(1L, 2L);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).contains("참가 취소가 완료되었습니다");
        verify(participantService).cancelJoinContest(1L, 2L);
    }

    @Test
    @DisplayName("대회 참가자 목록 조회를 서비스에 위임")
    void getContestParticipants_success() {
        Page<ContestParticipantResponse> page = new PageImpl<>(List.of());
        when(participantService.getContestParticipants(1L, Pageable.unpaged())).thenReturn(page);

        ResponseEntity<Page<ContestParticipantResponse>> result =
                participantController.getContestParticipants(1L, Pageable.unpaged());

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).isSameAs(page);
    }

    @Test
    @DisplayName("테스트 코드 제출을 서비스에 위임")
    void testerCodesSubmit_success() {
        TestSubmitRequest request = new TestSubmitRequest();
        request.setFrom(1);
        request.setTo(2);
        when(participantService.testerCodesSubmit(1L, 3L, request))
                .thenReturn("1~2번 유저 코드 제출 완료");

        ResponseEntity<String> result = participantController.testerCodesSubmit(3L, request, 1L);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).isEqualTo("1~2번 유저 코드 제출 완료");
        verify(participantService).testerCodesSubmit(1L, 3L, request);
    }
}
