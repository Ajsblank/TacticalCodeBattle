package com.asap.server.dto.request;

import com.asap.server.global.type.CodeLanguage;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TestSubmitRequest {
  int from;
  int to;
  CodeLanguage language;
  String sourceCode;
}
