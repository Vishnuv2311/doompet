// Headless check of the admin site against the dev server and the seeded emulators. One section per screen; each runs
// seed.mjs first, signs in on a fresh page, and fails on the first wrong check, console error or page error.
//
//   (start the emulators and `npm run dev` first)
//   ADMIN_URL=http://127.0.0.1:5195 FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099 \
//   FIREBASE_STORAGE_EMULATOR_HOST=127.0.0.1:9199 npm run smoke
import { spawnSync } from "node:child_process";
import { createRequire } from "node:module";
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
// Emulator-only Admin SDK, to change data behind the page's back
const admin = () => {
  Object.assign(process.env, seedEnv);
  const require = createRequire(join(here, "../../functions/package.json"));
  const { initializeApp, getApps } = require("firebase-admin/app");
  const { getFirestore, FieldValue } = require("firebase-admin/firestore");
  const app = getApps().find((a) => a.name === "smoke") ?? initializeApp({ projectId: "demo-doompet" }, "smoke");
  return { db: getFirestore(app), FieldValue };
};
const deleteDoc = async (path) => {
  await admin().db.doc(path).delete();
};
const deleteField = async (path, field) => {
  const { db, FieldValue } = admin();
  await db.doc(path).update({ [field]: FieldValue.delete() });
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

      // The seed flags f001.webp, the pack's second frame: the ring and the words land on frame 2
      await page.goto(`${URL_}/#/submission/${ID(1)}`);
      await page.locator("[data-flagged]").first().waitFor();
      const ringed = await page.locator("[data-flagged]").evaluateAll((els) => els.map((e) => e.getAttribute("data-frame")));
      check(ringed.length === 1 && ringed[0] === "2", "the flagged frame's ring is on frame 2");
      check((await page.getByText("Frame 2 was flagged.").count()) === 1, "the screening says Frame 2 was flagged");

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
  // Before listings: removing a listing there deletes its files from a trigger that can land after the next seed
  {
    name: "shelves that don't load",
    // The market settings call is cut on purpose until Try again
    allow: [/^console: Failed to load resource: net::ERR_FAILED/],
    async run(page) {
      let cut = true;
      await page.route("**/admin", (r) => (cut && (r.request().postData() ?? "").includes("getMarketConfig") ? r.abort() : r.fallback()));
      const boxes = page.locator("fieldset input[type=checkbox]");

      await page.goto(`${URL_}/#/listings/listing-wet-cat`);
      await page.getByText("Couldn't load the shelves.").waitFor();
      check((await boxes.count()) === 1 && (await boxes.first().isDisabled()), "the listing's shelf is shown, and its box is off");
      const shelves = await page.locator("fieldset").innerText();
      check(shelves.includes("animals") && !shelves.includes("not a shelf any more"), "a shelf that didn't load is never called gone");
      check(await page.getByRole("button", { name: "Save", exact: true }).isDisabled(), "Save is off until the shelves load");

      await page.goto(`${URL_}/#/submission/${ID(2)}`);
      await page.getByText("Couldn't load the shelves.").waitFor();
      check((await boxes.count()) === 0, "a submission on no shelf shows no boxes while they can't load");
      await page.waitForFunction(() => [...document.querySelectorAll("button")].some((b) => b.textContent === "Approve" && !b.disabled), null, { timeout: 15000 });
      check(true, "Approve stays possible (it sends no shelves)");

      cut = false;
      await page.getByRole("button", { name: "Try again" }).click();
      await page.getByText("Animals").waitFor();
      check((await page.getByText("Couldn't load the shelves.").count()) === 0, "Try again loads them");
      check((await boxes.count()) === 2 && !(await boxes.first().isDisabled()), "and the boxes can be used");
    },
  },
  {
    name: "listings",
    async run(page) {
      await page.goto(`${URL_}/#/listings`);
      await rows(page).first().waitFor();
      check((await rows(page).count()) === 2, "Listings shows 2 live");
      const wet = page.locator('[data-row="listing-wet-cat"]');
      check((await wet.innerText()).includes("3 reports"), "the reported one carries its report mark");
      await page.getByRole("tab", { name: "Reported" }).click();
      await page.locator("[data-tally]").waitFor();
      check((await page.locator("[data-tally]").innerText()) === "1 sexual, 1 other", "the Reported tab shows the tally");
      check((await page.locator("[data-anon]").innerText()).includes("1 other"), "signed-out reports are shown apart");

      await page.goto(`${URL_}/#/listings/listing-wet-cat`);
      await page.locator("canvas").waitFor();
      check(true, "the listing panel opens its player");
      await page.getByLabel("Rank").fill("7");
      await page.getByRole("button", { name: "Save", exact: true }).click();
      await page.getByText("Saved.").waitFor();
      check((await page.locator("canvas").count()) === 1 && (await page.getByText("Opening the scene…").count()) === 0, "saving a rank keeps the player");
      await page.getByRole("button", { name: "Remove from the market" }).click();
      const box = page.getByRole("alertdialog");
      check((await box.innerText()).includes("Its files are deleted now and can't be brought back. Copies people already installed keep working."), "removing asks first");
      await box.getByRole("button", { name: "Remove Wet Kitten" }).click();
      await page.waitForURL((u) => u.hash === "#/listings");
      await rows(page).first().waitFor();
      check((await rows(page).count()) === 1, "after removing, 1 is live");
      await page.getByRole("tab", { name: "Removed" }).click();
      await page.locator('[data-list="removed"] > li').first().waitFor();
      check((await page.locator('[data-list="removed"] > li').count()) === 1, "and 1 is removed");
    },
  },
  {
    name: "market settings",
    // The stale save is refused with 409 on purpose
    allow: [/^409 .*\/admin$/, /^console: Failed to load resource: the server responded with a status of 409/],
    async run(page) {
      await page.goto(`${URL_}/#/market-settings`);
      await page.getByLabel("New shelf").fill("Vehicles");
      await page.getByRole("button", { name: "Add shelf" }).click();
      check((await page.getByLabel("Id of vehicles").inputValue()) === "vehicles", "a new shelf takes its id from its name");
      await page.getByRole("button", { name: "Save", exact: true }).click();
      await page.getByText("Saved.").waitFor();
      await page.reload();
      await page.getByLabel("Name of vehicles").waitFor();
      check((await page.getByLabel("Name of vehicles").inputValue()) === "Vehicles", "after a reload the shelf is still there");
      check(await page.getByLabel("Id of vehicles").evaluate((e) => e.readOnly), "a saved shelf's id is read-only");
      check((await page.locator("[data-shelf]").count()) === 3, "3 shelves in all");

      // A shelf with a live scene asks first
      await page.locator('[data-shelf="animals"]').getByRole("button", { name: "Remove", exact: true }).click();
      check((await page.getByRole("alertdialog").innerText()).includes('More scenes'), "removing a used shelf says where its scenes go");
      await page.getByRole("button", { name: "Cancel" }).click();

      // A stale tab is refused
      const other = await page.context().newPage();
      await other.goto(`${URL_}/#/market-settings`);
      await other.getByLabel("Most per day").fill("11");
      await other.getByRole("button", { name: "Save", exact: true }).click();
      await other.getByText("Saved.").waitFor();
      await other.close();
      await page.getByLabel("Most per day").fill("12");
      await page.getByRole("button", { name: "Save", exact: true }).click();
      await page.getByText("Changed somewhere else. Reload and try again.").waitFor();
      check((await page.getByRole("button", { name: "Reload" }).count()) === 1, "a stale save offers Reload");
      await page.getByRole("button", { name: "Reload" }).click();
      await page.waitForFunction(() => document.querySelector('input[aria-label="Most per day"]')?.value === "11");
      check(true, "Reload brings the newer value");

      // Raising the rules version asks first
      await page.getByLabel("Rules version").fill("2");
      await page.getByRole("button", { name: "Save", exact: true }).click();
      check((await page.getByRole("alertdialog").innerText()).includes("Only raise this to a rules version that a released app shows. Older apps can't join until they update."), "raising the rules version asks first");
      await page.getByRole("button", { name: "Cancel" }).click();
    },
  },
  {
    name: "scene reports",
    // Marking a report that was cleaned up answers 404 on purpose
    allow: [/^404 .*\/admin$/, /^console: Failed to load resource: the server responded with a status of 404/],
    async run(page) {
      await page.goto(`${URL_}/#/scene-reports`);
      await rows(page).first().waitFor();
      check((await rows(page).count()) === 2, "2 reports to review");
      check((await page.getByText("Reports change nothing by themselves. A report goes 30 days after the last one.").count()) === 1, "the top line shows");

      const gone = page.locator('[data-row="job-gone"]');
      check((await gone.innerText()).includes("This scene was already deleted (scenes go after 30 days)."), "the report without a job says it was deleted");
      const withJob = page.locator(`[data-row="${ID(9)}"]`);
      check((await withJob.innerText()).includes("A snowman in the sun"), "the other shows the scene's words");
      // The seed marked it reviewed at 1 report; a second came after, so it is back with how many are new
      check((await withJob.locator("[data-new-since]").innerText()) === "1 new report since you reviewed it", "a report reported again after review is back, saying 1 is new");

      await withJob.getByRole("button", { name: "Open" }).click();
      await page.locator("canvas").waitFor();
      check(true, "opening a report plays its scene");

      await gone.getByRole("button", { name: "Open" }).click();
      await gone.getByRole("button", { name: "Mark reviewed" }).click();
      await page.waitForFunction(() => document.querySelectorAll("[data-list] > li").length === 1);
      check((await rows(page).count()) === 1, "marking one leaves 1 to review");

      await page.getByRole("tab", { name: "Reviewed" }).click();
      await page.locator('[data-list="reviewed"] > li').first().waitFor();
      check((await page.locator('[data-list="reviewed"] > li').count()) === 1, "it is under Reviewed");

      await page.getByRole("link", { name: /^Home/ }).click();
      await page.waitForFunction(() => document.querySelector('[data-count="sceneReports"]')?.textContent?.startsWith("1"));
      check(true, "Home's count says 1");

      // A report cleaned up while the page is open: marking it says so at the top, since its row leaves the list
      await page.getByRole("link", { name: /^Scene reports/ }).click();
      await withJob.getByRole("button", { name: "Open" }).click();
      await deleteDoc(`sceneReports/${ID(9)}`);
      await withJob.getByRole("button", { name: "Mark reviewed" }).click();
      await page.getByText("This report was cleaned up.").waitFor();
      await withJob.waitFor({ state: "detached", timeout: 5000 }); // the list reloads after the message appears
      check((await withJob.count()) === 0, "the cleaned-up report leaves the list");
      check((await page.getByText("This report was cleaned up.").count()) === 1, "and the message is shown at the top");
    },
  },
  {
    name: "messages",
    async run(page) {
      let dialogs = 0;
      page.on("dialog", (d) => { dialogs++; d.dismiss(); });
      await page.goto(`${URL_}/#/threads`);
      await rows(page).first().waitFor();
      check((await rows(page).count()) === 1, "Messages shows 1 new");
      await page.getByRole("link", { name: "Bug" }).click();
      await page.locator("[data-bubble]").first().waitFor();
      const bubbles = page.locator("[data-bubble]");
      check((await bubbles.nth(2).innerText()) === "<b>bold</b> <script>alert(1)</script>", "the message shows its text literally");
      check((await page.locator("[data-bubble] b, [data-bubble] script").count()) === 0, "no b or script element inside a bubble");
      check(dialogs === 0, "no dialog opened");
      check((await page.getByText("No notification will ring. They'll see it when they open the chat.").count()) === 1, "no-push line shows");
      check((await page.getByText(/new$/).count()) === 1, "opening it left it new");

      await page.getByLabel("Your reply").fill("Thanks");
      await page.getByRole("button", { name: "Send", exact: true }).click();
      await page.waitForFunction(() => document.querySelectorAll("[data-bubble]").length === 4);
      check((await bubbles.last().innerText()) === "Thanks", "the reply is the last bubble");
      check((await page.getByLabel("Your reply").inputValue()) === "", "the box is empty after sending");

      await page.goto(`${URL_}/#/threads`);
      await page.getByRole("tab", { name: /^Read/ }).click();
      await page.locator('[data-list="read"] > li').first().waitFor();
      check((await page.locator('[data-list="read"] > li').count()) === 1, "the thread is under Read");
    },
  },
  {
    name: "pricing with a field missing",
    async run(page) {
      // Older documents have no waitMinutes: the screen opens anyway, with no wait rows
      await deleteField("config/pricing", "waitMinutes");
      await page.goto(`${URL_}/#/pricing`);
      await page.locator('[data-table="prices"] tbody tr').first().waitFor();
      check((await page.getByLabel("Frame counts").inputValue()) === "10, 20, 30", "a document without wait times opens, with the rest as stored");
      check((await page.getByLabel("Wait frames 1").count()) === 0, "and no wait rows");
      check(await page.getByRole("button", { name: "Save", exact: true }).isDisabled(), "Save is off with nothing changed");
      await page.getByLabel("Free fix frames").fill("4");
      await page.getByRole("button", { name: "Save", exact: true }).click();
      const box = page.getByRole("alertdialog", { name: "What changes for people" });
      await box.waitFor();
      check((await box.innerText()).includes("Free fix: 3 → 4 frames"), "the confirmation compares against what was stored");
      check(!(await box.innerText()).includes("frames are offered"), "and lists no stored price as new");
    },
  },
  {
    name: "pricing",
    async run(page) {
      const column = (n) => page.locator(`[data-table="prices"] tbody tr td:nth-child(${n})`).allInnerTexts();
      await page.goto(`${URL_}/#/pricing`);
      await page.locator('[data-table="prices"] tbody tr').first().waitFor();
      check((await column(2)).join(",") === "1,2,3", "Ultra Thinking off costs 1, 2, 3");
      check((await column(3)).join(",") === "2,4,6", "Ultra Thinking on costs 2, 4, 6");
      check(await page.getByRole("button", { name: "Save", exact: true }).isDisabled(), "Save is disabled with nothing changed");
      check((await page.locator('[data-pack="credits_5"] input[type=text], [data-pack="credits_5"] input[aria-label^="Product id"]').count()) === 0, "an existing pack's id can't be typed over");
      check((await page.locator('[data-pack="credits_5"]').getByRole("button", { name: "Remove" }).count()) === 0, "an existing pack has no Remove");

      await page.getByLabel("Credits per frame, Ultra Thinking off").fill("0.15");
      await page.waitForFunction(() => document.querySelector('[data-table="prices"] tbody tr:nth-child(2) td:nth-child(2)')?.textContent === "3");
      check((await column(2)).join(",") === "2,3,5", "the table follows the edit");
      await page.getByRole("button", { name: "Save", exact: true }).click();
      await page.getByRole("alertdialog", { name: "What changes for people" }).waitFor();
      check((await page.getByText("20 frames: 2 → 3 credits (Ultra Thinking off)").count()) === 1, "the change is shown before saving: 20 frames: 2 → 3 credits");
      await page.getByRole("button", { name: "Change the prices" }).click();
      await page.getByText("Saved.").waitFor();

      await page.reload();
      await page.getByLabel("Credits per frame, Ultra Thinking off").waitFor();
      check((await page.getByLabel("Credits per frame, Ultra Thinking off").inputValue()) === "0.15", "after a reload the rate is 0.15");

      // Only the fix rate changes: the confirmation still names it, and doesn't say nothing changes
      await page.getByLabel("Credits per frame, Fix frames").fill("0.3");
      await page.getByRole("button", { name: "Save", exact: true }).click();
      await page.getByRole("alertdialog", { name: "What changes for people" }).waitFor();
      check((await page.getByText("Fixing frames: 0.2 → 0.3 credits a frame").count()) === 1, "changing only the fix rate shows it in the confirmation");
      check((await page.getByText("No price changes.").count()) === 0, "and it doesn't say no price changes");
      await page.getByRole("button", { name: "Cancel" }).click();
      await page.getByLabel("Credits per frame, Fix frames").fill("0.2");

      // A pack: new ones can be removed before saving
      await page.getByRole("button", { name: "Add pack" }).click();
      check((await page.getByText("The product id from Play Console").count()) === 1, "a new pack shows the product id hint");
      await page.getByRole("button", { name: "Remove" }).last().click();
      check((await page.locator("[data-pack]").count()) === 3, "a new pack can be removed before saving");
    },
  },
  {
    name: "app",
    async run(page) {
      const min = page.getByLabel("Lowest allowed version", { exact: true });
      const save = page.getByRole("button", { name: "Save", exact: true });
      await page.goto(`${URL_}/#/app`);
      await min.waitFor();
      check((await min.inputValue()) === "0", "the floor starts at 0");
      check(await save.isDisabled(), "Save is disabled with nothing changed");
      check((await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)) === true, "the page fits 360 px");

      await page.getByLabel("Code address", { exact: true }).fill("http://github.com/a/b");
      check((await page.getByText("Start with https://github.com/").count()) === 1, "a wrong address is explained under its box");
      check(await save.isDisabled(), "Save is disabled for a wrong address");
      await page.getByLabel("Code address", { exact: true }).fill("");

      await min.fill("7");
      await save.click();
      const dialog = page.getByRole("alertdialog", { name: "Lock out older apps" });
      await dialog.waitFor();
      check((await dialog.getByText("Apps below this show only an Update button. Raise it only after the newer version is live on Play for everyone.").count()) === 1, "the warning is repeated");
      const lock = dialog.getByRole("button", { name: "Lock out older apps" });
      check(await lock.isDisabled(), "the lock button waits for the number");
      await page.getByLabel("Type the version number").fill("8");
      check(await lock.isDisabled(), "a different number does not unlock it");
      await page.getByLabel("Type the version number").fill("7");
      await lock.click();
      await page.getByText("Saved.").waitFor();

      await page.reload();
      await min.waitFor();
      check((await min.inputValue()) === "7", "after a reload the floor is 7");

      await min.fill("3");
      await page.getByLabel("Nudge below version", { exact: true }).fill("9");
      await save.click();
      await page.getByText("Saved.").waitFor();
      check((await page.getByRole("alertdialog").count()) === 0, "lowering the floor asks for no typing");
      await page.reload();
      await min.waitFor();
      check((await min.inputValue()) === "3" && (await page.getByLabel("Nudge below version", { exact: true }).inputValue()) === "9", "after a reload the floor is 3 and the nudge 9");
    },
  },
  {
    name: "detectors",
    async run(page) {
      const pager = page.getByLabel("Instagram Reel pager (view id)", { exact: true });
      const reelBy = page.getByLabel("Instagram How a reel describes itself", { exact: true });
      const save = page.getByRole("button", { name: "Save", exact: true });
      await page.goto(`${URL_}/#/detectors`);
      await pager.waitFor();
      check((await pager.inputValue()) === "new_pager\nclips_viewer_view_pager", "the saved ids are in the box, one per line");
      check((await page.getByLabel("Instagram Video container (view id)", { exact: true }).getAttribute("placeholder")) === "clips_video_container", "an empty box shows the built-in value");
      check((await page.getByText("These are added to the built-in languages.").count()) === 1, "Facebook says its labels are added");
      check(await save.isDisabled(), "Save is disabled with nothing changed");
      check((await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)) === true, "the page fits 360 px");

      await pager.fill("has space");
      await page.getByText(/needs 1 to 4 view ids/).first().waitFor();
      check((await page.locator('[data-app="instagram"] [role="alert"]').count()) === 1, "the problem is under the Instagram box");
      check(await save.isDisabled(), "Save is disabled while a box has a problem");

      await pager.fill("a\nb");
      await reelBy.fill("Reel by \nReel de ");
      await page.waitForFunction(() => document.querySelectorAll('[role="alert"]').length === 0);
      await save.click();
      await page.getByRole("alertdialog", { name: "Send to every phone" }).waitFor();
      await page.getByRole("button", { name: "Save detectors" }).click();
      await page.getByText("Saved.").waitFor();

      await page.reload();
      await reelBy.waitFor();
      check((await reelBy.inputValue()) === "Reel by \nReel de ", "a label keeps the space at its end after a reload");
      check((await pager.inputValue()) === "a\nb", "the ids were saved");
      check((await page.getByLabel("Facebook Reel viewer description", { exact: true }).inputValue()) === "Reels tab details", "Facebook was kept");

      // Emptying an app's boxes takes it out of the document
      await page.getByLabel("Facebook Reel viewer description", { exact: true }).fill("");
      await page.getByLabel("Facebook Author button", { exact: true }).fill("");
      await save.click();
      await page.getByRole("alertdialog", { name: "Send to every phone" }).waitFor();
      check((await page.locator('[data-summary="builtin"]').innerText()).includes("Facebook"), "the confirmation says Facebook goes back to built-in values");
      await page.getByRole("button", { name: "Save detectors" }).click();
      await page.getByText("Saved.").waitFor();
      await page.reload();
      await pager.waitFor();
      check((await page.getByLabel("Facebook Author button", { exact: true }).inputValue()) === "", "Facebook is empty again, so the app uses its built-in languages");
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
      const wrong = errors.filter((e) => !(s.allow ?? []).some((a) => a.test(e)));
      check(wrong.length === 0, `no console or page errors${wrong.length ? ` (${wrong.join(" | ")})` : ""}`);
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
