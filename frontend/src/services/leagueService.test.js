import { afterEach, expect, test, vi } from 'vitest';
import { createLeague, deleteLeague, getLeague, listLeagues, pickStock, saveCalls, setFirstMonth, setSeasonLength } from './leagueService.js';

afterEach(() => {
  vi.restoreAllMocks();
});

function respond(status, body) {
  return vi.spyOn(globalThis, 'fetch').mockResolvedValue(
    new Response(body === undefined ? null : JSON.stringify(body), {
      status,
      headers: { 'Content-Type': 'application/json' },
    }),
  );
}

test('lists every league with the token', async () => {
  const fetchSpy = respond(200, [{ id: 1, name: 'Alpha Draft League' }, { id: 2, name: 'Second League' }]);

  const leagues = await listLeagues('player-token');

  expect(leagues).toHaveLength(2);
  const [url, options] = fetchSpy.mock.calls[0];
  expect(url).toBe('http://localhost:8080/leagues');
  expect(options.headers.Authorization).toBe('Bearer player-token');
});

test('asks for one league by its id', async () => {
  const fetchSpy = respond(200, { id: 7, name: 'Alpha Draft League' });

  const summary = await getLeague(7, 'player-token');

  expect(summary.name).toBe('Alpha Draft League');
  expect(fetchSpy.mock.calls[0][0]).toBe('http://localhost:8080/leagues/7');
});

test('shows the backend message for a rule the league enforces', async () => {
  respond(409, { message: 'It is not your pick.' });

  await expect(pickStock(1, 'AAPL', 'token')).rejects.toMatchObject({
    status: 409,
    message: 'It is not your pick.',
  });
});

test('sends calls for the chosen league as JSON with the 2x pick', async () => {
  const fetchSpy = respond(200, { month: 0, picks: [] });

  await saveCalls(3, 0, { AAPL: 'LONG', JPM: 'SHORT' }, 'AAPL', 'token');

  const [url, options] = fetchSpy.mock.calls[0];
  expect(url).toBe('http://localhost:8080/leagues/3/calls/0');
  expect(options.method).toBe('PUT');
  expect(JSON.parse(options.body)).toEqual({ directions: { AAPL: 'LONG', JPM: 'SHORT' }, levered: 'AAPL' });
});

test('an admin creates a league with its season length', async () => {
  const fetchSpy = respond(201, { id: 9 });

  const created = await createLeague({ name: 'New', leagueSize: 6, firstMonth: '2027-01', seasonMonths: 6 }, 'admin-token');

  expect(created.id).toBe(9);
  const [url, options] = fetchSpy.mock.calls[0];
  expect(url).toBe('http://localhost:8080/admin/leagues');
  expect(options.method).toBe('POST');
  expect(JSON.parse(options.body).seasonMonths).toBe(6);
});

test('an admin changes the season length', async () => {
  const fetchSpy = respond(204);

  await expect(setSeasonLength(4, 5, 'admin-token')).resolves.toBeNull();

  const [url, options] = fetchSpy.mock.calls[0];
  expect(url).toBe('http://localhost:8080/admin/leagues/4/season-length');
  expect(options.method).toBe('PUT');
  expect(JSON.parse(options.body)).toEqual({ months: 5 });
});

test('an admin sets the first month of the season', async () => {
  const fetchSpy = respond(204);

  await setFirstMonth(4, '2027-02', 'admin-token');

  const [url, options] = fetchSpy.mock.calls[0];
  expect(url).toBe('http://localhost:8080/admin/leagues/4/first-month');
  expect(JSON.parse(options.body)).toEqual({ firstMonth: '2027-02' });
});

test('deleting a league sends the typed name', async () => {
  const fetchSpy = respond(204);

  await deleteLeague(4, 'Old League', 'admin-token');

  const [url, options] = fetchSpy.mock.calls[0];
  expect(url).toBe('http://localhost:8080/admin/leagues/4/delete');
  expect(JSON.parse(options.body)).toEqual({ confirmName: 'Old League' });
});

test('a 204 response resolves to nothing', async () => {
  respond(204);
  const { acceptTeam } = await import('./leagueService.js');

  await expect(acceptTeam(1, 3, 'admin-token')).resolves.toBeNull();
});
