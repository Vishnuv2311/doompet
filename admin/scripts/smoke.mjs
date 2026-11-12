// Headless check of the admin site against the dev server and the seeded emulators. One section per screen; each runs
// seed.mjs first, signs in on a fresh page, and fails on the first wrong check, console error or page error.
//
//   (start the emulators and `npm run dev` first)
//   ADMIN_URL=http://127.0.0.1:5195 FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099 \
//   FIREBASE_STORAGE_EMULATOR_HOST=127.0.0.1:9199 npm run smoke
import { spawnSync } from "node:child_process";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { chromium } from "playwright-core";

const here = dirname(fileURLToPath(import.meta.url));
const URL_ = process.env.ADMIN_URL ?? "http://127.0.0.1:5195";
const seedEnv = {
  ...process.env,
  FIRESTORE_EMULATOR_HOST: process.env.FIRESTORE_EMULATOR_HOST ?? "127.0.0.1:8085",
  FIREBASE_AUTH_EMULATOR_HOST: process.env.FIREBASE_AUTH_EMULATOR_HOST ?? "127.0.0.1:9099",
  FIREBASE_STORAGE_EMULATOR_HOST: process.env.FIREBASE_STORAGE_EMULATOR_HOST ?? "127.0.0.1:9199",
};
const ID = (n) => `00000000-0000-4000-8000-${String(n).padStart(12, "0")}`;

const seed = () => {
  const r = spawnSync("node", [join(here, "seed.mjs")], { env: seedEnv, encoding: "utf8" });
  if (r.status !== 0) throw new Error(`seed failed: ${r.stdout}${r.stderr}`);
};

const check = (ok, what) => {
  if (!ok) throw new Error(`FAILED: ${what}`);
  console.log(`ok  ${what}`);
};

async function signIn(page) {
  await page.goto(URL_);
  await page.getByRole("button", { name: "Sign in as the test admin" }).click();
  await page.getByRole("navigation").waitFor();
}

const rows = (page) => page.locator("[data-list] > li");

const sections = [
  {
    name: "queue and review",
    async run(page) {
      await page.goto(`${URL_}/#/queue`);
      await rows(page).first().waitFor();
      check((await rows(page).count()) === 5, "the queue lists 5 rows");
      check((await rows(page).first().getAttribute("data-row")) === ID(1), "the flagged one is first");
      check((await rows(page).first().innerText()).includes("Flagged"), "the first row says Flagged");

      await page.goto(`${URL_}/#/submission/${ID(3)}`);
      await page.locator("canvas").waitFor();
      await page.waitForFunction(() => {
        const c = document.querySelector("canvas");
        const d = c?.getContext("2d")?.getImageData(0, 0, c.width, c.height).data;
        if (!d) return false;
        for (let i = 3; i < d.length; i += 4) if (d[i] > 0) return true;
        return false;
      }, null, { timeout: 15000 });
      check(true, "the clean scene's canvas has drawn something");
      await page.getByRole("button", { name: "Approve", exact: true }).click();
      await page.waitForURL((u) => !u.hash.includes(ID(3)));
      await page.goto(`${URL_}/#/queue`);
      await rows(page).first().waitFor();
      check((await rows(page).count()) === 4, "after approving, the queue lists 4");

      // Moving from a good scene to a broken one at once never leaves the good scene's player or Approve behind
      await page.goto(`${URL_}/#/submission/${ID(3)}`);
      await page.evaluate((h) => { location.hash = h; }, `#/submission/${ID(4)}`);
      await page.getByText("This file isn't a scene pack.").waitFor();
      await page.waitForTimeout(1500);
      check((await page.locator("canvas").count()) === 0, "a quick switch shows no other scene's player");
      check(await page.getByRole("button", { name: "Approve", exact: true }).isDisabled(), "a quick switch leaves Approve disabled");

      await page.goto(`${URL_}/#/submission/${ID(6)}`);
      await page.getByText("A picture in this scene can't be shown.").waitFor();
      check(await page.getByRole("button", { name: "Approve", exact: true }).isDisabled(), "a scene with undecodable pictures can't be approved");
      check((await page.getByRole("button", { name: "Refuse it as broken" }).count()) === 1, "it offers Refuse it as broken");
      await page.getByRole("button", { name: "Refuse it as broken" }).click();
      const garbledSheet = page.getByRole("dialog");
      check((await garbledSheet.getByLabel("Reason").inputValue()) === "broken", "its refuse sheet has Broken chosen");
      await garbledSheet.getByRole("button", { name: "Refuse", exact: true }).click();
      await page.waitForURL((u) => !u.hash.includes(ID(6)));
      await page.goto(`${URL_}/#/queue`);
      await rows(page).first().waitFor();
      check((await rows(page).count()) === 3, "after refusing the garbled one, the queue lists 3");

      await page.goto(`${URL_}/#/submission/${ID(4)}`);
      await page.getByText("This file isn't a scene pack.").waitFor();
      check(true, "the broken pack says it isn't a scene pack");
      check(await page.getByRole("button", { name: "Approve", exact: true }).isDisabled(), "Approve is disabled");
      await page.getByRole("button", { name: "Refuse it as broken" }).click();
      const sheet = page.getByRole("dialog");
      check((await sheet.getByLabel("Reason").inputValue()) === "broken", "the refuse sheet has Broken chosen");
      await sheet.getByRole("button", { name: "Refuse", exact: true }).click();
      await page.waitForURL((u) => !u.hash.includes(ID(4)));
      await page.goto(`${URL_}/#/queue`);
      await rows(page).first().waitFor();
      check((await rows(page).count()) === 2, "after refusing, the queue lists 2");

      await page.getByRole("tab", { name: "Refused" }).click();
      await page.getByText("Reason: Broken").first().waitFor();
      check(true, "the Refused tab shows the reason's label");

      await page.getByRole("tab", { name: "Couldn't publish" }).click();
      await page.getByText("Stuck Fox").waitFor();
      check(true, "the Couldn't publish tab lists the stuck scene");
    },
  },
];

const browser = await chromium.launch({ channel: "chrome", headless: true });
let failed = false;
try {
  for (const s of sections) {
    console.log(`-- ${s.name}`);
    seed();
    const context = await browser.newContext({ viewport: { width: 360, height: 800 } });
    const page = await context.newPage();
    const errors = [];
    page.on("console", (m) => m.type() === "error" && errors.push(`console: ${m.text()}`));
    // The dev server has no favicon (the hosted site's rewrite answers it); that 404 is not the site's
    await page.route("**/favicon.ico", (r) => r.fulfill({ status: 204 }));
    page.on("response", (r) => r.status() >= 400 && errors.push(`${r.status()} ${r.url()}`));
    page.on("pageerror", (e) => errors.push(`page: ${e.message}`));
    try {
      await signIn(page);
      await s.run(page);
      check(errors.length === 0, `no console or page errors${errors.length ? ` (${errors.join(" | ")})` : ""}`);
    } finally {
      await context.close();
    }
  }
} catch (e) {
  failed = true;
  console.log(String(e.message ?? e));
} finally {
  await browser.close();
}
process.exit(failed ? 1 : 0);
