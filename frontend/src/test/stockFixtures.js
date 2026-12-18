// Answers of the stock research endpoints, for tests.
export const APPLE_CARD = {
  stockId: 1,
  ticker: 'AAPL',
  name: 'Apple Inc.',
  sector: 'Technology',
  profile: {
    tagline: 'American technology company',
    blurb: 'Apple Inc. makes the iPhone.',
    blurbSource: 'wikipedia',
    blurbSourceUrl: 'https://en.wikipedia.org/wiki/Apple_Inc.',
    blurbLicense: 'CC BY-SA 4.0',
    industry: 'Consumer Electronics',
    headquarters: 'Cupertino, California',
    founded: 1977,
  },
  recentAction: {
    lastClose: 225.64, lastCloseDate: '2026-12-17', week: 1.7, month: 6.2, threeMonth: -6.3, ytd: null, high: 240, low: 180,
    pctFromHigh: -6, pctFromLow: 25, fullYear: true, since: '2025-12-17', upDays: 6, days: 10,
    summary: 'Up 6.2% over the past month and 6.0% below its 52-week high.',
  },
  sparkline: [
    { date: '2026-12-15', close: 220 },
    { date: '2026-12-16', close: 222 },
    { date: '2026-12-17', close: 225.64 },
  ],
  headlines: [],
  newsAvailable: false,
  newsPending: false,
  newsStale: false,
  moreNewsUrl: 'https://finance.yahoo.com/quote/AAPL/news',
  league: null,
};

export const STORY = { title: 'Apple ships a thing', source: 'Reuters', url: 'https://example.com/story', at: '2026-12-18T10:00:00Z' };
