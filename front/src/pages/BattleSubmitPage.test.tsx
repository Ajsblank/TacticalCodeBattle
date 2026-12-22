import React from "react";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import BattleSubmitPage from "./BattleSubmitPage";
import { getContestDetail, reviewContest, ContestDetail } from "../api/codeBattleApi";
import { useApp } from "../context/AppContext";

jest.mock("../context/AppContext", () => ({ useApp: jest.fn() }));
jest.mock("../api/codeBattleApi", () => ({
  getContestDetail: jest.fn(),
  reviewContest: jest.fn(),
  submitCode: jest.fn(),
  joinContest: jest.fn(),
}));
jest.mock("../api/sseApi", () => ({
  setMatchCallback: jest.fn(),
  setSummaryCallback: jest.fn(),
  setReconnectCallback: jest.fn(),
  setTestResultCallback: jest.fn(),
}));
jest.mock("@monaco-editor/react", () => ({ __esModule: true, default: () => null }));
jest.mock("../components/ContestProblemDetail", () => ({ detail }: { detail: unknown }) =>
  detail ? <span>상세 준비</span> : null);
jest.mock("../components/EditContestModal", () => () => null);
jest.mock("../components/CodeEditor", () => ({
  __esModule: true,
  default: () => null,
  LANGUAGE_DEFAULTS: { cpp: "", java: "", python: "" },
}));
jest.mock("../components/SubmitBar", () => () => null);
jest.mock("../components/SubmitSuccessModal", () => () => null);
jest.mock("../components/MySubmissionsTab", () => () => null);
jest.mock("../components/BattleSessionsTab", () => () => null);
jest.mock("../components/SessionDetailPanel", () => () => null);
jest.mock("../components/FinalResultTab", () => () => null);
jest.mock("../components/LeaderboardTab", () => () => null);
jest.mock("../components/Breadcrumb", () => () => null);
jest.mock("../components/BattleTopNav", () => () => null);

const contest: ContestDetail = {
  id: 5, creator_id: 42, title: "대회", description: "", certification: true,
  timeLimitSec: 3, memoryLimitMb: 256, status: "PLANNED", maxParticipants: 10,
  sampleCodes: [], exampleAiCodes: [], visualizationHtml: "", soloPlayHtml: "",
  startDate: "", endDate: "", createdAt: "",
};

function setUser(id: string, reviewers: number[] = [], joined: number[] = []) {
  jest.mocked(useApp).mockReturnValue({
    currentPage: "submit",
    user: { id, username: "user" },
    navigate: jest.fn(),
    login: jest.fn(),
    logout: jest.fn(),
    joinedContestIds: joined,
    hostedContestIds: reviewers,
    createdContestIds: [],
    addJoinedContest: jest.fn(),
    addCreatedContest: jest.fn(),
  });
}

beforeEach(() => {
  jest.resetAllMocks();
  window.location.hash = "submit/5/problem";
  jest.mocked(getContestDetail).mockResolvedValue(contest);
  jest.mocked(reviewContest).mockResolvedValue();
});

it("인증 대회 개최자는 검수자를 겸하지 않아도 검수 요청을 보낼 수 있다", async () => {
  setUser("42");
  render(<BattleSubmitPage />);

  fireEvent.click(await screen.findByRole("button", { name: "검수" }));
  fireEvent.click(screen.getByRole("button", { name: "▶ 대결 시작" }));
  await waitFor(() => expect(reviewContest).toHaveBeenCalledWith(
    5, "CPP", "CPP", expect.any(String), expect.any(String), expect.any(AbortSignal)
  ));
  fireEvent.click(screen.getByRole("button", { name: "취소" }));
});

it("참가한 개최자의 기존 제출 탭 접근은 유지된다", async () => {
  setUser("42", [], [5]);
  render(<BattleSubmitPage />);
  await screen.findByText("상세 준비");
  expect(screen.getByRole("button", { name: "제출" })).not.toHaveClass("sp-sub-tab-btn--disabled");
});

it("기존 검수자는 검수 탭을 사용하고 제출 탭 제한이 유지된다", async () => {
  setUser("7", [5], [5]);
  render(<BattleSubmitPage />);
  fireEvent.click(await screen.findByRole("button", { name: "검수" }));
  expect(screen.getByRole("button", { name: "▶ 대결 시작" })).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "제출" })).toHaveClass("sp-sub-tab-btn--disabled");
});

it.each([
  ["다른 사용자", "7", true],
  ["비인증 대회의 개최자", "42", false],
])("%s에게는 검수 탭이 추가되지 않는다", async (_label, id, certification) => {
  setUser(id);
  jest.mocked(getContestDetail).mockResolvedValue({ ...contest, certification });
  render(<BattleSubmitPage />);
  await screen.findByText("상세 준비");
  expect(screen.queryByRole("button", { name: "검수" })).not.toBeInTheDocument();
});
