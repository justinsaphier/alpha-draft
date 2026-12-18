import { afterEach, expect, test, vi } from 'vitest';
import { joinByInvite, leaveLeague, previewInvite, startLeague, updateMyTeam } from './inviteService.js';

afterEach(() => vi.restoreAllMocks());

function respond(status, body) {
  return vi.spyOn(globalThis, 'fetch').mockResolvedValue(
    new Response(body === undefined ? null : JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } }),
  );
}

const sent = (spy) => {
  const [url, options] = spy.mock.calls[0];
  return { url: url.replace('http://localhost:8080', ''), method: options.method ?? 'GET', auth: options.headers?.Authorization, body: options.body && JSON.parse(options.body) };
};

test('previews an invite without signing in', async () => {
  const spy = respond(200, { name: 'Night Owls' });
  await expect(previewInvite('AB/CD')).resolves.toEqual({ name: 'Night Owls' });
  expect(sent(spy)).toMatchObject({ url: '/invites/AB%2FCD', method: 'GET', auth: undefined });
});

test('joins with a team name and color', async () => {
  const spy = respond(201, { id: 3 });
  await joinByInvite('ABCD2345', { teamName: 'Bulls', teamColor: '#ef4444' }, 't');
  expect(sent(spy)).toEqual({ url: '/invites/ABCD2345/join', method: 'POST', auth: 'Bearer t', body: { teamName: 'Bulls', teamColor: '#ef4444' } });
});

test('starts a league, edits your team and leaves', async () => {
  let spy = respond(201, { id: 3 });
  await startLeague({ name: 'Night Owls' }, 't');
  expect(sent(spy)).toMatchObject({ url: '/leagues', method: 'POST', body: { name: 'Night Owls' } });
  spy.mockRestore();
  spy = respond(200, { id: 3 });
  await updateMyTeam(3, { name: 'Bears', color: '#22c55e' }, 't');
  expect(sent(spy)).toMatchObject({ url: '/leagues/3/my-team', method: 'PUT', body: { name: 'Bears', color: '#22c55e' } });
  spy.mockRestore();
  spy = respond(204);
  await leaveLeague(3, 't');
  expect(sent(spy)).toMatchObject({ url: '/leagues/3/leave', method: 'POST' });
});
