import { useState } from "react";
import type { Track } from "../types";

export function TrackCover({ track }: { track?: Track | null }) {
  const [failed, setFailed] = useState("");
  const url = track?.cover_url;
  return (
    <span className="fn-thumb" aria-hidden="true">
      {url && url !== failed && (
        <img src={url} loading="lazy" referrerPolicy="no-referrer" alt="" onError={() => setFailed(url)} />
      )}
    </span>
  );
}
