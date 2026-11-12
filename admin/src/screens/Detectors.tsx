import { useCallback, useEffect, useRef, useState } from "react";
import type { CheckDetectorsResult, DetectorIssue, DetectorsResult, Seen } from "../../../functions/src/adminTypes";
import { call, type Problem } from "../api";
import { Button } from "../ui/Button";
import { Field } from "../ui/Field";
import { ProblemLine } from "../ui/ProblemLine";
import { APPS, boxOf, canon, changes, fromForm, toForm, type Detectors, type Form } from "./detectorsForm";

const AREA = "block w-full border border-stone-300 rounded p-2 bg-white text-base font-mono";
const CHANGED = "Changed somewhere else. Reload and try again.";
const DELAY = 400;

type Checked = { key: string; issues: DetectorIssue[] } | null;

export function Detectors() {
  const [loaded, setLoaded] = useState(false);
  const [seen, setSeen] = useState<Seen>(null);
  const [savedDoc, setSavedDoc] = useState<Detectors>({});
  const [form, setForm] = useState<Form>(toForm({}));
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
      const r = await call<DetectorsResult>("getDetectors");
      if (mine !== generation.current) return;
      const f = toForm(r.detectors);
      setSeen(r.seen);
      setForm(f);
      setSavedDoc(fromForm(f));
      setChecked(null);
      setCheckProblem(null);
      setLoaded(true);
    } catch (e) {
      if (mine === generation.current) setProblem(e as Problem);
    }
  }, []);

  useEffect(() => () => { generation.current++; checkSeq.current++; }, []);
  useEffect(() => { load(); }, [load]);

  const doc = loaded ? fromForm(form) : null;
  const key = doc ? canon(doc) : null;

  // Ask the server what is wrong, 400 ms after the last edit. An older answer never replaces a newer one.
  useEffect(() => {
    const mine = ++checkSeq.current;
    if (!doc || !key) return;
    const timer = setTimeout(async () => {
      try {
        const r = await call<CheckDetectorsResult>("checkDetectors", { detectors: doc });
        if (mine !== checkSeq.current) return;
        setChecked({ key, issues: r.problems });
        setCheckProblem(null);
      } catch (e) {
        if (mine === checkSeq.current) setCheckProblem(e as Problem);
      }
    }, DELAY);
    return () => clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key]);

  if (!loaded || !doc || !key) return <div><h1 className="text-xl font-bold mb-3">Detectors</h1>{problem ? <><ProblemLine problem={problem} /><Button onClick={load}>Try again</Button></> : <p>Loading…</p>}</div>;

  const current = checked && checked.key === key ? checked : null;
  const issues = current?.issues ?? [];
  const changed = key !== canon(savedDoc);
  const ready = changed && !!current && issues.length === 0;
  const summary = changes(savedDoc, doc);
  const loose =issues.filter((i) => !boxOf(i.field));

  const edit = (name: string, text: string) => { setForm({ ...form, [name]: text }); setReview(false); setDone(false); };

  const send = async () => {
    setBusy(true);
    setProblem(null);
    setDone(false);
    try {
      const r = await call<{ seen: Seen }>("setDetectors", { detectors: doc, seen });
      setSeen(r.seen);
      setSavedDoc(doc);
      setReview(false);
      setDone(true);
    } catch (e) {
      const p = e as Problem;
      if (p.code === "aborted") {
        setStale(true);
        setReview(false);
      } else setProblem(p);
    }
    setBusy(false);
  };

  return (
    <div>
      <h1 className="text-xl font-bold mb-3">Detectors</h1>
      <p className="text-sm">What the app looks for to count reels in each app. A box left empty uses the app's built-in value, shown in grey. A change reaches phones within about 12 hours.</p>
      <p className="text-sm">When an app renames a view, list the new name first and keep the old one, so people who haven't updated still count.</p>

      {APPS.map((app) => (
        <section key={app.id} data-app={app.id}>
          <h2 className="font-semibold mt-4">{app.name}</h2>
          {app.note ? <p className="text-sm">{app.note}</p> : null}
          {app.boxes.map((b) => {
            const name = `${app.id}.${b.key}`;
            const mine = issues.filter((i) => i.field === name);
            return (
              <Field key={name} label={b.label} hint={b.hint}>
                <textarea aria-label={`${app.name} ${b.label}`} className={AREA} rows={Math.max(2, b.builtIn.length)} spellCheck={false} placeholder={b.builtIn.join("\n")} value={form[name]} onChange={(e) => edit(name, e.target.value)} />
                {mine.map((i) => <ProblemLine key={i.message} problem={i.message} />)}
              </Field>
            );
          })}
        </section>
      ))}

      <div className="my-4">
        <ProblemLine problem={checkProblem} />
        {loose.map((i) => <ProblemLine key={i.message} problem={i.message} />)}
        <ProblemLine problem={problem} />
        {stale ? (
          <div role="alert" className="my-2">
            <p className="text-sm text-red-700">{CHANGED}</p>
            <Button onClick={load}>Reload</Button>
          </div>
        ) : null}
        {done ? <p className="text-sm" role="status">Saved.</p> : null}
        {review && ready ? (
          <div role="alertdialog" aria-label="Send to every phone" className="border border-red-300 rounded-lg p-3 my-2 bg-white">
            <p className="font-semibold">Send these to every phone?</p>
            {summary.changed.length ? <p className="text-sm my-1" data-summary="changed">New lists for: {summary.changed.join(", ")}.</p> : null}
            {summary.builtIn.length ? <p className="text-sm my-1" data-summary="builtin">Back to the app's built-in values (the boxes are empty): {summary.builtIn.join(", ")}.</p> : null}
            <p className="text-sm my-1">A wrong name here can stop reels being counted until it is fixed. Check each name against a real dump first.</p>
            <div className="flex gap-2 flex-wrap">
              <Button danger busy={busy} onClick={send}>Save detectors</Button>
              <Button onClick={() => setReview(false)}>Cancel</Button>
            </div>
          </div>
        ) : null}
        <Button busy={busy} disabled={stale || !ready || review} onClick={() => { setDone(false); setProblem(null); setReview(true); }}>Save</Button>
      </div>
    </div>
  );
}
