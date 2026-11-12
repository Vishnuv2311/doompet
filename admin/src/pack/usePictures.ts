import { useEffect, useState } from "react";
import type { Pack } from "./readPack";

export type Picture = { url: string; image: HTMLImageElement | null; broken: boolean };

const NONE: Picture[] = [];

/** Object URLs for a pack's frames, decoded; released when the pack changes or the component goes away. */
export function usePictures(pack: Pack): Picture[] {
  const [state, setState] = useState<{ pack: Pack; list: Picture[] } | null>(null);
  useEffect(() => {
    let alive = true;
    const urls = pack.frames.map((f) => URL.createObjectURL(new Blob([f.bytes as BlobPart], { type: "image/webp" })));
    const list: Picture[] = urls.map((url) => ({ url, image: null, broken: false }));
    setState({ pack, list: list.slice() });
    urls.forEach((url, i) => {
      const img = new Image();
      img.onload = () => {
        if (!alive) return;
        list[i] = { url, image: img, broken: false };
        setState({ pack, list: list.slice() });
      };
      img.onerror = () => {
        if (!alive) return;
        list[i] = { url, image: null, broken: true };
        setState({ pack, list: list.slice() });
      };
      img.src = url;
    });
    return () => {
      alive = false;
      urls.forEach((u) => URL.revokeObjectURL(u));
    };
  }, [pack]);
  // never hand back pictures (and revoked URLs) of another pack
  return state && state.pack === pack ? state.list : NONE;
}
