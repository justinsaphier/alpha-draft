import { useId, useRef, useState } from 'react';
import { paths } from '../../routes/paths.js';
import '../../styles/leagues.css';
import { useToast } from '../toast/useToast.js';

// A league's invite link with a Copy button, and Share where the device has a share sheet.
function InviteLink({ code, leagueName }) {
  const toast = useToast();
  const inputRef = useRef(null);
  const id = useId();
  // The code that was copied, so a new link's button says "Copy link" again.
  const [copiedCode, setCopiedCode] = useState(null);
  const url = `${window.location.origin}${paths.join(code)}`;
  const canShare = typeof navigator.share === 'function';

  async function copy() {
    try {
      await navigator.clipboard.writeText(url);
      setCopiedCode(code);
      toast.success('Invite link copied.');
    } catch {
      // No clipboard access (an old browser, or not https): select the link so it is one key away.
      inputRef.current?.focus();
      inputRef.current?.select();
      toast.info('The link is selected. Copy it to share it.');
    }
  }

  async function share() {
    try {
      await navigator.share({
        title: `Join ${leagueName} on Alpha Draft`,
        text: `Join my stock-picking league, ${leagueName}:`,
        url,
      });
    } catch (err) {
      // Closing the share sheet is not an error.
      if (err?.name !== 'AbortError') copy();
    }
  }

  return (
    <div className="lg-invite">
      <label className="lg-field__label" htmlFor={id}>
        Invite link
      </label>
      <div className="lg-invite__row">
        <input
          ref={inputRef}
          id={id}
          className="lg-invite__url"
          value={url}
          readOnly
          onFocus={(event) => event.target.select()}
        />
        <button type="button" className="button button--primary" onClick={copy}>
          {copiedCode === code ? 'Copied' : 'Copy link'}
        </button>
        {canShare && (
          <button type="button" className="button" onClick={share}>
            Share
          </button>
        )}
      </div>
      <p className="muted small">
        Or give them the code <code className="code">{code}</code>
      </p>
    </div>
  );
}

export default InviteLink;
