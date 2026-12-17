import { render } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import App from '../App.jsx';
import LocationProbe from './LocationProbe.jsx';
import { signInAs } from './renderWithRouter.jsx';

// Renders the whole app (shell, routes and providers) at `route`, as a visitor would open it.
// session starts it signed in. Read the address with currentLocation() from renderWithRouter.jsx.
export function renderApp({ route = '/', session } = {}) {
  if (session) signInAs(session);
  return render(
    <MemoryRouter initialEntries={[route]} useTransitions={false}>
      <App />
      <LocationProbe />
    </MemoryRouter>,
  );
}
