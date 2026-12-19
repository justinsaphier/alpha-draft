import { useCallback, useEffect, useRef, useState } from 'react';
import {
  askToNotify, notificationState, notifyTurn, playTurnSound, readAlertChoices, saveAlertChoices, unlockSound,
} from './turnAlerts.js';

const FLASH_MS = 1000;

// Tells the player when it becomes their pick. turn is the pick's number while they are on the clock, or
// null. The tab title always flashes; sound and a browser notification are choices, remembered on this
// device. Returns { sound, notify, permission, toggleSound, toggleNotify } for the buttons.
export default function useTurnAlerts(turn, message) {
  const [choices, setChoices] = useState(readAlertChoices);
  const [permission, setPermission] = useState(notificationState);
  const latest = useRef({ choices, message });
  useEffect(() => {
    latest.current = { choices, message };
  });

  // Sound and notification: once, when the turn begins while the room is open.
  const lastTurn = useRef(undefined);
  useEffect(() => {
    const before = lastTurn.current;
    lastTurn.current = turn;
    if (turn == null || before === undefined || before === turn) return;
    const { choices: now, message: text } = latest.current;
    if (now.sound) playTurnSound();
    if (now.notify && (document.hidden || !document.hasFocus())) notifyTurn('It’s your pick!', text);
  }, [turn]);

  useEffect(() => {
    if (turn == null) return undefined;
    let usual = document.title;
    const alert = () => `Your pick! · ${usual}`;
    const calm = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    document.title = alert();
    const timer = setInterval(() => {
      const showing = document.title;
      if (showing !== usual && showing !== alert()) usual = showing; // The page's own title has changed.
      document.title = !calm && showing === alert() ? usual : alert();
    }, FLASH_MS);
    return () => {
      clearInterval(timer);
      if (document.title === alert()) document.title = usual;
    };
  }, [turn]);

  // After a reload the browser blocks sound again until the first touch or key.
  useEffect(() => {
    if (!choices.sound) return undefined;
    const events = ['pointerdown', 'keydown'];
    const unlock = () => {
      unlockSound();
      events.forEach((name) => document.removeEventListener(name, unlock));
    };
    events.forEach((name) => document.addEventListener(name, unlock));
    return () => events.forEach((name) => document.removeEventListener(name, unlock));
  }, [choices.sound]);

  const choose = useCallback((patch) => {
    setChoices((old) => {
      const next = { ...old, ...patch };
      saveAlertChoices(next);
      return next;
    });
  }, []);

  const toggleSound = useCallback(() => {
    const on = !latest.current.choices.sound;
    if (on) {
      unlockSound();
      playTurnSound(); // So they know what to listen for.
    }
    choose({ sound: on });
  }, [choose]);

  const toggleNotify = useCallback(async () => {
    if (latest.current.choices.notify && notificationState() === 'granted') {
      choose({ notify: false });
      return;
    }
    const answer = await askToNotify();
    setPermission(answer);
    choose({ notify: answer === 'granted' });
  }, [choose]);

  return { sound: choices.sound, notify: choices.notify && permission === 'granted', permission, toggleSound, toggleNotify };
}
