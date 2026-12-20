package com.asap.server.dto.response;

import java.util.List;
import java.util.Map;

import com.asap.server.dto.record.Standing;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record FinalResultResponse (int totalParticipants, Map<Long, String> nickname, List<Standing> finalStandings) {
}
