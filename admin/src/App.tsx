import { GoogleAuthProvider, onAuthStateChanged, signInWithEmailAndPassword, signInWithPopup, signOut, type User } from "firebase/auth";
import { useEffect, useState } from "react";
import { auth, DEV } from "./firebase";
import { OFFLINE } from "./problem";
import { parseRoute, routeHash, type Route } from "./route";
import { AppConfig } from "./screens/AppConfig";
import { Detectors } from "./screens/Detectors";
import { Home, useCounts } from "./screens/Home";
import { Listings } from "./screens/Listings";
import { MarketSettings } from "./screens/MarketSettings";
import { Pricing } from "./screens/Pricing";
import { Queue } from "./screens/Queue";
import { SceneReports } from "./screens/SceneReports";
import { Submission } from "./screens/Submission";
import { Thread } from "./screens/Thread";
import { Threads } from "./screens/Threads";
import { Button } from "./ui/Button";
import { ProblemLine } from "./ui/ProblemLine";

type Who = { state: "loading" } | { state: "out"; problem?: string } | { state: "plain"; user: User } | { state: "admin"; user: User };

function useWho(): Who {
  const [who, setWho] = useState<Who>({ state: "loading" });
  useEffect(
    () =>
      onAuthStateChanged(auth, async (user) => {
        if (!user) return setWho({ state: "out" });
        // Only chooses what to draw; the server decides. A slow answer for an earlier user must not overwrite a later one.
        try {
          const token = await user.getIdTokenResult();
          if (auth.currentUser !== user) return;
          setWho(token.claims.admin === true ? { state: "admin", user } : { state: "plain", user });
        } catch {
          if (auth.currentUser === user) setWho({ state: "out", problem: OFFLINE });
        }
      }),
    [],
  );
  return who;
}

function useRoute(): Route {
  const [route, setRoute] = useState(() => parseRoute(location.hash));
  useEffect(() => {
    const on = () => setRoute(parseRoute(location.hash));
    addEventListener("hashchange", on);
    return () => removeEventListener("hashchange", on);
  }, []);
  return route;
}

function SignIn({ first }: { first?: string }) {
  const [problem, setProblem] = useState<string | null>(first ?? null);
  const [busy, setBusy] = useState(false);
  const run = async (f: () => Promise<unknown>) => {
    setBusy(true);
    setProblem(null);
    try {
      await f();
    } catch {
      setProblem("Couldn't sign in. Try again.");
    }
    setBusy(false);
  };
  return (
    <main className="p-4 max-w-sm mx-auto">
      <h1 className="text-xl font-bold mb-3">DoomPet admin</h1>
      <div className="flex flex-col gap-2 items-start">
        <Button busy={busy} onClick={() => run(() => signInWithPopup(auth, new GoogleAuthProvider()))}>Sign in with Google</Button>
        {DEV ? <Button busy={busy} onClick={() => run(() => signInWithEmailAndPassword(auth, "admin@doompet.test", "admin-test-pass"))}>Sign in as the test admin</Button> : null}
        {DEV ? <Button busy={busy} onClick={() => run(() => signInWithEmailAndPassword(auth, "plain@doompet.test", "plain-test-pass"))}>Sign in as the plain account</Button> : null}
      </div>
      <ProblemLine problem={problem} />
    </main>
  );
}

type CountKey = "waiting" | "marketReports" | "threads" | "sceneReports";
const NAV: { text: string; to: Route; count?: CountKey }[] = [
  { text: "Home", to: { screen: "home" } },
  { text: "Queue", to: { screen: "queue" }, count: "waiting" },
  { text: "Listings", to: { screen: "listings" }, count: "marketReports" },
  { text: "Messages", to: { screen: "threads" }, count: "threads" },
  { text: "Scene reports", to: { screen: "scene-reports" }, count: "sceneReports" },
];
const SETTINGS: { text: string; to: Route }[] = [
  { text: "Market", to: { screen: "market-settings" } },
  { text: "Pricing", to: { screen: "pricing" } },
  { text: "App", to: { screen: "app" } },
  { text: "Detectors", to: { screen: "detectors" } },
];

function Shell() {
  const route = useRoute();
  const { counts, problem } = useCounts(route.screen);
  const link = (text: string, to: Route, n?: number) => (
    <a key={text} href={routeHash(to)} className={`px-2 py-1 rounded no-underline whitespace-nowrap ${route.screen === to.screen ? "bg-orange-200 font-semibold" : ""}`}>
      {text}
      {n ? ` (${n})` : ""}
    </a>
  );
  return (
    <div className="max-w-3xl mx-auto p-4">
      <nav className="flex flex-wrap gap-1 text-sm mb-4">
        {NAV.map((n) => link(n.text, n.to, n.count && counts ? counts[n.count] : undefined))}
        <span className="px-2 py-1 text-stone-500">Settings:</span>
        {SETTINGS.map((n) => link(n.text, n.to))}
        <span className="grow" />
        <Button onClick={() => signOut(auth)}>Sign out</Button>
      </nav>
      {route.screen === "home" ? (
        <Home counts={counts} problem={problem} />
      ) : route.screen === "queue" ? (
        <Queue />
      ) : route.screen === "submission" && route.id ? (
        <Submission key={route.id} id={route.id} />
      ) : route.screen === "listings" ? (
        <Listings id={route.id} />
      ) : route.screen === "market-settings" ? (
        <MarketSettings />
      ) : route.screen === "pricing" ? (
        <Pricing />
      ) : route.screen === "app" ? (
        <AppConfig />
      ) : route.screen === "detectors" ? (
        <Detectors />
      ) : route.screen === "threads" ? (
        <Threads />
      ) : route.screen === "scene-reports" ? (
        <SceneReports />
      ) : route.screen === "thread" && route.id ? (
        <Thread key={route.id} id={route.id} />
      ) : (
        <p>This screen isn't built yet.</p>
      )}
    </div>
  );
}

export function App() {
  const who = useWho();
  if (who.state === "loading") return <p className="p-4">Loading…</p>;
  if (who.state === "out") return <SignIn first={who.problem} />;
  if (who.state === "plain")
    return (
      <main className="p-4 max-w-sm mx-auto">
        <p className="font-semibold mb-3">This account can't use this site.</p>
        <Button onClick={() => signOut(auth)}>Sign out</Button>
      </main>
    );
  return <Shell />;
}
