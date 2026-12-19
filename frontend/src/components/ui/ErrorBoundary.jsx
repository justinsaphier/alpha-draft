import { Component } from 'react';
import '../../styles/ui.css';

// After a deploy, an open tab can ask for a page chunk that no longer exists.
function isStaleChunk(error) {
  return /dynamically imported module|Importing a module script failed|error loading dynamically/i.test(
    String(error?.message ?? ''),
  );
}

function reload() {
  window.location.reload();
}

// The screen shown when a page crashes, instead of a blank page.
export function CrashScreen({ error }) {
  const stale = isStaleChunk(error);
  return (
    <section className="state state--error crash" role="alert">
      <span className="state__icon" aria-hidden="true">
        !
      </span>
      <h1 className="state__title">{stale ? 'A new version is available' : 'Something went wrong'}</h1>
      <p className="state__text">
        {stale
          ? 'Alpha Draft was updated while this tab was open. Reload to get the latest version.'
          : 'This page hit an unexpected error. Reloading usually fixes it; your saved calls and picks are safe.'}
      </p>
      <div className="state__actions">
        <button type="button" className="button button--primary" onClick={reload}>
          Reload
        </button>
        <a className="button" href="/">
          Go to your home page
        </a>
      </div>
    </section>
  );
}

// Catches a crash below it and shows CrashScreen (or `fallback`). Pass resetKey (for example the
// path) to clear the error when the player moves on to another page.
class ErrorBoundary extends Component {
  constructor(props) {
    super(props);
    this.state = { error: null, resetKey: props.resetKey };
  }

  static getDerivedStateFromError(error) {
    return { error };
  }

  static getDerivedStateFromProps(props, state) {
    if (props.resetKey !== state.resetKey) {
      return { error: null, resetKey: props.resetKey };
    }
    return null;
  }

  // React itself logs the error and its component stack to the console.
  render() {
    const { error } = this.state;
    if (error) {
      return this.props.fallback ?? <CrashScreen error={error} />;
    }
    return this.props.children;
  }
}

export default ErrorBoundary;
