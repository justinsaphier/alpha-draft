import { renderHook, waitFor } from '@testing-library/react';
import { vi } from 'vitest';
import * as leagueService from '../services/leagueService.js';
import useHoldingsTape from './useHoldingsTape.js';

vi.mock('../services/leagueService.js', () => ({ getLiveBreakdown: vi.fn() }));

beforeEach(() => vi.clearAllMocks());

test('maps the live breakdown to tape items, with no return when there is no price', async () => {
  leagueService.getLiveBreakdown.mockResolvedValue([
    { ticker: 'NVDA', livePrice: 181.2, returnPct: 4.2 },
    { ticker: 'XOM', livePrice: null, returnPct: 0 },
  ]);
  const { result } = renderHook(() => useHoldingsTape(3, 'token'));

  await waitFor(() => expect(result.current).toHaveLength(2));
  expect(result.current).toEqual([
    { ticker: 'NVDA', price: 181.2, returnPct: 4.2 },
    { ticker: 'XOM', price: null, returnPct: null },
  ]);
  expect(leagueService.getLiveBreakdown).toHaveBeenCalledWith(3, 'token');
});

test('stays empty without a league and after a failed request', async () => {
  const { result } = renderHook(() => useHoldingsTape(null, 'token'));
  expect(result.current).toEqual([]);
  expect(leagueService.getLiveBreakdown).not.toHaveBeenCalled();

  leagueService.getLiveBreakdown.mockRejectedValue(new Error('Not in this league'));
  const failed = renderHook(() => useHoldingsTape(4, 'token'));
  await waitFor(() => expect(leagueService.getLiveBreakdown).toHaveBeenCalled());
  expect(failed.result.current).toEqual([]);
});
