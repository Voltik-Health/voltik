import type { GlucoseSeriesPoint } from '../../api/types';
import './glucose.css';

// The same scale for everyone, so that a flat line is a calm one.
const LOW = 40;
const HIGH = 300;
const WIDTH = 100;
const HEIGHT = 32;

/** The last hours in a line of a list. It is only a drawing: the value and the state are written beside it. */
export function Sparkline({ points }: { points: GlucoseSeriesPoint[] }) {
  if (points.length < 2) return null;
  const from = Date.parse(points[0]!.bucket_start);
  const span = Date.parse(points.at(-1)!.bucket_start) - from;
  const place = ({ bucket_start, mean_mg_dl }: GlucoseSeriesPoint) => {
    const x = ((Date.parse(bucket_start) - from) / span) * WIDTH;
    const y = HEIGHT - ((Math.min(HIGH, Math.max(LOW, mean_mg_dl)) - LOW) / (HIGH - LOW)) * HEIGHT;
    return `${x.toFixed(1)},${y.toFixed(1)}`;
  };
  return (
    <svg className="spark" viewBox={`0 0 ${WIDTH} ${HEIGHT}`} preserveAspectRatio="none" aria-hidden>
      <polyline points={points.map(place).join(' ')} />
    </svg>
  );
}
