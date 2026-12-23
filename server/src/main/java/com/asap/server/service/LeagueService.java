package com.asap.server.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.asap.server.global.type.ResultType;
import org.springframework.stereotype.Service;
import org.springframework.data.redis.core.StringRedisTemplate;
import com.asap.server.domain.CodeBattleContest;
import com.asap.server.domain.CodeBattleMatch;
import com.asap.server.domain.CodeBattleParticipant;
import com.asap.server.domain.CodeBattleSubmission;
import com.asap.server.dto.record.Standing;
import com.asap.server.repository.CodeBattleParticipantRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.jsonwebtoken.lang.Collections;
import com.asap.server.repository.CodeBattleMatchRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class LeagueService {
    private final CodeBattleParticipantRepository participantRepository;
    private final CodeBattleMatchRepository matchRepository;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redisTemplate;

    @Transactional
    public List<CodeBattleMatch> createFullLeagueMatches(CodeBattleContest contest) { // 풀리그 시작 함수
        Long contestId = contest.getId();
        // 2. Participant 기준으로 제출 코드 1인 1개 조회
        List<CodeBattleSubmission> submissions = participantRepository
                .findByContestIdAndSubmissionIsNotNull(contestId)
                .stream()
                .map(CodeBattleParticipant::getSubmission)
                .collect(Collectors.toList());
        if (submissions.size() < 2) {
            log.info("[풀리그] 풀리그 대회 ID {} 제출 코드 부족으로 매칭을 생성하지 못했습니다.", contestId);
            throw new IllegalStateException("대회 ID " + contestId + " 는 제출 코드가 부족합니다.");
        }

        log.info("[풀리그] 대회 ID={}을 위한 제출 코드를 불러옴", contestId);
        log.info("[풀리그] 풀리그 대회 ID: {}, {}개의 제출 코드로 매칭 리스트를 생성합니다.", contestId, submissions.size());

        // 3. 풀리그 매칭 (i < j 로 중복 방지)
        List<CodeBattleMatch> matches = new ArrayList<>();
        for (int i = 0; i < submissions.size(); i++) {
            for (int j = i + 1; j < submissions.size(); j++) {
                CodeBattleSubmission s1 = submissions.get(i);
                CodeBattleSubmission s2 = submissions.get(j);
                matches.add(CodeBattleMatch.builder()
                        .contest(contest)
                        .user1(s1.getUser())
                        .user2(s2.getUser())
                        .user1Submission(s1)
                        .user2Submission(s2)
                        .result(ResultType.PENDING)
                        .build());
            }
        }

        return matchRepository.saveAll(matches);
    }

    public void enqueueMatchToGradingQueue( // 풀리그/스위스리그 처리 함수
                                            Long matchId,
                                            CodeBattleContest contest,
                                            CodeBattleSubmission s1,
                                            CodeBattleSubmission s2,
                                            String player1Code,
                                            String player2Code,
                                            int aiOrder,
                                            String logPrefix,
                                            String queueKey
    ) throws Exception {

        String judgeCode = contest.getJudgeCode();

        // JSON 구성
        ObjectNode rootNode = objectMapper.createObjectNode();
        rootNode.put("matchId", matchId); // 이름 오류 부분 (정상 작동)
        rootNode.put("timeLimitSec", contest.getTimeLimitSec());
        rootNode.put("memoryLimitMb", contest.getMemoryLimitMB());
        rootNode.put("aiOrder", aiOrder);
        ObjectNode codesNode = rootNode.putObject("codes");
        codesNode.put("judge", judgeCode);
        codesNode.put("player1", player1Code);
        codesNode.put("player2", player2Code);
        ObjectNode languagesNode = rootNode.putObject("languages");
        languagesNode.put("judge", contest.getJudgeLanguage().name().toLowerCase());
        languagesNode.put("player1", s1.getLanguage().name().toLowerCase());
        languagesNode.put("player2", s2.getLanguage().name().toLowerCase());

        String payload = objectMapper.writeValueAsString(rootNode);
        Long queueSize = redisTemplate.opsForList().leftPush(queueKey, payload);

        log.info("[{}] 큐 적재 완료. matchId={}, queueSize={}", logPrefix, matchId, queueSize);
    }

    public List<Standing> configStandings(List<CodeBattleMatch> matches) {
        // 유저별 통계 Map
        Map<Long, Integer> winsMap = new HashMap<>();
        Map<Long, Integer> drawsMap = new HashMap<>();
        Map<Long, Integer> lossesMap = new HashMap<>();
        Map<Long, List<Long>> userMatchIds = new HashMap<>();
        for (CodeBattleMatch m : matches) {
            Long user1Id = m.getUser1().getId();
            Long user2Id = m.getUser2().getId();
            userMatchIds.computeIfAbsent(user1Id, k -> new ArrayList<>()).add(m.getId());
            userMatchIds.computeIfAbsent(user2Id, k -> new ArrayList<>()).add(m.getId());
            // 승/무/패 집계
            if ("WIN1".equals(m.getResult())) {
                winsMap.merge(user1Id, 1, Integer::sum);
                lossesMap.merge(user2Id, 1, Integer::sum);
            } else if ("WIN2".equals(m.getResult())) {
                winsMap.merge(user2Id, 1, Integer::sum);
                lossesMap.merge(user1Id, 1, Integer::sum);
            } else if ("DRAW".equals(m.getResult())) {
                drawsMap.merge(user1Id, 1, Integer::sum);
                drawsMap.merge(user2Id, 1, Integer::sum);
            }
        }

        // 동점자 시간 순 정렬, 현재 동점자 동순위 (현재 동점수 동순위 정책 사용)

        // 유저 ID 목록 추출 후 points 기준 정렬
        List<Long> userIds = new ArrayList<>(userMatchIds.keySet());
        userIds.sort((a, b) -> { // Tim Sort 사용
            // 정렬에 무승부 점수 0.5점 삭제
            double pointsA = winsMap.getOrDefault(a, 0) * 1.0;
            double pointsB = winsMap.getOrDefault(b, 0) * 1.0;
            // 1순위: points 내림차순
            int cmp = Double.compare(pointsB, pointsA);
            return cmp;
        });
        int currentRank = 1;
        // 최종 결과 생성
        List<Standing> standings = new ArrayList<>();
        for (int i = 0; i < userIds.size(); i++) {
            Long userId = userIds.get(i);

            int wins = winsMap.getOrDefault(userId, 0);
            int draws = drawsMap.getOrDefault(userId, 0);
            int losses = lossesMap.getOrDefault(userId, 0);
            // draw 값은 현재 집계에 사용하지 않음 (0 점)
            double points = wins * 1.0;

            int rank = (i > 0 && (double) standings.get(i - 1).points() == points)
                    ? standings.get(i - 1).rank()
                    : currentRank;
            currentRank++;

            Standing standing = new Standing(userId, wins, draws, losses, rank, (int) points, userMatchIds.getOrDefault(userId, Collections.emptyList()));
            standings.add(standing);
        }
        return standings;
    }
}
