// How to be told "you're up": sound and a browser notification, each off until the player turns it on.
function AlertSettings({ alerts }) {
  const { sound, notify, permission, toggleSound, toggleNotify } = alerts;
  return (
    <div className="dr-alerts" role="group" aria-label="When it’s your pick">
      <button type="button" className="button button--small button--quiet" aria-pressed={sound} onClick={toggleSound}>
        Sound when I’m up
      </button>
      {permission !== 'unsupported' && permission !== 'denied' && (
        <button type="button" className="button button--small button--quiet" aria-pressed={notify} onClick={toggleNotify}>
          Notify me when I’m up
        </button>
      )}
      {permission === 'denied' && (
        <p className="muted small">Notifications are blocked for this site. You can allow them in your browser’s settings.</p>
      )}
    </div>
  );
}

export default AlertSettings;
