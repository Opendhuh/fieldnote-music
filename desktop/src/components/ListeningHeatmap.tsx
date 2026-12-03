import { useMemo, useRef, type CSSProperties } from "react";
import { todayKey } from "../types";

const monthLabels = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
const thresholds = [1, 4, 8, 15];
const arrowSteps: Record<string, number> = { ArrowLeft: -7, ArrowRight: 7, ArrowUp: -1, ArrowDown: 1 };

interface HeatmapProps {
  year: number;
  counts: ReadonlyMap<string, number>;
  onSelect: (date: string) => void;
}

export function calendarMonth(year: number, month: number) {
  const leading = (new Date(year, month - 1, 1).getDay() + 6) % 7;
  const lastDay = new Date(year, month, 0).getDate();
  const days = Array.from({ length: lastDay }, (_, index) => todayKey(new Date(year, month - 1, index + 1)));
  return { leading, days };
}

function level(count: number) {
  return thresholds.reduce((result, minimum) => result + Number(count >= minimum), 0);
}

export function AnnualListeningHeatmap({ year, counts, onSelect, selectedDay }: HeatmapProps & { selectedDay: string }) {
  const grid = useRef<HTMLDivElement>(null);
  const layout = useMemo(() => {
    const months: number[] = [];
    const start = calendarMonth(year, 1).leading;
    const slots = Array<string | null>(start).fill(null);
    for (let month = 1; month <= 12; month++) {
      months.push(Math.floor(slots.length / 7) + 1);
      slots.push(...calendarMonth(year, month).days);
    }
    return { months, slots, start, weeks: Math.ceil(slots.length / 7) };
  }, [year]);
  const total = layout.slots.reduce((sum, date) => sum + (date ? counts.get(date) ?? 0 : 0), 0);

  return (
    <section className="fn-year-heatmap" aria-label={`${year} 年听歌热力图`}>
      <header className="fn-heatmap-header">
        <h3>ANNUAL MATRIX <span>/ {year}</span></h3>
        <div className="fn-heatmap-readout">
          <span aria-label={`全年 ${total} 次播放`}>TOTAL <strong>{total}</strong></span>
          <span className="fn-heatmap-legend" role="img" aria-label="亮度档位：1 至 3、4 至 7、8 至 14、15 次及以上">
            {thresholds.map((threshold, index) => (
              <span key={threshold} className="fn-heatmap-dot" data-level={index + 1}
                title={index === thresholds.length - 1 ? `${threshold}+ 次` : `${threshold}–${thresholds[index + 1] - 1} 次`} />
            ))}
          </span>
        </div>
      </header>
      <div className="fn-heatmap-body" style={{ "--fn-heatmap-weeks": layout.weeks } as CSSProperties}>
        <div className="fn-heatmap-months" aria-hidden="true">
          {monthLabels.map((label, index) => <span key={label} style={{ gridColumnStart: layout.months[index] }}>{label}</span>)}
        </div>
        <div ref={grid} className="fn-heatmap-grid" role="group" aria-label="用方向键选择日期">
          {layout.slots.map((date, index) => {
            if (!date) return <span key={`leading-${index}`} aria-hidden="true" />;
            const count = counts.get(date) ?? 0;
            const label = `${date}，${count} 次播放`;
            return (
              <button key={date} type="button" data-date={date} className="fn-heatmap-day" title={label} aria-label={label}
                aria-pressed={date === selectedDay} tabIndex={date === selectedDay ? 0 : -1} onClick={() => onSelect(date)}
                onKeyDown={(event) => {
                  const step = arrowSteps[event.key];
                  if (step === undefined && event.key !== "Home" && event.key !== "End") return;
                  event.preventDefault();
                  event.stopPropagation();
                  const last = layout.slots.length - 1;
                  const next = event.key === "Home" ? layout.start : event.key === "End" ? last
                    : Math.max(layout.start, Math.min(last, index + step));
                  const selected = layout.slots[next];
                  if (selected) {
                    onSelect(selected);
                    grid.current?.querySelector<HTMLButtonElement>(`[data-date="${selected}"]`)?.focus();
                  }
                }}>
                <span className="fn-heatmap-dot" data-level={level(count)} aria-hidden="true" />
              </button>
            );
          })}
        </div>
      </div>
    </section>
  );
}

export function MonthlyListeningMatrices({ year, counts, onSelect }: HeatmapProps) {
  const months = useMemo(() => monthLabels.map((_, index) => calendarMonth(year, index + 1)), [year]);
  return (
    <div className="fn-month-matrices" aria-label={`${year} 年的月份`}>
      {months.map(({ leading, days }, index) => {
        const count = days.reduce((sum, date) => sum + (counts.get(date) ?? 0), 0);
        return (
          <button key={days[0]} type="button" className="fn-month-matrix" aria-label={`${index + 1} 月，${count} 次播放`}
            onClick={() => onSelect(days[0])}>
            <span className="fn-month-matrix-heading"><strong>{index + 1} 月</strong><span>{count} TRK</span></span>
            <span className="fn-month-matrix-grid" aria-hidden="true">
              {Array.from({ length: leading }, (_, offset) => <span key={offset} />)}
              {days.map((date) => <span key={date} className="fn-heatmap-dot" data-level={level(counts.get(date) ?? 0)} />)}
            </span>
          </button>
        );
      })}
    </div>
  );
}
