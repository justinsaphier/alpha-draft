// Password rules and hints, shared by sign-up, the reset page and the profile.
export const MIN_PASSWORD_LENGTH = 8;

export const TOO_SHORT = `Password must be at least ${MIN_PASSWORD_LENGTH} characters.`;

const COMMON = /^(?:password|passw0rd|qwerty|abc123|letmein|welcome|iloveyou|football|alphadraft|12345678|11111111)/i;

// A rough guide, not a gate: { level: 0-3, label }. Length counts most, since a long phrase beats a short
// jumble. Level 0 means the backend will refuse it. Null for an empty field.
export function passwordStrength(password) {
  if (!password) return null;
  const missing = MIN_PASSWORD_LENGTH - password.length;
  if (missing > 0) {
    return { level: 0, label: `${missing} more ${missing === 1 ? 'character' : 'characters'} needed` };
  }
  const distinct = new Set(password.toLowerCase()).size;
  if (COMMON.test(password) || distinct < 5) {
    return { level: 1, label: 'Easy to guess. Try a few unrelated words' };
  }
  const kinds = [/[a-z]/, /[A-Z]/, /\d/, /[^A-Za-z0-9]/].filter((kind) => kind.test(password)).length;
  if (password.length >= 14 || (password.length >= 11 && kinds >= 3)) {
    return { level: 3, label: 'Strong' };
  }
  return { level: 2, label: 'Good. Longer is stronger' };
}

// Catches typos such as "me@" or "me@site"; the backend has the last word.
export function looksLikeEmail(value) {
  return /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(value.trim());
}
