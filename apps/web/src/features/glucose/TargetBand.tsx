import { CartesianGrid, ReferenceArea, ReferenceLine } from 'recharts';

import type { GlucoseLimits } from '../../api/types';

/** Behind the lines of a chart: the person's own range. */
export function TargetBand({ limits: { target_min_mg_dl: min, target_max_mg_dl: max } }: { limits: GlucoseLimits }) {
  return (
    <>
      <ReferenceArea y1={min} y2={max} fill="var(--v-chart-target-band-fill)" fillOpacity={1} />
      <CartesianGrid vertical={false} stroke="var(--v-chart-grid-line)" />
      {[min, max].map((y) => (
        <ReferenceLine key={y} y={y} stroke="var(--v-chart-target-band-stroke)" strokeWidth={1.5} strokeDasharray="4 4" />
      ))}
    </>
  );
}
