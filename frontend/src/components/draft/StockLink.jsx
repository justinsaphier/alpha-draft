import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';

// A stock in the draft room. A click opens its card in the drawer, so nobody has to leave the room; opened
// in a new tab (Ctrl or middle click, or "open link") it is the stock's own page.
function StockLink({ leagueId, ticker, onOpen, className = '', children }) {
  function open(event) {
    if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey || event.button !== 0) return;
    event.preventDefault();
    onOpen(ticker);
  }
  return (
    <Link className={`ticker-link ${className}`.trim()} to={paths.stock(leagueId, ticker)} aria-haspopup="dialog" onClick={open}>
      {children ?? ticker}
    </Link>
  );
}

export default StockLink;
