// The home page: one pet per visit, hit by reels in the hero, the scroll story, See for yourself,
// the App limits phone and the reels-a-year number. Loops run only while on screen, never with reduced motion.
import { LIMIT, pickPet, loadScene, preload, Pet, Volley, bubbleFor } from './story.js';

const reduce = matchMedia('(prefers-reduced-motion: reduce)').matches;
const $ = (s, root = document) => root.querySelector(s);
const $$ = (s, root = document) => [...root.querySelectorAll(s)];

// One pet per visit, the same one all the way down
const visit = pickPet(location.search, Math.random);
$$('.petname').forEach((e) => { e.textContent = visit.name; });

// The visit's scene, loaded once and shared; its first frame shows while the rest load
const firstFrame = `/scenes/${visit.id}/f000.webp`;
const ready = loadScene(visit.id).then(async (scene) => { await preload(scene); return scene; });
ready.catch(() => {}); // a scene that won't load leaves the pets as they are

// A pet in a box, still under reduced motion, playing the visit's scene once it is ready
function petIn(box) {
  const pet = new Pet(box);
  pet.still = reduce;
  const img = $('img.pet', box);
  if (img) img.src = firstFrame;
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
    whileSeen(stage, 0.2, () => { if (!timer) timer = setInterval(tick, 1800); }, () => { clearInterval(timer); timer = 0; });
  }, () => {});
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
initFinal();

