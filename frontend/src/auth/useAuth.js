import { useContext } from 'react';
import { AuthContext } from './context.js';

// The signed-in user and the session actions. See AuthProvider for what is inside.
export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used inside an AuthProvider');
  }
  return context;
}
