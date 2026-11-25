import type { CSSProperties } from "react";

const patterns = {
  "0": "01110 10001 10001 10001 10001 10001 01110",
  "1": "00100 01100 00100 00100 00100 00100 01110",
  "2": "01110 10001 00001 00010 00100 01000 11111",
  "3": "11110 00001 00001 01110 00001 00001 11110",
  "4": "00010 00110 01010 10010 11111 00010 00010",
  "5": "11111 10000 10000 11110 00001 00001 11110",
  "6": "01110 10000 10000 11110 10001 10001 01110",
  "7": "11111 00001 00010 00100 01000 01000 01000",
  "8": "01110 10001 10001 01110 10001 10001 01110",
  "9": "01110 10001 10001 01111 00001 00001 01110",
  ":": "0 0 1 0 1 0 0",
};

const glyphStyles = new Map<string, CSSProperties>();
for (const [character, pattern] of Object.entries(patterns)) {
  const shadows: string[] = [];
  pattern.split(" ").forEach((row, y) => {
    [...row].forEach((cell, x) => {
      if (cell === "1") shadows.push(`${x + 1}em ${y}em 0 currentColor`);
    });
  });
  glyphStyles.set(character, { "--fn-dot-shadow": shadows.join(",") } as CSSProperties);
}

export function DotMatrixTime({ value }: { value: string }) {
  const characters = [...value];
  if (characters.some((character) => !glyphStyles.has(character))) return <span>{value}</span>;

  return (
    <span className="fn-dot-readout">
      <span className="sr-only">{value}</span>
      <span className="fn-dot-readout-cells" aria-hidden="true">
        {characters.map((character, index) => (
          <span key={index} className="fn-dot-glyph" data-colon={character === ":" || undefined}
            style={glyphStyles.get(character)} />
        ))}
      </span>
    </span>
  );
}
