import React from "react";
import { AppProvider, useApp } from "./context/AppContext";
import LandingPage from "./pages/LandingPage";
import LoginPage from "./pages/LoginPage";
import SignUpPage from "./pages/SignUpPage";
import BattleHomePage from "./pages/BattleHomePage";
import BattleSubmitPage from "./pages/BattleSubmitPage";
import ProfilePage from "./pages/ProfilePage";
import BattleCreateContestPage from "./pages/BattleCreateContestPage";
import BattleCreateCertifiedPage from "./pages/BattleCreateCertifiedPage";
import ContestSettingsPage from "./pages/ContestSettingsPage";
import SwissTournamentPage from "./pages/SwissTournamentPage";

const PageRouter: React.FC = () => {
  const { currentPage } = useApp();

  switch (currentPage) {
    case "landing": return <LandingPage />;
    case "login": return <LoginPage />;
    case "signup": return <SignUpPage />;
    case "battle": return <BattleHomePage />;
    case "submit": return <BattleSubmitPage />;
    case "profile": return <ProfilePage />;
    case "create-contest": return <BattleCreateContestPage />;
    case "create-certified-contest": return <BattleCreateCertifiedPage />;
    case "contest-settings": return <ContestSettingsPage />;
    case "tournament": return <SwissTournamentPage />;
    case "tutorial-contest": return <BattleCreateContestPage tutorial />;
    default: return <LandingPage />;
  }
};

function App() {
  return (
    <AppProvider>
      <PageRouter />
    </AppProvider>
  );
}

export default App;
