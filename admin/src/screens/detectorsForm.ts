// The reel detectors' text boxes: one name or label per line. A box left empty isn't sent, so the app uses its built-in
// value for it (docs/remote-config.md). Pure, so it can be tested. Which boxes are view ids and which are labels comes from
// DETECTOR_APPS (adminTypes.ts), the same table the server checks with.
import { DETECTOR_APPS } from "../../../functions/src/adminTypes";

export type Box = { key: string; label: string; hint: string; builtIn: string[]; kind: "id" | "label" | "template" };
export type AppBoxes = { id: string; name: string; note?: string; boxes: Box[] };

const IDS = "One view id per line, the newest first. Keep the old one under it so older versions of the app still work. Up to 4. Letters, digits and _ only.";
const LABELS = "One label per line, up to 30. Spaces at the ends count. This replaces the built-in label, so include the English one too.";
const PREFIXES = "One description prefix per line, up to 30, up to 60 characters. A page matches when its description starts with one. Spaces at the ends count.";
const FB_VIEWER = "One label per line, up to 30. Spaces at the ends count.";
const FB_AUTHOR = "One label per line, up to 30. Each has exactly one %s where the name goes, with other text beside it.";

// Text for each box; the table says what kind it is
const TEXT: Record<string, { label: string; hint?: string; builtIn: string[] }> = {
  "instagram.pager": { label: "Reel pager (view id)", builtIn: ["clips_viewer_view_pager"] },
  "instagram.video": { label: "Video container (view id)", builtIn: ["clips_video_container"] },
  "instagram.caption": { label: "Caption (view id)", builtIn: ["clips_caption_component"] },
  "instagram.reelBy": { label: "How a reel describes itself", builtIn: ["Reel by "] },
  "instagram.sheet": { label: "Comments sheet (view id)", builtIn: ["bottom_sheet_container"] },
  "instagram.sponsored": { label: "How an ad describes itself", builtIn: ["Sponsored "] },
  "youtube.recycler": { label: "Shorts list (view id)", builtIn: ["reel_recycler"] },
  "youtube.overlay": { label: "Player overlay (view id)", builtIn: ["reel_player_overlay_root", "reel_player_page_container"] },
  "youtube.timeBar": { label: "Time bar (view id)", builtIn: ["reel_time_bar"] },
  "youtube.channel": { label: "Channel button", builtIn: ["Go to channel "] },
  "youtube.of": { label: "Time bar separator", builtIn: [" of "] },
  "youtube.panel": { label: "Comments panel (view id)", builtIn: ["app_engagement_panel"] },
  "snapchat.container": { label: "Spotlight container (view id)", builtIn: ["spotlight_container"] },
  "snapchat.viewer": { label: "Viewer (view id)", builtIn: ["opera_viewer"] },
  "snapchat.page": { label: "Page (description prefix)", hint: PREFIXES, builtIn: ["opera_content_index"] },
  "snapchat.survey": { label: "Survey (view id)", builtIn: ["spotlight_cta_survey"] },
  "facebook.viewer": { label: "Reel viewer description", hint: FB_VIEWER, builtIn: ["Reels tab details", "Reel details"] },
  "facebook.author": { label: "Author button", hint: FB_AUTHOR, builtIn: ["View %s's reels"] },
  "tiktok.player": { label: "Video player (view id)", builtIn: ["player_view"] },
  "tiktokLite.player": { label: "Video player (view id)", builtIn: ["simplayer_api_player_view"] },
  "instagramLite.player": { label: "Video player (view id)", builtIn: ["video_view"] },
  "instagramLite.top": { label: "Screen the reel list starts at the top of (view id)", builtIn: ["main_layout"] },
  "facebookLite.player": { label: "Video player (view id)", builtIn: ["video_view"] },
};

const PLAYER = "Read from other open-source reel blockers, not yet checked on a phone.";
const NOTES: Record<string, string> = {
  facebook: "These are added to the built-in languages.",
  tiktok: `${PLAYER} Also used for TikTok Asia and Douyin.`,
  tiktokLite: PLAYER,
  instagramLite: PLAYER,
  facebookLite: PLAYER,
};

export const APPS: AppBoxes[] = Object.entries(DETECTOR_APPS).map(([id, spec]) => {
  const keys: [string, Box["kind"]][] = [...spec.ids.map((k) => [k, "id"] as [string, Box["kind"]]), ...spec.labels.map((k) => [k, "label"] as [string, Box["kind"]]), ...spec.templates.map((k) => [k, "template"] as [string, Box["kind"]])];
  return {
    id,
    name: spec.name,
    note: NOTES[id],
    boxes: keys.map(([key, kind]) => {
      const t = TEXT[`${id}.${key}`];
      return { key, kind, label: t.label, builtIn: t.builtIn, hint: t.hint ?? (kind === "id" ? IDS : LABELS) };
    }),
  };
});

export type Form = Record<string, string>; // "instagram.pager" -> text
export type Detectors = Record<string, Record<string, string[]>>;

const fieldName = (app: string, key: string) => `${app}.${key}`;

// A stored document into boxes. Anything that isn't a list of text (or one text) shows as an empty box.
export function toForm(doc: unknown): Form {
  const form: Form = {};
  const d = typeof doc === "object" && doc !== null && !Array.isArray(doc) ? (doc as Record<string, unknown>) : {};
  for (const app of APPS) {
    const a = typeof d[app.id] === "object" && d[app.id] !== null && !Array.isArray(d[app.id]) ? (d[app.id] as Record<string, unknown>) : {};
    for (const b of app.boxes) {
      const v = a[b.key];
      const list = typeof v === "string" ? [v] : Array.isArray(v) ? v.filter((x): x is string => typeof x === "string") : [];
      form[fieldName(app.id, b.key)] = list.join("\n");
    }
  }
  return form;
}

// Boxes into the document to send. View ids are trimmed (they hold no spaces); a label is kept as typed, because a space at
// its end matters ("Reel by "). Empty lines go; a box with nothing in it isn't sent, nor an app with no boxes sent.
export function fromForm(form: Form): Detectors {
  const out: Detectors = {};
  for (const app of APPS) {
    const fields: Record<string, string[]> = {};
    for (const b of app.boxes) {
      const lines = (form[fieldName(app.id, b.key)] ?? "")
        .split(/\r?\n/)
        .map((l) => (b.kind === "id" ? l.trim() : l))
        .filter((l) => l !== "");
      if (lines.length) fields[b.key] = lines;
    }
    if (Object.keys(fields).length) out[app.id] = fields;
  }
  return out;
}

// What a save does, by app: the ones whose lists change, and the ones that had lists and now have none, so they go back to
// the app's built-in values (an app left out is removed from the document).
export function changes(saved: Detectors, next: Detectors): { changed: string[]; builtIn: string[] } {
  const changed: string[] = [];
  const builtIn: string[] = [];
  for (const app of APPS) {
    const was = saved[app.id];
    const now = next[app.id];
    if (!now) {
      if (was) builtIn.push(app.name);
    } else if (JSON.stringify(was ?? null) !== JSON.stringify(now)) changed.push(app.name);
  }
  return { changed, builtIn };
}

// What the screen can send, as text, so two documents compare
export const canon = (d: Detectors) => JSON.stringify(d);

// The box a server problem belongs to, from its `field` ("instagram.pager"); anything else belongs to the whole form
export const boxOf = (field: string): string | null => (APPS.some((a) => a.boxes.some((b) => fieldName(a.id, b.key) === field)) ? field : null);

export const boxName = fieldName;
