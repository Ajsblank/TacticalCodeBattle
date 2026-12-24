package com.asap.server.dto.response;

import java.time.LocalDateTime;
import java.util.List;

import com.asap.server.domain.CodeBattleContest;
import com.asap.server.global.type.ContestStatus;
import com.asap.server.global.type.CodeLanguage;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class ContestDetailAdminResponse {

  private Long id;
  private String title;
  private String description;
  private Boolean isCertified;
  private Integer timeLimitSec;
  private Integer memoryLimitMb;
  private String judgeCode;
  private CodeLanguage judgeLanguage;
  private List<SampleCodeResponse> sampleCodes;
  private List<ExampleAiResponse> exampleAiCodes;
  private ContestStatus status;
  private String visualizationHtml;
  private String soloPlayHtml;

  @JsonFormat(pattern = "yyyy-MM-dd HH:mm")
  private LocalDateTime startDate;

  @JsonFormat(pattern = "yyyy-MM-dd HH:mm")
  private LocalDateTime endDate;

  private Integer maxParticipants;
  private LocalDateTime createdAt;

  public static ContestDetailAdminResponse from(CodeBattleContest contest, List<ExampleAiResponse> exampleAiCodes,
      List<SampleCodeResponse> sampleCodes) {
    return ContestDetailAdminResponse.builder()
        .id(contest.getId())
        .title(contest.getTitle())
        .description(contest.getDescription())
        .isCertified(contest.getIsCertified())
        .timeLimitSec(contest.getTimeLimitSec())
        .memoryLimitMb(contest.getMemoryLimitMB())
        .judgeCode(contest.getJudgeCode())
        .judgeLanguage(contest.getJudgeLanguage())
        .exampleAiCodes(exampleAiCodes)
        .sampleCodes(sampleCodes)
        .status(contest.getStatus())
        .startDate(contest.getStartDate())
        .endDate(contest.getEndDate())
        .maxParticipants(contest.getMaxParticipants())
        .createdAt(contest.getCreatedAt())
        .visualizationHtml(contest.getVisualizationHtml())
        .soloPlayHtml(contest.getSoloPlayHtml())
        .build();
  }
}
