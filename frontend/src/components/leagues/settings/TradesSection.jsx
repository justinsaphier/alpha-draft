import TradeSettingsPanel from '../../trades/TradeSettingsPanel.jsx';

// The league's trade, veto and free-agent rules. The panel loads and saves itself.
function TradesSection({ view, token, onUnauthorized }) {
  return <TradeSettingsPanel leagueId={view.id} token={token} onUnauthorized={onUnauthorized} />;
}

export default TradesSection;
