import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as accountService from '../../services/accountService.js';
import ForgotPasswordForm from './ForgotPasswordForm.jsx';
import ResetPasswordForm from './ResetPasswordForm.jsx';

vi.mock('../../services/accountService.js', () => ({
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

  it('goes back to sign in', () => {
    const onBack = vi.fn();
    render(<ForgotPasswordForm onBack={onBack} />);
    fireEvent.click(screen.getByRole('button', { name: 'Back to sign in' }));
    expect(onBack).toHaveBeenCalled();
  });
});

describe('ResetPasswordForm', () => {
  beforeEach(() => vi.clearAllMocks());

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

  it('sets the new password with the link token', async () => {
    accountService.resetPassword.mockResolvedValue(null);
    const onDone = vi.fn();
    render(<ResetPasswordForm resetToken="tok" onDone={onDone} />);

    fill('long enough', 'long enough');

    expect(await screen.findByRole('status')).toHaveTextContent('Your password has been changed');
    expect(accountService.resetPassword).toHaveBeenCalledWith('tok', 'long enough');
    fireEvent.click(screen.getByRole('button', { name: 'Go to sign in' }));
    expect(onDone).toHaveBeenCalled();
  });

  it('shows the backend message for an expired link', async () => {
    accountService.resetPassword.mockRejectedValue(new Error('This reset link is invalid or has expired. Ask for a new one.'));
    render(<ResetPasswordForm resetToken="old" onDone={() => {}} />);

    fill('long enough', 'long enough');

    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('expired'));
  });
});
