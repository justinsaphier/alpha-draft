import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { API_BASE_URL } from '../services/api.js';
import { renderApp } from '../test/renderApp.jsx';
import { currentLocation } from '../test/renderWithRouter.jsx';

// The whole app, opened from the places people arrive: the landing page and the links in emails.
vi.mock('../routes/lazyPages.js', async (importOriginal) => {
  const { createElement } = await vi.importActual('react');
  const pages = await importOriginal();
  const stub = (title) => Object.assign(() => createElement('h1', null, title), { preload: () => Promise.resolve() });
  return { ...pages, CreateLeaguePage: stub('Create league page'), LeaguesPage: stub('All leagues page') };
});

const SESSION = { token: 'new-token', email: 'me@example.com', role: 'PLAYER', userId: 4 };
const json = (status, body) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

let answers;
let calls;
beforeEach(() => {
  calls = [];
  answers = {
    'GET /leagues': [200, []],
    'POST /auth/signup': [201, SESSION],
    'POST /auth/reset-password/check': [200, { email: SESSION.email }],
    'POST /auth/reset-password': [200, SESSION],
    'POST /auth/unsubscribe?token=abc': [200, { type: 'TRADES', label: 'Trades', enabled: false }],
    'POST /auth/resubscribe?token=abc': [200, { type: 'TRADES', label: 'Trades', enabled: true }],
  };
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, options = {}) => {
    const key = `${options.method ?? 'GET'} ${String(url).slice(API_BASE_URL.length)}`;
    calls.push(key);
    return json(...(answers[key] ?? [404, { message: 'Not found' }]));
  });
});
afterEach(() => {
  vi.restoreAllMocks();
  window.localStorage.clear();
  window.sessionStorage.clear();
});

function signUpAs(buttonName) {
  const form = screen.getByRole('form', { name: 'Create account' });
  fireEvent.change(within(form).getByLabelText('Email'), { target: { value: 'me@example.com' } });
  fireEvent.change(within(form).getByLabelText('Password'), { target: { value: 'correct horse' } });
  fireEvent.click(within(form).getByRole('button', { name: buttonName }));
}

describe('the landing page', () => {
  it('takes someone who wants to start a league straight to creating it', async () => {
    renderApp();
    fireEvent.click(await screen.findByRole('button', { name: 'Start a league' }));
    expect(screen.getByRole('radio', { name: 'Start a league' })).toBeChecked();
    signUpAs('Create account and start a league');

    expect(await screen.findByRole('heading', { name: 'Create league page' })).toBeInTheDocument();
    expect(currentLocation()).toBe('/leagues/new');
  });

  it('takes someone who wants to join to the league list', async () => {
    renderApp({ route: '/?signup=join' });
    expect(await screen.findByRole('radio', { name: 'Join a league' })).toBeChecked();
    signUpAs('Create account');

    expect(await screen.findByRole('heading', { name: 'All leagues page' })).toBeInTheDocument();
  });
});

describe('the reset link', () => {
  const setPassword = async () => {
    fireEvent.change(await screen.findByLabelText('New password'), { target: { value: 'long enough' } });
    fireEvent.change(screen.getByLabelText('Confirm new password'), { target: { value: 'long enough' } });
    fireEvent.click(screen.getByRole('button', { name: 'Set new password' }));
  };

  it('sets the password and signs the player in', async () => {
    renderApp({ route: '/reset-password?token=tok' });
    await setPassword();

    expect(await screen.findByText('Password changed. You’re signed in.')).toBeInTheDocument();
    await waitFor(() => expect(currentLocation()).not.toContain('reset-password'));
    expect(screen.queryByRole('form', { name: 'Sign in' })).not.toBeInTheDocument();
  });

  it('turns into a request for a new link when it has run out', async () => {
    answers['POST /auth/reset-password/check'] = [400, { message: 'expired' }];
    renderApp({ route: '/reset-password?token=old' });

    expect(await screen.findByRole('heading', { name: 'This link no longer works' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Email me a reset link' })).toBeInTheDocument();
  });
});

describe('the unsubscribe link', () => {
  it('turns the emails off without signing in, and can undo it', async () => {
    renderApp({ route: '/unsubscribe?token=abc' });

    expect(await screen.findByRole('heading', { name: 'You’re unsubscribed' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Undo' }));
    expect(await screen.findByRole('heading', { name: 'These emails are back on' })).toBeInTheDocument();
    expect(calls).toContain('POST /auth/resubscribe?token=abc');
  });

  it('explains a broken link', async () => {
    answers['POST /auth/unsubscribe?token=abc'] = [400, { message: 'This link is not valid.' }];
    renderApp({ route: '/unsubscribe?token=abc' });
    expect(await screen.findByText('This link is not valid.')).toBeInTheDocument();
  });
});

it('opens How to play signed out, with the rules and the questions', async () => {
  renderApp({ route: '/how-to-play' });
  expect(await screen.findByRole('heading', { level: 1, name: 'How to play' })).toBeInTheDocument();
  expect(screen.getByRole('row', { name: 'XOM Short, 2x −6.0% +12.0' })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Start a league' })).toHaveAttribute('href', '/?signup=start');
});
