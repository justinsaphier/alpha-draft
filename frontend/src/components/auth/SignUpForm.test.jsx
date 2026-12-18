import { fireEvent, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { peekReturnTo, rememberReturnTo } from '../../routes/returnTo.js';
import * as stockService from '../../services/stockService.js';
import { renderWithRouter } from '../../test/renderWithRouter.jsx';
import SignUpForm from './SignUpForm.jsx';

vi.mock('../../services/stockService.js', () => ({
  signIn: vi.fn(),
  signUp: vi.fn(),
}));

function renderForm(props) {
  return renderWithRouter(<SignUpForm {...props} />);
}

function fill(email, password) {
  fireEvent.change(screen.getByLabelText('Email'), { target: { value: email } });
  fireEvent.change(screen.getByLabelText('Password'), { target: { value: password } });
}

describe('SignUpForm', () => {
  beforeEach(() => {
    window.localStorage.clear();
    window.sessionStorage.clear();
    vi.clearAllMocks();
  });

  it('rejects a password shorter than 8 characters without calling the backend', () => {
    renderForm();
    fill('p@example.com', 'short');

    fireEvent.click(screen.getByRole('button', { name: 'Create account' }));

    expect(screen.getByRole('alert')).toHaveTextContent('Password must be at least 8 characters.');
    expect(stockService.signUp).not.toHaveBeenCalled();
  });

  it('submits the trimmed email and the password', async () => {
    stockService.signUp.mockResolvedValue({ token: 't', email: 'p@example.com', role: 'PLAYER' });
    renderForm();
    fill('  p@example.com ', 'correct horse');

    fireEvent.click(screen.getByRole('button', { name: 'Create account' }));

    await waitFor(() =>
      expect(stockService.signUp).toHaveBeenCalledWith({ email: 'p@example.com', password: 'correct horse' }),
    );
  });

  it('shows the duplicate-email message from the backend', async () => {
    const error = Object.assign(new Error('Please fix the highlighted fields.'), {
      fieldErrors: { email: 'An account with this email already exists.' },
    });
    stockService.signUp.mockRejectedValue(error);
    renderForm();
    fill('p@example.com', 'correct horse');

    fireEvent.click(screen.getByRole('button', { name: 'Create account' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('An account with this email already exists.');
  });

  it('offers to sign in when the email already has an account', async () => {
    stockService.signUp.mockRejectedValue(
      Object.assign(new Error('x'), { fieldErrors: { email: 'An account with this email already exists.' } }),
    );
    const onUseExisting = vi.fn();
    renderForm({ onUseExisting });
    fill('p@example.com', 'correct horse');
    fireEvent.click(screen.getByRole('button', { name: 'Create account' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Use this email to sign in instead' }));
    expect(onUseExisting).toHaveBeenCalled();
  });

  it('remembers where each kind of new player goes next', async () => {
    stockService.signUp.mockResolvedValue({ token: 't', email: 'p@example.com', role: 'PLAYER' });
    const { unmount } = renderForm({ intent: 'start' });
    fill('p@example.com', 'correct horse');
    fireEvent.click(screen.getByRole('button', { name: 'Create account and start a league' }));
    await waitFor(() => expect(stockService.signUp).toHaveBeenCalledTimes(1));
    expect(peekReturnTo()).toBe('/leagues/new');
    unmount();

    rememberReturnTo('/join/abc');
    renderForm({ intent: 'join' });
    fill('q@example.com', 'correct horse');
    fireEvent.click(screen.getByRole('button', { name: 'Create account' }));
    await waitFor(() => expect(stockService.signUp).toHaveBeenCalledTimes(2));
    expect(peekReturnTo()).toBe('/join/abc');
  });

  it('forgets the next page when sign-up fails', async () => {
    stockService.signUp.mockRejectedValue(new Error('Server trouble.'));
    renderForm({ intent: 'start' });
    fill('p@example.com', 'correct horse');
    fireEvent.click(screen.getByRole('button', { name: 'Create account and start a league' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Server trouble.');
    expect(peekReturnTo()).toBeNull();
  });

  it('shows and hides the password and rates it', () => {
    renderForm();
    fill('p@example.com', 'abc');
    expect(screen.getByText('5 more characters needed')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Show password' }));
    expect(screen.getByLabelText('Password')).toHaveAttribute('type', 'text');
    fireEvent.click(screen.getByRole('button', { name: 'Hide password' }));
    expect(screen.getByLabelText('Password')).toHaveAttribute('type', 'password');
  });
});
