import { useCallback, useEffect, useRef, useState } from "react";
import { MAX_TEXT, type MessageView, type ThreadResult, type ThreadStatus, type ThreadView } from "../../../functions/src/adminTypes";
import { call, type Problem } from "../api";
import { routeHash } from "../route";
import { Button } from "../ui/Button";
import { ProblemLine } from "../ui/ProblemLine";
import { ago } from "./decision";
import { kindLabel, phoneLine } from "./threadList";

const GONE = "This conversation was deleted.";
const list = routeHash({ screen: "threads" });

export function Thread({ id }: { id: string }) {
  const [data, setData] = useState<ThreadResult | null>(null);
  const [problem, setProblem] = useState<Problem | string | null>(null);
  const [draft, setDraft] = useState("");
  const [busy, setBusy] = useState(false);
  const generation = useRef(0);
  // One id per draft: a retry after a network error sends the same one, so it can't be written twice.
  const replyId = useRef(crypto.randomUUID());
  const leaving = useRef<number | null>(null);

  const deleted = useCallback(() => {
    setProblem(GONE);
    if (leaving.current === null) {
      leaving.current = window.setTimeout(() => {
        location.hash = list;
      }, 2500);
    }
  }, []);

  const load = useCallback(async () => {
    const mine = ++generation.current;
    try {
      const r = await call<ThreadResult>("thread", { id });
      if (mine !== generation.current) return false;
      setData(r);
      return true;
    } catch (e) {
      if (mine !== generation.current) return false;
      if ((e as Problem).code === "not-found") deleted();
      else setProblem(e as Problem);
      return false;
    }
  }, [id, deleted]);

  useEffect(() => {
    load();
    return () => {
      generation.current++;
      if (leaving.current !== null) clearTimeout(leaving.current);
    };
  }, [load]);

  const fail = (e: unknown) => {
    const p = e as Problem;
    if (p.code === "not-found") deleted();
    else setProblem(p);
  };

  const setStatus = async (status: ThreadStatus) => {
    setBusy(true);
    setProblem(null);
    try {
      await call("setThreadStatus", { id, status });
      setData((d) => (d ? { ...d, thread: { ...d.thread, status } } : d));
    } catch (e) {
      fail(e);
    }
    setBusy(false);
  };

  const send = async () => {
    const text = draft.trim();
    if (!text) return setProblem("Write a reply first.");
    if (text.length > MAX_TEXT) return setProblem(`A reply is at most ${MAX_TEXT} characters.`);
    setBusy(true);
    setProblem(null);
    try {
      await call("reply", { id, replyId: replyId.current, text });
    } catch (e) {
      // The draft and its id stay, so Send tries the same reply again
      fail(e);
      setBusy(false);
      return;
    }
    replyId.current = crypto.randomUUID();
    setDraft("");
    try {
      await call("setThreadStatus", { id, status: "read" });
    } catch (e) {
      fail(e);
    }
    await load();
    setBusy(false);
  };

  const back = <p><a href={list}>Back to the messages</a></p>;
  if (!data) return <div>{back}{problem ? <ProblemLine problem={problem} /> : <p>Loading…</p>}</div>;

  const t: ThreadView = data.thread;
  return (
    <div data-thread={t.id}>
      {back}
      <h1 className="text-xl font-bold my-2">{kindLabel(t.kind)}</h1>
      <p className="text-sm text-stone-600">{phoneLine(t)} · {t.status}</p>

      <ul className="p-0 my-3 flex flex-col gap-2">
        {data.messages.map((m: MessageView) => (
          <li key={m.id} data-from={m.from} className={`list-none max-w-[85%] rounded-lg px-3 py-2 ${m.from === "dev" ? "self-end bg-orange-100" : "self-start bg-white border border-stone-200"}`}>
            <div data-bubble className="whitespace-pre-wrap break-words [overflow-wrap:anywhere]">{m.text}</div>
            <div className="text-xs text-stone-600 mt-1">{m.from === "dev" ? "You" : "They"} · {ago(m.at)}</div>
          </li>
        ))}
      </ul>

      <label className="block my-3">
        <span className="block text-sm font-semibold">Your reply</span>
        <textarea
          aria-label="Your reply"
          rows={4}
          value={draft}
          onChange={(e) => setDraft(e.target.value)}
          className="block w-full border border-stone-300 rounded p-2 bg-white text-base"
        />
        <span className={`block text-xs ${draft.length > MAX_TEXT ? "text-red-700" : "text-stone-600"}`} data-counter>{draft.length} / {MAX_TEXT}</span>
      </label>
      {!t.canPush ? <p className="text-sm">No notification will ring. They'll see it when they open the chat.</p> : null}
      <ProblemLine problem={problem} />
      <div className="flex gap-2 flex-wrap my-3">
        <Button busy={busy} disabled={!draft.trim() || draft.length > MAX_TEXT} onClick={send}>Send</Button>
        {t.status !== "read" ? <Button busy={busy} onClick={() => setStatus("read")}>Mark read</Button> : null}
        {t.status !== "done" ? <Button busy={busy} onClick={() => setStatus("done")}>Mark done</Button> : null}
      </div>
    </div>
  );
}
