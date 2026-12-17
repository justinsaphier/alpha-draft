import '@testing-library/jest-dom';

// jsdom has no layout, so scrolling is a no-op that would otherwise log "Not implemented".
window.scrollTo = () => {};
