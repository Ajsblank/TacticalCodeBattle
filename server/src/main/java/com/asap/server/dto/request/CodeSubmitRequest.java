package com.asap.server.dto.request;

import com.asap.server.global.type.CodeLanguage;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CodeSubmitRequest {
    @NotNull
    private Long contestId;
    @NotNull
    private CodeLanguage language;
    @NotBlank
    private String sourceCode;
}