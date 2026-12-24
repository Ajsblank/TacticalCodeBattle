package com.asap.server.dto.request;

import java.time.LocalDateTime;
import java.util.List;

import com.asap.server.global.json.FlexibleMinuteLocalDateTimeDeserializer;
import com.asap.server.global.type.CodeLanguage;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateContestRequest {
    private String title;
    private String description;
    private Integer timeLimitSec;
    private Integer memoryLimitMb;
    private Integer maxParticipants;

    private String visualizationHtml;
    private String soloPlayHtml;

    private String judgeCode;
    private CodeLanguage judgeLanguage;

    private List<@NotBlank @Email String> reviewerEmails;
    private List<SampleCodeRequest> sampleCodes;
    private List<ExampleAiRequest> exampleAiCodes;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm")
    @JsonAlias("start_date")
    @JsonDeserialize(using = FlexibleMinuteLocalDateTimeDeserializer.class)
    @Schema(description = "대회 시작 시각. 권장 형식: yyyy-MM-dd HH:mm (예: 2026-04-26 18:20). TEST 상태에서는 null로 저장됩니다.", type = "string", format = "date-time", example = "2026-04-26 18:20")
    private LocalDateTime startDate;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm")
    @JsonAlias("end_date")
    @JsonDeserialize(using = FlexibleMinuteLocalDateTimeDeserializer.class)
    @Schema(description = "대회 종료 시각. 권장 형식: yyyy-MM-dd HH:mm (예: 2026-04-26 20:20). TEST 상태에서는 null로 저장됩니다.", type = "string", format = "date-time", example = "2026-04-26 20:20")
    private LocalDateTime endDate;

}
