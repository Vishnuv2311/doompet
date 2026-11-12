import { useCallback, useEffect, useRef, useState } from "react";
import type { CheckPricingResult, PriceRow, PricingDoc, PricingResult, Seen } from "../../../functions/src/adminTypes";
import { call, type Problem } from "../api";
import { Button } from "../ui/Button";
import { Field } from "../ui/Field";
import { ProblemLine } from "../ui/ProblemLine";
import { Row } from "../ui/Row";
import { changes, fromForm, toForm, type Form } from "./pricingForm";

const INPUT = "block w-full border border-stone-300 rounded p-2 bg-white text-base";
const SMALL = "block w-20 border border-stone-300 rounded p-2 bg-white text-base";
const CHANGED = "Changed somewhere else. Reload and try again.";
const DELAY = 400;

// The same document written the same way, so two documents can be compared as text.
const canon = (d: PricingDoc) =>
  JSON.stringify({
    ...d,
    frameStops: [...d.frameStops].sort((a, b) => a - b),
    packs: Object.fromEntries(Object.entries(d.packs).sort(([a], [b]) => (a < b ? -1 : 1))),
    waitMinutes: Object.fromEntries(Object.entries(d.waitMinutes).sort(([a], [b]) => Number(a) - Number(b))),
  });

type Checked = { key: string; problems: string[]; prices: PriceRow[] } | null;

export function Pricing() {
  const [loaded, setLoaded] = useState(false);
  const [seen, setSeen] = useState<Seen>(null);
  const [saved, setSaved] = useState<PricingDoc | null>(null);
  const [basePrices, setBasePrices] = useState<PriceRow[]>([]);
  const [form, setForm] = useState<Form>(toForm(null));
  const [checked, setChecked] = useState<Checked>(null);
  const [checkProblem, setCheckProblem] = useState<Problem | string | null>(null);
  const [problem, setProblem] = useState<Problem | string | null>(null);
  const [stale, setStale] = useState(false);
  const [review, setReview] = useState(false);
  const [done, setDone] = useState(false);
  const [busy, setBusy] = useState(false);
  const generation = useRef(0);
  const checkSeq = useRef(0);

  const load = useCallback(async () => {
    const mine = ++generation.current;
    checkSeq.current++;
    setProblem(null);
    setStale(false);
    setReview(false);
    setDone(false);
    try {
      const r = await call<PricingResult>("getPricing");
      const prices = r.pricing ? (await call<CheckPricingResult>("checkPricing", { pricing: r.pricing })).prices : [];
      if (mine !== generation.current) return;
      setSeen(r.seen);
      setSaved(r.pricing);
      setBasePrices(prices);
      setForm(toForm(r.pricing));
      setChecked(r.pricing ? { key: canon(r.pricing), problems: [], prices } : null);
      setCheckProblem(null);
      setLoaded(true);
    } catch (e) {
      if (mine === generation.current) setProblem(e as Problem);
    }
  }, []);

  useEffect(() => () => { generation.current++; checkSeq.current++; }, []);
  useEffect(() => { load(); }, [load]);

  const parsed = loaded ? fromForm(form) : { problem: "" };
  const doc = "problem" in parsed ? null : parsed;
  const key = doc ? canon(doc) : null;

  // Ask the server what each frame count would cost, 400 ms after the last edit. An older answer never replaces a newer one.
  useEffect(() => {
    if (!doc || !key) return;
    if (checked && checked.key === key) return;
    const mine = ++checkSeq.current;
    const timer = setTimeout(async () => {
      try {
        const r = await call<CheckPricingResult>("checkPricing", { pricing: doc });
        if (mine !== checkSeq.current) return;
        setChecked({ key, problems: r.problems, prices: r.prices });
        setCheckProblem(null);
      } catch (e) {
        if (mine === checkSeq.current) setCheckProblem(e as Problem);
      }
    }, DELAY);
    return () => clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key]);

  if (!loaded) return <div><h1 className="text-xl font-bold mb-3">Pricing</h1>{problem ? <><ProblemLine problem={problem} /><Button onClick={load}>Try again</Button></> : <p>Loading…</p>}</div>;

  const edit = (f: Form) => { setForm(f); setReview(false); setDone(false); };
  const set = (k: "sheet" | "ultra" | "redo" | "freeFix" | "stops" | "defaultFrames") => (e: { target: { value: string } }) => edit({ ...form, [k]: e.target.value });
  const setPack = (i: number, p: Partial<Form["packs"][number]>) => edit({ ...form, packs: form.packs.map((x, j) => (j === i ? { ...x, ...p } : x)) });
  const setWait = (i: number, p: Partial<Form["waits"][number]>) => edit({ ...form, waits: form.waits.map((x, j) => (j === i ? { ...x, ...p } : x)) });

  const differs = !!key && (!saved || canon(saved) !== key);
  const current = checked && key && checked.key === key ? checked : null;
  const serverProblems = current?.problems ?? [];
  const ready = differs && !!current && serverProblems.length === 0;

  const priceChanges = current ? changes(basePrices, current.prices) : [];
  const pickChanges = () => {
    if (!doc) return [];
    const out: string[] = [];
    const was = saved?.packs ?? {};
    for (const [id, p] of Object.entries(doc.packs)) {
      const before = was[id];
      if (!before) out.push(p.offered ? `${id} (${p.credits} credits) starts being offered.` : `${id} (${p.credits} credits) is added, not offered.`);
      else {
        if (before.offered !== p.offered) out.push(`${id} ${p.offered ? "starts" : "stops"} being offered.`);
        if (before.credits !== p.credits) out.push(`${id} gives ${before.credits} → ${p.credits} credits.`);
      }
    }
    return out;
  };
  const gone = current && saved ? basePrices.filter((b) => !current.prices.some((r) => r.frames === b.frames)).map((b) => b.frames) : [];
  const added = current && saved ? current.prices.filter((r) => !basePrices.some((b) => b.frames === r.frames)).map((r) => r.frames) : [];

  const send = async () => {
    if (!doc || !current) return;
    setBusy(true);
    setProblem(null);
    setDone(false);
    try {
      const r = await call<{ seen: Seen }>("setPricing", { pricing: doc, seen });
      setSeen(r.seen);
      setSaved(doc);
      setBasePrices(current.prices);
      setForm(toForm(doc));
      setReview(false);
      setDone(true);
    } catch (e) {
      const p = e as Problem;
      if (p.code === "aborted") setStale(true);
      else setProblem(p);
    }
    setBusy(false);
  };

  const table = current;

  return (
    <div>
      <h1 className="text-xl font-bold mb-3">Pricing</h1>

      <Field label="Credits per frame (Ultra Thinking off)" hint="Used for most scenes.">
        <input aria-label="Credits per frame, Ultra Thinking off" className={INPUT} inputMode="decimal" value={form.sheet} onChange={set("sheet")} />
      </Field>
      <Field label="Credits per frame (Ultra Thinking on)" hint="Charged for each frame when the person turns Ultra Thinking on.">
        <input aria-label="Credits per frame, Ultra Thinking on" className={INPUT} inputMode="decimal" value={form.ultra} onChange={set("ultra")} />
      </Field>
      <Field label="Credits per frame (Fix frames)" hint="Charged for each frame a person fixes.">
        <input aria-label="Credits per frame, Fix frames" className={INPUT} inputMode="decimal" value={form.redo} onChange={set("redo")} />
      </Field>
      <Field label="Free fix frames" hint="Frames the first fix of a scene doesn't charge for.">
        <input aria-label="Free fix frames" className={INPUT} inputMode="numeric" value={form.freeFix} onChange={set("freeFix")} />
      </Field>
      <Field label="Frame counts" hint="The counts people can choose, with commas between them, from 4 to 300.">
        <input aria-label="Frame counts" className={INPUT} value={form.stops} onChange={set("stops")} />
      </Field>
      <Field label="First pick" hint="The count picked at first. It must be one of the frame counts.">
        <input aria-label="First pick" className={INPUT} inputMode="numeric" value={form.defaultFrames} onChange={set("defaultFrames")} />
      </Field>

      <h2 className="font-semibold mt-4">Wait times</h2>
      <p className="text-xs text-stone-600">How many minutes a scene usually takes, shown while it is made.</p>
      <ul data-list="waits" className="p-0 m-0">
        {form.waits.map((w, i) => (
          <li key={i} className="list-none">
            <Row>
              <label className="text-sm">Frames <input aria-label={`Wait frames ${i + 1}`} className={SMALL} inputMode="numeric" value={w.frames} onChange={(e) => setWait(i, { frames: e.target.value })} /></label>
              <label className="text-sm">Fewest <input aria-label={`Fewest minutes ${i + 1}`} className={SMALL} inputMode="numeric" value={w.fewest} onChange={(e) => setWait(i, { fewest: e.target.value })} /></label>
              <label className="text-sm">Most <input aria-label={`Most minutes ${i + 1}`} className={SMALL} inputMode="numeric" value={w.most} onChange={(e) => setWait(i, { most: e.target.value })} /></label>
              <Button danger onClick={() => edit({ ...form, waits: form.waits.filter((_, j) => j !== i) })}>Remove</Button>
            </Row>
          </li>
        ))}
      </ul>
      <Button onClick={() => edit({ ...form, waits: [...form.waits, { frames: "", fewest: "", most: "" }] })}>Add wait time</Button>

      <h2 className="font-semibold mt-4">Credit packs</h2>
      <p className="text-xs text-stone-600">A pack is made in Play Console. A pack can't be deleted: stop offering it instead.</p>
      <ul data-list="packs" className="p-0 m-0">
        {form.packs.map((p, i) => (
          <li key={p.isNew ? `new${i}` : p.id} data-pack={p.id} className="list-none">
            <Row>
              {p.isNew ? (
                <div className="grow min-w-0">
                  <input aria-label={`Product id ${i + 1}`} className={INPUT} value={p.id} onChange={(e) => setPack(i, { id: e.target.value })} />
                  <span className="block text-xs text-stone-600">The product id from Play Console</span>
                </div>
              ) : (
                <span className="grow min-w-0 font-mono text-sm">{p.id}</span>
              )}
              <label className="text-sm">Credits <input aria-label={`Credits in ${p.id || `new pack ${i + 1}`}`} className={SMALL} inputMode="numeric" value={p.credits} onChange={(e) => setPack(i, { credits: e.target.value })} /></label>
              <label className="text-sm flex items-center gap-1">
                <input type="checkbox" aria-label={`Offered ${p.id || `new pack ${i + 1}`}`} checked={p.offered} onChange={(e) => setPack(i, { offered: e.target.checked })} /> Offered
              </label>
              {p.isNew ? <Button danger onClick={() => edit({ ...form, packs: form.packs.filter((_, j) => j !== i) })}>Remove</Button> : null}
            </Row>
          </li>
        ))}
      </ul>
      {form.packs.length === 0 ? <p>No packs.</p> : null}
      <Button onClick={() => edit({ ...form, packs: [...form.packs, { id: "", credits: "", offered: false, isNew: true }] })}>Add pack</Button>

      <h2 className="font-semibold mt-4">What each count costs</h2>
      {"problem" in parsed ? <ProblemLine problem={parsed.problem} /> : null}
      <ProblemLine problem={checkProblem} />
      {serverProblems.map((p) => <ProblemLine key={p} problem={p} />)}
      {table && table.prices.length ? (
        <table data-table="prices" className="text-sm my-2 w-full">
          <thead>
            <tr className="text-left"><th className="pr-2">Frames</th><th className="pr-2">Ultra Thinking off</th><th>Ultra Thinking on</th></tr>
          </thead>
          <tbody>
            {table.prices.map((r) => (
              <tr key={r.frames} data-frames={r.frames}><td>{r.frames}</td><td>{r.sheet}</td><td>{r.ultra}</td></tr>
            ))}
          </tbody>
        </table>
      ) : !("problem" in parsed) && !checkProblem && serverProblems.length === 0 ? <p className="text-sm">Working out the prices…</p> : null}

      <div className="my-4">
        <ProblemLine problem={problem} />
        {stale ? (
          <div role="alert" className="my-2">
            <p className="text-sm text-red-700">{CHANGED}</p>
            <Button onClick={load}>Reload</Button>
          </div>
        ) : null}
        {done ? <p className="text-sm" role="status">Saved.</p> : null}
        {review && ready ? (
          <div role="alertdialog" aria-label="What changes for people" className="border border-red-300 rounded-lg p-3 my-2 bg-white">
            <p className="font-semibold">What changes for people</p>
            <ul data-list="changes" className="text-sm my-1 pl-4">
              {priceChanges.map((c) => (
                <li key={c.frames} className="list-disc">
                  {c.sheet[0] !== c.sheet[1] ? <div>{c.frames} frames: {c.sheet[0]} → {c.sheet[1]} credits (Ultra Thinking off)</div> : null}
                  {c.ultra[0] !== c.ultra[1] ? <div>{c.frames} frames: {c.ultra[0]} → {c.ultra[1]} credits (Ultra Thinking on)</div> : null}
                </li>
              ))}
              {added.map((f) => <li key={`a${f}`} className="list-disc">{f} frames start being offered.</li>)}
              {gone.map((f) => <li key={`g${f}`} className="list-disc">{f} frames stop being offered.</li>)}
              {pickChanges().map((t) => <li key={t} className="list-disc">{t}</li>)}
            </ul>
            {priceChanges.length === 0 && added.length === 0 && gone.length === 0 && pickChanges().length === 0 ? <p className="text-sm">No price changes. Other settings are saved.</p> : null}
            <div className="flex gap-2 flex-wrap">
              <Button danger busy={busy} onClick={send}>Change the prices</Button>
              <Button onClick={() => setReview(false)}>Cancel</Button>
            </div>
          </div>
        ) : null}
        <Button busy={busy} disabled={stale || !ready || review} onClick={() => { setDone(false); setProblem(null); setReview(true); }}>Save</Button>
      </div>
    </div>
  );
}
