export type Screen = "home" | "queue" | "submission" | "listings" | "market-settings" | "threads" | "thread" | "scene-reports" | "pricing" | "app" | "detectors";
export type Route = { screen: Screen; id?: string };

const SCREENS: Screen[] = ["home", "queue", "submission", "listings", "market-settings", "threads", "thread", "scene-reports", "pricing", "app", "detectors"];

export function parseRoute(hash: string): Route {
  const [screen, ...rest] = hash.replace(/^#\/?/, "").split("/");
  if (!SCREENS.includes(screen as Screen)) return { screen: "home" };
  const id = rest.join("/");
  if (!id) return { screen: screen as Screen };
  try {
    return { screen: screen as Screen, id: decodeURIComponent(id) };
  } catch {
    return { screen: "home" };
  }
}

export function routeHash(route: Route): string {
  return `#/${route.screen}${route.id ? `/${encodeURIComponent(route.id)}` : ""}`;
}
