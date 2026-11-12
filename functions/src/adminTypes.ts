// Shapes the admin function and the admin website share. This file imports nothing, ever: the browser build includes it.
export type Ok = { ok: true };

// What the admin portal edits in config/market
export interface MarketConfig {
  collections: { id: string; label: string; order: number }[];
  termsVersion: number;
  maxWaiting: number;
  maxPerDay: number;
}
