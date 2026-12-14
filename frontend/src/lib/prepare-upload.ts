// The Java engine decodes with javax.imageio, which reads JPEG, PNG, BMP and GIF
// only. Anything else the *browser* can decode (WebP, AVIF, HEIC in Safari…) is
// re-encoded to PNG here before upload. Large photos are also scaled down: the
// engine works at 256 px anyway, so sending more pixels only slows the upload.

const ENGINE_TYPES = new Set(["image/jpeg", "image/png", "image/bmp", "image/gif"]);
const MAX_SIDE = 1024;
export const MAX_SOURCE_BYTES = 40 * 1024 * 1024;

export class UnreadableImageError extends Error {}

export async function prepareUpload(file: File): Promise<File> {
  let bitmap: ImageBitmap;
  try {
    bitmap = await createImageBitmap(file);
  } catch {
    // The browser can't decode it; the engine might still (e.g. an unusual BMP).
    if (ENGINE_TYPES.has(file.type)) return file;
    throw new UnreadableImageError(
      "Your browser can’t read that file as an image. Try a JPG, PNG, WebP, GIF or BMP.",
    );
  }

  const scale = Math.min(1, MAX_SIDE / Math.max(bitmap.width, bitmap.height));
  if (ENGINE_TYPES.has(file.type) && scale === 1) {
    bitmap.close();
    return file; // already a format the engine reads, and small enough
  }

  const width = Math.max(1, Math.round(bitmap.width * scale));
  const height = Math.max(1, Math.round(bitmap.height * scale));
  const canvas = document.createElement("canvas");
  canvas.width = width;
  canvas.height = height;
  const ctx = canvas.getContext("2d");
  if (!ctx) {
    bitmap.close();
    throw new UnreadableImageError("Couldn’t prepare the image for upload.");
  }
  ctx.imageSmoothingQuality = "high";
  ctx.drawImage(bitmap, 0, 0, width, height);
  bitmap.close();

  const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, "image/png"));
  if (!blob) throw new UnreadableImageError("Couldn’t prepare the image for upload.");
  return new File([blob], file.name, { type: "image/png" });
}
