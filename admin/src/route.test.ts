import { expect, test } from "vitest";
import { parseRoute, routeHash } from "./route";

test("routes round-trip and junk goes home", () => {
  expect(parseRoute("#/submission/abc")).toEqual({ screen: "submission", id: "abc" });
  expect(parseRoute(routeHash({ screen: "thread", id: "t1" }))).toEqual({ screen: "thread", id: "t1" });
  expect(parseRoute("#/nope")).toEqual({ screen: "home" });
  expect(parseRoute("")).toEqual({ screen: "home" });
});
