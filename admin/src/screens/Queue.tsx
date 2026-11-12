import { useCallback, useEffect, useState } from "react";
import type { SubmissionDetail, SubmissionView } from "../../../functions/src/adminTypes";
import { call, type Problem } from "../api";
import { routeHash } from "../route";
import { Button } from "../ui/Button";
import { ProblemLine } from "../ui/ProblemLine";
import { Row } from "../ui/Row";
import { ago, fixFor, flagText, MADE_WITH } from "./decision";
import { useStill } from "./useStill";

const TABS = [
  { id: "waiting", text: "Waiting" },
  { id: "approved", text: "Couldn't publish" },
  { id: "refused", text: "Refused" },
  { id: "live", text: "Live" },
] as const;
type Tab = (typeof TABS)[number]["id"];

/** The row's first still: the list has no file paths, so the detail is asked for it. */
function FirstStill({ id }: { id: string }) {
  const [path, setPath] = useState<string | null>(null);
  useEffect(() => {
    let live = true;
    call<SubmissionDetail>("submission", { id }).then(
      (d) => live && setPath(d.stills[0] ?? null),
      () => {},
    );
    return () => { live = false; };
  }, [id]);
  const url = useStill(path);
  return <div className="h-14 w-14 shrink-0 rounded bg-stone-200 flex items-center justify-center">{url ? <img src={url} alt="" className="max-h-14 max-w-14 object-contain" /> : null}</div>;
}

export const submissionHref = (id: string) => routeHash({ screen: "submission", id });

function Item({ sub, tab, onChanged }: { sub: SubmissionView; tab: Tab; onChanged: () => void }) {
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);
  const flags = flagText(sub);
  const fix = tab === "approved" && sub.publishProblem ? fixFor(sub.publishProblem) : null;
  const requeue = async (to: string) => {
    setBusy(true);
    setProblem(null);
    try {
      await call("requeue", { id: sub.id, to });
      onChanged();
    } catch (e) {
      setProblem(e as Problem);
    }
    setBusy(false);
  };
  return (
    <li data-row={sub.id} className="list-none">
      <Row>
        <FirstStill id={sub.id} />
        <div className="min-w-0 grow">
          <a href={submissionHref(sub.id)} className="font-semibold">{sub.name || "(no name)"}</a>
          <div className="text-sm text-stone-600">
            {sub.handle ? `@${sub.handle}` : "no handle"} · {sub.style} · {MADE_WITH[sub.madeWith] ?? sub.madeWith} · {ago(sub.at)}
          </div>
          {sub.replaces ? <div className="text-sm">New version of a live scene</div> : null}
          {flags ? <div className="text-sm font-semibold text-red-700">Flagged: {flags}</div> : null}
          {fix ? <div className="text-sm">{fix.text}</div> : null}
          {tab === "refused" && sub.reason ? <div className="text-sm">Reason: {sub.reason}</div> : null}
        </div>
        {fix?.action === "requeue-checking" ? <Button busy={busy} onClick={() => requeue("checking")}>Send back to checking</Button> : null}
        {fix?.action === "requeue-waiting" ? <Button busy={busy} onClick={() => requeue("waiting")}>Send back to waiting</Button> : null}
        {fix?.action === "edit" ? <a href={submissionHref(sub.id)}>Fix it</a> : null}
        {fix?.action === "refuse" ? <a href={submissionHref(sub.id)}>Refuse it</a> : null}
      </Row>
      <ProblemLine problem={problem} />
    </li>
  );
}

export function Queue() {
  const [tab, setTab] = useState<Tab>("waiting");
  const [items, setItems] = useState<SubmissionView[] | null>(null);
  const [problem, setProblem] = useState<Problem | null>(null);
  const [more, setMore] = useState(false);

  const load = useCallback(async (t: Tab, before?: number) => {
    try {
      const r = t === "waiting" ? await call<{ items: SubmissionView[] }>("queue") : await call<{ items: SubmissionView[] }>("submissions", { status: t, ...(before !== undefined ? { before } : {}) });
      setProblem(null);
      setMore(t !== "waiting" && r.items.length >= 50);
      setItems((old) => (before !== undefined && old ? [...old, ...r.items] : r.items));
    } catch (e) {
      setProblem(e as Problem);
      setItems((old) => old ?? []);
    }
  }, []);

  useEffect(() => {
    setItems(null);
    load(tab);
  }, [tab, load]);

  return (
    <div>
      <h1 className="text-xl font-bold mb-3">Queue</h1>
      <div role="tablist" className="flex flex-wrap gap-1 mb-3 text-sm">
        {TABS.map((t) => (
          <button key={t.id} type="button" role="tab" aria-selected={tab === t.id} onClick={() => setTab(t.id)} className={`px-3 py-1 rounded ${tab === t.id ? "bg-orange-200 font-semibold" : "bg-white border border-stone-200"}`}>
            {t.text}
          </button>
        ))}
      </div>
      <ProblemLine problem={problem} />
      {items === null ? <p>Loading…</p> : items.length === 0 && !problem ? <p>Nothing here.</p> : null}
      <ul data-list={tab} className="p-0 m-0">
        {(items ?? []).map((s) => (
          <Item key={s.id} sub={s} tab={tab} onChanged={() => load(tab)} />
        ))}
      </ul>
      {more && items ? <Button onClick={() => load(tab, items[items.length - 1].at)}>Show older</Button> : null}
    </div>
  );
}
