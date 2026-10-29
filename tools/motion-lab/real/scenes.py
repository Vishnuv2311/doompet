# Recipes for the lab's test prompts, in the shape the lab asks Claude for. Writes scenes/<id>.json
import json, pathlib
def scene(id, label, desc, **r):
    base = {"story": {}, "checks": [], "inferred": [], "life": "CREATURE", "state": {"start": "AWAKE", "dozesOff": False, "zzzFrom": None},
            "thrower": None, "eyes": None, "mouth": None, "grows": None, "impact": {"burst": "DUST"}, "stays": {"mode": "NONE", "at": None, "size": 0.2, "cap": 24},
            "damage": {"kind": "NONE"}, "idle": {"move": "BREATHE", "speed": 1, "effect": "NONE", "at": None}, "hurt": {"from": 0.5, "move": "SAG", "effect": "NONE", "at": None},
            "dead": {"move": "STILL"}, "perReel": {"body": "NONE", "amount": 0.5, "at": None, "colour": "NONE", "smokeFrom": None}, "needsFrames": []}
    base.update(r)
    pathlib.Path(f"scenes/{id}.json").write_text(json.dumps({"label": label, "desc": desc, "recipe": base}, ensure_ascii=False, indent=1))
def story(b, h, a, d, e): return {"before": b, "hit": h, "after": a, "day": d, "end": e}
def art(victim, thrown, stays=None, hurt=None, final=None, awake=None, ve="❓", te="❓", se=None):
    a = {"victim": {"emoji": ve, "prompt": victim}, "thrown": {"emoji": te, "prompt": thrown}, "stays": {"emoji": se, "prompt": stays}, "hurt": {"prompt": hurt}, "final": {"prompt": final}}
    if awake: a["awake"] = {"prompt": awake}
    return a
def thrower(prompt, action, faces="FRONT", emoji="🤚", size=0.4): return {"emoji": emoji, "prompt": prompt, "action": action, "faces": faces, "size": size}
HAND = "A small cartoon kid's hand, open palm, just letting go of a throw"

scene("plunger", "Plunger arrow", "My dog. Gets hit on the head by a toy plunger arrow.",
  story=story("A beagle puppy sits wagging its tail.", "A toy bow at the edge fires a plunger arrow; it thwacks onto the puppy's forehead and sticks there.", "It shakes its head, cross-eyed, trying to see the arrow.", "More arrows stick on its head, red suction rings where they pulled off, it gets grumpy and dizzy.", "It keels over onto its side, arrows still stuck, stars circling."),
  checks=["Suction cups stick, so the arrows stay on its head.", "It sees the bow, so it flinches.", "Nothing breaks the skin: just red rings."],
  inferred=["A kid's toy bow, fired from the edge of the screen.", "Arrows with red rubber suction cups that stick where they land.", "They go for the head, as the user said."],
  subject="my dog", thrower=thrower("A small cartoon toy bow, bright plastic, aimed sideways with its string pulled", "SHOOT", "UP_RIGHT", "🏹", 0.42),
  art=art("A cute cartoon beagle puppy sitting, front view", "A toy arrow with a red rubber suction cup on its tip, yellow shaft, the suction cup at the top", "A toy arrow with a red suction cup, stuck cup first, the shaft sticking out", "The same puppy, two round red suction-cup marks on its forehead, annoyed cross eyes, ears drooping", "The same puppy knocked out, lying on its side, X_X eyes, three toy suction-cup arrows stuck on its forehead", ve="🐶", te="🏹", se="🏹"),
  damage={"kind": "BUMP", "cause": "A suction cup grabs the fur and leaves a round red ring where it sticks.", "where": [[0.42, 0.22], [0.58, 0.2], [0.5, 0.3]], "color": "#e0606a", "size": 0.12, "swells": False, "redness": True, "prompt": "A small round red ring mark left by a rubber suction cup, on light fur"},
  idle={"move": "WAG", "speed": 1.2, "effect": "NONE", "at": None}, hurt={"from": 0.5, "move": "WOBBLE", "effect": "DIZZY", "at": None},
  thrown={"arrives": "SHOOT", "spin": False, "pointFirst": True, "tip": "UP", "size": 0.3, "target": None, "then": "VANISH"}, impact={"burst": "STARS"},
  stays={"mode": "STICK", "at": None, "size": 0.32, "cap": 8}, atLimit={"transition": "TIP_OVER", "then": "STARS", "at": [0.5, 0.3]}, notes="Toy plunger arrows stick on the puppy's head until it keels over.")

scene("cat", "Sleeping cat · pellets", "My cat asleep on the sofa. Someone shoots airsoft pellets at it.",
  story=story("A white cat sleeps curled up, breathing slowly, Zzz rising.", "A pellet stings its side; it jolts awake with a yowl.", "It looks around for the shooter, then dozes off again while it can.", "Pink welts with ruffled fur; from halfway it is too sore to sleep and glares, grumpy.", "Knocked out, it goes limp where it lies, stars circling."),
  checks=["A hit wakes it: it does not sleep through it.", "Asleep, it does not see the first shot, so no flinch.", "Pellets bounce off; none stay."],
  inferred=["A toy airsoft gun fired from the edge.", "Small yellow plastic pellets that sting but don't break the skin.", "White fur, so pink welts show."],
  subject="my cat", state={"start": "ASLEEP", "dozesOff": True, "zzzFrom": [0.75, 0.25]}, thrower=thrower("A small cartoon orange toy airsoft pistol, side view, barrel pointing left", "SHOOT", "LEFT", "🔫", 0.36),
  art=art("A fluffy white cat curled up asleep, eyes shut, side view", "A small round yellow plastic airsoft pellet", None, "The same white cat awake and grumpy, two small pink welts on its side with ruffled fur, glaring", "The same white cat knocked out, lying limp and flat, X_X eyes, tongue out, pink welts", "The same white cat jolted awake, eyes wide open, ears up, startled", "🐈", "🟡"),
  damage={"kind": "BUMP", "cause": "A pellet stings without breaking the skin: a small round pink welt with ruffled fur around it.", "where": [[0.62, 0.5], [0.42, 0.58]], "color": "#e5768a", "size": 0.15, "swells": True, "redness": True, "prompt": "A small round pink welt with a dimple, white fur ruffled up around it"},
  idle={"move": "BREATHE", "speed": 0.7, "effect": "NONE", "at": None}, hurt={"from": 0.5, "move": "SAG", "effect": "DIZZY", "at": None}, dead={"move": "FAINT"},
  thrown={"arrives": "SHOOT", "spin": False, "size": 0.12, "target": None, "then": "BOUNCE"}, impact={"burst": "STARS"}, atLimit={"transition": "SLUMP", "then": "STARS", "at": [0.5, 0.35]}, notes="A sleeping cat jolted awake by pellets until it's knocked out.")

scene("dog", "Dog · bees", "My dog. Bees.",
  story=story("A beagle puppy sits wagging its tail.", "A bee buzzes in, stings its nose or cheek and flies off.", "It yelps and paws at its face.", "Stings swell into puffy pink welts; its nose puffs up and one eye swells half shut; it cries.", "Its face swollen, it falls onto its side, twitching."),
  checks=["A bee flies off after stinging, so nothing stays.", "Only the stung spots swell; the dog isn't red all over.", "Bees fly in by themselves: nobody throws them."],
  inferred=["Honeybees go for the face: nose and around the eyes.", "A sting puffs up and leaves the stinger in.", "Stings on the same spot make it swell more."],
  subject="my dog", art=art("A cute cartoon beagle puppy sitting, front view", "A small cartoon honeybee flying, side view", None, "The same puppy with a puffy pink swollen nose, one eye swollen half shut, tears, sad", "The same puppy knocked out, lying on its side, face puffy with stings, X_X eyes", ve="🐶", te="🐝"),
  damage={"kind": "STING", "cause": "Bee venom puffs the skin into a pale pink welt with the stinger left in.", "where": [[0.5, 0.6], [0.32, 0.38], [0.68, 0.36]], "color": "#f08a9a", "size": 0.15, "swells": True, "redness": True, "prompt": "A puffy pale pink sting welt with a tiny black stinger sticking out"},
  idle={"move": "WAG", "speed": 1.3, "effect": "NONE", "at": None}, hurt={"from": 0.4, "move": "PANT", "effect": "TEARS", "at": None}, dead={"move": "TWITCH"},
  thrown={"arrives": "FLY_IN", "spin": False, "size": 0.18, "target": None, "then": "FLY_OFF"}, impact={"burst": "STARS"}, atLimit={"transition": "TIP_OVER", "then": "STARS", "at": [0.5, 0.3]}, notes="Bees sting the puppy's face until it swells up and keels over.")

scene("car", "Car · stones", "My red car. People throw stones at it.",
  story=story("A red car stands with its engine idling.", "A stone from a hand cracks the glass or dents a door, then falls away.", "The engine coughs.", "More cracks and dents; it sinks on its springs and smoke rises from the bonnet.", "It collapses into a burning wreck."),
  checks=["A car has no face: no tears or blinking.", "Stones bounce off, so none stay on it.", "A wreck doesn't idle: it sputters."],
  inferred=["Fist-sized grey stones thrown from the street.", "Glass cracks into stars, red panels dent.", "The car sits lower as it is battered."],
  subject="my red car", life="OBJECT", thrower=thrower(HAND, "THROW"),
  art=art("A shiny red hatchback car, side view facing left", "A rough grey stone", None, "The same red car with a cracked windscreen, dented doors and a scuffed bumper", "The same red car completely wrecked, smashed windows, flat tyres, crumpled roof, smoking", ve="🚗", te="🪨"),
  damage={"kind": "CRACK", "cause": "A stone cracks the glass into a white star or dents the red door where it lands.", "where": [[0.42, 0.38], [0.62, 0.4], [0.3, 0.6], [0.6, 0.62]], "color": None, "size": 0.2, "swells": False, "redness": False, "prompt": "A white star-shaped crack in glass with little radiating lines"},
  idle={"move": "VIBRATE", "speed": 1, "effect": "EXHAUST", "at": [0.06, 0.75]}, hurt={"from": 0.5, "move": "SPUTTER", "effect": "NONE", "at": None}, dead={"move": "SPUTTER"},
  thrown={"arrives": "THROW_ARC", "spin": True, "size": 0.16, "target": None, "then": "BOUNCE"}, perReel={"body": "SINK", "amount": 0.4, "at": None, "colour": "NONE", "smokeFrom": [0.85, 0.5]},
  atLimit={"transition": "COLLAPSE", "then": "FLAME", "at": [0.8, 0.45]}, notes="Stones crack and dent the car until it burns.")

scene("hamster", "Hamster · peanuts", "A greedy hamster. Peanuts keep flying into its mouth.",
  story=story("A chubby hamster sits up, nibbling.", "A peanut flicked from a hand flies straight into its mouth; it chomps it and drops the shell.", "Its cheeks bulge a little more.", "Cheeks and belly swell bigger and bigger, shells pile up, it pants and sweats.", "Too stuffed to stay up, it flops over, X_X, rocking."),
  checks=["Eaten peanuts are gone; only the shells pile up.", "Nothing smiles once it is stuffed.", "It ends stuffed, not hurt."],
  inferred=["Someone flicks peanuts at its mouth.", "It shells them and the shells drop to the ground.", "Its cheeks swell first, then its belly."],
  subject="a greedy hamster", thrower=thrower("A small cartoon hand flicking a peanut with its thumb", "FLICK"),
  art=art("A chubby golden cartoon hamster sitting up, front view, paws together", "A single peanut in its shell", "A broken empty peanut shell", "The same hamster with huge stuffed cheeks and a round belly, sweating, droopy eyes", "The same hamster flopped onto its side, belly huge and round, X_X eyes", ve="🐹", te="🥜", se="🥜"),
  damage={"kind": "NONE"}, idle={"move": "TALK", "speed": 1.8, "effect": "NONE", "at": None}, hurt={"from": 0.5, "move": "PANT", "effect": "SWEAT", "at": [0.25, 0.3]}, dead={"move": "ROCK"},
  thrown={"arrives": "THROW_ARC", "spin": True, "size": 0.15, "target": [0.5, 0.6], "then": "SWALLOW"}, impact={"burst": "NONE"}, stays={"mode": "PILE", "at": None, "size": 0.16, "cap": 20},
  perReel={"body": "INFLATE", "amount": 0.6, "at": [0.5, 0.6], "colour": "NONE", "smokeFrom": None}, atLimit={"transition": "SLUMP", "then": "STARS", "at": [0.5, 0.3]}, notes="Peanuts go in, shells pile up, and the hamster swells until it flops.")

scene("panda", "Panda · bamboo", "A panda. Bamboo falls on its head.",
  story=story("A panda sits munching.", "A bamboo stalk drops from above, bonks its head and falls beside it.", "It rubs its head, dazed.", "A lump grows on its head, stalks pile up around it, it gets dizzy.", "It slumps over under the pile, stars circling."),
  checks=["Dropped things land on its head first.", "Stalks fall to the ground and pile up.", "Nobody throws them: they fall."],
  inferred=["Bamboo falls from a tree above it.", "Each hit raises a sore lump on top of its head.", "The stalks pile up around it."],
  subject="a panda", art=art("A round cute cartoon panda sitting, front view", "A single green bamboo stalk with two leaves", "A single green bamboo stalk lying down", "The same panda with a big pink lump on top of its head, dizzy swirly eyes", "The same panda slumped over, X_X eyes, a huge lump on its head with a bandage", ve="🐼", te="🎋", se="🎋"),
  damage={"kind": "BUMP", "cause": "A stalk bonks the top of its head: a sore lump that rises more with each hit.", "where": [[0.5, 0.14]], "color": "#e25466", "size": 0.2, "swells": True, "redness": True, "prompt": "A sore pink-red lump with a red stripe across it"},
  idle={"move": "TALK", "speed": 1, "effect": "NONE", "at": None}, hurt={"from": 0.5, "move": "WOBBLE", "effect": "DIZZY", "at": None},
  thrown={"arrives": "DROP", "spin": False, "size": 0.3, "target": None, "then": "BOUNCE"}, impact={"burst": "STARS"}, stays={"mode": "PILE", "at": None, "size": 0.3, "cap": 16},
  atLimit={"transition": "SLUMP", "then": "STARS", "at": [0.5, 0.3]}, notes="Bamboo bonks the panda until it slumps under the pile.")

scene("auto", "Auto · luggage", "An auto rickshaw. Luggage keeps dropping onto its roof.",
  story=story("An auto rickshaw idles, puttering.", "A suitcase drops onto its roof and stays there.", "The suspension creaks.", "The bags stack up, it sinks lower and lower, smoke from the engine.", "It collapses under the load, smoking."),
  checks=["Bags dropped on the roof stay stacked there.", "A vehicle has no face.", "It sinks as the weight grows."],
  inferred=["Bags fall from above.", "They stack on the roof.", "The springs give way under the weight."],
  subject="an auto rickshaw", life="OBJECT", art=art("A yellow and green Indian auto rickshaw, side view facing left", "A small brown suitcase", "A small brown suitcase", "The same auto rickshaw sagging low, tilted, roof dented, smoke from the engine", "The same auto rickshaw crushed flat, flat tyres, bent frame, smoking", ve="🛺", te="🧳", se="🧳"),
  damage={"kind": "NONE"}, idle={"move": "VIBRATE", "speed": 1, "effect": "EXHAUST", "at": [0.9, 0.78]}, hurt={"from": 0.5, "move": "SPUTTER", "effect": "NONE", "at": None}, dead={"move": "SPUTTER"},
  thrown={"arrives": "DROP", "spin": False, "size": 0.24, "target": None, "then": "VANISH"}, stays={"mode": "STACK_TOP", "at": None, "size": 0.24, "cap": 12},
  perReel={"body": "SINK", "amount": 0.5, "at": None, "colour": "NONE", "smokeFrom": [0.8, 0.45]}, atLimit={"transition": "COLLAPSE", "then": "SMOKE", "at": [0.5, 0.3]}, notes="Luggage stacks on the roof until the auto collapses.")

scene("speaker", "Speaker · chai", "A speaker at a mic. Glasses of chai slide in and pile up in front of him.",
  story=story("A man in a suit talks into a microphone.", "A glass of chai slides in and lands in front of him on the stack.", "He glances at it and keeps talking, flustered.", "The tower of glasses grows in front of him; he sweats and sags.", "Buried behind the tower, he gives up."),
  checks=["The glasses stack in front of him; they don't hit him.", "A generic speaker, not a real person.", "He stops talking at the end."],
  inferred=["Small glass tumblers of milky chai, as served at a tea stall.", "They slide in along the table and stack up.", "The stack grows until only his head shows."],
  subject="a speaker at a mic", art=art("A generic cartoon man in a suit speaking at a microphone stand, front view, upper body", "A small glass tumbler of milky chai", "A small glass tumbler of milky chai", "The same man sweating, tie loose, tired and flustered", "The same man slumped over the microphone, exhausted, X_X eyes", ve="🧑‍💼", te="🍵", se="🍵"),
  damage={"kind": "NONE"}, idle={"move": "TALK", "speed": 1.2, "effect": "NONE", "at": None}, hurt={"from": 0.5, "move": "SAG", "effect": "SWEAT", "at": [0.3, 0.25]},
  thrown={"arrives": "SLIDE_IN", "spin": False, "size": 0.2, "target": None, "then": "VANISH"}, impact={"burst": "NONE"}, stays={"mode": "STACK_SIDE", "at": None, "size": 0.2, "cap": 20},
  atLimit={"transition": "BURY", "then": "SPARK", "at": [0.55, 0.3]}, notes="Chai glasses stack up in front of a speaker until he is buried.")

scene("brain", "Brain · lightning", "My brain. Lightning strikes it.",
  story=story("A pink brain floats, glowing softly.", "A lightning bolt zaps it and leaves a scorch mark.", "It sizzles and twitches.", "Burn marks spread, it shrinks and turns grey, smoke rises.", "Fried, it melts flat next to a tombstone."),
  checks=["A brain has no face: no tears or sweat.", "Lightning leaves burns, not bruises.", "Nobody throws lightning: it strikes."],
  inferred=["Lightning comes from above.", "Each bolt leaves a black scorch mark.", "It fries: shrinks and greys."],
  subject="my brain", life="OBJECT", art=art("A pink cartoon brain, side view", "A small yellow lightning bolt", None, "The same brain with black scorch marks, slightly shrivelled and greyish, smoking", "The same brain completely fried, grey, shrivelled and flat, smoking", ve="🧠", te="⚡"),
  damage={"kind": "SCORCH", "cause": "Each bolt leaves a black scorch mark with a glowing orange edge.", "where": None, "color": None, "size": 0.2, "swells": False, "redness": False, "prompt": "A black scorch burn mark with a glowing orange edge"},
  idle={"move": "FLOAT", "speed": 1, "effect": "GLOW", "at": None}, hurt={"from": 0.4, "move": "SHIVER", "effect": "SMOKE", "at": [0.5, 0.2]},
  thrown={"arrives": "ZAP", "spin": False, "size": 0.2, "target": None, "then": "AUTO"}, impact={"burst": "SPARKS"}, perReel={"body": "SHRINK", "amount": 0.4, "at": None, "colour": "GREY", "smokeFrom": None},
  atLimit={"transition": "FLATTEN", "then": "TOMBSTONE", "at": [1.1, 0.64]}, notes="Lightning fries the brain until it melts flat.")

scene("boxer", "Face · boxing glove", "A face. A boxing glove punches it.",
  story=story("A face looks around, unbothered.", "A boxing glove punches in and pulls back.", "Its head snaps back, dazed.", "Bruises on the eye and cheek swell, a black eye, dizzy stars.", "Knocked out, it falls onto its side."),
  checks=["The glove pulls back; it doesn't stay.", "Bruises land on the eye and cheek, where a punch hits.", "Nobody smiles while hurt."],
  inferred=["A red boxing glove on a spring, from the side.", "Punches land on the eye and cheek.", "Bruises go purple and swell."],
  subject="a face", art=art("A generic cartoon man's head, front view, neutral expression", "A red boxing glove, side view, punching left", None, "The same head with a purple black eye, a swollen cheek, a bandage, dazed", "The same head knocked out, lying on its side, X_X eyes, both eyes swollen and bruised", ve="😐", te="🥊"),
  damage={"kind": "BRUISE", "cause": "A punch leaves a purple bruise that swells; the eye puffs shut.", "where": [[0.33, 0.42], [0.7, 0.6]], "color": None, "size": 0.18, "swells": True, "redness": True, "prompt": "A purple bruise with a yellow-green edge"},
  idle={"move": "LOOK", "speed": 1, "effect": "NONE", "at": None}, hurt={"from": 0.5, "move": "WOBBLE", "effect": "DIZZY", "at": None}, dead={"move": "TWITCH"},
  thrown={"arrives": "PUNCH_IN", "spin": False, "size": 0.3, "target": None, "then": "RETRACT"}, impact={"burst": "STARS"}, atLimit={"transition": "TIP_OVER", "then": "STARS", "at": [0.5, 0.25]}, notes="A boxing glove punches the face until it's knocked out.")

scene("smoker", "Face · cigarettes", "A face. Every reel it gets one more cigarette.",
  story=story("A face nods along, a cigarette wisping smoke.", "A hand pokes one more cigarette into its mouth.", "It coughs.", "The cigarettes fan out from its mouth, its skin goes grey and sooty, it pants.", "It collapses, sick, in a cloud of smoke."),
  checks=["The cigarettes stay in its mouth.", "Soot covers all of it, so a whole-face tint fits.", "Nothing smiles at the end."],
  inferred=["A hand pushes each cigarette in from the side.", "They collect at the mouth.", "The smoke turns it grey and sick."],
  subject="a face", thrower=thrower("A small cartoon hand holding out a cigarette between two fingers", "FLICK"),
  art=art("A generic cartoon man's head, front view, neutral", "A single white cigarette, lit", "A single lit white cigarette", "The same head, greyish skin, bags under the eyes, coughing", "The same head, sick green-grey, X_X eyes, collapsed, smoke around it", ve="🙂", te="🚬", se="🚬"),
  damage={"kind": "NONE"}, idle={"move": "NOD", "speed": 1, "effect": "WISP", "at": [0.7, 0.68]}, hurt={"from": 0.5, "move": "PANT", "effect": "NONE", "at": None},
  thrown={"arrives": "SLIDE_IN", "spin": False, "size": 0.26, "target": None, "then": "VANISH"}, impact={"burst": "NONE"}, stays={"mode": "ANCHOR", "at": [0.66, 0.7], "size": 0.26, "cap": 16},
  perReel={"body": "NONE", "amount": 0.5, "at": None, "colour": "SOOT", "smokeFrom": None}, atLimit={"transition": "COLLAPSE", "then": "SMOKE", "at": [0.5, 0.2]}, notes="Every reel adds a cigarette until the face collapses.")

scene("samosa", "Girl · samosas", "A girl. Samosas fly into her mouth.",
  story=story("A girl sits, chatting.", "A samosa tossed by a hand flies into her mouth; the plate stacks beside her.", "She chews, cheeks full.", "Her belly swells, plates stack up, she sweats and pants.", "Stuffed, she slumps back and passes out."),
  checks=["Eaten samosas are gone; plates stack.", "She ends stuffed, not hurt.", "A generic girl, not a real person."],
  inferred=["Someone tosses samosas from the side.", "Each one comes on a small plate that stacks beside her.", "Her belly grows each reel."],
  subject="a girl", thrower=thrower(HAND, "THROW"),
  art=art("A generic cartoon girl sitting cross-legged, front view, happy", "A single golden fried samosa", "A small empty steel plate", "The same girl with a round stuffed belly, sweating, puffed cheeks", "The same girl slumped back, belly huge, passed out, X_X eyes", ve="👧", te="🥟", se="🍽️"),
  damage={"kind": "NONE"}, idle={"move": "TALK", "speed": 1.5, "effect": "NONE", "at": None}, hurt={"from": 0.5, "move": "PANT", "effect": "SWEAT", "at": [0.25, 0.25]}, dead={"move": "FAINT"},
  thrown={"arrives": "THROW_ARC", "spin": True, "size": 0.16, "target": [0.5, 0.42], "then": "SWALLOW"}, impact={"burst": "NONE"}, stays={"mode": "STACK_SIDE", "at": None, "size": 0.2, "cap": 16},
  perReel={"body": "INFLATE", "amount": 0.5, "at": [0.5, 0.7], "colour": "NONE", "smokeFrom": None}, atLimit={"transition": "SLUMP", "then": "STARS", "at": [0.5, 0.3]}, notes="Samosas fly in until she's stuffed and passes out.")

scene("plant", "Plant · tomatoes", "A potted plant. People throw tomatoes at it.",
  story=story("A potted plant sways gently.", "A tomato splats on its leaves or pot.", "It wobbles.", "Red splats cover it, it droops and tilts.", "The pot tips over on its side."),
  checks=["A tomato bursts: a splat, no pile.", "A plant has no face.", "Splats are where they land, not all over."],
  inferred=["Ripe tomatoes thrown from the street.", "Each bursts into a red splat on the leaves or pot.", "The weight makes it droop and tilt."],
  subject="a potted plant", life="OBJECT", thrower=thrower(HAND, "THROW"),
  art=art("A leafy green plant in a terracotta pot, front view", "A ripe red tomato", None, "The same plant drooping, leaves splattered with red tomato pulp, tilted", "The same pot knocked over on its side, leaves drooping, covered in tomato splats", ve="🪴", te="🍅"),
  damage={"kind": "SPLAT", "cause": "A tomato bursts into a red splat with seeds where it lands.", "where": None, "color": "#d7261e", "size": 0.22, "swells": False, "redness": False, "prompt": "A red tomato splat with seeds and drips"},
  idle={"move": "WAG", "speed": 0.8, "effect": "NONE", "at": None}, hurt={"from": 0.5, "move": "SAG", "effect": "NONE", "at": None},
  thrown={"arrives": "THROW_ARC", "spin": True, "size": 0.16, "target": None, "then": "AUTO"}, perReel={"body": "TILT", "amount": 0.5, "at": None, "colour": "NONE", "smokeFrom": None},
  atLimit={"transition": "TIP_OVER", "then": "NONE", "at": [0.5, 0.4]}, notes="Tomatoes splat the plant until its pot tips over.")

scene("catbees", "Cat · bees", "My white cat. Bees.",
  story=story("A white cat sits, tail swishing.", "A bee flies in, stings its nose or cheek, and flies off.", "It hisses and paws its face.", "Its nose and cheeks puff up pink, one eye swells, it cries.", "Face swollen, it falls onto its side."),
  checks=["Bees fly off; nothing stays.", "Only the stung spots swell.", "Bees come by themselves."],
  inferred=["Bees go for its face.", "White fur, so pink swellings show clearly.", "Repeat stings on the nose make it puff up."],
  subject="my white cat", art=art("A fluffy white cat sitting, front view", "A small cartoon honeybee flying, side view", None, "The same white cat with a puffy pink swollen nose and cheek, one eye swollen half shut, tears", "The same white cat knocked out, lying on its side, puffy swollen face, X_X eyes", ve="🐈", te="🐝"),
  damage={"kind": "STING", "cause": "Bee venom puffs the skin into a pale pink welt with the stinger left in.", "where": [[0.5, 0.58], [0.34, 0.45], [0.66, 0.45]], "color": "#f08a9a", "size": 0.15, "swells": True, "redness": True, "prompt": "A puffy pale pink sting welt with a tiny black stinger, on white fur"},
  idle={"move": "BREATHE", "speed": 1, "effect": "NONE", "at": None}, hurt={"from": 0.4, "move": "PANT", "effect": "TEARS", "at": None}, dead={"move": "TWITCH"},
  thrown={"arrives": "FLY_IN", "spin": False, "size": 0.18, "target": None, "then": "FLY_OFF"}, impact={"burst": "STARS"}, atLimit={"transition": "TIP_OVER", "then": "STARS", "at": [0.5, 0.3]}, notes="Bees sting the white cat's face until it swells and keels over.")

scene("catballoons", "Cat · water balloons", "My cat. Water balloons.",
  story=story("A tabby cat sits grooming.", "A water balloon bursts on it with a splash.", "It shakes off, furious.", "Its fur goes soaked and clumped, dripping, it shivers and glares.", "Drenched, it slumps into a soggy heap."),
  checks=["A balloon bursts: no pile, just water.", "Water wets the fur where it hits; no bruises.", "A wet cat is grumpy, never happy."],
  inferred=["Kids throw blue water balloons from the side.", "Each one bursts and soaks a patch of fur.", "It ends drenched and miserable, not injured."],
  subject="my cat", thrower=thrower(HAND, "THROW"),
  art=art("A tabby cat sitting, side view facing left", "A round blue water balloon", None, "The same tabby cat soaked, fur clumped and dripping, shivering, furious", "The same tabby cat slumped into a soggy heap, drenched, X_X eyes, puddle of water", ve="🐈", te="🎈"),
  damage={"kind": "WET", "cause": "A water balloon bursts and soaks the fur into dark wet clumps that drip.", "where": None, "color": "#2d5f8a", "size": 0.24, "swells": False, "redness": False, "prompt": "A patch of soaked dark wet fur clumps with water drops"},
  idle={"move": "BREATHE", "speed": 1, "effect": "NONE", "at": None}, hurt={"from": 0.5, "move": "SHIVER", "effect": "NONE", "at": None},
  thrown={"arrives": "THROW_ARC", "spin": True, "size": 0.16, "target": None, "then": "AUTO"}, impact={"burst": "SWEAT"}, atLimit={"transition": "SLUMP", "then": "NONE", "at": [0.5, 0.4]}, notes="Water balloons soak the cat until it's a soggy heap.")

scene("catbooks", "Sleeping cat · books", "A cat asleep on the sofa. Books fall off the shelf onto it.",
  story=story("An orange cat sleeps curled up, Zzz rising.", "A book falls off the shelf onto its head and thuds beside it.", "It jolts awake, glares around, then dozes again while it can.", "A lump rises on its head, books pile up, from halfway it stays awake, grumpy and dizzy.", "Bonked out, it goes limp under the pile."),
  checks=["A falling book wakes it.", "Asleep, it can't see the first one coming.", "Books end up in a pile, not stuck on it."],
  inferred=["Hardback books fall from a shelf above.", "They hit the top of its head.", "They pile up around it."],
  subject="a cat asleep on the sofa", state={"start": "ASLEEP", "dozesOff": True, "zzzFrom": [0.7, 0.2]},
  art=art("An orange tabby cat curled up asleep, eyes shut, side view", "A small red hardback book", "A small red hardback book lying flat", "The same orange cat awake and grumpy, a lump on its head, dizzy", "The same orange cat knocked out, lying limp, X_X eyes, a big lump on its head", "The same orange cat jolted awake, eyes wide, ears up", "🐈", "📕", "📕"),
  damage={"kind": "BUMP", "cause": "A book bonks its head: a lump rises and the fur gets squashed flat.", "where": [[0.3, 0.3]], "color": "#e25466", "size": 0.18, "swells": True, "redness": True, "prompt": "A sore pink lump with squashed fur around it"},
  idle={"move": "BREATHE", "speed": 0.7, "effect": "NONE", "at": None}, hurt={"from": 0.5, "move": "WOBBLE", "effect": "DIZZY", "at": None}, dead={"move": "FAINT"},
  thrown={"arrives": "DROP", "spin": True, "size": 0.24, "target": None, "then": "BOUNCE"}, impact={"burst": "STARS"}, stays={"mode": "PILE", "at": None, "size": 0.24, "cap": 14},
  atLimit={"transition": "SLUMP", "then": "STARS", "at": [0.4, 0.3]}, notes="Books wake the sleeping cat until it's bonked out under the pile.")

scene("snowman", "Snowman · sun", "A snowman. The sun beats down on it.",
  story=story("A snowman stands still, scarf fluttering.", "A hot sunbeam lands on it and a patch melts.", "Water drips.", "It drips, sags and shrinks, its carrot nose droops.", "It melts into a puddle with its hat, carrot and coal on top."),
  checks=["A snowman doesn't breathe or blink.", "Sun melts it: drips, no bruises.", "Nobody throws the sun."],
  inferred=["Sunbeams come from above.", "Each one melts a wet patch.", "It shrinks and sags toward a puddle."],
  subject="a snowman", life="OBJECT", art=art("A classic snowman with a top hat, carrot nose, coal eyes and a red scarf, front view", "A small glowing yellow sunbeam sparkle", None, "The same snowman half melted, sagging and dripping, carrot nose drooping", "A puddle of melted snow with the top hat, carrot, coal pieces and red scarf lying in it", ve="⛄", te="☀️"),
  damage={"kind": "WET", "cause": "Sunlight melts a wet, glistening patch that drips.", "where": None, "color": "#7fb7e0", "size": 0.22, "swells": False, "redness": False, "prompt": "A glistening wet melted patch of snow with drips"},
  idle={"move": "NONE", "speed": 1, "effect": "NONE", "at": None}, hurt={"from": 0.5, "move": "SAG", "effect": "NONE", "at": None},
  thrown={"arrives": "DROP", "spin": False, "size": 0.16, "target": None, "then": "AUTO"}, impact={"burst": "SWEAT"}, perReel={"body": "SHRINK", "amount": 0.4, "at": None, "colour": "NONE", "smokeFrom": None},
  atLimit={"transition": "FLATTEN", "then": "NONE", "at": [0.5, 0.4]}, notes="The sun melts the snowman into a puddle.")
print(len(list(pathlib.Path('scenes').glob('*.json'))), 'scenes')
