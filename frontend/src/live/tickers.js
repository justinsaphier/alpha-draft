// The same ticker shape the server accepts: "AAPL", "BRK.B", "BF-B".
const TICKER = /^[A-Z][A-Z0-9.-]{0,9}$/;

// Any list (or a single ticker) -> upper-case, valid, without repeats, sorted.
export function normalizeTickers(tickers) {
  const list = typeof tickers === 'string' ? [tickers] : Array.from(tickers ?? []);
  const clean = list.map((ticker) => String(ticker ?? '').trim().toUpperCase()).filter((ticker) => TICKER.test(ticker));
  return [...new Set(clean)].sort();
}

// "2026-12-17T15:59:59.123456789Z" -> milliseconds, or null. The server sends up to nine decimals,
// and Date.parse only promises to read three, so the rest is cut off first.
export function parseTime(value) {
  if (value === null || value === undefined || value === '') {
    return null;
  }
  if (typeof value === 'number') {
    return Number.isFinite(value) ? value : null;
  }
  const ms = Date.parse(String(value).replace(/(\.\d{3})\d+/, '$1'));
  return Number.isNaN(ms) ? null : ms;
}
