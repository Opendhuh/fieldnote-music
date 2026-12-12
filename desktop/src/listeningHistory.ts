import type { PlayHistoryItem } from "./types";

const legacyKey = "fn_history";
let database: Promise<IDBDatabase> | undefined;
let pending: Promise<unknown> = Promise.resolve();

export function legacyHistory(): PlayHistoryItem[] {
  try {
    const rows: unknown = JSON.parse(localStorage.getItem(legacyKey) ?? "[]");
    return Array.isArray(rows) ? rows.filter((row) => row && typeof row.id === "string"
      && typeof row.date_key === "string" && Number.isFinite(row.played_at) && row.track) : [];
  } catch {
    return [];
  }
}

function storeRequest<T>(db: IDBDatabase, mode: IDBTransactionMode, run: (store: IDBObjectStore) => T): Promise<T> {
  return new Promise((resolve, reject) => {
    const transaction = db.transaction("entries", mode);
    transaction.onabort = () => reject(transaction.error ?? new Error("听歌记录保存失败"));
    try {
      const result = run(transaction.objectStore("entries"));
      transaction.oncomplete = () => resolve(result);
    } catch (error) {
      transaction.abort();
      reject(error);
    }
  });
}

function openHistory() {
  database ??= new Promise<IDBDatabase>((resolve, reject) => {
    const request = indexedDB.open("fieldnote-listening", 1);
    request.onupgradeneeded = () => request.result.createObjectStore("entries", { keyPath: "id" });
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  }).then(async (db) => {
    try {
      const old = legacyHistory();
      if (old.length > 0) {
        await storeRequest(db, "readwrite", (store) => {
          for (const row of old) store.put(row);
        });
        localStorage.removeItem(legacyKey);
      }
      return db;
    } catch (error) {
      db.close();
      throw error;
    }
  }).catch((error) => {
    database = undefined;
    throw error;
  });
  return database;
}

export function serializeHistory<T>(run: () => Promise<T>): Promise<T> {
  const result = pending.then(run);
  pending = result.catch(() => {});
  return result;
}

export function loadListeningHistory() {
  return serializeHistory(async () => {
    const db = await openHistory();
    const request = await storeRequest(db, "readonly", (store) => store.getAll());
    return (request.result as PlayHistoryItem[]).sort((a, b) => b.played_at - a.played_at);
  });
}

export function appendListeningHistory(entry: PlayHistoryItem) {
  return serializeHistory(async () => storeRequest(await openHistory(), "readwrite", (store) => { store.put(entry); }));
}

// Called within the same serialized operation as the other restore writes.
export async function replaceListeningHistory(entries: PlayHistoryItem[]) {
  return storeRequest(await openHistory(), "readwrite", (store) => {
    store.clear();
    for (const entry of entries) store.add(entry);
  });
}

