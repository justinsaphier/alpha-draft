import { call } from './api.js';

// Profiles, trophies and passwords.
export const getMyProfile = (token) => call('/profile', { token });
export const updateMyProfile = (profile, token) => call('/profile', { method: 'PUT', token, body: profile });
// Changing the password signs out every older session, this one included, so the answer is a fresh
// session: { token, email, role, userId }. Keep it with AuthContext's updateSession. An older
// backend answers 204 with no body (null here), and then the current token keeps working.
export const changePassword = (currentPassword, newPassword, token) =>
  call('/profile/password', { method: 'PUT', token, body: { currentPassword, newPassword } });
export const getPlayer = (userId, token) => call(`/users/${userId}`, { token });
export const getTrophyTable = (token) => call('/trophies', { token });

// Swaps a token that is still valid for a fresh one: { token, email, role, userId }. A 401 means the
// token no longer works; a 404 means the backend is older than this endpoint.
export const refreshSession = (token) => call('/auth/refresh', { method: 'POST', token });

// No token: these are for players who cannot sign in.
export const requestPasswordReset = (email) => call('/auth/forgot-password', { method: 'POST', body: { email } });
export const resetPassword = (token, password) =>
  call('/auth/reset-password', { method: 'POST', body: { token, password } });
