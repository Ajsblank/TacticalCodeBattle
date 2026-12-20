package com.asap.server.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import com.asap.server.dto.request.CreateCertifiedContestRequest;
import com.asap.server.dto.request.CreateUncertifiedContestRequest;
import com.asap.server.dto.request.UpdateContestRequest;
import com.asap.server.dto.request.ValidateContestRequest;
import com.asap.server.dto.response.ContestCreateResponse;
import com.asap.server.dto.response.ContestDetailAdminResponse;
import com.asap.server.dto.response.ContestDetailResponse;
import com.asap.server.dto.response.ContestListResponse;
import com.asap.server.global.type.ContestStatus;
import com.asap.server.service.ContestService;

@ExtendWith(MockitoExtension.class)
class ContestControllerTest {

    @Mock private ContestService contestService;
    @InjectMocks private ContestController controller;

    @Test
    void createUncertified_passesAuthenticatedUserAndRequest() {
        var request = new CreateUncertifiedContestRequest();
        var response = new ContestCreateResponse(7L);
        when(contestService.createUncertifiedContest(2L, request)).thenReturn(response);

        var result = controller.createContest(request, 2L);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).isSameAs(response);
    }

    @Test
    void createCertified_passesAuthenticatedUserAndRequest() {
        var request = new CreateCertifiedContestRequest();
        var response = new ContestCreateResponse(7L);
        when(contestService.createCertifiedContest(2L, request)).thenReturn(response);

        assertThat(controller.createCertifiedContest(request, 2L).getBody()).isSameAs(response);
    }

    @Test
    void list_passesStatusAndPageable() {
        Pageable pageable = Pageable.unpaged();
        Page<ContestListResponse> page = new PageImpl<>(List.of());
        when(contestService.getContestList(ContestStatus.TEST, pageable)).thenReturn(page);

        assertThat(controller.getContestList(ContestStatus.TEST, pageable).getBody()).isSameAs(page);
    }

    @Test
    void detail_returnsServiceResult() {
        var response = mock(ContestDetailResponse.class);
        when(contestService.getContestDetail(7L)).thenReturn(response);
        assertThat(controller.getContestDetail(7L).getBody()).isSameAs(response);
    }

    @Test
    void adminDetail_passesAuthenticatedUser() {
        var response = mock(ContestDetailAdminResponse.class);
        when(contestService.getContestDetailResponse(2L, 7L)).thenReturn(response);
        assertThat(controller.getContestDetailAdmin(2L, 7L).getBody()).isSameAs(response);
    }

    @Test
    void adminDetail_propagatesAuthorizationFailure() {
        when(contestService.getContestDetailResponse(3L, 7L))
                .thenThrow(new IllegalArgumentException("권한 없음"));
        assertThatThrownBy(() -> controller.getContestDetailAdmin(3L, 7L))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("권한 없음");
    }

    @Test
    void update_passesAuthenticatedUserAndRequest() {
        var request = new UpdateContestRequest();
        var response = mock(ContestDetailResponse.class);
        when(contestService.updateContest(2L, 7L, request)).thenReturn(response);
        assertThat(controller.updateContestCertified(2L, 7L, request).getBody()).isSameAs(response);
    }

    @Test
    void submissions_useAuthenticatedUser() {
        when(contestService.getMySubmissionsWithAi(2L, 7L)).thenReturn(List.of());
        assertThat(controller.getMySubmissionWithAi(2L, 7L).getBody()).isEmpty();
        verify(contestService).getMySubmissionsWithAi(2L, 7L);
    }

    @Test
    void delete_passesAuthenticatedUserAndReturnsNoContent() {
        assertThat(controller.deleteContest(7L, 2L).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(contestService).deleteContest(2L, 7L);
    }

    @Test
    void delete_propagatesAuthorizationFailure() {
        doThrow(new IllegalArgumentException("권한 없음")).when(contestService).deleteContest(3L, 7L);
        assertThatThrownBy(() -> controller.deleteContest(7L, 3L))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("권한 없음");
    }

    @Test
    void validate_returnsAccepted() {
        var request = new ValidateContestRequest();
        assertThat(controller.validateContestCodes(2L, request).getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        verify(contestService).validateContestCodes(2L, request);
    }
}
