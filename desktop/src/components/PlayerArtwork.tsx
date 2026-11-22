import type { CSSProperties } from "react";
import { Music2 } from "lucide-react";
import type { Track } from "../types";
import type { Appearance } from "./AppearanceSettings";

interface Props {
  track: Track | null;
  cover: Appearance["cover"];
  progress: number;
}

export function PlayerArtwork({ track, cover, progress }: Props) {
  const image = track?.cover_url
    ? <img className="fn-artwork-image" src={track.cover_url} referrerPolicy="no-referrer" alt="" />
    : <Music2 className="fn-artwork-placeholder" />;
  const part = Math.max(0, Math.min(1, progress));

  return (
    <span className="fn-artwork" data-cover={cover} aria-hidden="true">
      <span className="fn-artwork-frame" />
      <span className="fn-artwork-well">
        {(cover === "vinyl" || cover === "cd") && (
          <span className="fn-artwork-disc">
            <span className="fn-artwork-disc-label">{image}</span>
          </span>
        )}
        {cover === "cassette" && (
          <span className="fn-artwork-cassette">
            <span className="fn-cassette-label">{image}<span>{track?.title || "FIELDNOTE"}</span></span>
            <span className="fn-cassette-window">
              {[1 - part * 0.72, 0.28 + part * 0.72].map((amount, side) => (
                <span className="fn-cassette-spool" key={side} style={{ "--fn-tape": 0.38 + amount * 0.62 } as CSSProperties}>
                  <span className="fn-cassette-tape" />
                  <span className="fn-cassette-hub" />
                </span>
              ))}
            </span>
          </span>
        )}
        {(cover === "square" || cover === "paper") && <span className="fn-artwork-photo">{image}</span>}
      </span>
    </span>
  );
}
