import type { ListingView } from "../../../functions/src/adminTypes";

export type Shelf = { id: string; label: string; order: number };

export const SHELF_ID_MAX = 30;

/** "Wild Animals!" → "wild-animals": lowercase letters and digits, dashes between, at most 30 characters. */
export function shelfId(label: string): string {
  const dashed = label.toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-+/, "");
  return dashed.slice(0, SHELF_ID_MAX).replace(/-+$/, "");
}

/** Swaps a shelf with its neighbour and numbers the list 1..n; at an end, or for an unknown id, only renumbers. */
export function move(shelves: Shelf[], id: string, by: -1 | 1): Shelf[] {
  const list = shelves.slice();
  const from = list.findIndex((s) => s.id === id);
  const to = from + by;
  if (from >= 0 && to >= 0 && to < list.length) [list[from], list[to]] = [list[to], list[from]];
  return list.map((s, i) => ({ ...s, order: i + 1 }));
}

/** How many of the given (live) listings sit on each shelf id. */
export function usedBy(listings: ListingView[]): Record<string, number> {
  const out: Record<string, number> = {};
  for (const l of listings) for (const id of l.sets) out[id] = (out[id] ?? 0) + 1;
  return out;
}
