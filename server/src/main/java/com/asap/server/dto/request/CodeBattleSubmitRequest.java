package com.asap.server.dto.request;

import com.asap.server.global.type.CodeLanguage;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CodeBattleSubmitRequest {

  @NotNull
  private Long userId;

  @NotNull
  private Long contestId;

  @NotNull
  private CodeLanguage language;
}