package com.asap.server.dto.request;

import com.asap.server.global.type.CodeLanguage;

import jakarta.persistence.Column;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CodeBattleTestRequest {
    @NotNull
    private Long contestId;
    @Column(columnDefinition = "language1", nullable = false)
    private CodeLanguage language1;
    @Column(columnDefinition = "language2", nullable = false)
    private CodeLanguage language2;
    @Column
    private CodeLanguage judgeLanguage = CodeLanguage.CPP;
    @NotBlank
    private String sourceCode1;
    @NotBlank
    private String sourceCode2;
}