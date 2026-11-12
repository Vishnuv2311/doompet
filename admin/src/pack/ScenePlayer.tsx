import { useEffect, useRef, useState } from "react";
import type { Pack } from "./readPack";
import { clipMs, frameAt, stageClips } from "./timeline";
import { usePictures, type Picture } from "./usePictures";

const SIZE = 240;
type Playing = { clip: string; loop: boolean; t0: number; then: string | null };

function reducedMotion(): boolean {
  try {
    return window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  } catch {
    return false;
  }
}

function stageLabel(pack: Pack, i: number): string {
  return i === pack.stages.length - 1 ? "End" : `${i + 1} · ${Math.round(pack.stages[i].from * 100)}%`;
}

function draw(canvas: HTMLCanvasElement, pic: Picture | undefined) {
  const ctx = canvas.getContext("2d");
  if (!ctx) return;
  const px = canvas.width;
  ctx.clearRect(0, 0, px, px);
  if (pic?.image) {
    const im = pic.image;
    const k = Math.min(px / im.naturalWidth, px / im.naturalHeight);
    const w = im.naturalWidth * k;
    const h = im.naturalHeight * k;
    ctx.drawImage(im, (px - w) / 2, (px - h) / 2, w, h);
  } else if (pic?.broken) {
    ctx.fillStyle = "#9ca3af";
    ctx.fillRect(0, 0, px, px);
    ctx.fillStyle = "#111827";
    ctx.font = `${Math.round(px / 16)}px sans-serif`;
    ctx.textAlign = "center";
    ctx.fillText("Can't show this picture", px / 2, px / 2);
  }
}

const ids = new WeakMap<Pack, number>();
let nextId = 1;

/** A new pack starts a fresh player: the inner one is keyed by the pack. */
export function ScenePlayer({ pack }: { pack: Pack }) {
  let id = ids.get(pack);
  if (id === undefined) ids.set(pack, (id = nextId++));
  return <Player key={id} pack={pack} />;
}

function Player({ pack }: { pack: Pack }) {
  const pictures = usePictures(pack);
  const [stage, setStage] = useState(0);
  const [started, setStarted] = useState(() => !reducedMotion());
  const canvas = useRef<HTMLCanvasElement>(null);
  const playing = useRef<Playing>({ clip: pack.stages[0].idle, loop: true, t0: 0, then: null });
  const picsRef = useRef(pictures);
  picsRef.current = pictures;
  const [, redraw] = useState(0);

  const play = (clip: string, loop: boolean, then: string | null) => {
    playing.current = { clip, loop, t0: performance.now(), then };
    setStarted(true);
    redraw((n) => n + 1);
  };
  const chooseStage = (i: number) => {
    setStage(i);
    play(pack.stages[i].idle, true, null);
  };

  useEffect(() => {
    const c = canvas.current;
    if (!c) return;
    const dpr = Math.max(1, window.devicePixelRatio || 1);
    c.width = Math.round(SIZE * dpr);
    c.height = Math.round(SIZE * dpr);
    let raf = 0;
    let shown = -2;
    const show = (now: number) => {
      let p = playing.current;
      if (!pack.clips[p.clip]) p = playing.current = { clip: pack.stages[stage]?.idle ?? pack.stages[0].idle, loop: true, t0: now, then: null };
      if (!started) now = p.t0;
      if (!p.loop && p.then && pack.clips[p.then] && now - p.t0 >= clipMs(pack.clips[p.clip])) {
        p = playing.current = { clip: p.then, loop: true, t0: now, then: null };
      }
      const id = frameAt(pack.clips[p.clip], now - p.t0, p.loop);
      const pic = picsRef.current[id];
      const key = id * 4 + (pic?.image ? 1 : 0) + (pic?.broken ? 2 : 0);
      if (key !== shown) {
        shown = key;
        draw(c, pic);
      }
    };
    const tick = (now: number) => {
      raf = 0;
      if (document.hidden) return;
      show(now);
      if (started) raf = requestAnimationFrame(tick);
    };
    const kick = () => {
      if (!raf && !document.hidden) raf = requestAnimationFrame(tick);
    };
    const onVisible = () => {
      if (document.hidden && raf) {
        cancelAnimationFrame(raf);
        raf = 0;
      } else kick();
    };
    document.addEventListener("visibilitychange", onVisible);
    kick();
    return () => {
      document.removeEventListener("visibilitychange", onVisible);
      if (raf) cancelAnimationFrame(raf);
    };
  }, [pack, started, pictures, stage, playing.current]);

  const chip = (on: boolean) =>
    `rounded-full border px-3 py-1 text-sm ${on ? "border-orange-700 bg-orange-700 text-white" : "border-neutral-300 bg-white text-neutral-900"}`;
  const clips = stageClips(pack, stage);

  return (
    <div className="flex max-w-full flex-col gap-3">
      <div className="flex flex-wrap gap-2" role="group" aria-label="Stages">
        {pack.stages.map((_, i) => (
          <button key={i} type="button" className={chip(i === stage)} onClick={() => chooseStage(i)}>
            {stageLabel(pack, i)}
          </button>
        ))}
      </div>
      <canvas ref={canvas} style={{ width: SIZE, height: SIZE }} className="rounded-md bg-neutral-100" role="img" aria-label="Scene preview" />
      <div className="flex flex-wrap gap-2">
        {!started ? (
          <button type="button" className={chip(true)} onClick={() => play(playing.current.clip, playing.current.loop, playing.current.then)}>
            Play
          </button>
        ) : null}
        {clips.map((c) => (
          <button
            key={c.label}
            type="button"
            className={chip(false)}
            onClick={() => play(c.clip, c.loop, c.loop ? null : pack.stages[stage].idle)}
          >
            {c.label}
          </button>
        ))}
        {pack.thrown ? (
          <button type="button" className={chip(false)} onClick={() => play(pack.thrown!, true, null)}>
            Thrown
          </button>
        ) : null}
        {pack.thrower ? (
          <button type="button" className={chip(false)} onClick={() => play(pack.thrower!, true, null)}>
            Thrower
          </button>
        ) : null}
      </div>
    </div>
  );
}
