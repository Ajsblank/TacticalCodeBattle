package com.asap.server.service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import com.asap.server.domain.*;
import com.asap.server.dto.record.EnqueueMatchRequest;
import com.asap.server.global.type.ContestStatus;
import com.asap.server.global.type.ResultType;
import com.asap.server.repository.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import org.springframework.stereotype.Service;
import org.springframework.data.redis.core.StringRedisTemplate;
import com.asap.server.dto.record.Standing;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.jsonwebtoken.lang.Collections;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Service
@RequiredArgsConstructor
public class LeagueService {
    private final CodeBattleParticipantRepository participantRepository;
    private final CodeBattleMatchRepository matchRepository;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redisTemplate;
    private final ContestSwissRoundRepository swissRoundRepository;
    private final ContestSwissMatchRepository swissMatchRepository;
    private final CodeBattleSubmissionRepository submissionRepository;
    private final SseService sseService;
    private static final String CODE_BATTLE_SWISS_LEAGUE_QUEUE_KEY = "code_battle_swiss_league_queue";
    private final String swissRound = "swiss:round:";
    private final String totalKey = ":total";
    private final String doneKey = ":done";
    private final String matchKey = ":matchIds";
    private final usersRepository usersRepository;
    private final MatchQueueStatusService queueMatchStatusService;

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

    public void enqueueMatchToGradingQueue(EnqueueMatchRequest request) throws Exception {

        // JSON 구성
        ObjectNode rootNode = objectMapper.createObjectNode();
        rootNode.put("matchId", request.matchId());
        rootNode.put("timeLimitSec", request.timeLimitSec());
        rootNode.put("memoryLimitMb", request.memoryLimitMB());
        ObjectNode codesNode = rootNode.putObject("codes");
        codesNode.put("judge", request.judgeCode());
        codesNode.put("player1", request.user1Code());
        codesNode.put("player2", request.user2Code());
        ObjectNode languagesNode = rootNode.putObject("languages");
        languagesNode.put("judge", request.judgeLanguage().name().toLowerCase());
        languagesNode.put("player1", request.user1Language().name().toLowerCase());
        languagesNode.put("player2", request.user2Language().name().toLowerCase());

        String payload = objectMapper.writeValueAsString(rootNode);
        Long queueSize = redisTemplate.opsForList().leftPush(request.queueKey(), payload);

        log.info("[{}] 큐 적재 완료. matchId={}, queueSize={}", request.competitionType(), request.matchId(), queueSize);
    }

    public List<Standing> configStandings(List<? extends MatchResult> matches) {
        // 유저별 통계 Map
        Map<Long, Integer> winsMap = new HashMap<>();
        Map<Long, Integer> drawsMap = new HashMap<>();
        Map<Long, Integer> lossesMap = new HashMap<>();
        Map<Long, List<Long>> userMatchIds = new HashMap<>();
        Map<Long, List<Long>> opponentsMap = new HashMap<>();
        for (MatchResult m : matches) {
            if (m.getResult() == ResultType.BYE) {
                Long uid = m.getUser1().getId();
                winsMap.merge(uid, 1, Integer::sum);
                userMatchIds.computeIfAbsent(uid, k -> new ArrayList<>()).add(m.getId());
                continue;
            }
            Long user1Id = m.getUser1().getId();
            Long user2Id = m.getUser2().getId();
            userMatchIds.computeIfAbsent(user1Id, k -> new ArrayList<>()).add(m.getId());
            userMatchIds.computeIfAbsent(user2Id, k -> new ArrayList<>()).add(m.getId());
            opponentsMap.computeIfAbsent(user1Id, k -> new ArrayList<>()).add(user2Id);
            opponentsMap.computeIfAbsent(user2Id, k -> new ArrayList<>()).add(user1Id);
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

            Standing standing = new Standing(userId, wins, draws, losses, rank, (int) points,
                    userMatchIds.getOrDefault(userId, Collections.emptyList()), opponentsMap.getOrDefault(userId, Collections.emptyList()));
            standings.add(standing);
        }
        return standings;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void proceedSwissRound(ContestSwissRound round) {
        if (round.getStatus() == ContestStatus.ENDED) {
            log.info("[스위스리그] roundId={} 이미 종료된 라운드이므로 진행을 스킵합니다.", round.getId());
            return;
        } else if (round.getStatus() == ContestStatus.RUNNING || round.getStatus() == ContestStatus.CANCELED) {
            // 매치 초기화 후 새로 진행
            log.info("[스위스리그] roundId={} 중단된 라운드이므로 진행을 스킵합니다.", round.getId());
            return;
        } else if (round.getStatus() == ContestStatus.PLANNED) {
            log.info("[스위스리그] roundId={} 라운드 진행 시작", round.getId());
        } else {
            log.warn("[스위스리그] roundId={} 비정상 상태({})로 인해 진행을 스킵합니다.", round.getId(), round.getStatus());
            return;
        }
        ContestSwissSession session = round.getSession();
        List<SwissParticipantsSnapshot> snapshots = session.getParticipantsSnapshot();
        java.util.Collections.shuffle(snapshots);
        snapshots.sort(Comparator.comparingDouble(
                SwissParticipantsSnapshot::point).reversed());

        round.setStatus(ContestStatus.RUNNING);
        round.setStartedAt(LocalDateTime.now());
        swissRoundRepository.save(round);

        CodeBattleContest contest = session.getContest();
        Long conestId = contest.getId();
        int matchesPerRound = snapshots.size() / 2;

        sseService.addRound(conestId, session.getId(), round);

        List<Long> userIds = snapshots.stream().map(SwissParticipantsSnapshot::userId).toList();
        Map<Long, Users> userMap = usersRepository.findAllById(userIds)
                .stream()
                .collect(Collectors.toMap(
                        Users::getId,
                        user -> user
                ));
        List<Long> submissionIds = snapshots.stream().map(SwissParticipantsSnapshot::submissionId).toList();
        Map<Long, SubmissionContents> codeMap = submissionRepository.findContentsByIds(submissionIds)
                .stream()
                .collect(Collectors.toMap(
                        CodeBattleSubmissionRepository.SubmissionContent::getSubmissionId,
                        submission -> new SubmissionContents(submission.getLanguage(), submission.getCode())
                ));
        List<EnqueueMatchRequest> enqueueRequests = new ArrayList<>();
        for (int j = 0; j < matchesPerRound * 2; j += 2) {
            ContestSwissMatch match = ContestSwissMatch.builder()
                    .round(round)
                    .user1(userMap.get(snapshots.get(j).userId()))
                    .user2(userMap.get(snapshots.get(j + 1).userId()))
                    .result(ResultType.PENDING)
                    .build();
            ContestSwissMatch savedMatch = swissMatchRepository.save(match);
            sseService.addMatch(conestId, session.getId(), round.getRoundNumber(), match);

            EnqueueMatchRequest request = EnqueueMatchRequest.builder()
                    .matchId(savedMatch.getId())
                    .timeLimitSec(contest.getTimeLimitSec())
                    .memoryLimitMB(contest.getMemoryLimitMB())
                    .judgeCode(contest.getJudgeCode())
                    .judgeLanguage(contest.getJudgeLanguage())
                    .user1Language(codeMap.get(snapshots.get(j).submissionId()).language())
                    .user2Language(codeMap.get(snapshots.get(j + 1).submissionId()).language())
                    .user1Code(codeMap.get(snapshots.get(j).submissionId()).code())
                    .user2Code(codeMap.get(snapshots.get(j + 1).submissionId()).code())
                    .competitionType("스위스리그")
                    .queueKey(CODE_BATTLE_SWISS_LEAGUE_QUEUE_KEY)
                    .build();
            enqueueRequests.add(request);
        }
        // 홀수 부전승 처리
        if (snapshots.size() % 2 == 1) {
            SwissParticipantsSnapshot bye = snapshots.getLast();

            ContestSwissMatch byeMatch = ContestSwissMatch.builder()
                    .round(round)
                    .user1(userMap.get(bye.userId()))
                    .user2(null)
                    .result(ResultType.BYE)
                    .winner(userMap.get(bye.userId()))
                    .build();
            swissMatchRepository.save(byeMatch);

            sseService.addMatch(conestId, session.getId(), round.getRoundNumber(), byeMatch);
            log.info("[스위스리그] roundId={} userId={} 부전승 처리", round.getId(), bye.userId());
            matchesPerRound++;
        }
        // 큐 적재
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                if (enqueueRequests.isEmpty()) {
                    log.info("[스위스리그] roundId={} 채점 요청할 매치가 없어 큐 적재를 스킵합니다.", round.getId());
                    return;
                }
                redisTemplate.opsForList().leftPushAll(CODE_BATTLE_SWISS_LEAGUE_QUEUE_KEY,
                        enqueueRequests.stream()
                                .map(request -> {
                                    try {
                                        return objectMapper.writeValueAsString(request);
                                    } catch (JsonProcessingException e) {
                                        log.error("[스위스리그] roundId={} 큐 적재 실패. matchId={}, 원인={}",
                                                round.getId(), request.matchId(), e.getMessage());
                                        throw new RuntimeException("큐 적재 실패", e);
                                    }
                                })
                                .toArray(String[]::new)
                );
                queueMatchStatusService.markSwissQueued(round.getId());
                log.info("[스위스리그] roundId={} {}라운드 매치 {}개 생성 완료", round.getId(), round.getRoundNumber(), enqueueRequests.size());
            }
        });
    }
}
