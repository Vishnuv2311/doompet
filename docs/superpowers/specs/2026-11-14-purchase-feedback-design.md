# After a purchase: the sheet says it (design)

Owner's pick A, 2026-11-14, from the options page `.agent/purchase-feedback/site` (Appllama references in
`.agent/purchase-feedback/research/img`).

## Why

The owner bought 5 credits on the Pixel and saw nothing until the app restarted. A purchase with no visible result
reads as lost money. What the Pixel showed on 2026-11-14 (debug build, licence tester, from Settings):

- **The wait is silent.** With a cold `redeemPurchase` (4 s start, then about 9 s more to check with Play and grant),
  the credits arrived 13 s after Play closed. For those 13 s the sheet looked exactly as before the purchase. Warm, it
  took about 2 s.
- **The result is small.** It's one plain line at the bottom, "Added 5 credits", plus the number changing inside the
  grey sentence. With the sheet closed, it's a pill that stays about 4 s.
- **From Make and Fix it vanishes.** `ShopSheet` closes itself as soon as the balance covers the price
  (`shouldClose`), and its `onDispose` calls `dismissMessage()`, so the line goes with it.
- The refused test purchase's "Paid…" line was most likely lost the same way: a long silent wait, then a small line
  or a short pill.

## Approaches considered

- **A. The sheet says it (picked).** Same sheet: the balance rolls up with "+5", the bought pack gets a tick, and one
  button goes on. The result shows where the person is looking, with no new screen and no extra tap.
- B. The pet says it: the sheet goes, and the pet hops with "5 credits added!". Rejected: the pet exists to make
  people feel bad about scrolling, and cheering a payment muddles that.
- C. A full-screen moment with confetti, +5 and Continue. Rejected as too loud for ₹149.

## What the person sees

1. **Tap a price.** Google Play's sheet opens, as today.
2. **Adding.** Back in DoomPet, while the server adds the credits:
   - the tapped pack's price button shows a spinner;
   - the other prices can't be tapped;
   - the line under the packs says "Adding your credits…".
3. **Added.**
   - The title becomes the balance, rolling from the old number to the new one (`RollingNumber`), e.g. 9 → 14, with a
     small "+5" chip.
   - The bought pack's price button becomes a tick.
   - The line says "Added 5 credits" (the existing string).
   - One confirm haptic, because something happened.
   - A full-width button appears under the packs:
     - From Settings it says **Done** and closes the sheet.
     - From Make or Fix, when the balance now covers the price, it says what that screen's own button
       says, such as **Make scene · 2 credits** or **Remake 3 frames · 2 credits**. It closes the sheet and starts the job. The price is on the button, as the rule for
       paid buttons asks. Swiping the sheet away starts nothing.
     - From Make or Fix when the balance still falls short, the title goes back to "You need 12, you have 10", the
       packs stay buyable, and the button says Done.
4. **Not added yet.** If the server can't add the credits yet: "Paid. Credits on the way." This replaces "Paid. Your
   credits arrive next time you open DoomPet." because the app already retries after 5 s, 20 s and 60 s and on return.
   When a retry works, step 3 follows in the sheet if it's open, or as the existing pill if it isn't.
5. **Pending and failed** payments read and behave as today.

The sheet no longer closes itself when the balance covers the price. Only Done, the Make/Fix button, a swipe or Back
closes it.

## Parts

- `Shop`:
  - a new `ShopNote.Adding(productId)`, set only by Play's purchase listener for a PURCHASED item, before the redeem.
    A start or return redeem never sets it, so no pill says "Adding…" on launch.
  - `ShopNote.Added` carries the `productId` too, so the sheet knows which pack to tick.
- `ShopCopy`:
  - `shouldClose` goes;
  - a pure function decides the sheet's phase (packs, adding, added) and the button (Done, or go with its price) from
    `need`, `have` and the note. JVM-tested, like the rest of `ShopCopy`.
- `ShopSheet`:
  - takes an optional `go: ShopGo(label, onGo)` from `OurAiTab` and `RedoScreen`;
  - Settings passes none.
- `MainActivity`'s pill ignores `Adding`.
- Colours from `RcTheme`:
  - the tick uses `badge`;
  - the +5 chip uses `live`;
  - the button follows `NightButton`.
- With system animations off the number changes in place (`motionOn`).

## Not in scope

No new screen, no confetti, no pet, no sound. Server and prices unchanged. The 13 s cold wait could be cut on the
server later: keep one `redeemPurchase` instance warm, which costs money each month, or call Play without loading
`googleapis`. That is a separate decision.

## Builder notes

- "Adding your credits…" must hold up for 13 s: a cold server is the normal case for a purchase.
- If the sheet is closed while adding, the result still comes as the pill (today's behaviour, checked on the Pixel).
- Strings: "Adding your credits…" and "Paid. Credits on the way." go in `strings_shop.xml`. The go labels reuse
  Make's and Fix's own button words with the price.
- Verify on the Pixel: Settings, Make with too few credits (covered and still short), and Fix, each in light and dark.
