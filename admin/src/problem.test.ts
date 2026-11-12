import { expect, test } from "vitest";
import { OFFLINE, Problem, problemOf } from "./problem";

const err = (code: string, message: string) => Object.assign(new Error(message), { code });

test("a server sentence passes through for the codes that carry one", () => {
  for (const code of ["invalid-argument", "failed-precondition", "not-found", "aborted"]) {
    const p = problemOf(err(`functions/${code}`, "No longer waiting"));
    expect([p.message, p.code]).toEqual(["No longer waiting", code]);
  }
});

test("offline says the server can't be reached", () => {
  expect(problemOf(err("functions/internal", "internal"), false).message).toBe(OFFLINE);
  expect(problemOf(err("functions/unavailable", "x"), true).message).toBe(OFFLINE);
  expect(problemOf(err("functions/deadline-exceeded", "x"), true).message).toBe(OFFLINE);
  expect(OFFLINE).toBe("Can't reach the server.");
});

test("an unknown code gets the generic sentence, and server text is hidden", () => {
  expect(problemOf(err("functions/internal", "stack trace here"), true).message).toBe("Something went wrong. Try again.");
  expect(problemOf(new Error("weird"), true).message).toBe("Something went wrong. Try again.");
  expect(problemOf(err("functions/permission-denied", "secret")).message).toBe("This account can't do that.");
});

test("a Problem passes through untouched", () => {
  const p = new Problem("x", "c");
  expect(problemOf(p)).toBe(p);
});
