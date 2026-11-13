import type { FrameFlag } from "../../../functions/src/adminTypes";
import { flagsByFrame } from "./frameFlags";
import type { Pack } from "./readPack";
import { usePictures } from "./usePictures";

/** Every frame at 96 px with its number; a flagged frame (found by its file name) gets a red ring and the flag in words. All text is plain. */
export function FrameGrid({ pack, flags }: { pack: Pack; flags?: FrameFlag[] }) {
  const pictures = usePictures(pack);
  const flagged = flagsByFrame(flags ?? [], pack.frames.map((f) => f.name));
  return (
    <ul className="grid grid-cols-[repeat(auto-fill,minmax(96px,1fr))] gap-3">
      {pack.frames.map((f, i) => {
        const hits = flagged[i];
        const pic = pictures[i];
        return (
          <li key={i} className="flex flex-col items-center gap-1 text-xs" data-frame={i + 1} {...(hits.length ? { "data-flagged": "" } : {})}>
            <div className={`flex h-24 w-24 items-center justify-center rounded-md bg-neutral-100 ${hits.length ? "ring-2 ring-red-600" : ""}`}>
              {pic?.broken ? (
                <span className="bg-neutral-400 p-1 text-center text-neutral-900">Can't show this picture</span>
              ) : pic ? (
                <img src={pic.url} alt={`Frame ${i + 1}`} className="max-h-24 max-w-24 object-contain" />
              ) : null}
            </div>
            <span>{i + 1}</span>
            {hits.map((h, k) => (
              <span key={k} className="font-semibold text-red-700">{h}</span>
            ))}
          </li>
        );
      })}
    </ul>
  );
}
