package com.asap.server.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.asap.server.domain.ContestParticipant;
import com.asap.server.domain.Profile;
import org.springframework.stereotype.Service;
import com.asap.server.repository.ProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class CommonService {
    private final ProfileRepository profileRepository;

    public Map<Long, String> getNicknameTagMap(List<Long> userIds) {
        return profileRepository.findByUserIdIn(userIds).stream()
                .collect(Collectors.toMap(
                        p -> p.getUser().getId(),
                        p -> p.getNickname() + "-" + String.format("%04d", p.getTag())));
    }

    public String getNicknameTag(Long userId) {
        return profileRepository.findByUserId(userId)
                .map(p -> p.getNickname() + "-" + String.format("%04d", p.getTag()))
                .orElse(null);
    }

    public Map<Long, String> buildParticipantMap(List<ContestParticipant> participants) {
        Map<Long, String> map = new LinkedHashMap<>();
        for (ContestParticipant p : participants) {
            Profile profile = p.getUser().getProfile();
            if (profile == null)
                continue;
            String nameTag = profile.getNickname() + "-" + String.format("%04d", profile.getTag());
            map.put(p.getUser().getId(), nameTag);
        }
        return map;
    }
}
