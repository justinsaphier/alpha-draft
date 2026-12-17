import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { AuthProvider } from '../auth/AuthContext.jsx';
import { SESSION_KEY } from '../auth/session.js';
import { ToastProvider } from '../components/toast/ToastProvider.jsx';
import LocationProbe from './LocationProbe.jsx';

// Saves a session the way a sign-in does, so the next AuthProvider starts signed in.
export function signInAs(session) {
  window.localStorage.setItem(SESSION_KEY, JSON.stringify(session));
}

// Renders a page or component the way the app does: inside a router at `route`, with the auth and
// toast providers around it.
//   session  { token, email, role, userId } to start signed in; leave out to start signed out
//   path     a route pattern such as '/leagues/:leagueId/teams/:teamId', so useParams works
// The current address is printed into the page; read it with currentLocation().
export function renderWithRouter(ui, { route = '/', path, session } = {}) {
  if (session) signInAs(session);
  const content = path ? (
    <Routes>
      <Route path={path} element={ui} />
      <Route path="*" element={null} />
    </Routes>
  ) : (
    ui
  );
  return render(
    <MemoryRouter initialEntries={[route]} useTransitions={false}>
      <ToastProvider>
        <AuthProvider>
          {content}
          <LocationProbe />
        </AuthProvider>
      </ToastProvider>
    </MemoryRouter>,
  );
}

// The address the app is showing now, such as '/leagues/3/draft'.
export function currentLocation() {
  return screen.getByTestId('location').textContent;
}
