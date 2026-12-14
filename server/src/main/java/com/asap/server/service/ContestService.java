package com.asap.server.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.asap.server.domain.CodeBattleContest;
import com.asap.server.domain.CodeBattleExampleAI;
import com.asap.server.domain.CodeBattleMatch;
import com.asap.server.domain.CodeBattleSampleCode;
import com.asap.server.domain.ContestReviewer;
import com.asap.server.domain.ContestSwissSession;
import com.asap.server.domain.FullLeagueResult;
import com.asap.server.domain.Users;
import com.asap.server.dto.request.ContestCreateRequest;
import com.asap.server.dto.request.CreateCertifiedContestRequest;
import com.asap.server.dto.request.CreateUncertifiedContestRequest;
import com.asap.server.dto.request.ExampleAiRequest;
import com.asap.server.dto.request.SampleCodeRequest;
import com.asap.server.dto.request.UpdateContestRequest;
import com.asap.server.dto.request.ValidateContestRequest;
import com.asap.server.dto.response.CodeBattleAiMatchResult;
import com.asap.server.dto.response.CodeBattleMySubmissionResponse;
import com.asap.server.dto.response.ContestCreateResponse;
import com.asap.server.dto.response.ContestDetailAdminResponse;
import com.asap.server.dto.response.ContestDetailResponse;
import com.asap.server.dto.response.ContestListResponse;
import com.asap.server.dto.response.ContestSessionListResponse;
import com.asap.server.dto.response.ExampleAiResponse;
import com.asap.server.dto.response.FinalResultResponse;
import com.asap.server.dto.response.SampleCodeResponse;
import com.asap.server.global.type.ContestStatus;
import com.asap.server.global.type.Language;
import com.asap.server.repository.CodeBattleContestRepository;
import com.asap.server.repository.CodeBattleExampleAIRepository;
import com.asap.server.repository.CodeBattleMatchRepository;
import com.asap.server.repository.CodeBattleSampleCodeRepository;
import com.asap.server.repository.ContestReviewerRepository;
import com.asap.server.repository.ContestSwissSessionRepository;
import com.asap.server.repository.FullLeagueResultRepository;
import com.asap.server.repository.ProfileRepository;
import com.asap.server.repository.usersRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class ContestService {

    private final CodeBattleContestRepository contestRepository;
    private final CodeBattleExampleAIRepository exampleAIRepository;
    private final ContestReviewerRepository reviewerRepository;
    private final usersRepository userRepository;
    private final ContestRunService contestRun;
    private final ContestReviewerRepository contestReviewerRepository;
    private final CodeBattleMatchRepository matchRepository;
    private final CodeBattleSampleCodeRepository sampleCodeRepository;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final FullLeagueResultRepository fullLeagueResultRepository;
    private final ProfileRepository profileRepository;
    private final ContestSwissSessionRepository sessionRepository;

    private static final String CODE_BATTLE_TEST_QUEUE_KEY = "code_battle_test_queue";

    // 의도적으로 오류를 발생시키는 probe 코드 — judge가 각 에러 상황을 올바르게 처리하는지 검증
    private static final Map<Language, String> RUNTIME_ERROR_PROBE = Map.of(
            Language.CPP, "int main(){int*p=nullptr;*p=1;return 0;}",
            Language.JAVA, "public class Main{public static void main(String[]a){throw new RuntimeException();}}",
            Language.PYTHON, "raise RuntimeError()",
            Language.C, "int main(){int*p=0;*p=1;return 0;}");

    private static final Map<Language, String> COMPILE_ERROR_PROBE = Map.of(
            Language.CPP, "int main(){thisisnotvalidcpp",
            Language.JAVA, "public class Main{public static void",
            Language.PYTHON, "def f(:",
            Language.C, "int main(){thisisnotvalidc");

    // TLE probe: READY/INIT/OPP는 정상 처리하고 TIME 명령을 받으면 무한루프 → judge가 TIME_LIMIT 판정해야
    // 함
    // (단순 while(true)는 READY에 OK도 안 보내 RUNTIME_ERROR로 오판됨)
    private static final Map<Language, String> TLE_PROBE = Map.of(
            Language.CPP,
            "#include<iostream>\n#include<string>\nusing namespace std;\n"
                    + "int main(){\n"
                    + "  string line;\n"
                    + "  while(getline(cin,line)){\n"
                    + "    if(line.find(\"READY\")==0){cout<<\"OK\"<<endl;}\n"
                    + "    else if(line.find(\"TIME\")==0){while(true){}}\n"
                    + "  }\n"
                    + "}",
            Language.JAVA,
            "import java.util.Scanner;\n"
                    + "public class Main{\n"
                    + "  public static void main(String[]a)throws Exception{\n"
                    + "    Scanner sc=new Scanner(System.in);\n"
                    + "    while(sc.hasNextLine()){\n"
                    + "      String line=sc.nextLine();\n"
                    + "      if(line.startsWith(\"READY\")){System.out.println(\"OK\");System.out.flush();}\n"
                    + "      else if(line.startsWith(\"TIME\")){while(true){}}\n"
                    + "    }\n"
                    + "  }\n"
                    + "}",
            Language.PYTHON,
            "import sys\n"
                    + "for line in sys.stdin:\n"
                    + "    line=line.strip()\n"
                    + "    if line.startswith('READY'):\n"
                    + "        print('OK',flush=True)\n"
                    + "    elif line.startswith('TIME'):\n"
                    + "        while True:pass\n",
            Language.C,
            "#include<stdio.h>\n#include<string.h>\n"
                    + "int main(){\n"
                    + "  char buf[256];\n"
                    + "  while(fgets(buf,sizeof(buf),stdin)){\n"
                    + "    if(strncmp(buf,\"READY\",5)==0){printf(\"OK\\n\");fflush(stdout);}\n"
                    + "    else if(strncmp(buf,\"TIME\",4)==0){while(1){}}\n"
                    + "  }\n"
                    + "  return 0;\n"
                    + "}");

    public CodeBattleContest createContest(Long creatorId, ContestCreateRequest request) {
        // 사용자 조회
        Users creator = userRepository.findById(creatorId)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        if (request.getSampleCodes() == null || request.getSampleCodes().isEmpty())
            throw new IllegalArgumentException("대회 생성 시 sampleCode가 필요합니다.");
        if (request.getJudgeCode() == null || request.getJudgeCode().isBlank())
            throw new IllegalArgumentException("대회 생성 시 judgeCode가 필요합니다.");
        if (request.getExampleAiCodes() == null || request.getExampleAiCodes().isEmpty()) {
            throw new IllegalArgumentException("대회 생성 시 exampleAiCodes(1개 이상)가 필요합니다.");
        }

        CodeBattleContest contest = CodeBattleContest.builder()
                .title(request.getTitle())
                .description(request.getDescription())
                .status(request.getStatus())
                .isCertified(request.isCertified())
                .timeLimitSec(request.getTimeLimitSec())
                .memoryLimitMB(request.getMemoryLimitMb())
                .judgeCode(request.getJudgeCode())
                .judgeLanguage(request.getJudgeLanguage())
                .maxParticipants(request.getMaxParticipants())
                .startDate(request.getStartDate())
                .endDate(request.getEndDate())
                .visualizationHtml(request.getVisualizationHtml())
                .soloPlayHtml(request.getSoloPlayHtml())
                .creator(creator)
                .build();

        CodeBattleContest savedContest = contestRepository.save(contest);
        Long order = 1L;
        for (ExampleAiRequest req : request.getExampleAiCodes()) {
            exampleAIRepository.save(new CodeBattleExampleAI(savedContest, order, req.getDescription(), req.getCode()));
            order++;
        }
        order = 1L;
        for (SampleCodeRequest sampleCode : request.getSampleCodes()) {
            sampleCodeRepository.save(
                    new CodeBattleSampleCode(savedContest, order, sampleCode.getCode(), sampleCode.getLanguage()));
            order++;
        }
        return savedContest;
    }

    @Transactional(rollbackFor = Exception.class)
    public ContestCreateResponse createUncertifiedContest(
            Long creatorId,
            CreateUncertifiedContestRequest request) {

        CodeBattleContest savedContest = createContest(creatorId, request);

        // 메소드 분리 고려, 실패 시 롤백 필요
        Long contestId = savedContest.getId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                contestRun.initSwissContest(contestId);
                contestRun.registerContest(contestId);
            }
        });

        return new ContestCreateResponse(savedContest.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public ContestCreateResponse createCertifiedContest(
            Long creatorId,
            CreateCertifiedContestRequest request) {

        CodeBattleContest savedContest = createContest(creatorId, request);

        // 검수자 정보 저장
        List<String> reviewerEmails = request.getReviewerEmails();
        for (String email : reviewerEmails) {
            ContestReviewer reviewer = ContestReviewer.create(savedContest, email.trim());
            reviewerRepository.save(reviewer);
        }
        // 메소드 분리 고려, 실패 시 롤백 필요
        Long contestId = savedContest.getId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                contestRun.initSwissContest(contestId);
                contestRun.registerContest(contestId);
            }
        });

        return new ContestCreateResponse(savedContest.getId());
    }

    @Transactional(readOnly = true)
    public ContestDetailResponse getContestDetail(Long contestId) {
        CodeBattleContest contest = getContestById(contestId);
        return ContestDetailResponse.from(contest, getExampleAiCodes(contestId), getSampleCodes(contestId));
    }

    @Transactional(readOnly = true)
    public ContestDetailAdminResponse getContestDetailResponse(Long userId, Long contestId) {
        CodeBattleContest contest = getContestById(contestId);
        if (!contest.getCreator().getId().equals(userId)) {
            log.info("대회 개최자와 일치하지 않는 유저 contestId={} userId={}", contestId, userId);
            throw new IllegalArgumentException("대회 개최자와 일치하지 않는 유저입니다.");
        }
        return ContestDetailAdminResponse.from(contest, getExampleAiCodes(contestId), getSampleCodes(contestId));
    }

    private List<ExampleAiResponse> getExampleAiCodes(Long contestId) {
        return exampleAIRepository.findByContestIdOrderByExampleOrderAsc(contestId)
                .stream()
                .map(e -> ExampleAiResponse.builder()
                        .code(e.getCode())
                        .description(e.getDescription())
                        .language(e.getLanguage())
                        .build())
                .toList();
    }

    private List<SampleCodeResponse> getSampleCodes(Long contestId) {
        return sampleCodeRepository.findByContestIdOrderBySampleOrderAsc(contestId)
                .stream()
                .map(s -> SampleCodeResponse.builder()
                        .code(s.getCode())
                        .language(s.getLanguage())
                        .build())
                .toList();
    }

    @Transactional
    public ContestDetailResponse updateContest(Long userId, Long contestId, UpdateContestRequest request) {
        CodeBattleContest contest = getContestById(contestId);
        if (!contest.getCreator().getId().equals(userId))
            throw new IllegalArgumentException("대회 개최자와 일치하지 않는 유저입니다.");

        // 필드 갱신 -- NULL 일 때 바꾸면 안됨
        contest.update(request);

        // 정밀한 로직 필요
        Long order = 1L;
        for (ExampleAiRequest req : request.getExampleAiCodes()) {
            exampleAIRepository.save(new CodeBattleExampleAI(contest, order, req.getDescription(), req.getCode()));
            order++;
        }
        order = 1L;
        for (SampleCodeRequest sampleCode : request.getSampleCodes()) {
            sampleCodeRepository.save(
                    new CodeBattleSampleCode(contest, order, sampleCode.getCode(), sampleCode.getLanguage()));
            order++;
        }

        // 인증 대회 리소스 패치
        if (contest.getIsCertified() &&
                request.getReviewerEmails() != null &&
                !request.getReviewerEmails().isEmpty()) {
            // 기존 검수자 삭제 후 새로 등록
            contestReviewerRepository.deleteByContestId(contest.getId());
            request.getReviewerEmails().forEach(email -> {
                ContestReviewer reviewer = ContestReviewer.create(contest, email);
                contestReviewerRepository.save(reviewer);
            });
        }
        // 시간 수정 후 대회 상태를 갱신하는 로직 필요

        return ContestDetailResponse.from(contest, getExampleAiCodes(contestId), getSampleCodes(contestId));
    }

    @Transactional(readOnly = true)
    public Page<ContestListResponse> getContestList(ContestStatus status, Pageable pageable) {
        if (status != null) {
            return contestRepository.findByStatusAndDeletedAtIsNull(status, pageable)
                    .map(ContestListResponse::from);
        }
        return contestRepository.findAllByDeletedAtIsNull(pageable)
                .map(ContestListResponse::from);
    }

    @Transactional(readOnly = true)
    public CodeBattleContest getContestById(Long contestId) {
        return contestRepository.findById(contestId)
                .orElseThrow(() -> new IllegalArgumentException("해당 ID의 대회를 찾을 수 없습니다: " + contestId));
    }

    public void validateContestCodes(Long userId, ValidateContestRequest req) {
        String pendingKey = "validate:" + userId + ":pending";
        String labelsKey = "validate:" + userId + ":labels";
        String resultsKey = "validate:" + userId + ":results";
        String probeTypesKey = "validate:" + userId + ":probe_types";
        String queuedJobsKey = "validate:" + userId + ":queued_jobs"; // Phase 2 대기 잡 목록

        if (Boolean.TRUE.equals(redisTemplate.hasKey(pendingKey))) {
            throw new IllegalStateException("이미 진행 중인 검증 요청이 있습니다. 완료 후 다시 시도해주세요.");
        }

        SampleCodeRequest skeleton = req.getSampleCodes().get(0);
        Language sampleLang = skeleton.getLanguage();
        String skeletonLang = sampleLang.name().toLowerCase();
        List<ExampleAiRequest> aiCodes = req.getExampleAiCodes();

        redisTemplate.delete(labelsKey);
        redisTemplate.delete(resultsKey);
        redisTemplate.delete(probeTypesKey);
        redisTemplate.delete(queuedJobsKey);

        // Phase 1: smoke test 1건만 대기
        redisTemplate.opsForValue().set(pendingKey, "1", 10, java.util.concurrent.TimeUnit.MINUTES);

        try {
            // ── 실제 검증 잡 미리 직렬화 → Redis 임시 목록에 보관 (Phase 2에서 제출) ──

            // Job 0: judge vs 샘플 × 샘플
            String jobId0 = userId + "_0";
            redisTemplate.opsForHash().put(labelsKey, jobId0, "샘플 코드");
            redisTemplate.opsForList().rightPush(queuedJobsKey,
                    buildTestJobJson(jobId0, userId, req.getJudgeCode(),
                            skeleton.getCode(), skeletonLang,
                            skeleton.getCode(), skeletonLang));

            // Jobs 1+: judge vs 샘플 × exampleAi[i]
            for (int i = 0; i < aiCodes.size(); i++) {
                ExampleAiRequest ai = aiCodes.get(i);
                String jobId = userId + "_" + (i + 1);
                redisTemplate.opsForHash().put(labelsKey, jobId, "Example AI " + (i + 1) + "번");
                redisTemplate.opsForList().rightPush(queuedJobsKey,
                        buildTestJobJson(jobId, userId, req.getJudgeCode(),
                                skeleton.getCode(), skeletonLang,
                                ai.getCode(), ai.getLanguage().name().toLowerCase()));
            }

            // Probe jobs
            int probeBase = 1 + aiCodes.size();

            String rteJobId = userId + "_" + probeBase;
            redisTemplate.opsForHash().put(labelsKey, rteJobId, "런타임 에러 처리 검증");
            redisTemplate.opsForHash().put(probeTypesKey, rteJobId, "RUNTIME_ERROR");
            redisTemplate.opsForList().rightPush(queuedJobsKey,
                    buildTestJobJson(rteJobId, userId, req.getJudgeCode(),
                            skeleton.getCode(), skeletonLang,
                            RUNTIME_ERROR_PROBE.get(sampleLang), skeletonLang));

            String ceJobId = userId + "_" + (probeBase + 1);
            redisTemplate.opsForHash().put(labelsKey, ceJobId, "컴파일 에러 처리 검증");
            redisTemplate.opsForHash().put(probeTypesKey, ceJobId, "COMPILE_ERROR");
            redisTemplate.opsForList().rightPush(queuedJobsKey,
                    buildTestJobJson(ceJobId, userId, req.getJudgeCode(),
                            skeleton.getCode(), skeletonLang,
                            COMPILE_ERROR_PROBE.get(sampleLang), skeletonLang));

            String tleJobId = userId + "_" + (probeBase + 2);
            redisTemplate.opsForHash().put(labelsKey, tleJobId, "시간 초과 처리 검증");
            redisTemplate.opsForHash().put(probeTypesKey, tleJobId, "TIME_LIMIT");
            redisTemplate.opsForList().rightPush(queuedJobsKey,
                    buildTestJobJson(tleJobId, userId, req.getJudgeCode(),
                            skeleton.getCode(), skeletonLang,
                            TLE_PROBE.get(sampleLang), skeletonLang));

            redisTemplate.expire(queuedJobsKey, 10, java.util.concurrent.TimeUnit.MINUTES);
            redisTemplate.expire(labelsKey, 10, java.util.concurrent.TimeUnit.MINUTES);
            redisTemplate.expire(resultsKey, 10, java.util.concurrent.TimeUnit.MINUTES);
            redisTemplate.expire(probeTypesKey, 10, java.util.concurrent.TimeUnit.MINUTES);

            // ── Phase 1: smoke test 잡만 제출 ─────────────────────────────
            // 즉시 종료하는 Python 플레이어로 judge를 실행해 무한루프 여부를 판별.
            // timeoutSec=10: 정상 judge는 EOF 감지 후 수 초 내 종료, 무한루프는 10초 만에 탐지.
            String smokeJobId = userId + "_smoke";
            String smokePlayer = "import sys\nsys.exit(0)\n";
            pushSmokeJob(smokeJobId, userId, req.getJudgeCode(),
                    smokePlayer, "python", smokePlayer, "python");

        } catch (JsonProcessingException e) {
            redisTemplate.delete(java.util.List.of(pendingKey, labelsKey, resultsKey, probeTypesKey, queuedJobsKey));
            throw new IllegalStateException("검증 요청 직렬화 실패", e);
        }

        log.info("[검증] userId={} Phase 1: judge smoke test 제출", userId);

        // } catch (IllegalStateException e) {
        //     return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
        // } catch (IllegalArgumentException e) {
        //     return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        // } catch (Exception e) {
        //     return ResponseEntity.internalServerError().body(Map.of("error", "검증 요청 중 오류 발생"));
        // }
    }

    /** job JSON 직렬화만 수행 (큐에 넣지 않음) */
    private String buildTestJobJson(String jobId, Long userId,
            String judgeCode,
            String p1Code, String p1Lang,
            String p2Code, String p2Lang) throws JsonProcessingException {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("jobId", jobId);
        payload.put("userId", userId);
        payload.put("judge", judgeCode);
        payload.put("player1", p1Code);
        payload.put("player2", p2Code);
        ObjectNode languages = payload.putObject("languages");
        languages.put("judge", "cpp");
        languages.put("player1", p1Lang);
        languages.put("player2", p2Lang);
        return objectMapper.writeValueAsString(payload);
    }

    /** smoke test 전용: timeoutSec=10 으로 채점서버 타임아웃을 단축해 빠른 무한루프 탐지 */
    private void pushSmokeJob(String jobId, Long userId,
            String judgeCode,
            String p1Code, String p1Lang,
            String p2Code, String p2Lang) throws JsonProcessingException {
        ObjectNode payload = objectMapper.readValue(
                buildTestJobJson(jobId, userId, judgeCode, p1Code, p1Lang, p2Code, p2Lang),
                ObjectNode.class);
        payload.put("timeoutSec", 10);
        redisTemplate.opsForList().leftPush(CODE_BATTLE_TEST_QUEUE_KEY,
                objectMapper.writeValueAsString(payload));
    }

    @Transactional(readOnly = true)
    public List<CodeBattleMySubmissionResponse> getMySubmissionsWithAi(Long userId, Long contestId) {

        // 해당 유저가 AI와 진행한 모든 매치 기록 조회
        List<CodeBattleMatch> matches = matchRepository.findByUserIdAndContestId(userId, contestId);

        return matches.stream()
                .filter(match -> !"PENDING".equals(match.getResult()))
                .map(match -> {
                    CodeBattleAiMatchResult aiResult = CodeBattleAiMatchResult.from(match, userId);

                    return CodeBattleMySubmissionResponse.of(match.getUser1Submission(), aiResult);
                })
                .collect(Collectors.toList());
    }

    // 대회 영구 삭제
    @Transactional
    public void deleteContest(Long userId, Long contestId) {
        CodeBattleContest contest = getContestById(contestId);

        // 관리자 계정 ID 1로 하드코딩
        if (!userId.equals(1L))
            if (!contest.getCreator().getId().equals(userId)) {
                log.warn("대회 개최자와 일치하지 않는 유저 contestId={} userId={}", contestId, userId);
                throw new IllegalArgumentException("대회 개최자와 일치하지 않는 유저입니다.");
            }
        contestRepository.delete(contest);
        log.info("대회 ID = {} 삭제 완료 삭제 유저 = {}", contest.getId(), userId);
    }

    @Transactional(readOnly = true)
    public FinalResultResponse getFinalResult(Long contestId) {
        CodeBattleContest contest = getContestById(contestId);

        if (contest.getStatus() != ContestStatus.END)
            throw new IllegalArgumentException("아직 종료되지 않은 대회입니다.");

        // 결과 조회
        Map<String, Object> result = fullLeagueResultRepository.findByContestId(contestId)
                .map(FullLeagueResult::getResult)
                .orElseThrow(() -> new IllegalArgumentException("풀리그 결과가 없습니다. contestId=" + contestId));
        FinalResultResponse response = objectMapper.convertValue(result, FinalResultResponse.class);
        Map<Long, String> nicknameTagMap = getNicknameTagMap(
                response.getFinalStandings().stream().map(FinalResultResponse.StandingDto::getUserId).toList());
        response.getFinalStandings()
                .forEach(s -> s.setNicknameTag(nicknameTagMap.getOrDefault(s.getUserId(), "")));
        return response;
    }

    @Transactional
    public List<ContestSessionListResponse> getSessionList(Long contestId) {
        return sessionRepository.findByContestId(contestId)
                .stream()
                .filter(s -> s.getSessionNumber() != null)
                .collect(Collectors.toMap(
                        ContestSwissSession::getSessionNumber,
                        s -> s,
                        (a, b) -> b.getId() > a.getId() ? b : a))
                .values()
                .stream()
                .sorted(Comparator.comparing(ContestSwissSession::getSessionNumber))
                .map(ContestSessionListResponse::from)
                .collect(Collectors.toList());
    }

    private Map<Long, String> getNicknameTagMap(List<Long> userIds) {
        return profileRepository.findByUserIdIn(userIds).stream()
                .collect(Collectors.toMap(
                        p -> p.getUser().getId(),
                        p -> p.getNickname() + "-" + String.format("%04d", p.getTag())));
    }

}
