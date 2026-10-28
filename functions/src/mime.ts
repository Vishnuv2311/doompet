// The media type of an image from its first bytes. OpenAI rejects uploads typed as
// application/octet-stream, and the app's photo is JPEG while made images are PNG.
export type ImageType = "image/png" | "image/jpeg" | "image/webp";

export function imageType(bytes: Buffer): ImageType {
  if (bytes.length >= 4 && bytes.readUInt32BE(0) === 0x89504e47) return "image/png";
  if (bytes.length >= 3 && bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) return "image/jpeg";
  if (bytes.length >= 12 && bytes.toString("latin1", 0, 4) === "RIFF" && bytes.toString("latin1", 8, 12) === "WEBP") {
    return "image/webp";
  }
  throw new Error("Not a PNG, JPEG or WebP image");
}
