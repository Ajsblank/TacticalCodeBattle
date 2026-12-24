package com.asap.server.dto.record;

import com.asap.server.domain.CodeBattleSubmission;
import com.asap.server.global.type.CodeLanguage;
import lombok.Builder;

@Builder
public record EnqueueMatchRequest(
        Long matchId,
        Integer timeLimitSec,
        Integer memoryLimitMB,
        String judgeCode,
        CodeLanguage judgeLanguage,
        CodeLanguage user1Language,
        CodeLanguage user2Language,
        String user1Code,
        String user2Code,
        String competitionType,
        String queueKey
) {
}
