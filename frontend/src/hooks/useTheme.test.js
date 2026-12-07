import { act, renderHook } from '@testing-library/react';
import useTheme, { THEME_KEY, savedTheme } from './useTheme.js';

beforeEach(() => {
  window.localStorage.clear();
  delete document.documentElement.dataset.theme;
});

test('starts dark, applies it to <html>, and remembers a switch to light', () => {
  const { result } = renderHook(() => useTheme());
  expect(result.current.theme).toBe('dark');
  expect(document.documentElement.dataset.theme).toBe('dark');

  act(() => result.current.toggle());

  expect(result.current.theme).toBe('light');
  expect(document.documentElement.dataset.theme).toBe('light');
  expect(window.localStorage.getItem(THEME_KEY)).toBe('light');
});

test('reads the saved theme and ignores anything unknown', () => {
  window.localStorage.setItem(THEME_KEY, 'light');
  expect(savedTheme()).toBe('light');
  window.localStorage.setItem(THEME_KEY, 'purple');
  expect(savedTheme()).toBe('dark');
});
