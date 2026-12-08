# Pricing settings

For whoever builds the admin portal. All of DoomPet's pricing lives in one Firestore document, `config/pricing`, in project `reality-check-36679`. The server reads it on every call and the app holds no copy, so a change applies at the next call, with no app release.

## Fields

| Field | Type | Meaning | Starting value |
|---|---|---|---|
| `creditsPerSheetFrame` | positive number | Credits per frame, Ultra Thinking off | 0.1 |
| `creditsPerFrame` | positive number | Credits per frame, Ultra Thinking on | 0.2 |
| `creditsPerRedoFrame` | positive number | Credits per frame, Fix frames | 0.2 |
| `freeFixFrames` | whole number, 0 or more | Frames the first fix of a sheet scene doesn't charge for | 3 |
| `freeSceneFrames` | whole number, 0 or more | Frames a new account's first scene doesn't charge for; 0 turns it off | 0 |
| `frameStops` | list of whole numbers, 4 to 300 | Frame counts Our AI offers | `[10, 20, 30]` |
| `defaultFrames` | one of `frameStops` | The count picked at first | 20 |
| `packs` | map of Play product id to `{credits, offered}` | Credits a pack gives, and whether the shop shows it | see below |
| `waitMinutes` | map of frame count to [fewest, most] whole minutes | How long a job usually takes, shown while it runs. A count with no entry uses the next larger one; none at all shows no time | `{"10": [2, 6], "20": [5, 15], "30": [20, 45]}` |

Starting `packs`:

```json
{
  "credits_5": { "credits": 5, "offered": true },
  "credits_15": { "credits": 15, "offered": true },
  "credits_40": { "credits": 40, "offered": true }
}
```

`waitMinutes` keys are frame counts (4 to 300) written as strings, since Firestore map keys are strings. Each value is two whole numbers, fewest first, the fewest at least 1.

`ourAiOptions` sends the app `frameStops`, `defaultFrames`, the offered packs, `freeFixFrames` (so Fix frames can say a fix is free), `freeSceneFrames` (so Make can offer the free first scene, and start at the most frames it covers) and `waitMinutes`. It never sends a rate: a price only comes from a quote.

## How a price is worked out

`credits = ceil(frames x rate)`, and at least 1. Credits are whole numbers, so at the starting rates 10, 20 and 30 frames cost 1, 2 and 3 credits with Ultra Thinking off, and 2, 4 and 6 with it on.

A fix of a sheet scene first takes off its free frames. If none are left to pay for, it costs 0. Otherwise it's `ceil(remaining frames x creditsPerRedoFrame)`. A scene gets one free fix, and using it for fewer frames than `freeFixFrames` still spends it.

An account's first scene works the same way with `freeSceneFrames`: its first frames are free, the rest are paid at the scene's rate, and a scene with none left to pay for costs 0. The server keeps the job that used it on the account (`users/{uid}.freeSceneJob`); a refund of that job (a technical failure, or a refusal before any picture was paid for) gives it back. Setting `freeSceneFrames` to 0 stops new free scenes at once.

If a rate changes while a user is looking at the old price, their next tap is refused with the new price, and they're charged nothing until they accept it.

## If a value is bad or missing

The portal should refuse bad values before saving, but the server survives them:

| Value | What happens |
|---|---|
| A rate | That method can't be bought; the app shows it can't get the price |
| `frameStops` | Our AI offers no frame counts, so Make stays disabled |
| `defaultFrames` | The first stop is picked |
| `freeFixFrames` | No free fix |
| `freeSceneFrames` | No free first scene |
| `waitMinutes` | No time is shown. A bad entry is dropped and the others stay |
| A pack | That pack is ignored |
| `packs` | The shop offers nothing |

## Rules for packs

- **Never delete a pack that has ever been sold.** Set `offered` to false. A purchase is granted by looking its product up here, so a deleted pack leaves a paid purchase ungranted until the pack is back.
- A pack's real money price and its product id are made in Play Console. The portal can't change them. Only a product that exists in Play Console will show in the shop.

## Access

`firebase/firestore.rules` keeps `config` closed to the app. The admin website reaches `config` through the `admin` function (`functions/src/admin*.ts`), which checks the `admin` claim on every call and writes with the Admin SDK. The rules are unchanged: don't open `config` to signed-in users, since a user could then set their own prices.

## What isn't here

The picture budget and ceiling are in server code (`functions/src/sheetPlan.ts`). They limit what a job can spend, not what a user pays.
