// Ways to tell a player it is their pick. All of them fail quietly: an alert must never break the room.

const KEY = 'alphadraft.draftAlerts';

export function readAlertChoices() {
  try {
    const saved = JSON.parse(window.localStorage.getItem(KEY)) ?? {};
    return { sound: Boolean(saved.sound), notify: Boolean(saved.notify) };
  } catch {
    return { sound: false, notify: false };
  }
}

export function saveAlertChoices(choices) {
  try {
    window.localStorage.setItem(KEY, JSON.stringify(choices));
  } catch {
    // Private browsing: the choice lasts until the page closes.
  }
}

let audio = null;

// Browsers allow sound only after the player has touched the page, so this runs from a click.
export function unlockSound() {
  const Audio = window.AudioContext ?? window.webkitAudioContext;
  if (!Audio) return false;
  try {
    audio ??= new Audio();
    if (audio.state === 'suspended') audio.resume()?.catch?.(() => {});
    return true;
  } catch {
    return false;
  }
}

// Two short rising notes.
export function playTurnSound() {
  if (!audio || audio.state !== 'running') return;
  [660, 880].forEach((pitch, i) => {
    const at = audio.currentTime + i * 0.18;
    const tone = audio.createOscillator();
    const volume = audio.createGain();
    tone.frequency.value = pitch;
    volume.gain.setValueAtTime(0.0001, at);
    volume.gain.exponentialRampToValueAtTime(0.25, at + 0.02);
    volume.gain.exponentialRampToValueAtTime(0.0001, at + 0.3);
    tone.connect(volume).connect(audio.destination);
    tone.start(at);
    tone.stop(at + 0.32);
  });
}

// 'unsupported', 'default' (not asked yet), 'granted' or 'denied'.
export function notificationState() {
  return 'Notification' in window ? window.Notification.permission : 'unsupported';
}

export async function askToNotify() {
  if (notificationState() === 'unsupported') return 'unsupported';
  try {
    return await window.Notification.requestPermission();
  } catch {
    return notificationState();
  }
}

export function notifyTurn(title, body) {
  if (notificationState() !== 'granted') return;
  try {
    const note = new window.Notification(title, { body, tag: 'alphadraft-your-pick' });
    note.onclick = () => {
      window.focus();
      note.close();
    };
  } catch {
    // Chrome on Android only allows notifications from a service worker, which the app doesn't have.
  }
}
