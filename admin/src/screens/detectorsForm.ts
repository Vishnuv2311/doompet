// The reel detectors' text boxes: one name or label per line. A box left empty isn't sent, so the app uses its built-in
// value for it (docs/remote-config.md). Pure, so it can be tested.

export type Box = { key: string; label: string; hint: string; builtIn: string[]; kind: "id" | "label" | "template" };
export type AppBoxes = { id: string; name: string; note?: string; boxes: Box[] };

const IDS = "One view id per line, the newest first. Keep the old one under it so older versions of the app still work. Up to 4. Letters, digits and _ only.";
const LABELS = "One label per line, up to 30. Spaces at the ends count. This replaces the built-in label, so include the English one too.";

export const APPS: AppBoxes[] = [
  {
    id: "instagram",
    name: "Instagram",
    boxes: [
      { key: "pager", label: "Reel pager (view id)", hint: IDS, builtIn: ["clips_viewer_view_pager"], kind: "id" },
      { key: "video", label: "Video container (view id)", hint: IDS, builtIn: ["clips_video_container"], kind: "id" },
      { key: "caption", label: "Caption (view id)", hint: IDS, builtIn: ["clips_caption_component"], kind: "id" },
      { key: "reelBy", label: "How a reel describes itself", hint: LABELS, builtIn: ["Reel by "], kind: "label" },
    ],
  },
  {
    id: "youtube",
    name: "YouTube",
    boxes: [
      { key: "recycler", label: "Shorts list (view id)", hint: IDS, builtIn: ["reel_recycler"], kind: "id" },
      { key: "overlay", label: "Player overlay (view id)", hint: IDS, builtIn: ["reel_player_overlay_root"], kind: "id" },
      { key: "timeBar", label: "Time bar (view id)", hint: IDS, builtIn: ["reel_time_bar"], kind: "id" },
      { key: "channel", label: "Channel button", hint: LABELS, builtIn: ["Go to channel "], kind: "label" },
      { key: "of", label: "Time bar separator", hint: LABELS, builtIn: [" of "], kind: "label" },
    ],
  },
  {
    id: "snapchat",
    name: "Snapchat",
    boxes: [
      { key: "container", label: "Spotlight container (view id)", hint: IDS, builtIn: ["spotlight_container"], kind: "id" },
      { key: "viewer", label: "Viewer (view id)", hint: IDS, builtIn: ["opera_viewer"], kind: "id" },
      { key: "page", label: "Page (view id)", hint: IDS, builtIn: ["opera_content_index"], kind: "id" },
      { key: "survey", label: "Survey (view id)", hint: IDS, builtIn: ["spotlight_cta_survey"], kind: "id" },
    ],
  },
  {
    id: "facebook",
    name: "Facebook",
    note: "These are added to the built-in languages.",
    boxes: [
      { key: "viewer", label: "Reel viewer description", hint: "One label per line, up to 30. Spaces at the ends count.", builtIn: ["Reels tab details", "Reel details"], kind: "label" },
      { key: "author", label: "Author button", hint: "One label per line, up to 30. Each has exactly one %s where the name goes, with other text beside it.", builtIn: ["View %s's reels"], kind: "template" },
    ],
  },
];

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

// What the screen can send, as text, so two documents compare
export const canon = (d: Detectors) => JSON.stringify(d);

// The box a server problem belongs to, from its `field` ("instagram.pager"); anything else belongs to the whole form
export const boxOf = (field: string): string | null => (APPS.some((a) => a.boxes.some((b) => fieldName(a.id, b.key) === field)) ? field : null);

export const boxName = fieldName;
