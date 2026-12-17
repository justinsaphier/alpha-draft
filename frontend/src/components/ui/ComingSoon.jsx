import { Link } from 'react-router';
import '../../styles/ui.css';

// The tidy "coming soon" panel the placeholder pages show until their feature is built.
function ComingSoon({ eyebrow, title, children, backTo, backLabel = 'Back', actions }) {
  return (
    <section className="coming-soon">
      {eyebrow && <p className="eyebrow">{eyebrow}</p>}
      <h1 className="coming-soon__title">{title}</h1>
      <span className="coming-soon__tag">Coming soon</span>
      {children && <div className="coming-soon__text">{children}</div>}
      <div className="state__actions">
        {actions}
        {backTo && (
          <Link className="button" to={backTo}>
            <span aria-hidden="true">←</span> {backLabel}
          </Link>
        )}
      </div>
    </section>
  );
}

export default ComingSoon;
