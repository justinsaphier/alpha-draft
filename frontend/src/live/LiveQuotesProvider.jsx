import { useEffect, useState } from 'react';
import { LiveQuotesContext } from './context.js';
import { createLiveClient } from './liveClient.js';
import { createQuoteStore } from './quoteStore.js';

// Shares one live price connection with every component below it. Pass the signed-in user's
// token: with no token there is no connection. onUnauthorized runs when the server rejects the
// token (the same 401 handling as the rest of the app). baseUrl defaults to VITE_API_URL.
export default function LiveQuotesProvider({ token, onUnauthorized, baseUrl, children }) {
  const [live] = useState(() => {
    const store = createQuoteStore();
    return { store, client: createLiveClient({ store, baseUrl }) };
  });

  useEffect(() => {
    live.client.setOnUnauthorized(onUnauthorized);
  }, [live, onUnauthorized]);

  useEffect(() => {
    live.client.setToken(token);
  }, [live, token]);

  // Started and stopped by an effect (not created and thrown away) so StrictMode's extra
  // mount and unmount in development leaves a working client behind.
  useEffect(() => {
    live.client.start();
    return () => live.client.stop();
  }, [live]);

  return <LiveQuotesContext value={live}>{children}</LiveQuotesContext>;
}
