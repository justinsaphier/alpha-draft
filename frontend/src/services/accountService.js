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
// Whether a reset link still works, and whose it is: { email }. Throws a 400 for a used or expired one.
export const checkResetLink = (token) => call('/auth/reset-password/check', { method: 'POST', body: { token } });
// Sets the password and answers with a session, like a sign-in (null from an older backend).
export const resetPassword = (token, password) =>
  call('/auth/reset-password', { method: 'POST', body: { token, password } });

// League emails: { preferences: [{ type, label, description, enabled }] }. changes is { TYPE: true|false }
// and only touches the kinds it names.
export const getNotifications = (token) => call('/profile/notifications', { token });
export const updateNotifications = (changes, token) =>
  call('/profile/notifications', { method: 'PUT', token, body: { preferences: changes } });

// The link at the foot of a league email: no sign-in, its signed token is enough for that one switch.
// Both answer { type, label, enabled }.
export const unsubscribe = (linkToken) =>
  call(`/auth/unsubscribe?token=${encodeURIComponent(linkToken)}`, { method: 'POST' });
export const resubscribe = (linkToken) =>
  call(`/auth/resubscribe?token=${encodeURIComponent(linkToken)}`, { method: 'POST' });
