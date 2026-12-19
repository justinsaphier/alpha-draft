import './App.css';
import { AuthProvider } from './auth/AuthContext.jsx';
import { useAuth } from './auth/useAuth.js';
import { ToastProvider } from './components/toast/ToastProvider.jsx';
import ErrorBoundary from './components/ui/ErrorBoundary.jsx';
import { LiveQuotesProvider } from './live/index.js';
import AppRoutes from './routes/AppRoutes.jsx';

// The providers every page relies on, around the route table. The router itself is in main.jsx,
// so tests can render App inside a MemoryRouter at any URL. Live prices (docs/live-prices.md)
// stream only while someone is signed in; a refused token signs them out like any other 401.
function App() {
  return (
    <ErrorBoundary>
      <ToastProvider>
        <AuthProvider>
          <LivePrices>
            <AppRoutes />
          </LivePrices>
        </AuthProvider>
      </ToastProvider>
    </ErrorBoundary>
  );
}

function LivePrices({ children }) {
  const { isSignedIn, token, expireSession } = useAuth();
  return (
    <LiveQuotesProvider token={isSignedIn ? token : null} onUnauthorized={expireSession}>
      {children}
    </LiveQuotesProvider>
  );
}

export default App;
