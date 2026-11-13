import { useCallback, useEffect, useRef, useState } from "react";
import type { SceneReportView } from "../../../functions/src/adminTypes";
import { call, file, type Problem } from "../api";
import { FrameGrid } from "../pack/FrameGrid";
import { readPack, type Pack } from "../pack/readPack";
import { ScenePlayer } from "../pack/ScenePlayer";
import { Button } from "../ui/Button";
import { ProblemLine } from "../ui/ProblemLine";
import { Row } from "../ui/Row";
import { ago } from "./decision";
import { inReportTab, newSinceLine, reportTally, type ReportTab } from "./sceneReportList";

const TABS: { id: ReportTab; text: string }[] = [
  { id: "review", text: "To review" },
  { id: "reviewed", text: "Reviewed" },
];

type PackState = { state: "none" } | { state: "loading" } | { state: "ok"; pack: Pack } | { state: "bad"; problem: string };

async function loadPack(path: string | null): Promise<PackState> {
  if (!path) return { state: "none" };
  try {
    const blob = await file(path);
    const r = readPack(new Uint8Array(await blob.arrayBuffer()));
    return "problem" in r ? { state: "bad", problem: r.problem } : { state: "ok", pack: r };
  } catch (e) {
    return { state: "bad", problem: (e as Problem).message };
  }
}

function Opened({ r, onMark }: { r: SceneReportView; onMark: (reviewed: boolean) => Promise<void> }) {
  const [pack, setPack] = useState<PackState>(r.gone ? { state: "none" } : { state: "loading" });
  const [busy, setBusy] = useState(false);
  const alive = useRef(true);

  useEffect(() => {
    alive.current = true;
    let mine = true;
    if (!r.gone) loadPack(r.pack).then((p) => mine && setPack(p));
    return () => { mine = false; alive.current = false; };
  }, [r.gone, r.pack]);

  const mark = async () => {
    setBusy(true);
    await onMark(!r.reviewed);
    if (alive.current) setBusy(false);
  };

  return (
    <div data-panel={r.jobId} className="my-2">
      {r.gone ? <p>This scene was already deleted (scenes go after 30 days).</p> : null}
      {pack.state === "loading" ? <p>Opening the scene…</p> : null}
      {pack.state === "ok" ? (
        <>
          <ScenePlayer pack={pack.pack} />
          <h2 className="font-semibold mt-3">Frames</h2>
          <FrameGrid pack={pack.pack} flags={[]} />
        </>
      ) : null}
      {pack.state === "bad" ? <div className="border border-red-300 rounded p-3 bg-white"><p className="font-semibold">{pack.problem}</p></div> : null}
      {!r.gone && pack.state === "none" ? <p className="text-sm">This report has no scene file to open.</p> : null}
      <div className="my-3">
        <Button busy={busy} onClick={mark}>{r.reviewed ? "Undo" : "Mark reviewed"}</Button>
      </div>
    </div>
  );
}

function Item({ r, open, onToggle, onMark }: { r: SceneReportView; open: boolean; onToggle: () => void; onMark: (reviewed: boolean) => Promise<void> }) {
  const signedIn = reportTally(r.reasons);
  const signedOut = reportTally(r.anonReasons);
  const again = newSinceLine(r);
  return (
    <li data-row={r.jobId} className="list-none">
      <Row>
        <div className="min-w-0 grow">
          {again ? <div className="text-sm font-semibold text-red-700" data-new-since>{again}</div> : null}
          <div className="text-sm font-semibold" data-tally>{signedIn || "No signed-in reports"}</div>
          {r.anonCount ? <div className="text-xs text-stone-600" data-anon>Signed out: {signedOut}</div> : null}
          <div className="text-sm text-stone-600">last {ago(r.at)}{r.style ? ` · ${r.style}` : ""}</div>
          {r.gone ? <div className="text-sm">This scene was already deleted (scenes go after 30 days).</div> : r.description ? <div className="text-sm break-words">{r.description}</div> : null}
        </div>
        <Button onClick={onToggle}>{open ? "Close" : "Open"}</Button>
      </Row>
      {open ? <Opened r={r} onMark={onMark} /> : null}
    </li>
  );
}

export function SceneReports() {
  const [tab, setTab] = useState<ReportTab>("review");
  const [items, setItems] = useState<SceneReportView[] | null>(null);
  const [problem, setProblem] = useState<Problem | null>(null);
  // Shown at the top: a report cleaned up meanwhile leaves the list, and its row would take the message along
  const [markProblem, setMarkProblem] = useState<string | null>(null);
  const [openId, setOpenId] = useState<string | null>(null);
  const generation = useRef(0);

  const load = useCallback(async () => {
    const mine = ++generation.current;
    try {
      const r = await call<{ items: SceneReportView[] }>("sceneReports");
      if (mine !== generation.current) return;
      setProblem(null);
      setItems(r.items);
    } catch (e) {
      if (mine !== generation.current) return;
      setProblem(e as Problem);
      setItems((old) => old ?? []);
    }
  }, []);

  useEffect(() => () => { generation.current++; }, []);
  useEffect(() => { load(); }, [load]);

  const mark = async (jobId: string, reviewed: boolean) => {
    setMarkProblem(null);
    try {
      await call("markSceneReport", { jobId, reviewed });
      setOpenId(null);
    } catch (e) {
      const p = e as Problem;
      setMarkProblem(p.code === "not-found" ? "This report was cleaned up." : p.message);
    }
    await load();
  };

  const shown = inReportTab(items ?? [], tab);
  return (
    <div>
      <h1 className="text-xl font-bold mb-3">Scene reports</h1>
      <p className="text-sm text-stone-600 mb-3">Reports change nothing by themselves. A report goes 30 days after the last one.</p>
      <div role="tablist" className="flex flex-wrap gap-1 mb-3 text-sm">
        {TABS.map((t) => (
          <button key={t.id} type="button" role="tab" aria-selected={tab === t.id} onClick={() => { setTab(t.id); setOpenId(null); setMarkProblem(null); }} className={`px-3 py-1 rounded ${tab === t.id ? "bg-orange-200 font-semibold" : "bg-white border border-stone-200"}`}>
            {t.text}
          </button>
        ))}
      </div>
      <ProblemLine problem={markProblem} />
      <ProblemLine problem={problem} />
      {items === null ? <p>Loading…</p> : shown.length === 0 && !problem ? <p>Nothing here.</p> : null}
      <ul data-list={tab} className="p-0 m-0">
        {shown.map((r) => (
          <Item
            key={r.jobId}
            r={r}
            open={openId === r.jobId}
            onToggle={() => setOpenId(openId === r.jobId ? null : r.jobId)}
            onMark={(v) => mark(r.jobId, v)}
          />
        ))}
      </ul>
    </div>
  );
}
