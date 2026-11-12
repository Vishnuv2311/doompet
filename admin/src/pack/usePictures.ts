import { useEffect, useState } from "react";
import type { Pack } from "./readPack";

export type Picture = { url: string; image: HTMLImageElement | null; broken: boolean };

/** Object URLs for a pack's frames, decoded; released when the pack changes or the component goes away. */
export function usePictures(pack: Pack): Picture[] {
  const [pictures, setPictures] = useState<Picture[]>([]);
  useEffect(() => {
    let alive = true;
    const urls = pack.frames.map((f) => URL.createObjectURL(new Blob([f.bytes as BlobPart], { type: "image/webp" })));
    const list: Picture[] = urls.map((url) => ({ url, image: null, broken: false }));
    setPictures(list.slice());
    urls.forEach((url, i) => {
      const img = new Image();
      img.onload = () => {
        if (!alive) return;
        list[i] = { url, image: img, broken: false };
        setPictures(list.slice());
      };
      img.onerror = () => {
        if (!alive) return;
        list[i] = { url, image: null, broken: true };
        setPictures(list.slice());
      };
      img.src = url;
    });
    return () => {
      alive = false;
      urls.forEach((u) => URL.revokeObjectURL(u));
    };
  }, [pack]);
  return pictures;
}
