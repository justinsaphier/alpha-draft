import '../../styles/ui.css';

// A load that failed, in plain words, with a way to try again.
//   <ErrorState message={error} onRetry={refresh} />
// message is usually the ApiError's message, which the API layer already words for people.
function ErrorState({ title = 'Something went wrong', message, onRetry, retryLabel = 'Try again', action, as: Heading = 'h2' }) {
  return (
    <section className="state state--error" role="alert">
      <span className="state__icon" aria-hidden="true">
        !
      </span>
      <Heading className="state__title">{title}</Heading>
      {message && <p className="state__text">{message}</p>}
      {(onRetry || action) && (
        <div className="state__actions">
          {onRetry && (
            <button type="button" className="button" onClick={onRetry}>
              {retryLabel}
            </button>
          )}
          {action}
        </div>
      )}
    </section>
  );
}

export default ErrorState;
