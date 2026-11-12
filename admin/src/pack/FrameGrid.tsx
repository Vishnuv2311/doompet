import type { Pack } from "./readPack";
import { usePictures } from "./usePictures";

/** Every frame at 96 px with its number; a flagged frame gets a red ring and the flag's name. All text is plain. */
export function FrameGrid({ pack, flags }: { pack: Pack; flags?: { frame: number; flag: string }[] }) {
  const pictures = usePictures(pack);
  return (
    <ul className="grid grid-cols-[repeat(auto-fill,minmax(96px,1fr))] gap-3">
      {pack.frames.map((f, i) => {
        const hits = (flags ?? []).filter((x) => x.frame === i);
        const pic = pictures[i];
        return (
          <li key={i} className="flex flex-col items-center gap-1 text-xs">
            <div className={`flex h-24 w-24 items-center justify-center rounded-md bg-neutral-100 ${hits.length ? "ring-2 ring-red-600" : ""}`}>
              {pic?.broken ? (
                <span className="bg-neutral-400 p-1 text-center text-neutral-900">Can't show this picture</span>
              ) : pic ? (
                <img src={pic.url} alt={`Frame ${i + 1}`} className="max-h-24 max-w-24 object-contain" />
              ) : null}
            </div>
            <span>{i + 1}</span>
            {hits.map((h, k) => (
              <span key={k} className="font-semibold text-red-700">{h.flag}</span>
            ))}
          </li>
        );
      })}
    </ul>
  );
}
