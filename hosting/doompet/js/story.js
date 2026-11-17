// The scene player and the page's rules. Plays DoomPet's own frame scenes (scene.json clips and stages),
// the same files the app ships. Nothing here touches the page when it loads, so Node can test it.

export const LIMIT = 30;

export const PETS = [
  { id: 'baby', name: 'baby', label: 'Baby', ending: 'is very sick' },
  { id: 'wet_cat', name: 'kitten', label: 'Kitten', ending: "isn't okay" },
  { id: 'duckling', name: 'duckling', label: 'Duckling', ending: "isn't okay" },
  { id: 'stung_dog', name: 'puppy', label: 'Puppy', ending: "isn't okay" },
  { id: 'brain', name: 'brain', label: 'Brain', ending: "isn't okay" },
];

// One pet per visit. ?pet=<id> picks one (for checking and the share image).
export function pickPet(search, random) {
  const asked = new URLSearchParams(search).get('pet');
  return PETS.find((p) => p.id === asked) || PETS[Math.min(PETS.length - 1, Math.floor(random() * PETS.length))];
}

// As the app's FramePlayer: the last stage whose `from` is reached.
export function stageIdx(scene, count, limit) {
  const f = count / limit;
  let i = 0;
  scene.stages.forEach((st, k) => { if (f >= st.from - 1e-9) i = k; });
  return i;
}

// The scroll story's beats from progress p (0 to 1): intro, the reels, the limit, then midnight.
export function beat(p, limit) {
  if (p < 0.08) return { k: 'intro', count: 0, rot: 0 };
  if (p < 0.62) { const rot = (p - 0.08) / 0.54; return { k: 'rot', count: Math.round(rot * limit), rot }; }
  if (p < 0.76) return { k: 'limit', count: limit, rot: 1 };
  return { k: 'reset', count: 0, rot: Math.max(0, 1 - (p - 0.76) / 0.08) };
}

// The app's "Last reel." note shows one reel before the limit and stays through the limit.
export const headsUpOn = (b, limit) => (b.k === 'rot' && b.count >= limit - 1) || b.k === 'limit';

export function stateFor(count, limit, info) {
  if (count <= 0) return { text: 'Fine', tone: 'green' };
  if (count < 10) return { text: 'A bit hurt', tone: 'green' };
  if (count < 20) return { text: 'Not doing well', tone: 'amber' };
  if (count < limit) return { text: 'Really not okay', tone: 'red' };
  return { text: `${info.label} ${info.ending}`, tone: 'red' };
}

// The story's health meter: green, then amber under 60, then red under 30
export const healthTone = (health) => (health >= 60 ? 'green' : health >= 30 ? 'amber' : 'red');

export const bubbleFor = (swipe) => (swipe > 6 ? 'Please stop.' : swipe > 3 ? 'Ouch.' : 'Ow.');

export async function loadScene(id, base = '/scenes') {
  const res = await fetch(`${base}/${id}/scene.json`);
  if (!res.ok) throw new Error(`scene ${id}: ${res.status}`);
  const json = await res.json();
  return { ...json, id, frames: json.frames.map((f) => `${base}/${id}/${f}`) };
}

// The frames the first shot needs: stage 0's idle and hit, and the thrown thing coming and going
export function firstFrames(scene) {
  const clips = [scene.stages[0].idle, scene.stages[0].hit];
  if (scene.throw) clips.push(scene.throw.thrown.clip, scene.throw.after.clip);
  return [...new Set(clips.flatMap((c) => (scene.clips[c] ? scene.clips[c].frames : [])).map((i) => scene.frames[i]))];
}

// Fetches and decodes frames (all of them by default) and marks each in `scene.loaded` once it can show.
// A pet never switches to a frame that isn't loaded, so a slow or broken frame holds the last one instead of a blank.
export async function preload(scene, urls = scene.frames) {
  if (!scene.loaded) scene.loaded = new Set();
  if (!scene.waiting) scene.waiting = new Set(); // pets waiting on a frame, told as each one arrives
  await Promise.all(urls.filter((src) => !scene.loaded.has(src)).map((src) => {
    const img = new Image();
    img.src = src;
    return img.decode().then(() => {
      scene.loaded.add(src);
      scene.waiting.forEach((tell) => tell(src));
    }, () => {});
  }));
}

export class Pet {
  constructor(box) {
    this.box = box;
    this.img = box.querySelector('img.pet');
    this.sc = null;
    this.st = 0;
    this.still = false; // reduced motion: frames change in place, no throws, jolts or waits
    this.t = null;
    this.gen = 0;
    this.sprite = null;
    this.off = false; // paused while off screen: an idle loop rests on its first frame
    this.halted = false;
    // A frame asked for before it loaded shows once it does (unless something newer was asked for since)
    this.arrived = (src) => {
      for (const el of [this.img, this.sprite]) if (el && el.__want === src) this.paint(el, src);
    };
  }

  // Shows a frame on an image: only once it has loaded, and only when it changes
  paint(el, url) {
    el.__want = url;
    if (el.__frame === url) return;
    if (this.sc.loaded && !this.sc.loaded.has(url)) return; // hold the last frame; `arrived` paints it later
    el.__frame = url;
    el.src = url;
  }

  pause() { this.off = true; }

  resume() {
    if (!this.off) return;
    this.off = false;
    if (this.halted && this.sc) { this.halted = false; this.idle(this.st); }
  }

  use(scene) {
    this.stop();
    if (this.sc && this.sc.waiting) this.sc.waiting.delete(this.arrived);
    this.sc = scene;
    if (!scene.waiting) scene.waiting = new Set();
    scene.waiting.add(this.arrived);
    this.idle(Math.min(this.st, scene.stages.length - 1));
  }

  stop() {
    clearTimeout(this.t);
    this.t = null;
    this.gen++;
    if (this.sprite) { this.sprite.remove(); this.sprite = null; }
  }

  run(clip, loop, done) {
    clearTimeout(this.t);
    const c = this.sc.clips[clip];
    if (!c) { done && done(); return; }
    if (this.still) { this.paint(this.img, this.sc.frames[c.frames[0]]); done && done(); return; }
    let i = 0;
    const step = () => {
      if (loop && this.off) { this.paint(this.img, this.sc.frames[c.frames[0]]); this.halted = true; return; }
      this.paint(this.img, this.sc.frames[c.frames[i]]);
      i++;
      if (i >= c.frames.length) {
        if (!loop) { this.t = setTimeout(() => done && done(), 1000 / c.fps); return; }
        if (c.frames.length === 1) return;
        i = 0;
      }
      this.t = setTimeout(step, 1000 / c.fps);
    };
    step();
  }

  idle(st) {
    if (!this.sc) return;
    this.st = st;
    this.halted = false;
    this.run(this.sc.stages[st].idle, true);
  }

  hit(st, done) {
    if (!this.sc) return;
    if (st < 0) { done && done(); return; } // the count went back down while the shot flew: no hit
    this.st = st;
    if (this.still) { this.idle(st); done && done(); return; }
    this.box.classList.remove('jolt', 'hop'); // a .hop left on the box would win over .jolt
    void this.box.offsetWidth;
    this.box.classList.add('jolt');
    this.run(this.sc.stages[st].hit, false, () => { this.idle(st); done && done(); });
  }

  // One shot: the scene's thrown thing flies in from an allowed edge, the hit plays, then it leaves and fades.
  shoot(stageFn, done) {
    if (!this.sc) return;
    const th = this.sc.throw;
    if (!th || this.still) { this.hit(stageFn(), done); return; }
    const gen = this.gen;
    const W = this.box.clientWidth, H = this.box.clientHeight;
    const edge = th.edges[Math.floor(Math.random() * th.edges.length)];
    const r = Math.random() * 0.6 + 0.2;
    const from = edge === 'LEFT' ? [-0.35, r] : edge === 'RIGHT' ? [1.35, r] : edge === 'TOP' ? [r, -0.35] : [r, 1.35];
    const to = [th.thrown.to.x, th.thrown.to.y];
    const size = th.thrown.size * W;
    if (this.sprite) this.sprite.remove();
    const sp = document.createElement('img');
    sp.className = 'thrown';
    sp.alt = '';
    sp.style.width = sp.style.height = `${size}px`;
    this.box.appendChild(sp);
    this.sprite = sp;
    const fly = this.sc.clips[th.thrown.clip], away = this.sc.clips[th.after.clip];
    const place = (x, y) => { sp.style.transform = `translate(${x * W - size / 2}px, ${y * H - size / 2}px)`; };
    const ms = th.thrown.ms * 0.55, t0 = performance.now();
    const frame = (now) => {
      if (gen !== this.gen) return;
      const t = Math.min(1, (now - t0) / ms);
      place(from[0] + (to[0] - from[0]) * t, from[1] + (to[1] - from[1]) * t - th.thrown.lift * Math.sin(Math.PI * t));
      this.paint(sp, this.sc.frames[fly.frames[Math.floor(now / (1000 / fly.fps)) % fly.frames.length]]);
      if (t < 1) { requestAnimationFrame(frame); return; }
      const st = stageFn();
      if (st < 0) { sp.remove(); if (this.sprite === sp) this.sprite = null; done && done(); return; }
      this.hit(st, done);
      const leave = (a0) => (now2) => {
        if (gen !== this.gen) return;
        const u = Math.min(1, (now2 - a0) / (th.after.ms * 0.7));
        place(to[0] + th.after.dx * u, to[1] + th.after.dy * u - th.after.lift * Math.sin(Math.PI * u));
        this.paint(sp, this.sc.frames[away.frames[Math.min(away.frames.length - 1, Math.floor(u * away.frames.length))]]);
        sp.style.opacity = String(1 - u);
        if (u < 1) { requestAnimationFrame(leave(a0)); return; }
        sp.remove();
        if (this.sprite === sp) this.sprite = null;
      };
      setTimeout(() => { if (gen === this.gen) requestAnimationFrame(leave(performance.now())); }, 120);
    };
    requestAnimationFrame(frame);
  }
}

// One volley at a time, like the app: fast scrolling only moves the count, and the next shot shows the newest stage.
export class Volley {
  constructor(pet, limit) { this.pet = pet; this.limit = limit; this.count = 0; this.landed = 0; this.busy = false; }

  set(count) {
    const up = count > this.count;
    this.count = count;
    if (!up) {
      if (!this.busy) { this.landed = count; this.pet.idle(stageIdx(this.pet.sc, count, this.limit)); }
      return;
    }
    this.kick();
  }

  kick() {
    if (this.busy || this.landed >= this.count) return;
    this.busy = true;
    const from = this.landed;
    this.pet.shoot(() => {
      this.landed = this.count;
      const st = stageIdx(this.pet.sc, this.count, this.limit);
      if (this.count <= from) { this.pet.idle(st); return -1; } // scrolled back while it flew: it misses
      return st;
    }, () => {
      this.busy = false;
      if (this.landed === this.count) return;
      if (this.count < this.landed) { this.landed = this.count; this.pet.idle(stageIdx(this.pet.sc, this.count, this.limit)); }
      else this.kick();
    });
  }

  // Back to 0; a shot in flight lands first, and its done then brings the pet back to stage 0
  reset() { this.count = 0; if (!this.busy) { this.landed = 0; this.pet.idle(0); } }
}
