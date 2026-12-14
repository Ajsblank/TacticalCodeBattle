package com.asap.server.dto.request;

import java.time.LocalDateTime;
import java.util.List;

import com.asap.server.global.type.ContestStatus;
import com.asap.server.global.type.Language;

public interface ContestCreateRequest {
    String getTitle();
    String getDescription();
    Integer getTimeLimitSec();
    Integer getMemoryLimitMb();
    ContestStatus getStatus();
    LocalDateTime getStartDate();
    LocalDateTime getEndDate();
    Integer getMaxParticipants();
    String getJudgeCode();
    Language getJudgeLanguage();
    String getVisualizationHtml();
    String getSoloPlayHtml();
    List<SampleCodeRequest> getSampleCodes();
    List<ExampleAiRequest> getExampleAiCodes();
    boolean isCertified();
}
