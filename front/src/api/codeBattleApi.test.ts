jest.mock('axios', () => {
  const instance = {
    post: jest.fn(),
    get: jest.fn(),
    patch: jest.fn(),
    defaults: { headers: { common: {} as Record<string, string> } },
    interceptors: {
      request: { use: jest.fn() },
      response: { use: jest.fn() },
    },
  };
  (global as any).__mockBattleAxios = instance;
  return {
    __esModule: true,
    default: {
      create: jest.fn(() => instance),
      defaults: { headers: { common: {} } },
    },
    create: jest.fn(() => instance),
  };
});

// codeBattleApi.ts가 authApi에서 getAccessToken, applyAuthInterceptor를 import하므로 mock 필요
jest.mock('./authApi', () => ({
  getAccessToken: jest.fn().mockReturnValue('test-token'),
  applyAuthInterceptor: jest.fn(),
}));

import {
  getContestList,
  getContestDetail,
  joinContest,
  submitCode,
  getMyBattleSubmissions,
  getContestSessions,
  getFinalResult,
  getSessionLeaderboard,
  getSwissMatchLog,
  getFullLeagueMatchLog,
  getSubmissionCode,
  getMySelectedSubmission,
  selectSubmissionCode,
  reviewContest,
  getMyProfile,
} from './codeBattleApi';
import { SubmitRequest } from '../types';

const mockApi = (global as any).__mockBattleAxios as {
  post: jest.Mock;
  get: jest.Mock;
  patch: jest.Mock;
};

beforeEach(() => {
  jest.clearAllMocks();
});

// ─────────────────────────────────────────────────────────
describe('getContestList()', () => {
  it('대회 목록을 반환한다', async () => {
    const mockData = {
      content: [{ id: 1, title: '테스트 대회', status: 'OPEN' }],
      totalPages: 1,
      totalElements: 1,
      size: 10,
      number: 0,
    };
    mockApi.get.mockResolvedValue({ data: mockData });

    const result = await getContestList(0, 10);

    expect(result.content).toHaveLength(1);
    expect(result.content[0].title).toBe('테스트 대회');
    expect(result.totalPages).toBe(1);
  });

  it('page와 size가 URL 파라미터에 포함된다', async () => {
    mockApi.get.mockResolvedValue({
      data: { content: [], totalPages: 0, totalElements: 0, size: 5, number: 2 },
    });

    await getContestList(2, 5);

    const url: string = mockApi.get.mock.calls[0][0];
    expect(url).toContain('page=2');
    expect(url).toContain('size=5');
  });

  it('sort 파라미터가 있으면 URL에 포함된다', async () => {
    mockApi.get.mockResolvedValue({
      data: { content: [], totalPages: 0, totalElements: 0, size: 10, number: 0 },
    });

    await getContestList(0, 10, ['startDate,desc']);

    const url: string = mockApi.get.mock.calls[0][0];
    expect(url).toContain('sort=startDate%2Cdesc');
  });

  it('API 실패 시 에러를 전파한다', async () => {
    mockApi.get.mockRejectedValue(new Error('서버 오류'));
    await expect(getContestList(0, 10)).rejects.toThrow('서버 오류');
  });
});

// ─────────────────────────────────────────────────────────
describe('getContestDetail()', () => {
  const mockDetail = {
    id: 42,
    title: '알고리즘 대전',
    description: '설명',
    isCertified: false,
    timeLimitSec: 2,
    memoryLimitMb: 256,
    sampleCodes: [],
    status: 'OPEN',
    visualizationHtml: '',
    soloPlayHtml: '',
    startDate: '2026-01-01',
    endDate: '2026-12-31',
    maxParticipants: 50,
    createdAt: '2026-01-01',
    exampleAiCodes: [],
    creator_id: 1,
  };

  it('대회 상세 정보를 반환한다', async () => {
    mockApi.get.mockResolvedValue({ data: mockDetail });

    const result = await getContestDetail(42);

    expect(result.id).toBe(42);
    expect(result.title).toBe('알고리즘 대전');
    expect(result.certification).toBe(false);
    expect(mockApi.get).toHaveBeenCalledWith('/api/contests/42');
  });
});

// ─────────────────────────────────────────────────────────
describe('joinContest()', () => {
  it('인증된 사용자로 참가 요청을 전송한다', async () => {
    mockApi.post.mockResolvedValue({ data: {} });

    await joinContest(10);

    expect(mockApi.post).toHaveBeenCalledWith(
      '/api/contests/10/join'
    );
  });
});

// ─────────────────────────────────────────────────────────
describe('submitCode()', () => {
  it('제출 데이터를 올바른 경로로 전송하고 응답을 반환한다', async () => {
    const payload: SubmitRequest = {
      userId: 'user_1',
      problemId: '5',
      language: 'python',
      sourceCode: 'print("hello")',
    };
    const mockResponse = { success: true, message: '제출 완료' };
    mockApi.post.mockResolvedValue({ data: mockResponse });

    const result = await submitCode(payload);

    expect(result).toEqual(mockResponse);
    expect(mockApi.post).toHaveBeenCalledWith('/api/code/submit/codebattle', {
      contestId: 5, language: 'PYTHON', sourceCode: 'print("hello")',
    });
  });
});

// ─────────────────────────────────────────────────────────
describe('getMyBattleSubmissions()', () => {
  it('특정 유저의 제출 내역을 반환한다', async () => {
    const mockSubmissions = [
      { submissionId: 1, language: 'CPP', submittedAt: '2026-01-01T00:00:00', results: [{ matchId: 3, aiId: 10, status: 'WIN', log: '' }] },
      { submissionId: 2, language: 'PYTHON', submittedAt: '2026-01-02T00:00:00', results: [] },
    ];
    mockApi.get.mockResolvedValue({ data: mockSubmissions });

    const result = await getMyBattleSubmissions(5);

    expect(result).toHaveLength(2);
    expect(result[0].results[0].status).toBe('WIN');
    expect(mockApi.get).toHaveBeenCalledWith('/api/contests/5/mySubmission');
  });
});

describe('제출 코드 API', () => {
  it('제출 코드를 문자열로 조회한다', async () => {
    mockApi.get.mockResolvedValue({ data: 'int main() {}' });
    await expect(getSubmissionCode(8)).resolves.toBe('int main() {}');
    expect(mockApi.get).toHaveBeenCalledWith('/api/code/submit/8');
  });

  it('출전 코드를 선택하고 현재 선택을 조회한다', async () => {
    mockApi.post.mockResolvedValue({ data: {} });
    mockApi.get.mockResolvedValue({ data: 8 });
    await selectSubmissionCode(5, 8);
    await expect(getMySelectedSubmission(5)).resolves.toBe(8);
    expect(mockApi.post).toHaveBeenCalledWith('/api/code/submit/contest/5/codeSelect', { submissionId: 8 });
    expect(mockApi.get).toHaveBeenCalledWith('/api/code/submit/5/final');
  });

  it('선택된 출전 코드가 없는 빈 응답을 처리하고 조회 실패는 전파한다', async () => {
    mockApi.get.mockResolvedValueOnce({ data: '' }).mockRejectedValueOnce(new Error('조회 실패'));
    await expect(getMySelectedSubmission(5)).resolves.toBeNull();
    await expect(getMySelectedSubmission(5)).rejects.toThrow('조회 실패');
  });

  it('잘못된 출전 코드 응답을 거부한다', async () => {
    mockApi.get.mockResolvedValue({ data: 'int main() {}' });
    await expect(getMySelectedSubmission(5)).rejects.toThrow('출전 코드 조회 응답이 올바르지 않습니다.');
  });
});

it('검수 요청은 현재 대회 ID와 코드 DTO를 전송한다', async () => {
  mockApi.post.mockResolvedValue({ data: '' });
  await reviewContest(5, 'CPP', 'PYTHON', 'code1', 'code2');
  expect(mockApi.post).toHaveBeenCalledWith('/api/code/verify', {
    contestId: 5, language1: 'CPP', language2: 'PYTHON', sourceCode1: 'code1', sourceCode2: 'code2',
  }, { signal: undefined });
});

it('프로필 이미지 필드를 화면에서 사용하는 이름으로 변환한다', async () => {
  mockApi.get.mockResolvedValue({ data: { image: 'image-data' } });
  await expect(getMyProfile()).resolves.toMatchObject({ imageUrl: 'image-data' });
});

// ─────────────────────────────────────────────────────────
describe('getContestSessions()', () => {
  it('세션 목록을 반환한다', async () => {
    mockApi.get.mockResolvedValue({
      data: [
        { sessionNumber: 1, scheduledAt: '2026-06-01T09:00', status: 'END' },
        { sessionNumber: 2, scheduledAt: null, status: 'RUNNING' },
      ],
    });

    const result = await getContestSessions(3);

    expect(result).toHaveLength(2);
    expect(result[0].status).toBe('END');
    expect(result[1].scheduledAt).toBeNull();
    expect(mockApi.get).toHaveBeenCalledWith(
      '/api/contests/3/sessionList',
      expect.objectContaining({ headers: expect.any(Object), params: expect.any(Object) }),
    );
  });
});

// ─────────────────────────────────────────────────────────
describe('getFinalResult()', () => {
  it('최종 결과와 순위를 반환한다', async () => {
    mockApi.get.mockResolvedValue({
      data: {
        totalParticipants: 4,
        nickname: { 1: 'alice-0001' },
        finalStandings: [
          { userId: 1, wins: 3, draws: 0, losses: 0, rank: 1, points: 9, matchIds: [9] },
          { userId: 2, wins: 2, draws: 1, losses: 0, rank: 2, points: 7, matchIds: [] },
        ],
      },
    });

    const result = await getFinalResult(5);

    expect(result.total_participants).toBe(4);
    expect(result['final-standings']).toHaveLength(2);
    expect(result['final-standings'][0].rank).toBe(1);
    expect(result['final-standings'][0].nickname_tag).toBe('alice-0001');
    expect(result['final-standings'][0].match_ids).toEqual([9]);
    expect(mockApi.get).toHaveBeenCalledWith('/fullLeague/5/Result');
  });
});

// ─────────────────────────────────────────────────────────
describe('getSessionLeaderboard()', () => {
  it('세션 리더보드를 반환한다', async () => {
    mockApi.get.mockResolvedValue({
      data: {
        session_number: 1,
        total_participants: 8,
        total_rounds: 3,
        final_standings: [{ user_id: 1, wins: 3, draws: 0, losses: 0, points: 9, rank: 1 }],
      },
    });

    const result = await getSessionLeaderboard(7, 1);

    expect(result.session_number).toBe(1);
    expect(result.final_standings).toHaveLength(1);
    expect(mockApi.get).toHaveBeenCalledWith(
      '/api/contests/7/sessionLeaderBoard',
      expect.objectContaining({ params: { sessionNumber: 1 } })
    );
  });
});

// ─────────────────────────────────────────────────────────
describe('getSwissMatchLog()', () => {
  it('매치 로그를 반환한다', async () => {
    mockApi.get.mockResolvedValue({ data: { log: 'round1: player1 wins' } });

    const result = await getSwissMatchLog(3, 101);

    expect(result.log).toBe('round1: player1 wins');
    expect(mockApi.get).toHaveBeenCalledWith('/api/contests/3/swiss/viewMatchLog/101');
  });
});

// ─────────────────────────────────────────────────────────
describe('getFullLeagueMatchLog()', () => {
  it('서버가 string을 직접 반환하면 그대로 반환한다', async () => {
    mockApi.get.mockResolvedValue({ data: 'round1: player1 wins by score' });

    const result = await getFullLeagueMatchLog(5, 201);

    expect(result).toBe('round1: player1 wins by score');
    expect(mockApi.get).toHaveBeenCalledWith(
      '/fullLeague/5/viewMatchLog/201'
    );
  });

  it('빈 string이 반환되면 빈 문자열을 그대로 반환한다', async () => {
    mockApi.get.mockResolvedValue({ data: '' });

    const result = await getFullLeagueMatchLog(5, 204);

    expect(result).toBe('');
  });
});
