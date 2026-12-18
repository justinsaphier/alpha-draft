// The panels of the draft room. Side by side on a wide screen; on a narrow one only the panel picked in
// DraftTabs shows. panels is [{ id, tab, content }]; a tab can hold several panels.
export function DraftPanels({ panels, tab, layout }) {
  return (
    <div className={`dr-grid dr-grid--${layout}`}>
      {panels.map((panel) => (
        <section key={panel.id} className={`panel dr-panel dr-panel--${panel.id}${panel.tab === tab ? ' is-current' : ''}`}>
          {panel.content}
        </section>
      ))}
    </div>
  );
}

export function DraftTabs({ tabs, tab, onTab }) {
  return (
    <div className="dr-tabs" role="group" aria-label="Draft room sections">
      {tabs.map(({ id, label }) => (
        <button key={id} type="button" aria-pressed={id === tab} onClick={() => onTab(id)}>
          {label}
        </button>
      ))}
    </div>
  );
}
