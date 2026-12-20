import React from "react";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import BattleCreateCertifiedPage from "./BattleCreateCertifiedPage";
import { createCertifiedContest, CreateContestData } from "../api/contestApi";
import { clearContestDraft, getContestDraft } from "../contestDraft";
import { useApp } from "../context/AppContext";

jest.mock("../api/contestApi", () => ({ createCertifiedContest: jest.fn() }));
jest.mock("../contestDraft", () => ({
  getContestDraft: jest.fn(),
  clearContestDraft: jest.fn(),
}));
jest.mock("../context/AppContext", () => ({ useApp: jest.fn() }));
jest.mock("../components/BattleTopNav", () => () => null);
jest.mock("../components/Breadcrumb", () => () => null);
jest.mock("../components/ContestSidebar", () => () => null);

const draft: CreateContestData = {
  title: "대회",
  description: "설명",
  certification: true,
  timeLimitSec: 3,
  memoryLimitMb: 256,
  status: "PLANNED",
  maxParticipants: 10,
  creatorId: 1,
  sampleCodes: [new File(["sample"], "sample.cpp")],
  judgeCode: new File(["judge"], "judge.cpp"),
  exampleAiCodes: [{ file: new File(["ai"], "ai.cpp"), description: "AI" }],
  visualizationHtml: new File(["viz"], "viz.html"),
  soloPlayHtml: new File(["solo"], "solo.html"),
  startDate: "2026-12-21T09:00",
  endDate: "2026-12-22T09:00",
};

const navigate = jest.fn();
const addCreatedContest = jest.fn();

beforeEach(() => {
  jest.clearAllMocks();
  jest.mocked(useApp).mockReturnValue({
    currentPage: "create-certified-contest",
    user: { id: "1", username: "host", email: "host@test.com" },
    navigate,
    addCreatedContest,
    login: jest.fn(),
    logout: jest.fn(),
    joinedContestIds: [],
    hostedContestIds: [],
    createdContestIds: [],
    addJoinedContest: jest.fn(),
  });
  jest.mocked(getContestDraft).mockReturnValue(draft);
});

it("결제 없이 인증 대회를 생성하고 목록으로 이동한다", async () => {
  jest.mocked(createCertifiedContest).mockResolvedValue({ id: 7 });
  render(<BattleCreateCertifiedPage />);

  fireEvent.click(screen.getByRole("button", { name: "대회 생성" }));

  await waitFor(() => expect(createCertifiedContest).toHaveBeenCalledWith(draft, ["host@test.com"]));
  expect(addCreatedContest).toHaveBeenCalledWith(7);
  expect(clearContestDraft).toHaveBeenCalled();
  expect(navigate).toHaveBeenCalledWith("battle");
});

it("생성 실패 시 입력값을 유지하고 서버 오류를 표시한다", async () => {
  jest.mocked(createCertifiedContest).mockRejectedValue({ response: { data: "생성 실패" } });
  render(<BattleCreateCertifiedPage />);

  fireEvent.click(screen.getByRole("button", { name: "대회 생성" }));

  expect(await screen.findByText("생성 실패")).toBeInTheDocument();
  expect(clearContestDraft).not.toHaveBeenCalled();
  expect(navigate).not.toHaveBeenCalled();
});
