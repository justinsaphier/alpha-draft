import { useToast } from '../toast/useToast.js';

// Sends the recap as text: the phone's share sheet where there is one, otherwise the clipboard.
function ShareRecapButton({ title, text }) {
  const toast = useToast();
  async function share() {
    const touch = window.matchMedia?.('(pointer: coarse)').matches;
    if (touch && navigator.share) {
      try {
        await navigator.share({ title, text });
        return;
      } catch (err) {
        if (err?.name === 'AbortError') return; // closed without sharing
      }
    }
    try {
      await navigator.clipboard.writeText(text);
      toast.success('Recap copied. Paste it into your group chat.');
    } catch {
      toast.error('Your browser blocked copying. Share the page’s address instead.');
    }
  }
  return (
    <button type="button" className="button button--primary" onClick={share}>
      Share recap
    </button>
  );
}

export default ShareRecapButton;
