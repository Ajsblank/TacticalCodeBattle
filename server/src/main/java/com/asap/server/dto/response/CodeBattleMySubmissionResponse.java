package com.asap.server.dto.response;

import java.time.LocalDateTime;
import java.util.List;

import com.asap.server.global.type.Language;

public record CodeBattleMySubmissionResponse(
        Long submissionId, Language language, LocalDateTime submittedAt, List<MatchResult> results) {

    public record MatchResult(Long matchId, Long aiId, String status, String log) {
    }
}
