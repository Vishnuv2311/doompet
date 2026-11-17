// The home page: one pet per visit, hit by reels in the hero, the scroll story, See for yourself,
// the App limits phone and the reels-a-year number. Loops run only while on screen, never with reduced motion.
import { PETS, LIMIT, pickPet, loadScene, preload, firstFrames, Pet, Volley, bubbleFor, beat, headsUpOn, healthTone, stageIdx, stateFor } from './story.js';

const reduce = matchMedia('(prefers-reduced-motion: reduce)').matches;
const $ = (s, root = document) => root.querySelector(s);
const $$ = (s, root = document) => [...root.querySelectorAll(s)];

// One pet per visit, the same one all the way down
const visit = pickPet(location.search, Math.random);
$$('.petname').forEach((e) => { e.textContent = visit.name; });

// The visit's scene, loaded once and shared; its first frame shows while the rest load
const firstFrame = `/scenes/${visit.id}/f000.webp`;
// A scene is ready to play once the frames its first shot needs are in; the rest follow in the background,
// and a pet holds its last frame until the next one arrives.
const loadPet = (id) => loadScene(id).then(async (scene) => {
  await preload(scene, firstFrames(scene));
  preload(scene);
  return scene;
});
const ready = loadPet(visit.id);
ready.catch(() => {}); // a scene that won't load leaves the pets as they are

// A pet in a box, still under reduced motion, resting while off screen, playing the visit's scene once it is ready.
// The markup's kitten is only for visitors without the script (it sits in <noscript>), so the image is made here.
function petIn(box) {
  const img = el('img', 'pet', box);
  img.alt = '';
  img.width = img.height = 384;
  img.src = firstFrame;
  const pet = new Pet(box);
  pet.still = reduce;
  whileSeen(box, 0, () => pet.resume(), () => pet.pause());
  return pet;
}

const hop = (el) => {
  if (reduce) return;
  el.classList.remove('hop');
  void el.offsetWidth;
  el.classList.add('hop');
};

// Runs `start` while at least `threshold` of the element is on screen and `stop` when it leaves
function whileSeen(el, threshold, start, stop) {
  new IntersectionObserver(([e]) => (e.isIntersecting ? start() : stop()), { threshold }).observe(el);
}

// A phone's parts, with stand-in reels: bright gradients, two blobs, a rail and caption lines
const HUES = [['#ff8a5b', '#ffcf5b'], ['#5bc0ff', '#7b5bff'], ['#2fcb6b', '#c8f25b'], ['#ff5b8a', '#ffa05b'], ['#5b6bff', '#5bffd9'], ['#ffd25b', '#ff6b5b'], ['#9b5bff', '#ff5bd2'], ['#5bffa0', '#5bb4ff']];
const setText = (e, t) => { if (e.textContent !== t) e.textContent = t; };
const el = (tag, cls, parent) => { const e = document.createElement(tag); if (cls) e.className = cls; if (parent) parent.appendChild(e); return e; };

function phone(root, reels) {
  const ph = { reels: $('.reels', root), pill: $('.pill', root), petBox: $('.petbox', root), banner: $('.banner', root), night: $('.night', root) };
  for (let i = 0; i <= reels; i++) {
    const [a, c] = HUES[i % HUES.length];
    const r = el('div', 'reel', ph.reels);
    r.style.top = `${i * 100}%`;
    r.style.background = `linear-gradient(${(i * 47) % 360}deg, ${a}, ${c})`;
    const b1 = el('span', 'blob light', r);
    b1.style.width = `${45 + (i * 7) % 25}%`;
    b1.style.left = `${8 + (i * 13) % 40}%`;
    b1.style.top = `${22 + (i * 7) % 26}%`;
    const b2 = el('span', 'blob dark', r);
    b2.style.left = `${50 - (i * 11) % 36}%`;
    b2.style.top = `${58 - (i * 5) % 20}%`;
    const side = el('div', 'side', r);
    for (let k = 0; k < 4; k++) el('i', '', side);
    const lines = el('div', 'lines', r);
    for (let k = 0; k < 3; k++) el('i', '', lines);
  }
  return ph;
}

// ---------- hero: a reel swipes every 1.8 s, the pet takes a shot and says so ----------
function initHero() {
  const stage = $('#heroStage');
  const ph = phone(stage, 8);
  const pet = petIn(ph.petBox), v = new Volley(pet, LIMIT);
  const bubble = $('#bubble');
  let n = 0, timer = 0, quiet = 0;
  const tick = () => {
    n = n >= 8 ? 0 : n + 1;
    if (n === 0) { v.reset(); hop(ph.petBox); } else v.set(n * 3);
    ph.reels.style.transform = `translateY(${-n * 100}%)`;
    ph.pill.textContent = `${n * 3}/${LIMIT}`;
    ph.pill.classList.toggle('hot', n * 3 >= 24);
    if (n > 0) {
      bubble.textContent = bubbleFor(n);
      bubble.classList.add('on');
      clearTimeout(quiet);
      quiet = setTimeout(() => bubble.classList.remove('on'), 1200);
    }
  };
  ready.then((scene) => {
    pet.use(scene);
    if (reduce) return;
    whileSeen(stage, 0.2, () => {
      if (timer) return;
      timer = setTimeout(() => { tick(); timer = setInterval(tick, 1800); }, 600);
    }, () => { clearTimeout(timer); clearInterval(timer); timer = 0; });
  }, () => {});
}

// ---------- the scroll story: 30 reels, the limit, then midnight ----------
// Notification cards that pile up behind the phone: side, top (cqh), nudge (px), app colour, app, title, line
const ALERTS = [
  ['L', 26, 0, 'feed', 'Feed', 'New reel for you', 'From someone you follow'],
  ['R', 30, 6, 'clips', 'Clips', 'Trending now', 'Everyone is watching it'],
  ['L', 46, 10, 'chat', 'Chat', 'Someone replied', '"wait what"'],
  ['R', 50, 0, 'shop', 'Shop', 'Back in stock', 'Only 3 left'],
  ['L', 64, 4, 'feed', 'Feed', '41 new reactions', 'On a reel you liked'],
  ['R', 68, 12, 'clips', 'Clips', 'Because you watched 20', 'Here are 20 more'],
  ['L', 36, 22, 'shop', 'Shop', 'Ends tonight', "Don't miss it"],
  ['R', 40, 26, 'chat', 'Chat', 'You were tagged', 'In a reel'],
];

function initStory() {
  const story = $('#how'), root = $('#mix');
  story.classList.add('live');
  const ph = phone(root, LIMIT);
  $('.hu', ph.banner).textContent = `One more and ${visit.label} takes the last hit.`;
  $('.meter .who', root).textContent = visit.label;
  const pet = petIn(ph.petBox), v = new Volley(pet, LIMIT);
  let scene = null;

  const nfs = $('.nfs', root);
  const cards = ALERTS.map(([side, y, nudge, cls, app, title, line]) => {
    const d = el('div', 'nf', nfs);
    d.style.top = `${y}cqh`;
    d.style.left = side === 'L'
      ? `max(4px, calc(50cqw - var(--pw) * .32 - var(--cw) - ${nudge}px - max(0px, (100cqw - 420px) * .14)))`
      : `min(calc(100cqw - var(--cw) - 4px), calc(50cqw + var(--pw) * .32 + ${nudge}px + max(0px, (100cqw - 420px) * .14)))`;
    const h = el('div', 'h', d);
    el('i', cls, h);
    h.append(app);
    el('time', '', h).textContent = 'now';
    el('b', '', d).textContent = title;
    d.append(line);
    return d;
  });

  const rotEls = $$('.rot', root), fresh = [$('.sun', root), ...$$('.flower', root)];
  const bar = $('.meter .bar2 i', root), num = $('.meter .num', root);
  const h2 = $('.cap h2', root), cap = $('.cap p', root);
  const say = (title, line, count) => {
    if (h2.textContent !== title) h2.textContent = title;
    const text = count === undefined ? line : `${count} reels today`;
    if (cap.textContent !== text) {
      cap.textContent = '';
      if (count === undefined) cap.textContent = line;
      else { el('b', '', cap).textContent = count; cap.append(' reels today'); }
    }
  };
  let hopped = false;

  const update = () => {
    const span = story.offsetHeight - innerHeight;
    const p = span > 0 ? Math.min(1, Math.max(0, -story.getBoundingClientRect().top / span)) : 0;
    const b = beat(p, LIMIT);
    if (scene) v.set(b.count);
    rotEls.forEach((e) => { e.style.opacity = b.rot.toFixed(3); });
    fresh.forEach((e) => { e.style.opacity = (1 - b.rot).toFixed(3); });
    root.classList.toggle('rotten', b.rot > 0.5);
    const health = Math.round(100 - (b.count / LIMIT) * 100);
    bar.style.transform = `scaleX(${health / 100})`;
    const tone = healthTone(health);
    bar.classList.toggle('amber', tone === 'amber');
    bar.classList.toggle('red', tone === 'red');
    setText(num, `${health}%`);
    ph.reels.style.transform = `translateY(${-(b.k === 'reset' ? 0 : b.count) * 100}%)`;
    setText(ph.pill, `${b.count}/${LIMIT}`);
    ph.pill.classList.toggle('hot', b.count >= LIMIT * 0.8);
    ph.banner.classList.toggle('on', headsUpOn(b, LIMIT));
    ph.night.classList.toggle('on', b.k === 'reset' && p < 0.88);
    const shown = b.k === 'rot' ? Math.ceil(b.rot * cards.length * 1.05) : b.k === 'limit' ? cards.length : 0;
    cards.forEach((c, i) => c.classList.toggle('on', i < shown));
    if (b.k === 'intro') say(`This is your ${visit.name}`, 'Now watch what 30 reels do to it.');
    if (b.k === 'rot') say(`This is your ${visit.name} on reels`, '', b.count);
    if (b.k === 'limit') say(`Your ${visit.name} ${visit.ending}.`, 'That was your daily limit.');
    if (b.k === 'reset') say("Midnight. It's back.", 'Keep it under 30 tomorrow.');
    if (b.k === 'reset' && p >= 0.88) { if (!hopped) { hop(ph.petBox); hopped = true; } } else hopped = false;
  };

  let ticking = false, seen = false;
  const onScroll = () => {
    if (ticking || !seen) return; // off screen the story has nothing to draw
    ticking = true;
    requestAnimationFrame(() => { ticking = false; update(); });
  };
  addEventListener('scroll', onScroll, { passive: true });
  addEventListener('resize', onScroll);
  // While off screen the clouds rest and nothing is drawn; coming back draws the current beat
  whileSeen(story, 0, () => { seen = true; root.classList.remove('away'); update(); }, () => { seen = false; root.classList.add('away'); });
  update();
  ready.then((s) => { scene = s; pet.use(s); update(); }, () => {});
}

// ---------- See for yourself: five chips and a slider; a chip's frames load on its tap ----------
function initSeeIt() {
  const box = $('#seePet'), chips = $$('#seeChips .chip'), range = $('#seeRange');
  const n = $('#seeN'), state = $('#seeState');
  const pet = petIn(box);
  const scenes = new Map([[visit.id, ready]]);
  let chosen = visit, v = null;

  const show = () => {
    const count = +range.value;
    n.textContent = count;
    const s = stateFor(count, LIMIT, chosen);
    state.textContent = s.text;
    state.className = `state ${s.tone}`;
  };
  const mark = () => chips.forEach((c) => {
    const on = c.dataset.pet === chosen.id;
    c.classList.toggle('on', on);
    c.setAttribute('aria-pressed', String(on));
  });
  const choose = (info) => {
    chosen = info;
    mark();
    show();
    pet.stop();
    v = null;
    $('img.pet', box).src = `/scenes/${info.id}/f000.webp`;
    if (!scenes.has(info.id)) scenes.set(info.id, loadPet(info.id));
    scenes.get(info.id).then((scene) => {
      if (chosen !== info) return; // another chip was tapped while this one loaded
      pet.use(scene);
      v = new Volley(pet, LIMIT);
      v.count = v.landed = +range.value;
      pet.idle(stageIdx(scene, v.count, LIMIT));
    }, () => { scenes.delete(info.id); }); // the next tap tries again
  };

  chips.forEach((c) => c.addEventListener('click', () => {
    const info = PETS.find((p) => p.id === c.dataset.pet);
    if (info && info !== chosen) choose(info);
  }));
  range.addEventListener('input', () => { if (v) v.set(+range.value); show(); });
  mark();
  show();
  ready.then((scene) => {
    if (chosen !== visit) return;
    pet.use(scene);
    v = new Volley(pet, LIMIT);
    v.count = v.landed = +range.value;
    pet.idle(stageIdx(scene, v.count, LIMIT));
  }, () => {});
}

// ---------- reels a year, from the visitor's own number ----------
function initYear() {
  const r = $('#perDay'), d = $('#perDayN'), y = $('#year');
  const fmt = (n) => n.toLocaleString('en-US');
  const label = () => r.setAttribute('aria-valuetext', `${r.value} a day, ${fmt(+r.value * 365)} reels a year`);
  let shown = +r.value * 365, raf = 0;
  d.textContent = r.value; // a browser may bring back the slider where the visitor left it
  y.textContent = fmt(shown);
  label();
  const roll = (to) => {
    cancelAnimationFrame(raf);
    const from = shown, t0 = performance.now(), ms = reduce ? 0 : 450;
    const step = (now) => {
      const u = ms ? Math.min(1, (now - t0) / ms) : 1;
      shown = Math.round(from + (to - from) * (1 - Math.pow(1 - u, 3)));
      y.textContent = fmt(shown);
      if (u < 1) raf = requestAnimationFrame(step);
    };
    if (reduce) step(t0); else raf = requestAnimationFrame(step);
  };
  r.addEventListener('input', () => { d.textContent = r.value; label(); roll(+r.value * 365); });
}

// ---------- App limits: a reels app plays, then the "Go study." stop screen covers it ----------
// As the app: no warning before the first stop screen, and Open counts down a second a step.
const REELS = [['sk8.daily', 'golden hour push', '48.2K', '1,204'], ['wild.meadow', 'wait for the sun', '212K', '3,881'], ['swell.report', 'cleanest set this year', '91.5K', '2,047']];

function initLimits() {
  const root = $('#limitsPhone');
  const q = (s) => $(s, root);
  const scr = q('.in'), feed = q('.feed'), heart = q('.heart'), dim = q('.dim'), stop = q('.stop');
  const close = q('.close'), open = q('.open'), prog = q('.prog i'), h = q('.h'), cap = q('.cap'), n = q('.n'), c = q('.c');
  let timers = [], running = false, round = 0;
  const at = (ms, fn) => timers.push(setTimeout(fn, ms));
  const show = (i) => {
    feed.style.transform = `translateY(${-i * 100}%)`;
    [h.textContent, cap.textContent, n.textContent, c.textContent] = REELS[i];
    heart.classList.remove('on');
    prog.classList.remove('run');
    void prog.offsetWidth;
    prog.classList.add('run');
  };
  const covered = () => { prog.classList.remove('run'); dim.classList.add('on'); stop.classList.add('on'); };
  const reset = (from) => {
    feed.style.transition = 'none';
    show(from);
    void feed.offsetWidth;
    feed.style.transition = '';
    dim.classList.remove('on');
    stop.classList.remove('on', 'away');
    close.classList.remove('press');
    open.textContent = 'Open in 5s';
    open.classList.remove('ready');
    scr.classList.remove('off');
  };
  const loop = () => {
    timers = [];
    const from = round++ % 2; // skate -> meadow, then meadow -> surf
    reset(from);
    at(450, () => show(from + 1));
    at(800, () => heart.classList.add('on'));
    at(1500, covered);
    for (let s = 4; s >= 0; s--) at(1900 + (5 - s) * 1000, () => { open.textContent = s ? `Open in ${s}s` : 'Open'; open.classList.toggle('ready', !s); });
    at(7700, () => close.classList.add('press'));
    at(7900, () => { close.classList.remove('press'); stop.classList.add('away'); dim.classList.remove('on'); scr.classList.add('off'); });
    at(8600, loop);
  };
  if (reduce) { show(1); covered(); return; }
  whileSeen(root, 0.35, () => { if (running) return; running = true; round = 0; loop(); }, () => {
    running = false;
    timers.forEach(clearTimeout);
    timers = [];
  });
}

// ---------- final: the pet, fresh, hops when it comes into view ----------
function initFinal() {
  const box = $('#finalPet');
  const pet = petIn(box);
  ready.then((scene) => {
    pet.use(scene);
    whileSeen(box, 0.6, () => hop(box), () => {});
  }, () => {});
}

// ---------- chrome: rise-ins, the top bar's hairline, the phone dock ----------
function initChrome() {
  if (!reduce) {
    const io = new IntersectionObserver((es) => es.forEach((e) => {
      if (!e.isIntersecting) return;
      e.target.classList.add('in');
      io.unobserve(e.target);
    }), { threshold: 0.15 });
    $$('.reveal').forEach((r) => {
      if (r.getBoundingClientRect().top < innerHeight) return; // already on the first screen
      r.classList.add('armed');
      io.observe(r);
    });
  }

  const bar = $('.bar');
  const line = () => bar.classList.toggle('lined', scrollY > 8);
  addEventListener('scroll', line, { passive: true });
  line();

  const dock = $('#dock');
  let ctaGone = false, atEnd = false, inStory = false;
  const sync = () => {
    const on = ctaGone && !atEnd && !inStory;
    dock.classList.toggle('on', on);
    dock.inert = !on;
  };
  new IntersectionObserver(([e]) => { ctaGone = !e.isIntersecting && e.boundingClientRect.top < 0; sync(); }).observe($('#heroCta'));
  new IntersectionObserver(([e]) => { atEnd = e.isIntersecting; sync(); }).observe($('#get'));
  new IntersectionObserver(([e]) => { inStory = e.isIntersecting; sync(); }, { rootMargin: '-40% 0px -40% 0px' }).observe($('#how'));
  sync();
}

initChrome();
initHero();
initStory();
initSeeIt();
initYear();
initLimits();
initFinal();

