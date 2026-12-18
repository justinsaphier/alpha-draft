import '../../styles/account.css';

// "Casey Morgan" -> "CM", "Warren" -> "W". A player with no name yet ("Player 12") gets "P".
function initialsOf(name) {
  const words = String(name ?? '').trim().split(/\s+/).filter((word) => /^\p{L}/u.test(word));
  const letters = words.length > 1 ? [words[0], words[words.length - 1]] : words;
  return letters.map((word) => [...word][0].toUpperCase()).join('') || '?';
}

// A player's initials in their colour (avatarColor from the backend). The name is always written beside
// it, so screen readers skip it.
function Avatar({ name, color, large = false }) {
  return (
    <span
      className={`player-avatar${large ? ' player-avatar--large' : ''}`}
      style={color ? { '--avatar': color } : undefined}
      aria-hidden="true"
    >
      {initialsOf(name)}
    </span>
  );
}

export default Avatar;
