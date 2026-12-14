"use client";

import { useEffect, useId, useRef, useState } from "react";
import { ImagePlusIcon, RepeatIcon } from "@/components/icons";
import { api, imageUrl, MAX_UPLOAD_BYTES, type DatasetImage, type Query } from "@/lib/api";
import { cn } from "@/lib/cn";
import { MAX_SOURCE_BYTES, prepareUpload, UnreadableImageError } from "@/lib/prepare-upload";

/**
 * Left-hand panel: the current query, an upload drop zone and a browsable
 * sample of the dataset filtered by class.
 */
export function QueryPicker({
  classes,
  query,
  onQuery,
}: {
  classes: string[];
  query: Query | null;
  onQuery: (q: Query) => void;
}) {
  const [label, setLabel] = useState("");
  const [seed, setSeed] = useState(1);
  const [images, setImages] = useState<DatasetImage[] | null>(null);
  const [galleryError, setGalleryError] = useState<string | null>(null);
  const [uploadError, setUploadError] = useState<string | null>(null);
  const [dragging, setDragging] = useState(false);
  const fileRef = useRef<HTMLInputElement>(null);
  const filterId = useId();

  useEffect(() => {
    let cancelled = false;
    api
      .images({ label, seed, n: 24 })
      .then((r) => {
        if (!cancelled) {
          setImages(r.images);
          setGalleryError(null);
        }
      })
      .catch((e: Error) => !cancelled && setGalleryError(e.message));
    return () => {
      cancelled = true;
    };
  }, [label, seed]);

  async function acceptFile(file: File | undefined) {
    if (!file) return;
    // Some systems leave HEIC/AVIF with an empty type, so only reject non-image types we know about.
    if (file.type && !file.type.startsWith("image/")) {
      setUploadError("That file isn’t an image. Use a JPG, PNG, WebP, GIF or BMP.");
      return;
    }
    if (file.size > MAX_SOURCE_BYTES) {
      setUploadError("Images must be under 40 MB.");
      return;
    }
    try {
      const upload = await prepareUpload(file);
      if (upload.size > MAX_UPLOAD_BYTES) {
        setUploadError("That image is too large to upload, even after resizing.");
        return;
      }
      setUploadError(null);
      onQuery({ kind: "upload", file: upload, previewUrl: URL.createObjectURL(file) });
    } catch (e) {
      setUploadError(e instanceof UnreadableImageError ? e.message : "Couldn’t read that image.");
    }
  }

  const current =
    query?.kind === "dataset"
      ? { src: imageUrl(query.image.id), title: query.image.label, sub: query.image.path }
      : query?.kind === "upload"
        ? { src: query.previewUrl, title: "Your upload", sub: query.file.name }
        : null;

  return (
    <div className="flex flex-col gap-5">
      <div className="rounded-lg border bg-card/60 p-3">
        <p className="mb-2 font-mono text-[11px] tracking-wider text-muted-foreground uppercase">
          query
        </p>
        <div className="flex items-center gap-3">
          {current ? (
            // eslint-disable-next-line @next/next/no-img-element
            <img
              src={current.src}
              alt={`Query image: ${current.title}`}
              width={112}
              height={84}
              className="h-21 w-28 shrink-0 rounded-md object-cover ring-2 ring-primary"
            />
          ) : (
            <div className="grid h-21 w-28 shrink-0 place-items-center rounded-md border border-dashed text-muted-foreground">
              <ImagePlusIcon className="size-5" />
            </div>
          )}
          <div className="min-w-0">
            <p className="truncate font-medium" title={current?.title}>
              {current?.title ?? "No query yet"}
            </p>
            <p className="truncate font-mono text-xs text-muted-foreground" title={current?.sub}>
              {current?.sub ?? "pick an image below or upload one"}
            </p>
          </div>
        </div>
      </div>

      <div>
        <button
          type="button"
          onClick={() => fileRef.current?.click()}
          onDragOver={(e) => {
            e.preventDefault();
            setDragging(true);
          }}
          onDragLeave={() => setDragging(false)}
          onDrop={(e) => {
            e.preventDefault();
            setDragging(false);
            void acceptFile(e.dataTransfer.files[0]);
          }}
          className={cn(
            "flex w-full items-center justify-center gap-2 rounded-lg border border-dashed px-4 py-4 font-mono text-xs text-muted-foreground transition-colors hover:border-primary/60 hover:text-foreground",
            dragging && "border-primary bg-primary/10 text-foreground",
          )}
        >
          <ImagePlusIcon className="size-4" />
          drop an image or click to upload · jpg, png, webp, gif
        </button>
        <input
          ref={fileRef}
          type="file"
          accept="image/*"
          className="sr-only"
          tabIndex={-1}
          aria-label="Upload a query image"
          onChange={(e) => {
            void acceptFile(e.target.files?.[0]);
            e.target.value = "";
          }}
        />
        {uploadError ? (
          <p role="alert" className="mt-2 text-sm text-bad">
            {uploadError}
          </p>
        ) : null}
      </div>

      <div>
        <div className="mb-2 flex items-end gap-2">
          <div className="flex-1">
            <label
              htmlFor={filterId}
              className="mb-1 block font-mono text-[11px] tracking-wider text-muted-foreground uppercase"
            >
              browse the dataset
            </label>
            <select
              id={filterId}
              value={label}
              onChange={(e) => setLabel(e.target.value)}
              className="h-9 w-full rounded-md border bg-card px-2 text-base sm:text-sm"
            >
              <option value="">All classes</option>
              {classes.map((c) => (
                <option key={c} value={c}>
                  {c}
                </option>
              ))}
            </select>
          </div>
          <button
            type="button"
            onClick={() => setSeed((s) => s + 1)}
            className="inline-flex h-9 items-center gap-1.5 rounded-md border px-3 font-mono text-xs text-muted-foreground transition-colors hover:text-foreground"
          >
            <RepeatIcon className="size-3.5" />
            shuffle
          </button>
        </div>

        {galleryError ? (
          <p role="alert" className="text-sm text-bad">
            Couldn’t load the dataset: {galleryError}
          </p>
        ) : (
          <ul className="grid max-h-[26rem] grid-cols-4 gap-1.5 overflow-y-auto pr-1">
            {(images ?? Array.from({ length: 16 }, () => null)).map((img, i) => (
              <li key={img?.id ?? `s${i}`}>
                {img ? (
                  <button
                    type="button"
                    onClick={() => onQuery({ kind: "dataset", image: img })}
                    className={cn(
                      "block w-full overflow-hidden rounded-md ring-2 ring-transparent transition hover:ring-primary/70",
                      query?.kind === "dataset" && query.image.id === img.id && "ring-primary",
                    )}
                    aria-label={`Search with ${img.label} image ${img.path}`}
                  >
                    {/* eslint-disable-next-line @next/next/no-img-element */}
                    <img
                      src={imageUrl(img.id)}
                      alt=""
                      width={96}
                      height={72}
                      loading="lazy"
                      decoding="async"
                      className="aspect-[4/3] w-full object-cover"
                    />
                  </button>
                ) : (
                  <div className="aspect-[4/3] animate-pulse rounded-md bg-muted" />
                )}
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}
