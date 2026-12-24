package com.asap.server.dto.record;

import java.util.List;

public record Standing(Long userId, int wins, int draws, int losses, int rank, int points,
                       List<Long> matchIds, List<Long> opponents) {
}
