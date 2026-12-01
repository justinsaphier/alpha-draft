import { call } from './api.js';

// Profiles, trophies and passwords.
export const getMyProfile = (token) => call('/profile', { token });
export const updateMyProfile = (profile, token) => call('/profile', { method: 'PUT', token, body: profile });
export const changePassword = (currentPassword, newPassword, token) =>
  call('/profile/password', { method: 'PUT', token, body: { currentPassword, newPassword } });
export const getPlayer = (userId, token) => call(`/users/${userId}`, { token });
export const getTrophyTable = (token) => call('/trophies', { token });

// No token: these are for players who cannot sign in.
export const requestPasswordReset = (email) => call('/auth/forgot-password', { method: 'POST', body: { email } });
export const resetPassword = (token, password) =>
  call('/auth/reset-password', { method: 'POST', body: { token, password } });
