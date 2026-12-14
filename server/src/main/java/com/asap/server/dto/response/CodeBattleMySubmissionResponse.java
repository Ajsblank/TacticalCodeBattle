package com.asap.server.dto.response;

import com.asap.server.domain.CodeBattleSubmission;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@AllArgsConstructor
public class CodeBattleMySubmissionResponse {
    private Long submissionId; // 제출 번호
    private String code;
    private CodeBattleAiMatchResult result; // 결과(AI번호, 승패, 로그)

    public static CodeBattleMySubmissionResponse of(CodeBattleSubmission submission, CodeBattleAiMatchResult result) {
        return CodeBattleMySubmissionResponse.builder()
                .submissionId(submission.getId())
                .code(submission.getCode())
                .result(result)
                .build();
    }
}