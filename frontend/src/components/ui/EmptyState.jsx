import '../../styles/ui.css';

// "Nothing here yet", said kindly, with the next thing to do.
//   <EmptyState title="No calls yet" action={<Link className="button" to={...}>Make your calls</Link>}>
//     Calls open once the draft is over.
//   </EmptyState>
// Use as="h1" when the empty state is the whole page, so it is the page's main heading.
function EmptyState({ title, children, action, icon, as: Heading = 'h2' }) {
  return (
    <section className="state state--empty">
      {icon && (
        <span className="state__icon" aria-hidden="true">
          {icon}
        </span>
      )}
      <Heading className="state__title">{title}</Heading>
      {children && <div className="state__text">{children}</div>}
      {action && <div className="state__actions">{action}</div>}
    </section>
  );
}

export default EmptyState;
