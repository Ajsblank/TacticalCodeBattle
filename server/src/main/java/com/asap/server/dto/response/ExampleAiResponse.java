package com.asap.server.dto.response;

import com.asap.server.global.type.CodeLanguage;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class ExampleAiResponse {
  private String code;
  private String description;
  private CodeLanguage language;
}
