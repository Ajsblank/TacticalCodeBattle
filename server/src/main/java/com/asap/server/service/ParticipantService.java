package com.asap.server.service;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

import com.asap.server.domain.CodeBattleContest;
import com.asap.server.domain.CodeBattleParticipant;
import com.asap.server.domain.Users;
import com.asap.server.dto.request.CodeSubmitRequest;
import com.asap.server.dto.request.TestSubmitRequest;
import com.asap.server.dto.response.ContestParticipantResponse;
import com.asap.server.global.type.ContestStatus;
import com.asap.server.repository.CodeBattleContestRepository;
import com.asap.server.repository.CodeBattleParticipantRepository;
import com.asap.server.repository.usersRepository;

import lombok.extern.slf4j.Slf4j;
import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Slf4j
@Service
@RequiredArgsConstructor
public class ParticipantService {
    private final CodeBattleParticipantRepository participantRepository;
    private final CodeBattleContestRepository contestRepository;
    private final usersRepository userRepository;
    private final CodeService codeService;
    private final ProfileService profileService;
    @Transactional
    public void joinContest(Long contestId, Long userId) {
        CodeBattleContest contest = contestRepository.findById(contestId)
                .orElseThrow(() -> new IllegalArgumentException("해당 ID의 대회를 찾을 수 없습니다: " + contestId));

        ContestStatus status = contest.getStatus();
        if (status == ContestStatus.END || status == ContestStatus.CANCELED) {
            throw new IllegalArgumentException("종료되거나 취소된 대회에는 참가할 수 없습니다.");
        }

        Users user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        if (participantRepository.existsByUserIdAndContestId(userId, contestId)) {
            throw new IllegalArgumentException("이미 참가 신청한 대회입니다.");
        }

        long currentParticipants = participantRepository.countByContestId(contestId);
        if (currentParticipants >= contest.getMaxParticipants()) {
            throw new IllegalArgumentException("대회 최대 참가자 수를 초과했습니다.");
        }

        CodeBattleParticipant participant = new CodeBattleParticipant(user, contest, 0, null);
        participantRepository.save(participant);
    }

    @Transactional
    public void cancelJoinContest(Long contestId, Long userId) {
        CodeBattleParticipant participant = participantRepository.findByUserIdAndContestId(userId, contestId)
                .orElseThrow(
                        () -> contestRepository.existsById(contestId)
                                ? new IllegalArgumentException("참가 내역이 없습니다.")
                                : new IllegalArgumentException("해당 대회를 찾을 수 없습니다: " + contestId));
        participantRepository.delete(participant);
    }

    @Transactional(readOnly = true)
    public Page<ContestParticipantResponse> getContestParticipants(Long contestId, Pageable pageable) {
        if (contestRepository.existsById(contestId) == false)
            throw new IllegalArgumentException("해당 대회를 찾을 수 없습니다: " + contestId);

        return participantRepository.findAllByContestId(contestId, pageable)
                .map(ContestParticipantResponse::from);
    }

    @Transactional
    public String testerCodesSubmit(Long userId, Long contestId, TestSubmitRequest req) {
    
        if(userId != 1L) {
            throw new IllegalArgumentException("테스트 코드 제출은 관리자만 수행할 수 있습니다.");
        }
        
        int from = req.getFrom();
        int to = req.getTo();
        if (from < 1 || to > 50 || from > to) {
            log.info("잘못된 범위의 숫자입니다.");
            throw new IllegalArgumentException("1~50 사이의 숫자를 입력해주세요. (from <= to)");
        }
        CodeBattleContest contest = contestRepository.findById(contestId)
                .orElseThrow(() -> new IllegalArgumentException("해당 ID의 대회를 찾을 수 없습니다: " + contestId));

        for (int i = from; i <= to; i++) {
            String email = String.format("test_%02d@test.com", i);
            String nickname = String.format("test_%02d", i);
            Users user = userRepository.findByEmail(email)
                    .orElseGet(() -> {
                        Users newUser = Users.builder()
                                .email(email)
                                .password("password")
                                .build();
                        newUser.setProfile(profileService.createProfile(newUser, nickname));
                        userRepository.save(newUser);
                        return newUser;
                    });

            if (participantRepository.findByUserIdAndContestId(user.getId(), contestId).isEmpty())
                participantRepository.save(new CodeBattleParticipant(user, contest, 0, null));

            CodeSubmitRequest request = new CodeSubmitRequest();
            request.setContestId(contestId);
            request.setLanguage(req.getLanguage());
            request.setSourceCode(req.getSourceCode());
            codeService.submitCode(user.getId(), request);
        }
        return String.format("%d~%d번 유저 코드 제출 완료", from, to);
    }
}
