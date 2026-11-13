import { useCallback, useEffect, useRef, useState } from "react";
import type { ListingView, MarketConfigResult, MarketReportView } from "../../../functions/src/adminTypes";
import { call, file, type Problem } from "../api";
import { FrameGrid } from "../pack/FrameGrid";
import { readPack, type Pack } from "../pack/readPack";
import { ScenePlayer } from "../pack/ScenePlayer";
import { routeHash } from "../route";
import { Button } from "../ui/Button";
import { Confirm } from "../ui/Confirm";
import { Field } from "../ui/Field";
import { ProblemLine } from "../ui/ProblemLine";
import { Row } from "../ui/Row";
import { ago, shelfOptions } from "./decision";
import { reportTally } from "./sceneReportList";
import { useStill } from "./useStill";

const TABS = [
  { id: "live", text: "Live" },
  { id: "reported", text: "Reported" },
  { id: "removed", text: "Removed" },
  { id: "withdrawn", text: "Withdrawn" },
] as const;
type Tab = (typeof TABS)[number]["id"];
type Status = "live" | "removed" | "withdrawn";

const INPUT = "block w-full border border-stone-300 rounded p-2 bg-white text-base";
export const listingHref = (id: string) => routeHash({ screen: "listings", id });

function Still({ path, size }: { path: string | undefined; size: number }) {
  const url = useStill(path);
  return (
    <div className="shrink-0 rounded bg-stone-200 flex items-center justify-center" style={{ width: size, height: size }}>
      {url ? <img src={url} alt="" className="object-contain" style={{ maxWidth: size, maxHeight: size }} /> : null}
    </div>
  );
}

function Item({ l, reports, shelfNames }: { l: ListingView; reports: MarketReportView | undefined; shelfNames: Record<string, string> }) {
  const total = reports ? reports.count + reports.anonCount : 0;
  return (
    <li data-row={l.id} className="list-none">
      <Row>
        <Still path={l.status === "live" ? l.stills[0] : undefined} size={56} />
        <div className="min-w-0 grow">
          <a href={listingHref(l.id)} className="font-semibold">{l.name || "(no name)"}</a>
          <div className="text-sm text-stone-600">
            @{l.handle} · {l.uses} uses, {l.week} this week · rank {l.rank}
          </div>
          <div className="text-sm text-stone-600">Shelves: {l.sets.length ? l.sets.map((s) => shelfNames[s] ?? s).join(", ") : "none"}</div>
          {total ? <div className="text-sm font-semibold text-red-700" data-report-mark>{total === 1 ? "1 report" : `${total} reports`}</div> : null}
        </div>
      </Row>
    </li>
  );
}

function ReportItem({ r }: { r: MarketReportView }) {
  const signedIn = reportTally(r.reasons);
  const signedOut = reportTally(r.anonReasons);
  return (
    <li data-row={r.listingId} className="list-none">
      <Row>
        <div className="min-w-0 grow">
          <div className="font-semibold">{r.name ?? "(no name)"}</div>
          {r.status === null ? (
            <div className="text-sm">This listing is gone.</div>
          ) : (
            <>
              <div className="text-sm" data-tally>{signedIn || "No signed-in reports"}</div>
              {r.anonCount ? <div className="text-xs text-stone-600" data-anon>Signed out: {signedOut}</div> : null}
              <div className="text-sm text-stone-600">{r.status}{r.lastAt ? ` · last ${ago(r.lastAt)}` : ""}</div>
              <a href={listingHref(r.listingId)} className="text-sm">Open the listing</a>
            </>
          )}
        </div>
      </Row>
    </li>
  );
}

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

/** The listing wherever it sits: live first, then removed, then withdrawn. */
async function findListing(id: string): Promise<ListingView | null> {
  for (const status of ["live", "removed", "withdrawn"] as Status[]) {
    const { items } = await call<{ items: ListingView[] }>("listings", { status });
    const hit = items.find((l) => l.id === id);
    if (hit) return hit;
  }
  return null;
}

function Panel({ id }: { id: string }) {
  const [listing, setListing] = useState<ListingView | "gone" | null>(null);
  // null until config/market loads; while null the shelves can't be changed and Save stays off
  const [shelves, setShelves] = useState<{ id: string; label: string }[] | null>(null);
  const [shelvesFailed, setShelvesFailed] = useState(false);
  const [pack, setPack] = useState<PackState>({ state: "none" });
  const [problem, setProblem] = useState<Problem | null>(null);
  const [sets, setSets] = useState<string[]>([]);
  const [rank, setRank] = useState("0");
  const [formProblem, setFormProblem] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);
  const [busy, setBusy] = useState(false);
  const generation = useRef(0);

  const load = useCallback(async () => {
    const mine = ++generation.current;
    setProblem(null);
    try {
      setShelvesFailed(false);
      const [l, cfg] = await Promise.all([findListing(id), call<MarketConfigResult>("getMarketConfig").catch(() => null)]);
      if (mine !== generation.current) return;
      if (cfg) setShelves(cfg.config.collections.slice().sort((a, b) => a.order - b.order));
      else setShelvesFailed(true);
      if (!l) return setListing("gone");
      setListing(l);
      setSets(l.sets);
      setRank(String(l.rank));
      setPack({ state: l.status === "live" ? "loading" : "none" });
      if (l.status === "live") loadPack(l.pack).then((p) => mine === generation.current && setPack(p));
    } catch (e) {
      if (mine === generation.current) setProblem(e as Problem);
    }
  }, [id]);

  useEffect(() => () => { generation.current++; }, []);
  useEffect(() => {
    setListing(null);
    setFormProblem(null);
    setSaved(false);
    load();
  }, [load]);

  const back = <p><a href={routeHash({ screen: "listings" })}>Back to the listings</a></p>;
  if (problem) return <div>{back}<ProblemLine problem={problem} /></div>;
  if (!listing) return <p>Loading…</p>;
  if (listing === "gone") return <div>{back}<p>That listing isn't there.</p></div>;

  const live = listing.status === "live";
  const shelvesLoaded = shelves !== null;
  const retryShelves = () => {
    const mine = generation.current;
    setShelvesFailed(false);
    call<MarketConfigResult>("getMarketConfig").then(
      (cfg) => mine === generation.current && setShelves(cfg.config.collections.slice().sort((a, b) => a.order - b.order)),
      () => mine === generation.current && setShelvesFailed(true),
    );
  };
  const fail = (e: unknown) => {
    const p = e as Problem;
    setFormProblem(p.code === "failed-precondition" ? "That listing isn't live any more." : p.message);
    if (p.code === "failed-precondition") load();
  };
  const save = async () => {
    if (!shelvesLoaded) return setFormProblem("Couldn't load the shelves.");
    const r = rank.trim();
    if (!/^-?\d+$/.test(r)) return setFormProblem("Rank is a whole number.");
    const edits: Record<string, unknown> = { id: listing.id };
    if (Number(r) !== listing.rank) edits.rank = Number(r);
    if (sets.length !== listing.sets.length || sets.some((s, i) => s !== listing.sets[i])) edits.sets = sets;
    if (Object.keys(edits).length === 1) return setFormProblem("Change something to save.");
    setBusy(true);
    setFormProblem(null);
    setSaved(false);
    try {
      await call("editListing", edits);
      // Only the fields change: the pack stays as it is, so the player keeps going
      setListing({ ...listing, ...(edits.rank !== undefined ? { rank: edits.rank as number } : {}), ...(edits.sets !== undefined ? { sets: edits.sets as string[] } : {}) });
      setSaved(true);
    } catch (e) {
      fail(e);
    }
    setBusy(false);
  };
  const remove = async () => {
    setBusy(true);
    setFormProblem(null);
    try {
      await call("removeListing", { id: listing.id });
      location.hash = routeHash({ screen: "listings" });
    } catch (e) {
      fail(e);
    }
    setBusy(false);
  };

  return (
    <div data-panel={listing.id}>
      {back}
      <h1 className="text-xl font-bold my-2 break-words">{listing.name || "(no name)"}</h1>
      <p className="text-sm text-stone-600">@{listing.handle} · {listing.status} · {listing.uses} uses, {listing.week} this week · {listing.frames} frames</p>
      {listing.idea ? <p className="text-sm break-words">{listing.idea}</p> : null}

      <section className="my-3">
        {pack.state === "loading" ? <p>Opening the scene…</p> : null}
        {pack.state === "ok" ? (
          <>
            <ScenePlayer pack={pack.pack} />
            <h2 className="font-semibold mt-3">Frames</h2>
            <FrameGrid pack={pack.pack} flags={[]} />
          </>
        ) : null}
        {pack.state === "bad" ? <div className="border border-red-300 rounded p-3 bg-white"><p className="font-semibold">{pack.problem}</p></div> : null}
        {!live ? <p className="text-sm">Its files are deleted.</p> : null}
        {live && pack.state === "none" ? <p className="text-sm">This listing has no pack.</p> : null}
      </section>

      {live ? (
        <section className="my-3">
          <fieldset className="my-3">
            <legend className="text-sm font-semibold">Shelves</legend>
            {shelvesFailed ? (
              <div className="flex items-center gap-2 flex-wrap" data-shelves-problem>
                <ProblemLine problem="Couldn't load the shelves." />
                <Button onClick={retryShelves}>Try again</Button>
              </div>
            ) : null}
            {shelfOptions(shelves, listing.sets).map((s) => (
              <label key={s.id} className="flex items-center gap-2 py-1">
                <input type="checkbox" disabled={!shelvesLoaded} checked={sets.includes(s.id)} onChange={(e) => setSets(e.target.checked ? [...sets, s.id] : sets.filter((x) => x !== s.id))} />
                {s.label}
              </label>
            ))}
          </fieldset>
          <Field label="Rank">
            <input aria-label="Rank" className={INPUT} inputMode="numeric" value={rank} onChange={(e) => setRank(e.target.value)} />
          </Field>
          <ProblemLine problem={formProblem} />
          {saved ? <p className="text-sm" role="status">Saved.</p> : null}
          <div className="flex gap-2 flex-wrap my-3">
            <Button busy={busy} disabled={!shelvesLoaded} onClick={save}>Save</Button>
          </div>
          <Confirm
            title="Remove it from the market?"
            body="Its files are deleted now and can't be brought back. Copies people already installed keep working."
            trigger="Remove from the market"
            action={`Remove ${listing.name}`}
            onConfirm={remove}
          />
        </section>
      ) : (
        <ProblemLine problem={formProblem} />
      )}
    </div>
  );
}

export function Listings({ id }: { id?: string }) {
  const [tab, setTab] = useState<Tab>("live");
  const [items, setItems] = useState<ListingView[] | null>(null);
  const [reports, setReports] = useState<MarketReportView[] | null>(null);
  const [shelfNames, setShelfNames] = useState<Record<string, string>>({});
  const [problem, setProblem] = useState<Problem | null>(null);
  const [reportsProblem, setReportsProblem] = useState<string | null>(null);
  const generation = useRef(0);

  const load = useCallback(async (t: Tab) => {
    const mine = ++generation.current;
    setProblem(null);
    setItems(null);
    try {
      if (t === "reported") {
        const r = await call<{ items: MarketReportView[] }>("marketReports");
        if (mine !== generation.current) return;
        setReports(r.items);
      } else {
        const [r, rep] = await Promise.all([
          call<{ items: ListingView[] }>("listings", { status: t }),
          t === "live" ? call<{ items: MarketReportView[] }>("marketReports").catch(() => "failed" as const) : Promise.resolve(null),
        ]);
        if (mine !== generation.current) return;
        setReportsProblem(rep === "failed" ? "Report counts didn't load." : null);
        if (rep && rep !== "failed") setReports(rep.items);
        setItems(r.items);
      }
    } catch (e) {
      if (mine !== generation.current) return;
      setProblem(e as Problem);
      if (t === "reported") setReports((old) => old ?? []);
      else setItems([]);
    }
  }, []);

  useEffect(() => () => { generation.current++; }, []);
  useEffect(() => {
    if (id) return;
    load(tab);
  }, [tab, load, id]);
  useEffect(() => {
    call<MarketConfigResult>("getMarketConfig").then(
      (r) => setShelfNames(Object.fromEntries(r.config.collections.map((c) => [c.id, c.label]))),
      () => {},
    );
  }, []);

  if (id) return <Panel key={id} id={id} />;

  const byListing = new Map((reports ?? []).map((r) => [r.listingId, r]));
  const sorted = (reports ?? []).slice().sort((a, b) => b.count - a.count || b.anonCount - a.anonCount);
  const loaded = tab === "reported" ? reports !== null && !problem : items !== null;
  const empty = tab === "reported" ? sorted.length === 0 : (items ?? []).length === 0;

  return (
    <div>
      <h1 className="text-xl font-bold mb-3">Listings</h1>
      <div role="tablist" className="flex flex-wrap gap-1 mb-3 text-sm">
        {TABS.map((t) => (
          <button key={t.id} type="button" role="tab" aria-selected={tab === t.id} onClick={() => setTab(t.id)} className={`px-3 py-1 rounded ${tab === t.id ? "bg-orange-200 font-semibold" : "bg-white border border-stone-200"}`}>
            {t.text}
          </button>
        ))}
      </div>
      <ProblemLine problem={problem} />
      {tab === "live" ? <ProblemLine problem={reportsProblem} /> : null}
      {!loaded && !problem ? <p>Loading…</p> : empty && !problem ? <p>Nothing here.</p> : null}
      <ul data-list={tab} className="p-0 m-0">
        {tab === "reported"
          ? sorted.map((r) => <ReportItem key={r.listingId} r={r} />)
          : (items ?? []).map((l) => <Item key={l.id} l={l} reports={byListing.get(l.id)} shelfNames={shelfNames} />)}
      </ul>
    </div>
  );
}
