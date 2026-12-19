import { useSyncExternalStore } from 'react';
import { requestStatus } from '../../services/api.js';

function subscribeToConnection(onChange) {
  window.addEventListener('online', onChange);
  window.addEventListener('offline', onChange);
  return () => {
    window.removeEventListener('online', onChange);
    window.removeEventListener('offline', onChange);
  };
}

const isOnline = () => navigator.onLine !== false;

// A quiet strip under the header while the free server wakes up (a request waiting more than a
// few seconds, or being retried), so a slow first load never looks broken. The live region is
// always on the page, so screen readers hear the message when it appears.
function ServerStatusBanner() {
  const { slow } = useSyncExternalStore(requestStatus.subscribe, requestStatus.getSnapshot);
  const online = useSyncExternalStore(subscribeToConnection, isOnline, () => true);

  let message = '';
  if (!online) message = 'You’re offline. Check your connection.';
  else if (slow) message = 'Waking up the server — this can take up to a minute';

  return (
    <div className={`server-banner${message ? ' is-visible' : ''}`} role="status" aria-live="polite">
      {message && (
        <>
          <span className="server-banner__pulse" aria-hidden="true" />
          <span>{message}</span>
        </>
      )}
    </div>
  );
}

export default ServerStatusBanner;
