import { useCallback, useEffect, useRef, useState } from "react";
import type { ThreadView, ThreadsResult } from "../../../functions/src/adminTypes";
import { call, type Problem } from "../api";
import { routeHash } from "../route";
import { Button } from "../ui/Button";
import { ProblemLine } from "../ui/ProblemLine";
import { Row } from "../ui/Row";
import { ago } from "./decision";
import { appendPage, inTab, kindLabel, lastWriter, phoneLine, type ThreadTab } from "./threadList";

const TABS: { id: ThreadTab; text: string }[] = [
  { id: "new", text: "New" },
  { id: "read", text: "Read" },
  { id: "done", text: "Done" },
  { id: "all", text: "All" },
];
const PAGE = 100;

export const threadHref = (id: string) => routeHash({ screen: "thread", id });

export function Threads() {
  const [tab, setTab] = useState<ThreadTab>("new");
  const [items, setItems] = useState<ThreadView[] | null>(null);
  const [more, setMore] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);
  const [busy, setBusy] = useState(false);
  const generation = useRef(0);

  const load = useCallback(async (before?: number) => {
    const mine = ++generation.current;
    setProblem(null);
    setBusy(true);
    try {
      const r = await call<ThreadsResult>("threads", before === undefined ? {} : { before });
      if (mine !== generation.current) return;
      setItems((old) => (before === undefined ? r.items : appendPage(old ?? [], r.items)));
      setMore(r.items.length >= PAGE);
    } catch (e) {
      if (mine !== generation.current) return;
      setProblem(e as Problem);
      setItems((old) => old ?? []);
    }
    setBusy(false);
  }, []);

  useEffect(() => {
    load();
    return () => {
      generation.current++;
    };
  }, [load]);

  const shown = inTab(items ?? [], tab);
  const oldest = items && items.length ? items[items.length - 1].lastAt : undefined;

  return (
    <div>
      <h1 className="text-xl font-bold mb-3">Messages</h1>
      <div role="tablist" className="flex flex-wrap gap-1 mb-3 text-sm">
        {TABS.map((t) => (
          <button key={t.id} type="button" role="tab" aria-selected={tab === t.id} onClick={() => setTab(t.id)} className={`px-3 py-1 rounded ${tab === t.id ? "bg-orange-200 font-semibold" : "bg-white border border-stone-200"}`}>
            {t.text}
            {items ? ` (${inTab(items, t.id).length})` : ""}
          </button>
        ))}
      </div>
      <ProblemLine problem={problem} />
      {items === null && !problem ? <p>Loading…</p> : shown.length === 0 && !problem ? <p>Nothing here.</p> : null}
      <ul data-list={tab} className="p-0 m-0">
        {shown.map((t) => (
          <li key={t.id} data-row={t.id} className="list-none">
            <Row>
              <div className="min-w-0 grow">
                <a href={threadHref(t.id)} className="font-semibold">{kindLabel(t.kind)}</a>
                {t.status === "new" ? <span className="ml-2 text-xs font-semibold text-orange-800">New</span> : null}
                <div className="text-sm text-stone-600">{phoneLine(t)}</div>
                <div className="text-sm text-stone-600">{ago(t.lastAt)} · {lastWriter(t.lastFrom)}</div>
              </div>
            </Row>
          </li>
        ))}
      </ul>
      {more && oldest !== undefined ? (
        <div className="my-3">
          <Button busy={busy} onClick={() => load(oldest)}>Load more</Button>
        </div>
      ) : null}
    </div>
  );
}
