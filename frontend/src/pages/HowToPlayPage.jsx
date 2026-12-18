import ComingSoon from '../components/ui/ComingSoon.jsx';
import { paths } from '../routes/paths.js';

// /how-to-play. Placeholder until the how-to-play guide is built.
function HowToPlayPage() {
  return (
    <ComingSoon title="How to play" backTo={paths.home()} backLabel="Back home">
      <p>Draft six stocks, call each one long or short every month, and put 2x on your best idea.</p>
    </ComingSoon>
  );
}

export default HowToPlayPage;
