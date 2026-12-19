import { createContext } from 'react';

// Kept apart from ToastProvider.jsx, which may then export only components (fast refresh needs that).
export const ToastContext = createContext(null);
