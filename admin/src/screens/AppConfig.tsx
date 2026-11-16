import { useCallback, useEffect, useRef, useState } from "react";
import type { AppConfigResult, Seen } from "../../../functions/src/adminTypes";
import { MAX_VERSION, REPO_URL } from "../../../functions/src/adminTypes";
import { call, type Problem } from "../api";
import { Button } from "../ui/Button";
import { Field } from "../ui/Field";
import { ProblemLine } from "../ui/ProblemLine";

const INPUT = "block w-full border border-stone-300 rounded p-2 bg-white text-base";
const CHANGED = "Changed somewhere else. Reload and try again.";
const WARNING = "Apps below this show only an Update button. Raise it only after the newer version is live on Play for everyone.";

const whole = (s: string) => /^\d+$/.test(s.trim()) && Number(s.trim()) <= MAX_VERSION;

export function AppConfig() {
  const [loaded, setLoaded] = useState(false);
  const [seen, setSeen] = useState<Seen>(null);
  const [savedMin, setSavedMin] = useState(0);
  const [min, setMin] = useState("0");
  const [nudge, setNudge] = useState("0");
  const [repo, setRepo] = useState("");
  const [savedRepo, setSavedRepo] = useState("");
  const [savedKey, setSavedKey] = useState("");
  const [typed, setTyped] = useState("");
  const [asking, setAsking] = useState(false);
  const [problem, setProblem] = useState<Problem | string | null>(null);
  const [stale, setStale] = useState(false);
  const [done, setDone] = useState(false);
  const [busy, setBusy] = useState(false);
  const generation = useRef(0);

  const key = (a: string, b: string, c: string) => JSON.stringify([a.trim(), b.trim(), c.trim()]);

  const load = useCallback(async () => {
    const mine = ++generation.current;
    setProblem(null);
    setStale(false);
    setAsking(false);
    setDone(false);
    try {
      const r = await call<AppConfigResult>("getAppConfig");
      if (mine !== generation.current) return;
      setSeen(r.seen);
      setSavedMin(r.config.minVersion);
      setMin(String(r.config.minVersion));
      setNudge(String(r.config.nudgeVersion));
      setRepo(r.config.repoUrl ?? "");
      setSavedRepo(r.config.repoUrl ?? "");
      setSavedKey(key(String(r.config.minVersion), String(r.config.nudgeVersion), r.config.repoUrl ?? ""));
      setLoaded(true);
    } catch (e) {
      if (mine === generation.current) setProblem(e as Problem);
    }
  }, []);

  useEffect(() => () => { generation.current++; }, []);
  useEffect(() => { load(); }, [load]);

  if (!loaded) return <div><h1 className="text-xl font-bold mb-3">App settings</h1>{problem ? <><ProblemLine problem={problem} /><Button onClick={load}>Try again</Button></> : <p>Loading…</p>}</div>;

  const edit = (f: () => void) => { f(); setAsking(false); setDone(false); };
  const minProblem = whole(min) ? null : `A whole number from 0 to ${MAX_VERSION}.`;
  const nudgeProblem = whole(nudge) ? null : `A whole number from 0 to ${MAX_VERSION}.`;
  // An address already saved stays as it is, even where this site's rule would refuse it as new (phones use it)
  const repoKept = repo.trim() !== "" && repo.trim() === savedRepo;
  const repoRefused = repo.trim() !== "" && !REPO_URL.test(repo.trim());
  const repoProblem = !repoRefused ? null : repoKept ? "This address is saved and phones use it. This site wouldn't accept it as a new one, so it stays only while you leave it as it is." : "Start with https://github.com/ and add a path after it.";
  const valid = !minProblem && !nudgeProblem && (!repoRefused || repoKept);
  const changed = key(min, nudge, repo) !== savedKey;
  const raising = valid && Number(min) > savedMin;

  const send = async () => {
    setBusy(true);
    setProblem(null);
    setDone(false);
    try {
      const config = { minVersion: Number(min), nudgeVersion: Number(nudge), ...(repo.trim() ? { repoUrl: repo.trim() } : {}) };
      const r = await call<{ seen: Seen }>("setAppConfig", { config, seen, ...(raising ? { confirmMin: Number(typed.trim()) } : {}) });
      setSeen(r.seen);
      setSavedMin(config.minVersion);
      setSavedKey(key(min, nudge, repo));
      setSavedRepo(repo.trim());
      setAsking(false);
      setTyped("");
      setDone(true);
    } catch (e) {
      const p = e as Problem;
      if (p.code === "aborted") {
        setStale(true);
        setAsking(false);
      } else setProblem(p);
    }
    setBusy(false);
  };

  const save = () => {
    setDone(false);
    setProblem(null);
    if (raising) {
      setTyped("");
      return setAsking(true);
    }
    send();
  };

  return (
    <div>
      <h1 className="text-xl font-bold mb-3">App settings</h1>
      <Field label="Lowest allowed version" hint={`Apps below this show only an Update button. 0 means no floor. ${WARNING}`} problem={minProblem}>
        <input aria-label="Lowest allowed version" className={INPUT} inputMode="numeric" value={min} onChange={(e) => edit(() => setMin(e.target.value))} />
      </Field>
      <Field label="Nudge below version" hint="Apps below this are offered Play's update screen once for each new version. 0 means never." problem={nudgeProblem}>
        <input aria-label="Nudge below version" className={INPUT} inputMode="numeric" value={nudge} onChange={(e) => edit(() => setNudge(e.target.value))} />
      </Field>
      <Field label="Code address" hint="Where About's Read the code card opens. Leave empty to use the app's own address." problem={repoProblem}>
        <input aria-label="Code address" className={INPUT} value={repo} placeholder="https://github.com/Vishnuv2311/RealityCheck" onChange={(e) => edit(() => setRepo(e.target.value))} />
      </Field>
      <p className="text-xs text-stone-600">A version number is the app's versionCode, as Play Console lists it. Phones pick up a change within about 12 hours.</p>

      <div className="my-4">
        <ProblemLine problem={problem} />
        {stale ? (
          <div role="alert" className="my-2">
            <p className="text-sm text-red-700">{CHANGED}</p>
            <Button onClick={load}>Reload</Button>
          </div>
        ) : null}
        {done ? <p className="text-sm" role="status">Saved.</p> : null}
        {asking ? (
          <div role="alertdialog" aria-label="Lock out older apps" className="border border-red-300 rounded-lg p-3 my-2 bg-white">
            <p className="font-semibold">Lock out older apps?</p>
            <p className="text-sm my-1">{WARNING}</p>
            <label className="block text-sm my-2">
              Type {Number(min)} to confirm
              <input aria-label="Type the version number" className={INPUT} inputMode="numeric" value={typed} onChange={(e) => setTyped(e.target.value)} />
            </label>
            <div className="flex gap-2 flex-wrap">
              <Button danger busy={busy} disabled={typed.trim() !== String(Number(min))} onClick={send}>Lock out older apps</Button>
              <Button onClick={() => setAsking(false)}>Cancel</Button>
            </div>
          </div>
        ) : null}
        <Button busy={busy} disabled={stale || !valid || !changed || asking} onClick={save}>Save</Button>
      </div>
    </div>
  );
}
