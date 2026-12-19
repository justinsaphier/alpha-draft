import { useLayoutEffect, useRef } from 'react';

// Slides the rows of a list to their new places when their order changes. Put the ref on the list and
// data-key on each row. Does nothing under "reduce motion"; the rows are then simply in their new order.
export default function useRankMotion() {
  const listRef = useRef(null);
  const last = useRef({ order: '', tops: new Map() });

  useLayoutEffect(() => {
    const rows = [...(listRef.current?.children ?? [])];
    const order = rows.map((row) => row.dataset.key).join();
    const tops = new Map(rows.map((row) => [row.dataset.key, row.offsetTop]));
    const before = last.current;
    last.current = { order, tops };
    if (!before.order || before.order === order || window.matchMedia?.('(prefers-reduced-motion: reduce)').matches) return;
    for (const row of rows) {
      const from = before.tops.get(row.dataset.key);
      const shift = from == null ? 0 : from - row.offsetTop;
      if (shift !== 0) {
        row.animate?.([{ transform: `translateY(${shift}px)` }, { transform: 'none' }], { duration: 350, easing: 'ease-out' });
      }
    }
  });

  return listRef;
}
