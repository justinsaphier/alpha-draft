import { useContext } from 'react';
import { ToastContext } from './context.js';

// Short notes that pop up and go away on their own:
//   const toast = useToast();
//   toast.success('Calls saved.');
//   toast.error('Could not save your calls.');
//   toast.info('The draft starts in 5 minutes.', { duration: 10000 });
// Each returns an id for toast.dismiss(id). Options: title, duration (ms; 0 stays until closed),
// and action: { label, onClick } for one button, such as "Undo".
export function useToast() {
  const context = useContext(ToastContext);
  if (!context) {
    throw new Error('useToast must be used inside a ToastProvider');
  }
  return context;
}
