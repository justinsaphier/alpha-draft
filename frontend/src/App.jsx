import './App.css';
import { AuthProvider } from './auth/AuthContext.jsx';
import { ToastProvider } from './components/toast/ToastProvider.jsx';
import ErrorBoundary from './components/ui/ErrorBoundary.jsx';
import AppRoutes from './routes/AppRoutes.jsx';

// The providers every page relies on, around the route table. The router itself is in main.jsx,
// so tests can render App inside a MemoryRouter at any URL.
function App() {
  return (
    <ErrorBoundary>
      <ToastProvider>
        <AuthProvider>
          <AppRoutes />
        </AuthProvider>
      </ToastProvider>
    </ErrorBoundary>
  );
}

export default App;
