import { lazy } from 'react';

// A page loaded on first visit instead of with the app. preload() fetches it early, for example
// when a nav link is hovered, so the click feels instant. Pages must be default exports.
export function lazyPage(load) {
  let promise = null;
  const preload = () => {
    promise ??= load().catch((err) => {
      // Let a later visit try again (for example after a network blip).
      promise = null;
      throw err;
    });
    return promise;
  };
  const Page = lazy(preload);
  Page.preload = preload;
  return Page;
}

// The heavy pages (charts, the admin console) and everything behind sign-in live in their own chunks.
export const DashboardPage = lazyPage(() => import('../pages/DashboardPage.jsx'));
export const CallsPage = lazyPage(() => import('../pages/CallsPage.jsx'));
export const LeaderboardPage = lazyPage(() => import('../pages/LeaderboardPage.jsx'));
export const DraftPage = lazyPage(() => import('../pages/DraftPage.jsx'));
export const ComparePage = lazyPage(() => import('../pages/ComparePage.jsx'));
export const StocksPage = lazyPage(() => import('../pages/StocksPage.jsx'));
export const StockDetailPage = lazyPage(() => import('../pages/StockDetailPage.jsx'));
export const TeamPage = lazyPage(() => import('../pages/TeamPage.jsx'));
export const TradesPage = lazyPage(() => import('../pages/TradesPage.jsx'));
export const ProposeTradePage = lazyPage(() => import('../pages/ProposeTradePage.jsx'));
export const MovesPage = lazyPage(() => import('../pages/MovesPage.jsx'));
export const TransactionsPage = lazyPage(() => import('../pages/TransactionsPage.jsx'));
export const RecapPage = lazyPage(() => import('../pages/RecapPage.jsx'));
export const PowerRankingsPage = lazyPage(() => import('../pages/PowerRankingsPage.jsx'));
export const HowToPlayPage = lazyPage(() => import('../pages/HowToPlayPage.jsx'));
export const LeagueSettingsPage = lazyPage(() => import('../pages/LeagueSettingsPage.jsx'));
export const LeaguesPage = lazyPage(() => import('../pages/LeaguesPage.jsx'));
export const CreateLeaguePage = lazyPage(() => import('../pages/CreateLeaguePage.jsx'));
export const TrophiesPage = lazyPage(() => import('../pages/TrophiesPage.jsx'));
export const ProfilePage = lazyPage(() => import('../pages/ProfilePage.jsx'));
export const AdminPage = lazyPage(() => import('../pages/AdminPage.jsx'));
