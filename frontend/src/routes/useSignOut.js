import { useCallback } from 'react';
import { useNavigate } from 'react-router';
import { useAuth } from '../auth/useAuth.js';
import { useToast } from '../components/toast/useToast.js';
import { paths } from './paths.js';
import { clearReturnTo } from './returnTo.js';

// Signing out on purpose: end the session, forget any page waiting for after sign-in, and go to
// the landing page.
export function useSignOut() {
  const { signOut } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();
  return useCallback(() => {
    clearReturnTo();
    signOut();
    navigate(paths.home(), { replace: true });
    toast.info('You’re signed out. See you at the next close.');
  }, [signOut, navigate, toast]);
}
