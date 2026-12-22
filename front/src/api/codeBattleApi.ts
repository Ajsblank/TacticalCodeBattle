import axios from "axios";
import { SubmitRequest, SubmitResponse } from "../types";
import { getAccessToken, applyAuthInterceptor } from "./authApi";

export interface ContestItem {
  id: number;
  title: string;
  status?: string;
  startDate?: string;
  endDate?: string;
  maxParticipants?: number;
}

export interface SampleCodeEntry {
  code: string;
  language: string;
}

export interface ExampleAiCodeEntry {
  code: string;
  description: string;
  language: string;
}

export interface ContestDetail {
  id: number;
  title: string;
  description: string;
  certification: boolean;
  timeLimitSec: number;
  memoryLimitMb: number;
  sampleCodes: SampleCodeEntry[];
  status: string;
  visualizationHtml: string;
  soloPlayHtml: string;
  startDate: string;
  endDate: string;
  maxParticipants: number;
  createdAt: string;
  exampleAiCodes: ExampleAiCodeEntry[];
  creator_id: number;
  reviewerEmails?: string[];
}

export interface ContestListResponse {
  content: ContestItem[];
  totalPages: number;
  totalElements: number;
  size: number;
  number: number;
}

export interface UserProfile {
  userId: number;
  nickname: string;
  tag: number;
  tagCode: string;
  nicknameTag: string;
  profileUrl: string;
  bio: string;
  affiliation: string;
  imageUrl: string;
}

export interface UserProfilePatch {
  nickname?: string;
  bio?: string;
  affiliation?: string;
  imageBase64?: string; // 서버가 S3에 업로드 (조회 시에는 UserProfile.imageUrl로 S3 URL 수신)
}

export interface LeaderboardStanding {
  user_id: number;
  nickname_tag?: string;
  wins: number;
  draws: number;
  losses: number;
  points: number;
  rank: number;
}

export interface SessionLeaderboard {
  session_number: number;
  total_participants: number;
  total_rounds: number;
  final_standings: LeaderboardStanding[];
}

export interface MyMatchInfo {
  match_id: number;
  round_number: number;
  user1_id: number;
  user2_id: number | null;
  winner: 0 | 1 | 2 | null;
  result: "WIN1" | "WIN2" | "DRAW" | "BYE" | null;
}



// 끝 슬래시 제거로 BASE_URL + "/path" 조합 시 // 방지
const BASE_URL = (process.env.REACT_APP_API_BASE_URL || "").replace(/\/$/, "");

const api = axios.create({
  baseURL: BASE_URL,
  headers: { "Content-Type": "application/json" },
});

api.interceptors.request.use((config) => {
  const token = getAccessToken();
  if (token) config.headers["Authorization"] = `Bearer ${token}`;
  return config;
});
applyAuthInterceptor(api);

export const submitCode = async (payload: SubmitRequest): Promise<SubmitResponse> => {
  const response = await api.post<SubmitResponse>("/api/code/submit/codebattle", {
    contestId: Number(payload.problemId),
    language: payload.language.toUpperCase(),
    sourceCode: payload.sourceCode,
  });
  return response.data;
};

// ── 대회 목록 조회 — GET /api/contests/list ──
export const getContestList = async (
  page: number,
  size: number,
  sort: string[] = []
): Promise<ContestListResponse> => {
  const params = new URLSearchParams();
  params.append("page", String(page));
  params.append("size", String(size));
  sort.forEach((s) => params.append("sort", s));
  const response = await api.get<ContestListResponse>(`/api/contests/list?${params.toString()}`);
  return response.data;
};

// ── 대회 상세 조회 — GET /api/contests/{contestId} ──
export const getContestDetail = async (contestId: number): Promise<ContestDetail> => {
  const { data } = await api.get<Omit<ContestDetail, "certification"> & { isCertified: boolean }>(`/api/contests/${contestId}`);
  return { ...data, certification: data.isCertified };
};

export interface ContestMatchResult {
  matchId: number;
  aiId: number;
  status: "WIN" | "LOSS" | "DRAW" | "PENDING" | "FAILED";
  log: string | null;
}

export interface ContestSubmissionResponse {
  submissionId: number;
  language: string;
  submittedAt: string | null;
  results: ContestMatchResult[];
}

// ── 대회 참가 — POST /api/contests/{contestId}/join ──
export const joinContest = async (contestId: number): Promise<void> => {
  await api.post(`/api/contests/${contestId}/join`);
};

// ── 내 제출 목록 조회 — GET /api/contests/{contestId}/mySubmission ──
export const getMyBattleSubmissions = async (
  contestId: number
): Promise<ContestSubmissionResponse[]> => {
  const response = await api.get<ContestSubmissionResponse[]>(
    `/api/contests/${contestId}/mySubmission`
  );
  return response.data;
};

// ── 제출 코드 조회 — GET /api/code/submit/{submissionId} ──
export const getSubmissionCode = async (submissionId: number): Promise<string> => {
  const { data } = await api.get<string>(`/api/code/submit/${submissionId}`);
  return data;
};

// ── 코드 선택 — POST /api/code/submit/contest/{contestId}/codeSelect ──
export const selectSubmissionCode = async (contestId: number, submissionId: number): Promise<void> => {
  await api.post(`/api/code/submit/contest/${contestId}/codeSelect`, { submissionId });
};

// ── 선택된 출전 코드 조회 — GET /api/code/submit/{contestId}/final ──
export const getMySelectedSubmission = async (contestId: number): Promise<number | null> => {
  const { data } = await api.get<unknown>(`/api/code/submit/${contestId}/final`);
  if (data === "" || data == null) return null;
  if (typeof data !== "number" || !Number.isSafeInteger(data) || data <= 0) {
    throw new Error("출전 코드 조회 응답이 올바르지 않습니다.");
  }
  return data;
};

// ── 세션 목록 조회 — GET /api/contests/{contestId}/sessionList ──
export interface ContestSession {
  sessionNumber: number;
  scheduledAt: string | null;
  status: string; // "RUNNING" | "END" | ...
}

export const getContestSessions = async (contestId: number): Promise<ContestSession[]> => {
  const { data } = await api.get<ContestSession[]>(`/api/contests/${contestId}/sessionList`, {
    params: { _t: Date.now() },
    headers: { "Cache-Control": "no-cache", "Pragma": "no-cache" },
  });
  return data;
};

// ── 최종 결과 조회 — GET /fullLeague/{contestId}/Result ──
export interface FinalStanding {
  user_id: number;
  nickname_tag?: string;
  wins: number;
  draws: number;
  losses: number;
  rank: number;
  points: number;
  match_ids?: number[];
}

export interface FinalResult {
  total_participants: number;
  "final-standings": FinalStanding[];
}

export const getFinalResult = async (contestId: number): Promise<FinalResult> => {
  const { data } = await api.get<{
    totalParticipants: number;
    nickname: Record<string, string>;
    finalStandings: Array<{ userId: number; wins: number; draws: number; losses: number; rank: number; points: number; matchIds: number[] }>;
  }>(`/fullLeague/${contestId}/Result`);
  return {
    total_participants: data.totalParticipants,
    "final-standings": data.finalStandings.map(standing => ({
      user_id: standing.userId,
      nickname_tag: data.nickname?.[standing.userId],
      wins: standing.wins,
      draws: standing.draws,
      losses: standing.losses,
      rank: standing.rank,
      points: standing.points,
      match_ids: standing.matchIds,
    })),
  };
};

// ── 프로필 조회 — GET /api/profile/me ──
export const getMyProfile = async (): Promise<UserProfile> => {
  const { data } = await api.get<UserProfile & { image: string }>("/api/profile/me");
  return { ...data, imageUrl: data.image };
};

// ── 프로필 수정 — PATCH /api/profile/me ──
export const updateMyProfile = async (patch: UserProfilePatch): Promise<UserProfile> => {
  const { data } = await api.patch<UserProfile & { image: string }>("/api/profile/me", patch);
  return { ...data, imageUrl: data.image };
};

// ── 세션 리더보드 — GET /api/contests/{contestId}/sessionLeaderBoard ──
export const getSessionLeaderboard = async (contestId: number, sessionNumber: number): Promise<SessionLeaderboard> => {
  const { data } = await api.get<SessionLeaderboard>(`/api/contests/${contestId}/sessionLeaderBoard`, {
    params: { sessionNumber },
  });
  return data;
};

export const getMiddleRanking = async (contestId: number, sessionNumber: number, userId: number): Promise<MyMatchInfo[]> => {
  const { data } = await api.get<MyMatchInfo[]>(`/api/contests/${contestId}/${sessionNumber}/${userId}`);
  return data;
};

// ── 스위스 매치 로그 — GET /api/contests/{contestId}/swiss/viewMatchLog/{matchId} ──
export interface MatchLogDetail {
  log: string;
}

// ── 스위스 세션 예약 — POST /api/contests/{contestId}/scheduleSwissLeague ──
export const scheduleSwissLeague = async (contestId: number, scheduledAts: string[]): Promise<void> => {
  await api.post(`/api/contests/${contestId}/scheduleSwissLeague`, scheduledAts);
};

export const getSwissMatchLog = async (contestId: number, matchId: number): Promise<MatchLogDetail> => {
  const { data } = await api.get<MatchLogDetail>(`/api/contests/${contestId}/swiss/viewMatchLog/${matchId}`);
  return data;
};

// ── 풀리그 매치 로그 — GET /fullLeague/{contestId}/viewMatchLog/{matchId} ──
export const getFullLeagueMatchLog = async (contestId: number, matchId: number): Promise<string> => {
  const { data } = await api.get<string>(`/fullLeague/${contestId}/viewMatchLog/${matchId}`);
  return data;
};

// ── 검수 코드 대결 — POST /api/code/verify (결과는 SSE test_result 이벤트로 수신) ──
export const reviewContest = async (
  contestId: number,
  language1: string,
  language2: string,
  sourceCode1: string,
  sourceCode2: string,
  signal?: AbortSignal
): Promise<void> => {
  await api.post(
    `/api/code/verify`,
    { contestId, language1, language2, sourceCode1, sourceCode2 },
    { signal }
  );
};
