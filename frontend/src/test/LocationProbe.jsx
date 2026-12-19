import { useLocation } from 'react-router';

// Prints the current address into the page (hidden, so it never counts as content or a live
// region), so a test can check where a link or redirect went.
function LocationProbe() {
  const { pathname, search } = useLocation();
  return (
    <span data-testid="location" hidden>
      {`${pathname}${search}`}
    </span>
  );
}

export default LocationProbe;
