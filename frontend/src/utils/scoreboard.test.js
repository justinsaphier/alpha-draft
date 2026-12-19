import { expect, it } from 'vitest';
import { boardTickers, liveBoard } from './scoreboard.js';

const position = (ticker, changes = {}) => ({ ticker, name: ticker, direction: 'LONG', levered: false, startPrice: 100, livePrice: 100, ...changes });
const board = {
  live: true,
  teams: [
    { teamId: 1, monthPoints: 2, seasonPoints: 12, rank: 1, seasonRank: 1, positions: [position('AAPL', { livePrice: 102 })] },
    { teamId: 2, monthPoints: 1, seasonPoints: 11, rank: 2, seasonRank: 2, positions: [position('XOM', { direction: 'SHORT', levered: true, livePrice: 99.5 })] },
  ],
};

it('re-ranks the teams and moves their season points as prices change', () => {
  const live = liveBoard(board, { XOM: { price: 98, live: true } });
  expect(live.teams.map((team) => [team.teamId, team.rank, team.seasonRank])).toEqual([[2, 1, 1], [1, 2, 2]]);
  expect(live.teams[0].monthPoints).toBeCloseTo(4);
  expect(live.teams[0].seasonPoints).toBeCloseTo(14);
  expect(live.teams[1].seasonPoints).toBeCloseTo(12);
});

it('keeps the server order for a tie', () => {
  const live = liveBoard(board, { XOM: { price: 99 }, AAPL: { price: 102 } });
  expect(live.teams.map((team) => team.teamId)).toEqual([1, 2]);
});

it('leaves a board that is not live alone and asks for no quotes', () => {
  const waiting = { live: false, teams: [{ teamId: 1, positions: null }] };
  expect(liveBoard(waiting, {})).toBe(waiting);
  expect(boardTickers(waiting)).toEqual([]);
  expect(boardTickers(board)).toEqual(['AAPL', 'XOM']);
  expect(liveBoard(null)).toBeNull();
});
