import { afterEach, expect, test, vi } from 'vitest';
import {
  changePassword,
  getPlayer,
  getTrophyTable,
  requestPasswordReset,
  resetPassword,
  updateMyProfile,
} from './accountService.js';

afterEach(() => {
  vi.restoreAllMocks();
});

function respond(status, body) {
  // A fresh Response for every call: a body can only be read once.
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async () =>
    new Response(body === undefined ? null : JSON.stringify(body), {
      status,
      headers: { 'Content-Type': 'application/json' },
    }),
  );
}

test('saves the profile with the token', async () => {
  const fetchSpy = respond(200, { displayName: 'Warren' });

  await updateMyProfile({ displayName: 'Warren', bio: 'Value', credentials: 'CFA' }, 'token');

  const [url, options] = fetchSpy.mock.calls[0];
  expect(url).toBe('http://localhost:8080/profile');
  expect(options.method).toBe('PUT');
  expect(options.headers.Authorization).toBe('Bearer token');
  expect(JSON.parse(options.body)).toEqual({ displayName: 'Warren', bio: 'Value', credentials: 'CFA' });
});

test('reads another player by id and the trophy table', async () => {
  const fetchSpy = respond(200, []);

  await getPlayer(12, 'token');
  await getTrophyTable('token');

  expect(fetchSpy.mock.calls[0][0]).toBe('http://localhost:8080/users/12');
  expect(fetchSpy.mock.calls[1][0]).toBe('http://localhost:8080/trophies');
});

test('a wrong current password shows the field message', async () => {
  respond(400, { errors: { currentPassword: 'Your current password is incorrect.' } });

  await expect(changePassword('wrong', 'new password', 'token')).rejects.toMatchObject({
    status: 400,
    message: 'Your current password is incorrect.',
  });
});

test('asking for a reset link sends no token', async () => {
  const fetchSpy = respond(202, { message: 'If that email has an account, a reset link is on its way.' });

  const result = await requestPasswordReset('me@example.com');

  expect(result.message).toMatch(/reset link/);
  const [url, options] = fetchSpy.mock.calls[0];
  expect(url).toBe('http://localhost:8080/auth/forgot-password');
  expect(options.headers.Authorization).toBeUndefined();
});

test('resetting sends the link token and the new password', async () => {
  const fetchSpy = respond(204);

  await resetPassword('abc123', 'new password');

  expect(JSON.parse(fetchSpy.mock.calls[0][1].body)).toEqual({ token: 'abc123', password: 'new password' });
});
