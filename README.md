# DoomPet

A small pet sits on top of your reels and takes a hit for every reel you scroll. Stay under your daily limit and it's fine. Reach it and your pet is done for the day. At midnight it's back.

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/01_hook.png" alt="A crying baby on top of a reel, with the count 15" width="300">

**[Get it on Google Play](https://play.google.com/store/apps/details?id=dev.vishnuv.realitycheck)** · [doompet.app](https://doompet.app/) · [Privacy](https://doompet.app/privacy)

Free, with no ads. For Android.

## How it works

1. Pick a pet.
2. Set a daily limit.
3. Open your feed. Your pet sits on top and counts every reel. At midnight it's fresh again.

## Screens

<table>
  <tr>
    <td><img src="docs/screens/home.png" alt="Home: the pet and today's count" width="180"></td>
    <td><img src="docs/screens/reel.png" alt="The pet on top of a reel, taking a hit" width="180"></td>
    <td><img src="docs/screens/scenes.png" alt="The list of pets" width="180"></td>
    <td><img src="docs/screens/market.png" alt="The market of scenes" width="180"></td>
  </tr>
  <tr>
    <td align="center">Today</td>
    <td align="center">On top of a reel</td>
    <td align="center">Pick a pet</td>
    <td align="center">The market</td>
  </tr>
  <tr>
    <td><img src="docs/screens/make.png" alt="Making a scene from a few words" width="180"></td>
    <td><img src="docs/screens/block.png" alt="A stop screen when an app's time is up" width="180"></td>
    <td><img src="docs/screens/record.png" alt="28 days of the pet's face" width="180"></td>
    <td></td>
  </tr>
  <tr>
    <td align="center">Make your own</td>
    <td align="center">Time's up</td>
    <td align="center">Your record</td>
    <td></td>
  </tr>
</table>

## What's in it

- **Pets.** A baby and mosquitoes, a kitten and water balloons, a duckling and a tiny phone, a puppy and bees, or a brain that goes darker with every swipe. They never die: at the limit the baby is very sick and the others aren't okay.
- **App limits.** Give any app a daily timer. When it runs out, the app closes until midnight, behind a stop screen you design with your own photo and words, like "Go study."
- **Your own scene.** Our AI makes one from a few words or a photo (uses credits). Your AI sends DoomPet's prompt to the AI app you already use (free). The market has scenes other people made, each checked by a person (free to use).
- **Your record.** Your pet's face for the last 28 days with each day's count, a home screen widget, a morning report, and a heads-up before your last reel.

## Works on

Instagram Reels, YouTube Shorts, Facebook Reels and Snapchat Spotlight.

Also built in, less tested: TikTok, TikTok Lite, Instagram Lite, Facebook Lite and YouTube Kids.

## What DoomPet can see

DoomPet uses Android's Accessibility service, which you turn on yourself. To count a reel it reads a few labels on screen, like who posted it, and turns them into a code in memory. The labels are never saved or sent. It never reads what you type.

- **Stays on your phone:** reel counts, limits and scenes.
- **Leaves your phone:** crash reports and a few statistics, like which screens open and whether counting works in each reel app. None holds a reel count, a caption or your limit.
- **Only if you use it:** a scene made with Our AI sends your words and photo to the server that draws it.

The [privacy page](https://doompet.app/privacy) lists everything.

## Questions

**Can DoomPet see what I watch?**
No. To count a reel it reads a few labels on screen, like who posted it, and turns them into a code in memory. The labels are never saved or sent. Only the number of reels stays, on your phone.

**Which apps does it work on?**
Instagram Reels, YouTube Shorts, Facebook Reels and Snapchat Spotlight.

**What happens at my limit?**
Your pet is done for the day: very sick or not okay, never gone. Nothing is blocked unless you set an app limit. At midnight it's back.

**Does it cost anything?**
DoomPet is free, with no ads. Only Our AI scenes use credits, which you buy in the app.

**Is there an iPhone app?**
Not yet. It's coming.

## For developers

Everything is here: the Android app, the iPhone app, the server, the admin website and the tools that make the art.

- [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md): build it, test it, run your own copy.
- [CLAUDE.md](CLAUDE.md): how it all works and why.
- [CONTRIBUTING.md](CONTRIBUTING.md) and [SECURITY.md](SECURITY.md).
- [docs/scene-format/](docs/scene-format/): the `.doompet` scene file.

## Licence

Code: Apache License 2.0 ([LICENSE](LICENSE)). The pets, scenes, icon and store art: CC BY-NC 4.0 ([LICENSE-ASSETS](LICENSE-ASSETS)). The DoomPet name and icon aren't licensed ([NOTICE](NOTICE)). Fonts and libraries: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
