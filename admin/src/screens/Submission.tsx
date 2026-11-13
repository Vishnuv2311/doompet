import { useCallback, useEffect, useRef, useState } from "react";
import type { MarketConfigResult, SubmissionDetail, SubmissionView } from "../../../functions/src/adminTypes";
import { call, file, type Problem } from "../api";
import { readPack, type Pack } from "../pack/readPack";
import { usePictures } from "../pack/usePictures";
import { FrameGrid } from "../pack/FrameGrid";
import { ScenePlayer } from "../pack/ScenePlayer";
import { routeHash } from "../route";
import { Button } from "../ui/Button";
import { Field } from "../ui/Field";
import { ProblemLine } from "../ui/ProblemLine";
import { ago, approveInput, fixFor, fixInput, IDEA_MAX, MADE_WITH, NAME_MAX, NOTE_MAX, reasonLabel, REASONS, screeningLines, shelfOptions } from "./decision";
import { useStill } from "./useStill";

type PackState = { state: "loading" } | { state: "ok"; pack: Pack } | { state: "bad"; problem: string };

const INPUT = "block w-full border border-stone-300 rounded p-2 bg-white text-base";

function Still({ path }: { path: string }) {
  const url = useStill(path);
  return <div className="h-24 w-24 rounded bg-stone-200 flex items-center justify-center">{url ? <img src={url} alt="" className="max-h-24 max-w-24 object-contain" /> : null}</div>;
}

/** Draws nothing; says whether every frame decodes, which readPack (header-level) can't. */
function DecodeCheck({ pack, onResult }: { pack: Pack; onResult: (r: "pending" | "ok" | "broken") => void }) {
  const pics = usePictures(pack);
  const result = pics.some((p) => p.broken) ? "broken" : pics.length === pack.frames.length && pics.every((p) => p.image) ? "ok" : "pending";
  useEffect(() => onResult(result), [result, onResult]);
  return null;
}

async function loadPack(path: string | null): Promise<PackState> {
  if (!path) return { state: "bad", problem: "This submission has no checked copy." };
  try {
    const blob = await file(path);
    const r = readPack(new Uint8Array(await blob.arrayBuffer()));
    return "problem" in r ? { state: "bad", problem: r.problem } : { state: "ok", pack: r };
  } catch (e) {
    return { state: "bad", problem: (e as Problem).message };
  }
}

async function goNext(current: string) {
  try {
    const { items } = await call<{ items: SubmissionView[] }>("queue");
    const next = items.find((s) => s.id !== current);
    location.hash = routeHash(next ? { screen: "submission", id: next.id } : { screen: "queue" });
  } catch {
    location.hash = routeHash({ screen: "queue" });
  }
}

function RefuseSheet({ sub, first, onDone, onChanged }: { sub: SubmissionDetail; first: string; onDone: () => void; onChanged: () => void }) {
  const [reason, setReason] = useState(first);
  const [note, setNote] = useState("");
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);
  const send = async () => {
    if (!reason) return setProblem("Choose a reason.");
    setBusy(true);
    setProblem(null);
    try {
      await call("decide", { id: sub.id, status: "refused", reason, ...(note.trim() ? { note: note.trim() } : {}) });
      await goNext(sub.id);
    } catch (e) {
      const p = e as Problem;
      if (p.code === "failed-precondition") {
        setProblem("Someone already decided this one.");
        onChanged();
      } else setProblem(p.message);
    }
    setBusy(false);
  };
  return (
    <div role="dialog" aria-label="Refuse" className="border border-red-300 rounded-lg p-3 my-3 bg-white">
      <p className="font-semibold">Refuse this scene</p>
      <Field label="Reason">
        <select aria-label="Reason" className={INPUT} value={reason} onChange={(e) => setReason(e.target.value)}>
          <option value="">Choose a reason</option>
          {REASONS.map((r) => <option key={r.value} value={r.value}>{r.label}</option>)}
        </select>
      </Field>
      <Field label="Note" hint="The creator reads this. Don't quote a file name.">
        <textarea aria-label="Note" className={INPUT} rows={3} maxLength={NOTE_MAX} value={note} onChange={(e) => setNote(e.target.value)} />
        <span className="text-xs text-stone-600">{note.length} / {NOTE_MAX}</span>
      </Field>
      <ProblemLine problem={problem} />
      <div className="flex gap-2 flex-wrap">
        <Button danger busy={busy} onClick={send}>Refuse</Button>
        <Button onClick={onDone}>Cancel</Button>
      </div>
    </div>
  );
}

export function Submission({ id }: { id: string }) {
  const [sub, setSub] = useState<SubmissionDetail | null>(null);
  const [pack, setPack] = useState<PackState>({ state: "loading" });
  // null until config/market loads; while null the shelves can't be changed or sent
  const [shelves, setShelves] = useState<{ id: string; label: string }[] | null>(null);
  const [shelvesFailed, setShelvesFailed] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);
  const [name, setName] = useState("");
  const [idea, setIdea] = useState("");
  const [sets, setSets] = useState<string[]>([]);
  const [rank, setRank] = useState("0");
  const [formProblem, setFormProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [refusing, setRefusing] = useState<string | null>(null);

  const [decode, setDecode] = useState<"pending" | "ok" | "broken">("pending");
  // Only the latest load may write; the screen is also keyed by id, so another submission is a fresh instance
  const generation = useRef(0);

  const load = useCallback(async () => {
    const mine = ++generation.current;
    setProblem(null);
    try {
      const d = await call<SubmissionDetail>("submission", { id });
      if (mine !== generation.current) return;
      setSub(d);
      setName(d.name);
      setIdea(d.idea);
      setSets(d.sets);
      setRank(String(d.rank));
      setPack({ state: "loading" });
      setDecode("pending");
      loadPack(d.pack).then((p) => mine === generation.current && setPack(p));
    } catch (e) {
      if (mine === generation.current) setProblem(e as Problem);
    }
  }, [id]);

  useEffect(() => () => { generation.current++; }, []);

  useEffect(() => {
    setSub(null);
    setRefusing(null);
    setFormProblem(null);
    load();
  }, [load]);

  const loadShelves = useCallback(() => {
    setShelvesFailed(false);
    call<MarketConfigResult>("getMarketConfig").then(
      (r) => setShelves(r.config.collections.slice().sort((a, b) => a.order - b.order)),
      () => setShelvesFailed(true),
    );
  }, []);
  useEffect(() => { loadShelves(); }, [loadShelves]);

  if (problem) return <div><a href={routeHash({ screen: "queue" })}>Back to the queue</a><ProblemLine problem={problem} /></div>;
  if (!sub) return <p>Loading…</p>;

  const waiting = sub.status === "waiting";
  const stuck = sub.status === "approved" && sub.publishProblem !== null;
  const fix = stuck ? fixFor(sub.publishProblem!) : null;
  const canApprove = waiting && pack.state === "ok" && decode === "ok";
  const draft = { name, idea, sets, rank };
  const shelvesLoaded = shelves !== null;

  const fail = (e: unknown) => {
    const p = e as Problem;
    if (p.code === "failed-precondition" && waiting) {
      setFormProblem("Someone already decided this one.");
      load();
    } else setFormProblem(p.message);
  };
  const approve = async () => {
    const input = approveInput(sub, draft, shelvesLoaded);
    if (typeof input.problem === "string") return setFormProblem(input.problem);
    setBusy(true);
    setFormProblem(null);
    try {
      await call("decide", input);
      await goNext(sub.id);
    } catch (e) {
      fail(e);
    }
    setBusy(false);
  };
  const saveFix = async () => {
    const edits = fixInput(sub, draft, shelvesLoaded);
    if (typeof edits.problem === "string") return setFormProblem(edits.problem);
    setBusy(true);
    setFormProblem(null);
    try {
      await call("fixSubmission", edits);
      await load();
    } catch (e) {
      fail(e);
    }
    setBusy(false);
  };
  const requeue = async (to: string) => {
    setBusy(true);
    setFormProblem(null);
    try {
      await call("requeue", { id: sub.id, to });
      location.hash = routeHash({ screen: "queue" });
    } catch (e) {
      fail(e);
    }
    setBusy(false);
  };

  const flags = sub.screening?.frames ?? [];
  const copied = sub.screening?.copiedListings ?? [];
  const editable = waiting || fix?.action === "edit";

  return (
    <div>
      <p><a href={routeHash({ screen: "queue" })}>Back to the queue</a></p>
      <h1 className="text-xl font-bold my-2 break-words">{sub.name || "(no name)"}</h1>
      <p className="text-sm text-stone-600">
        {sub.handle ? `@${sub.handle}` : "no handle"} · {ago(sub.at)} · {sub.status}
        {sub.replaces ? " · New version of a live scene" : ""}
      </p>

      <section className="my-3">
        {pack.state === "loading" ? <p>Opening the scene…</p> : null}
        {pack.state === "ok" ? (
          <>
            <DecodeCheck pack={pack.pack} onResult={setDecode} />
            {decode === "broken" ? (
              <div className="border border-red-300 rounded p-3 bg-white" data-pack-problem>
                <p className="font-semibold">A picture in this scene can't be shown.</p>
                {waiting || stuck ? <Button danger onClick={() => setRefusing("broken")}>Refuse it as broken</Button> : null}
              </div>
            ) : (
              <ScenePlayer pack={pack.pack} />
            )}
            <h2 className="font-semibold mt-3">Frames</h2>
            <FrameGrid pack={pack.pack} flags={flags} />
          </>
        ) : null}
        {pack.state === "bad" ? (
          <div className="border border-red-300 rounded p-3 bg-white" data-pack-problem>
            <p className="font-semibold">{pack.problem}</p>
            {waiting || stuck ? <Button danger onClick={() => setRefusing("broken")}>Refuse it as broken</Button> : null}
          </div>
        ) : null}
      </section>

      {sub.stills.length ? (
        <section className="my-3">
          <h2 className="font-semibold">Stills</h2>
          <div className="flex flex-wrap gap-2">{sub.stills.map((s) => <Still key={s} path={s} />)}</div>
        </section>
      ) : null}

      <section className="my-3">
        <h2 className="font-semibold">What the creator wrote</h2>
        <dl className="text-sm">
          <dt className="font-semibold">Name</dt><dd className="m-0 break-words">{sub.name}</dd>
          <dt className="font-semibold">Idea</dt><dd className="m-0 break-words">{sub.idea || "(none)"}</dd>
          <dt className="font-semibold">Style</dt><dd className="m-0">{sub.style}</dd>
          <dt className="font-semibold">Made with</dt><dd className="m-0">{MADE_WITH[sub.madeWith] ?? sub.madeWith}</dd>
          {sub.job ? <><dt className="font-semibold">Words it was made from</dt><dd className="m-0 break-words">{sub.job.description}</dd></> : null}
        </dl>
      </section>

      <section className="my-3">
        <h2 className="font-semibold">Screening</h2>
        <ul className="text-sm">{screeningLines(sub, pack.state === "ok" ? pack.pack.frames.map((f) => f.name) : undefined).map((l, i) => <li key={i}>{l}</li>)}</ul>
        {copied.length ? (
          <p className="text-sm">Copied from: {copied.map((l) => <a key={l} href={routeHash({ screen: "listings", id: l })} className="mr-2">{l}</a>)}</p>
        ) : null}
      </section>

      {sub.status === "refused" ? <p className="text-sm">Refused: {sub.reason ? reasonLabel(sub.reason) : ""}{sub.note ? `. ${sub.note}` : ""}</p> : null}
      {fix ? <p className="text-sm font-semibold">{fix.text}</p> : null}

      {editable ? (
        <section className="my-3">
          <h2 className="font-semibold">{waiting ? "Decision" : "Fix"}</h2>
          <Field label="Name">
            <input aria-label="Name" className={INPUT} value={name} onChange={(e) => setName(e.target.value)} />
            <span className="text-xs text-stone-600">{name.length} / {NAME_MAX}</span>
          </Field>
          <Field label="Idea">
            <textarea aria-label="Idea" className={INPUT} rows={3} value={idea} onChange={(e) => setIdea(e.target.value)} />
            <span className="text-xs text-stone-600">{idea.length} / {IDEA_MAX}</span>
          </Field>
          <fieldset className="my-3">
            <legend className="text-sm font-semibold">Shelves</legend>
            {shelvesFailed ? (
              <div className="flex items-center gap-2 flex-wrap" data-shelves-problem>
                <ProblemLine problem="Couldn't load the shelves." />
                <Button onClick={loadShelves}>Try again</Button>
              </div>
            ) : null}
            {shelfOptions(shelves, sub.sets).map((s) => (
              <label key={s.id} className="flex items-center gap-2 py-1">
                <input type="checkbox" disabled={!shelvesLoaded} checked={sets.includes(s.id)} onChange={(e) => setSets(e.target.checked ? [...sets, s.id] : sets.filter((x) => x !== s.id))} />
                {s.label}
              </label>
            ))}
          </fieldset>
          <Field label="Rank">
            <input aria-label="Rank" className={INPUT} inputMode="numeric" value={rank} onChange={(e) => setRank(e.target.value)} />
          </Field>
        </section>
      ) : null}

      <ProblemLine problem={formProblem} />
      <div className="flex gap-2 flex-wrap my-3">
        {waiting ? <Button busy={busy} disabled={!canApprove} onClick={approve}>Approve</Button> : null}
        {fix?.action === "edit" ? <Button busy={busy} disabled={sub.publishProblem === "sets" && !shelvesLoaded} onClick={saveFix}>Save the fix</Button> : null}
        {fix?.action === "requeue-checking" ? <Button busy={busy} onClick={() => requeue("checking")}>Send back to checking</Button> : null}
        {fix?.action === "requeue-waiting" ? <Button busy={busy} onClick={() => requeue("waiting")}>Send back to waiting</Button> : null}
        {waiting || stuck ? <Button danger onClick={() => setRefusing(refusing ?? "")}>Refuse</Button> : null}
      </div>
      {refusing !== null ? <RefuseSheet key={refusing} sub={sub} first={refusing} onDone={() => setRefusing(null)} onChanged={load} /> : null}
    </div>
  );
}
