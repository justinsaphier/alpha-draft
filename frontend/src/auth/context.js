import { createContext } from 'react';

// The context object on its own, so AuthContext.jsx exports only a component (fast refresh needs that).
export const AuthContext = createContext(null);
