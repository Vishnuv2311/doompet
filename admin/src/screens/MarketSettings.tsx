import { useCallback, useEffect, useRef, useState } from "react";
import type { ListingView, MarketConfigResult, Seen } from "../../../functions/src/adminTypes";
import { call, type Problem } from "../api";
import { Button } from "../ui/Button";
import { Confirm } from "../ui/Confirm";
import { Field } from "../ui/Field";
import { ProblemLine } from "../ui/ProblemLine";
import { Row } from "../ui/Row";
import { move, shelfId, usedBy, type Shelf } from "./shelves";

const INPUT = "block w-full border border-stone-300 rounded p-2 bg-white text-base";
const CHANGED = "Changed somewhere else. Reload and try again.";
const LABEL_MAX = 30;
const SHELVES_MAX = 50;

const whole = (s: string) => /^\d+$/.test(s.trim());

export function MarketSettings() {
  const [loaded, setLoaded] = useState(false);
  const [seen, setSeen] = useState<Seen>(null);
  const [saved, setSaved] = useState<Set<string>>(new Set());
  const [shelves, setShelves] = useState<Shelf[]>([]);
  const [terms, setTerms] = useState("0");
  const [termsWas, setTermsWas] = useState(0);
  const [maxWaiting, setMaxWaiting] = useState("3");
  const [maxPerDay, setMaxPerDay] = useState("10");
  const [uses, setUses] = useState<Record<string, number>>({});
  const [newLabel, setNewLabel] = useState("");
  const [addProblem, setAddProblem] = useState<string | null>(null);
  const [problem, setProblem] = useState<Problem | string | null>(null);
  const [stale, setStale] = useState(false);
  const [askTerms, setAskTerms] = useState(false);
  const [done, setDone] = useState(false);
  const [busy, setBusy] = useState(false);
  const generation = useRef(0);

  const load = useCallback(async () => {
    const mine = ++generation.current;
    setProblem(null);
    setStale(false);
    setAskTerms(false);
    setDone(false);
    try {
      const [r, live] = await Promise.all([
        call<MarketConfigResult>("getMarketConfig"),
        call<{ items: ListingView[] }>("listings", { status: "live" }).catch(() => ({ items: [] as ListingView[] })),
      ]);
      if (mine !== generation.current) return;
      const list = r.config.collections.slice().sort((a, b) => a.order - b.order).map((s, i) => ({ ...s, order: i + 1 }));
      setSeen(r.seen);
      setShelves(list);
      setSaved(new Set(list.map((s) => s.id)));
      setTerms(String(r.config.termsVersion));
      setTermsWas(r.config.termsVersion);
      setMaxWaiting(String(r.config.maxWaiting));
      setMaxPerDay(String(r.config.maxPerDay));
      setUses(usedBy(live.items));
      setLoaded(true);
    } catch (e) {
      if (mine === generation.current) setProblem(e as Problem);
    }
  }, []);

  useEffect(() => () => { generation.current++; }, []);
  useEffect(() => { load(); }, [load]);

  if (!loaded) return <div><h1 className="text-xl font-bold mb-3">Market settings</h1>{problem ? <><ProblemLine problem={problem} /><Button onClick={load}>Try again</Button></> : <p>Loading…</p>}</div>;

  const add = () => {
    const label = newLabel.trim();
    const id = shelfId(label);
    if (!label || !id) return setAddProblem("Give the shelf a name with letters or digits.");
    if (label.length > LABEL_MAX) return setAddProblem(`A shelf name is at most ${LABEL_MAX} characters.`);
    if (id === "all" || id === "rest") return setAddProblem("That name can't be used.");
    if (shelves.some((s) => s.id === id)) return setAddProblem("That shelf is already there.");
    if (shelves.length >= SHELVES_MAX) return setAddProblem(`There can be at most ${SHELVES_MAX} shelves.`);
    setAddProblem(null);
    setShelves([...shelves, { id, label, order: shelves.length + 1 }]);
    setNewLabel("");
  };
  const remove = (id: string) => setShelves(shelves.filter((s) => s.id !== id).map((s, i) => ({ ...s, order: i + 1 })));
  const relabel = (id: string, label: string) => setShelves(shelves.map((s) => (s.id === id ? { ...s, label } : s)));

  const send = async () => {
    setAskTerms(false);
    setBusy(true);
    setProblem(null);
    setDone(false);
    try {
      const config = { collections: shelves, termsVersion: Number(terms), maxWaiting: Number(maxWaiting), maxPerDay: Number(maxPerDay) };
      const r = await call<{ seen: Seen }>("setMarketConfig", { config, seen });
      setSeen(r.seen);
      setSaved(new Set(shelves.map((s) => s.id)));
      setTermsWas(config.termsVersion);
      setDone(true);
    } catch (e) {
      const p = e as Problem;
      if (p.code === "aborted") setStale(true);
      else setProblem(p);
    }
    setBusy(false);
  };
  const save = () => {
    setDone(false);
    if (!whole(terms)) return setProblem("The rules version is a whole number, 0 or more.");
    if (!whole(maxWaiting) || Number(maxWaiting) < 1) return setProblem("Most waiting is a whole number, 1 or more.");
    if (!whole(maxPerDay) || Number(maxPerDay) < 1) return setProblem("Most per day is a whole number, 1 or more.");
    if (shelves.some((s) => s.label !== s.label.trim() || s.label.length < 1 || s.label.length > LABEL_MAX)) return setProblem(`A shelf name is 1 to ${LABEL_MAX} characters with no space at the ends.`);
    setProblem(null);
    if (Number(terms) > termsWas) return setAskTerms(true);
    send();
  };

  return (
    <div>
      <h1 className="text-xl font-bold mb-3">Market settings</h1>
      <Field label="Rules version" hint="Creators must have accepted this version to join.">
        <input aria-label="Rules version" className={INPUT} inputMode="numeric" value={terms} onChange={(e) => setTerms(e.target.value)} />
      </Field>
      <Field label="Most waiting" hint="Submissions one person can have waiting for review.">
        <input aria-label="Most waiting" className={INPUT} inputMode="numeric" value={maxWaiting} onChange={(e) => setMaxWaiting(e.target.value)} />
      </Field>
      <Field label="Most per day" hint="Submissions one person can send in a day.">
        <input aria-label="Most per day" className={INPUT} inputMode="numeric" value={maxPerDay} onChange={(e) => setMaxPerDay(e.target.value)} />
      </Field>

      <h2 className="font-semibold mt-4">Shelves</h2>
      <ul data-list="shelves" className="p-0 m-0">
        {shelves.map((s, i) => (
          <li key={s.id} data-shelf={s.id} className="list-none">
            <Row>
              <div className="min-w-0 grow">
                <input aria-label={`Name of ${s.id}`} className={INPUT} value={s.label} onChange={(e) => relabel(s.id, e.target.value)} />
                <div className="text-xs text-stone-600">
                  Id <input aria-label={`Id of ${s.id}`} readOnly className="bg-transparent w-40" value={s.id} />
                  {saved.has(s.id) ? "" : " · new"} · {uses[s.id] ?? 0} live
                </div>
              </div>
              <Button disabled={i === 0} onClick={() => setShelves(move(shelves, s.id, -1))}>Up</Button>
              <Button disabled={i === shelves.length - 1} onClick={() => setShelves(move(shelves, s.id, 1))}>Down</Button>
              {uses[s.id] ? (
                <Confirm
                  title={`Remove ${s.label}?`}
                  body={`${uses[s.id]} live ${uses[s.id] === 1 ? "scene is" : "scenes are"} on it. ${uses[s.id] === 1 ? "It falls" : "They fall"} to "More scenes".`}
                  trigger="Remove"
                  action={`Remove ${s.label}`}
                  onConfirm={() => remove(s.id)}
                />
              ) : (
                <Button danger onClick={() => remove(s.id)}>Remove</Button>
              )}
            </Row>
          </li>
        ))}
      </ul>
      {shelves.length === 0 ? <p>No shelves.</p> : null}

      <Field label="New shelf" hint={newLabel.trim() && shelfId(newLabel) ? `Its id will be ${shelfId(newLabel)}. It can't be changed after saving.` : undefined} problem={addProblem}>
        <input aria-label="New shelf" className={INPUT} value={newLabel} maxLength={LABEL_MAX} onChange={(e) => setNewLabel(e.target.value)} />
      </Field>
      <Button onClick={add}>Add shelf</Button>

      <div className="my-4">
        <ProblemLine problem={problem} />
        {stale ? (
          <div role="alert" className="my-2">
            <p className="text-sm text-red-700">{CHANGED}</p>
            <Button onClick={load}>Reload</Button>
          </div>
        ) : null}
        {done ? <p className="text-sm" role="status">Saved.</p> : null}
        {askTerms ? (
          <div role="alertdialog" aria-label="Raise the rules version" className="border border-red-300 rounded-lg p-3 my-2 bg-white">
            <p className="font-semibold">Raise the rules version?</p>
            <p className="text-sm my-1">Only raise this to a rules version that a released app shows. Older apps can't join until they update.</p>
            <div className="flex gap-2 flex-wrap">
              <Button danger busy={busy} onClick={send}>Raise and save</Button>
              <Button onClick={() => setAskTerms(false)}>Cancel</Button>
            </div>
          </div>
        ) : null}
        <Button busy={busy} disabled={stale} onClick={save}>Save</Button>
      </div>
    </div>
  );
}
