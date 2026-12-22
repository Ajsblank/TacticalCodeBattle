import React, { useState } from "react";
import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import MySubmissionsTab from "./MySubmissionsTab";
import { LocalSubmission } from "../pages/BattleSubmitPage";
import { getMyBattleSubmissions, getMySelectedSubmission, getSubmissionCode, selectSubmissionCode } from "../api/codeBattleApi";

jest.mock("../api/codeBattleApi", () => ({
  getMyBattleSubmissions: jest.fn(),
  getMySelectedSubmission: jest.fn(),
  getSubmissionCode: jest.fn(),
  selectSubmissionCode: jest.fn(),
}));
jest.mock("../api/sseApi", () => ({
  getSseStatus: () => "connected",
  setStatusCallback: jest.fn(),
}));
jest.mock("@monaco-editor/react", () => ({
  __esModule: true,
  default: ({ value }: { value: string }) => <pre>{value}</pre>,
}));

function TestTab({ refreshKey = 0 }: { refreshKey?: number }) {
  const [submissions, setSubmissions] = useState<LocalSubmission[]>([]);
  return <MySubmissionsTab contestId={5} refreshKey={refreshKey} localSubmissions={submissions}
    onLocalUpdate={setSubmissions} onLogClick={jest.fn()} userId="2" />;
}

beforeEach(() => {
  jest.resetAllMocks();
  jest.mocked(getMySelectedSubmission).mockResolvedValue(null);
});

it("제출별 매치와 대기 상태를 표시하고 코드는 클릭할 때만 조회한다", async () => {
  jest.mocked(getMyBattleSubmissions).mockResolvedValue([
    {
      submissionId: 10, language: "CPP", submittedAt: "2026-01-02T00:00:00",
      results: [
        { matchId: 101, aiId: 3, status: "WIN", log: "WIN LOSE" },
        { matchId: 102, aiId: 4, status: "PENDING", log: null },
      ],
    },
    { submissionId: 9, language: "JAVA", submittedAt: "2026-01-01T00:00:00", results: [] },
  ]);
  jest.mocked(getSubmissionCode).mockResolvedValue("submitted code");
  render(<TestTab />);

  expect(await screen.findByText("1승")).toBeInTheDocument();
  expect(screen.getByText("채점 중...")).toBeInTheDocument();
  expect(screen.getByText("매치 결과 없음")).toBeInTheDocument();
  expect(getSubmissionCode).not.toHaveBeenCalled();

  fireEvent.click(screen.getByText("#2"));
  expect(screen.getByText("AI #3")).toBeInTheDocument();
  expect(screen.getByText("AI #4")).toBeInTheDocument();
  expect(screen.getByText("채점 중")).toBeInTheDocument();
  const table = screen.getByRole("table");
  fireEvent.click(within(table).getAllByRole("button", { name: "코드 확인" })[0]);
  expect(await screen.findByText("submitted code")).toBeInTheDocument();
  expect(getSubmissionCode).toHaveBeenCalledWith(10);

  fireEvent.click(screen.getByText("#1", { selector: ".ms-item-seq" }));
  const codeButtons = screen.getAllByRole("button", { name: "코드 확인" });
  fireEvent.click(codeButtons[codeButtons.length - 1]);
  await waitFor(() => expect(getSubmissionCode).toHaveBeenCalledWith(9));
});

it("나중에 도착한 오래된 조회 결과로 최신 매치 상태를 덮어쓰지 않는다", async () => {
  let resolveFirst!: (value: Awaited<ReturnType<typeof getMyBattleSubmissions>>) => void;
  const first = new Promise<Awaited<ReturnType<typeof getMyBattleSubmissions>>>(resolve => { resolveFirst = resolve; });
  jest.mocked(getMyBattleSubmissions)
    .mockReturnValueOnce(first)
    .mockResolvedValueOnce([{
      submissionId: 10, language: "CPP", submittedAt: "2026-01-02T00:00:00",
      results: [{ matchId: 101, aiId: 1, status: "WIN", log: "WIN LOSE" }],
    }]);

  const { rerender } = render(<TestTab />);
  rerender(<TestTab refreshKey={1} />);
  expect(await screen.findByText("1승")).toBeInTheDocument();
  await act(async () => {
    resolveFirst([{
      submissionId: 10, language: "CPP", submittedAt: "2026-01-02T00:00:00",
      results: [{ matchId: 101, aiId: 1, status: "PENDING", log: null }],
    }]);
  });
  expect(screen.getByText("1승")).toBeInTheDocument();
  expect(screen.queryByText("채점 중...")).not.toBeInTheDocument();
});

it("서버의 출전 코드를 표시하고 새로고침 시 다시 확인한다", async () => {
  jest.mocked(getMyBattleSubmissions).mockResolvedValue([
    { submissionId: 10, language: "CPP", submittedAt: "2026-01-02T00:00:00", results: [] },
    { submissionId: 9, language: "JAVA", submittedAt: "2026-01-01T00:00:00", results: [] },
  ]);
  jest.mocked(getMySelectedSubmission).mockResolvedValueOnce(9).mockResolvedValueOnce(10);
  render(<TestTab />);

  const badge = await screen.findByText("출전 코드");
  expect(badge.closest(".ms-item")).toHaveTextContent("#1");
  await waitFor(() => expect(screen.getByRole("button", { name: "새로고침" })).toBeEnabled());
  fireEvent.click(screen.getByRole("button", { name: "새로고침" }));
  await waitFor(() => expect(screen.getByText("출전 코드").closest(".ms-item")).toHaveTextContent("#2"));
  expect(getMySelectedSubmission).toHaveBeenLastCalledWith(5);
});

it("출전 코드 선택 후 서버 값을 다시 조회한다", async () => {
  jest.mocked(getMyBattleSubmissions).mockResolvedValue([
    { submissionId: 10, language: "CPP", submittedAt: "2026-01-02T00:00:00", results: [] },
    { submissionId: 9, language: "JAVA", submittedAt: "2026-01-01T00:00:00", results: [] },
  ]);
  jest.mocked(getMySelectedSubmission).mockResolvedValueOnce(9).mockResolvedValueOnce(10);
  jest.mocked(selectSubmissionCode).mockResolvedValue();
  render(<TestTab />);

  expect((await screen.findByText("출전 코드")).closest(".ms-item")).toHaveTextContent("#1");
  fireEvent.click(screen.getAllByRole("button", { name: "코드 선택" })[0]);
  fireEvent.click(screen.getByText("#2", { selector: ".ms-item-seq" }));
  fireEvent.click(screen.getByRole("button", { name: "확인" }));
  await waitFor(() => expect(screen.getByText("출전 코드").closest(".ms-item")).toHaveTextContent("#2"));
  expect(selectSubmissionCode).toHaveBeenCalledWith(5, 10);
  expect(getMySelectedSubmission).toHaveBeenCalledTimes(2);
});

it("출전 코드 조회에 실패하면 오류를 표시하고 오래된 배지를 제거한다", async () => {
  jest.mocked(getMyBattleSubmissions).mockResolvedValue([
    { submissionId: 10, language: "CPP", submittedAt: null, results: [] },
  ]);
  jest.mocked(getMySelectedSubmission).mockResolvedValueOnce(10).mockRejectedValueOnce(new Error("network"));
  render(<TestTab />);

  expect(await screen.findByText("출전 코드")).toBeInTheDocument();
  await waitFor(() => expect(screen.getByRole("button", { name: "새로고침" })).toBeEnabled());
  fireEvent.click(screen.getByRole("button", { name: "새로고침" }));
  expect(await screen.findByRole("alert")).toHaveTextContent("출전 코드를 불러오지 못했습니다");
  expect(screen.queryByText("출전 코드")).not.toBeInTheDocument();
});

it("늦게 도착한 이전 출전 코드 응답이 새 응답을 덮어쓰지 않는다", async () => {
  let resolveFirst!: (id: number | null) => void;
  jest.mocked(getMyBattleSubmissions).mockResolvedValue([
    { submissionId: 10, language: "CPP", submittedAt: null, results: [] },
    { submissionId: 9, language: "JAVA", submittedAt: null, results: [] },
  ]);
  jest.mocked(getMySelectedSubmission)
    .mockReturnValueOnce(new Promise(resolve => { resolveFirst = resolve; }))
    .mockResolvedValueOnce(10);
  render(<TestTab />);

  await screen.findByText("#2", { selector: ".ms-item-seq" });
  fireEvent.click(screen.getByRole("button", { name: "새로고침" }));
  expect((await screen.findByText("출전 코드")).closest(".ms-item")).toHaveTextContent("#2");
  await act(async () => { resolveFirst(9); });
  expect(screen.getByText("출전 코드").closest(".ms-item")).toHaveTextContent("#2");
});
