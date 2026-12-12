import { useEffect, useRef, useState } from "react";

const databaseName = "fieldnote-appearance";
const storeName = "images";
type ImageKey = "wallpaper" | "ascii";
const imageTypes = new Set(["image/png", "image/jpeg", "image/webp"]);
export const maxImageBytes = 16 * 1024 * 1024;

async function imageRequest<T>(
  mode: IDBTransactionMode,
  request: (store: IDBObjectStore) => { readonly result: T },
): Promise<T> {
  const database = await new Promise<IDBDatabase>((resolve, reject) => {
    const open = indexedDB.open(databaseName, 1);
    open.onupgradeneeded = () => open.result.createObjectStore(storeName);
    open.onsuccess = () => resolve(open.result);
    open.onerror = () => reject(open.error);
  });
  try {
    return await new Promise<T>((resolve, reject) => {
      const transaction = database.transaction(storeName, mode);
      transaction.onabort = () => reject(transaction.error);
      try {
        const result = request(transaction.objectStore(storeName));
        transaction.oncomplete = () => resolve(result.result);
      } catch (error) {
        transaction.abort();
        reject(error);
      }
    });
  } finally {
    database.close();
  }
}

export async function validateImage(file: Blob) {
  if (!imageTypes.has(file.type) || file.size > maxImageBytes || file.size === 0) {
    throw new Error("请选择 16 MB 以内的 JPG、PNG 或 WebP 图片。");
  }
  const bitmap = await createImageBitmap(file).catch(() => { throw new Error("无法打开这张图片，请换一张。"); });
  const tooLarge = bitmap.width * bitmap.height > 40_000_000;
  bitmap.close();
  if (tooLarge) throw new Error("请选择像素总数不超过 4000 万的图片。");
}

export interface AppearanceImages { wallpaper: Blob | null; ascii: Blob | null }

export function replaceImages(images: AppearanceImages) {
  return imageRequest<IDBValidKey | undefined>("readwrite", (store) => {
    if (images.wallpaper) store.put(images.wallpaper, "wallpaper");
    else store.delete("wallpaper");
    return images.ascii ? store.put(images.ascii, "ascii") : store.delete("ascii");
  });
}

export function useAppearanceImage(key: ImageKey) {
  const [image, setImage] = useState<Blob | null>(null);
  const [url, setUrl] = useState<string | null>(null);
  const [busy, setBusy] = useState(true);
  const [readFailed, setReadFailed] = useState(false);
  const [error, setError] = useState("");
  const pending = useRef(true);

  useEffect(() => {
    let active = true;
    imageRequest("readonly", (store) => store.get(key))
      .then((saved) => { if (active && saved instanceof Blob) setImage(saved); })
      .catch(() => {
        if (!active) return;
        setReadFailed(true);
        setError("无法读取已保存的图片。");
      })
      .finally(() => {
        if (active) {
          pending.current = false;
          setBusy(false);
        }
      });
    return () => { active = false; };
  }, [key]);

  useEffect(() => {
    const nextUrl = image ? URL.createObjectURL(image) : null;
    setUrl(nextUrl);
    return () => { if (nextUrl) URL.revokeObjectURL(nextUrl); };
  }, [image]);

  async function change(file: File | null) {
    if (pending.current) return;
    pending.current = true;
    setBusy(true);
    setError("");
    try {
      if (file) await validateImage(file);

      try {
        if (file) await imageRequest("readwrite", (store) => store.put(file, key));
        else await imageRequest("readwrite", (store) => store.delete(key));
      } catch {
        throw new Error("无法保存图片设置，请稍后重试。");
      }
      setReadFailed(false);
      setImage(file);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "图片操作失败，请稍后重试。");
    } finally {
      pending.current = false;
      setBusy(false);
    }
  }

  function restored(value: Blob | null) {
    setImage(value);
    setReadFailed(false);
    setError("");
  }

  return { url, busy, error, change, image, readFailed, restored };
}

export type AppearanceImage = ReturnType<typeof useAppearanceImage>;
