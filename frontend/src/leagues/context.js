import { createContext } from 'react';

// Kept apart from LeaguesProvider.jsx, which may then export only a component (fast refresh needs that).
export const LeaguesContext = createContext(null);
