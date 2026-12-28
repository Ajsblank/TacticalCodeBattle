package com.asap.server.dto.record;

import com.asap.server.global.type.CodeLanguage;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Builder;

@Builder
public record EnqueueMatchRequest(
        Long matchId,
        Integer timeLimitSec,
        Integer memoryLimitMB,
        Languages languages,
        Codes codes,

        @JsonIgnore
        String competitionType,

        @JsonIgnore
        String queueKey
) {
    public record Codes(
            String judgeCode,
            String user1Code,
            String user2Code
    ) {
    }
    public record Languages(
            CodeLanguage judgeLanguage,
            CodeLanguage user1Language,
            CodeLanguage user2Language
    ) {
    }
}
