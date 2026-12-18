import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as accountService from '../../services/accountService.js';
import ForgotPasswordForm from './ForgotPasswordForm.jsx';
import ResetPasswordForm from './ResetPasswordForm.jsx';

vi.mock('../../services/accountService.js', () => ({
  checkResetLink: vi.fn(),
  requestPasswordReset: vi.fn(),
  resetPassword: vi.fn(),
}));

describe('ForgotPasswordForm', () => {
  beforeEach(() => vi.clearAllMocks());

  it('asks for an email before calling the backend', () => {
    render(<ForgotPasswordForm onBack={() => {}} />);
    fireEvent.click(screen.getByRole('button', { name: 'Email me a reset link' }));
    expect(screen.getByRole('alert')).toHaveTextContent('Enter the email you signed up with.');
    expect(accountService.requestPasswordReset).not.toHaveBeenCalled();
  });

  it('shows the backend answer once the link is requested', async () => {
    accountService.requestPasswordReset.mockResolvedValue({ message: 'If that email has an account, a reset link is on its way.' });
    render(<ForgotPasswordForm onBack={() => {}} />);

    fireEvent.change(screen.getByLabelText('Email'), { target: { value: ' me@example.com ' } });
    fireEvent.click(screen.getByRole('button', { name: 'Email me a reset link' }));

    expect(await screen.findByRole('status')).toHaveTextContent('reset link is on its way');
    expect(accountService.requestPasswordReset).toHaveBeenCalledWith('me@example.com');
  });

  it('offers another link after a minute', async () => {
    vi.useFakeTimers();
    try {
      accountService.requestPasswordReset.mockResolvedValue({});
      render(<ForgotPasswordForm />);
      fireEvent.change(screen.getByLabelText('Email'), { target: { value: 'me@example.com' } });
      await act(async () => fireEvent.click(screen.getByRole('button', { name: 'Email me a reset link' })));
      expect(screen.getByRole('button', { name: 'Resend in 60 s' })).toBeDisabled();
      for (let i = 0; i < 60; i += 1) await act(async () => vi.advanceTimersByTime(1000));
      await act(async () => fireEvent.click(screen.getByRole('button', { name: 'Resend the link' })));
      expect(accountService.requestPasswordReset).toHaveBeenCalledTimes(2);
    } finally {
      vi.useRealTimers();
    }
  });

  it('goes back to sign in', () => {
    const onBack = vi.fn();
    render(<ForgotPasswordForm onBack={onBack} />);
    fireEvent.click(screen.getByRole('button', { name: 'Back to sign in' }));
    expect(onBack).toHaveBeenCalled();
  });
});

describe('ResetPasswordForm', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    accountService.checkResetLink.mockResolvedValue({ email: 'me@example.com' });
  });

  function fill(password, confirm) {
    fireEvent.change(screen.getByLabelText('New password'), { target: { value: password } });
    fireEvent.change(screen.getByLabelText('Confirm new password'), { target: { value: confirm } });
    fireEvent.click(screen.getByRole('button', { name: 'Set new password' }));
  }

  it('checks length and match before calling the backend', () => {
    render(<ResetPasswordForm resetToken="tok" onDone={() => {}} />);
    fill('short', 'short');
    expect(screen.getByRole('alert')).toHaveTextContent('at least 8 characters');
    fill('long enough', 'different!!');
    expect(screen.getByRole('alert')).toHaveTextContent('do not match');
    expect(accountService.resetPassword).not.toHaveBeenCalled();
  });

  it('sets the new password with the link token and hands back the session', async () => {
    const session = { token: 'new', email: 'me@example.com', role: 'PLAYER', userId: 4 };
    accountService.resetPassword.mockResolvedValue(session);
    const onDone = vi.fn();
    render(<ResetPasswordForm resetToken="tok" onDone={onDone} />);
    expect(await screen.findByText(/For me@example.com/)).toBeInTheDocument();

    fill('long enough', 'long enough');

    await waitFor(() => expect(onDone).toHaveBeenCalledWith(session));
    expect(accountService.resetPassword).toHaveBeenCalledWith('tok', 'long enough');
  });

  it('says so when the link is used or expired, before or after typing', async () => {
    const expired = Object.assign(new Error('expired'), { status: 400 });
    accountService.checkResetLink.mockRejectedValue(expired);
    const onBadLink = vi.fn();
    const { unmount } = render(<ResetPasswordForm resetToken="old" onDone={() => {}} onBadLink={onBadLink} />);
    await waitFor(() => expect(onBadLink).toHaveBeenCalledTimes(1));
    unmount();

    accountService.checkResetLink.mockResolvedValue({ email: 'me@example.com' });
    accountService.resetPassword.mockRejectedValue(expired);
    render(<ResetPasswordForm resetToken="old" onDone={() => {}} onBadLink={onBadLink} />);
    fill('long enough', 'long enough');
    await waitFor(() => expect(onBadLink).toHaveBeenCalledTimes(2));
  });

  it('still works when the check cannot reach the server', async () => {
    accountService.checkResetLink.mockRejectedValue(Object.assign(new Error('offline'), { status: 0 }));
    const onBadLink = vi.fn();
    render(<ResetPasswordForm resetToken="tok" onDone={() => {}} onBadLink={onBadLink} />);
    await act(async () => {});
    expect(onBadLink).not.toHaveBeenCalled();
    expect(screen.getByRole('form', { name: 'Set a new password' })).toBeInTheDocument();
  });
});
