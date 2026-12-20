package com.asap.server.dto.record;
import java.util.List;

public record FinalResult (int totalParticipants, List<Standing> standings) {}
