import type { ClinicalReport } from '../../api/types';
import { num } from '../../lib/numbers';
import { useCopy, useLocale } from '../i18n/useLocale';

const pt = {
  caption: 'Todos os números do relatório',
  measure: 'Medida',
  value: 'Valor',
  tir: 'Tempo no intervalo (TIR), 70 a 180 mg/dL',
  target: (min: number, max: number) => `Tempo no intervalo da própria pessoa, ${min} a ${max} mg/dL`,
  tbr: 'Tempo abaixo (TBR), menos de 70 mg/dL',
  tbr2: 'Do qual, menos de 54 mg/dL',
  tar: 'Tempo acima (TAR), mais de 180 mg/dL',
  tar2: 'Do qual, mais de 250 mg/dL',
  mean: 'Glicemia média',
  sd: 'Desvio padrão',
  cv: 'Coeficiente de variação (CV)',
  gmi: 'Indicador de gestão da glicose (GMI), uma estimativa da HbA1c',
  hypo: 'Episódios abaixo de 70 mg/dL',
  hyper: 'Episódios acima de 180 mg/dL',
  coverage: 'Tempo com leituras',
  unknown: 'Sem dados suficientes',
};
const en: typeof pt = {
  caption: 'Every figure of the report',
  measure: 'Measure',
  value: 'Value',
  tir: 'Time in range (TIR), 70 to 180 mg/dL',
  target: (min, max) => `Time in the person’s own range, ${min} to ${max} mg/dL`,
  tbr: 'Time below range (TBR), under 70 mg/dL',
  tbr2: 'Of which, under 54 mg/dL',
  tar: 'Time above range (TAR), over 180 mg/dL',
  tar2: 'Of which, over 250 mg/dL',
  mean: 'Mean glucose',
  sd: 'Standard deviation',
  cv: 'Coefficient of variation (CV)',
  gmi: 'Glucose management indicator (GMI), an estimate of HbA1c',
  hypo: 'Episodes under 70 mg/dL',
  hyper: 'Episodes over 180 mg/dL',
  coverage: 'Time with readings',
  unknown: 'Not enough data',
};

type Row = [name: string, value: string];

/** Every figure of a report, with the names a doctor uses. They come worked out from the API: nothing is counted here. */
export function ReportTable({ report: r }: { report: ClinicalReport }) {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const show = (value: number | null, unit: string, digits = 1) => (value === null ? t.unknown : `${num(value, locale, digits)}${unit}`);
  const own: Row = [t.target(r.target_min_mg_dl, r.target_max_mg_dl), show(r.time_in_target_percent, '%')];
  const rows: Row[] = [
    [t.tir, show(r.time_in_range_percent, '%')],
    // The same as the line above for whoever has the usual range.
    ...(r.target_min_mg_dl === 70 && r.target_max_mg_dl === 180 ? [] : [own]),
    [t.tbr, show(r.time_below_range_percent, '%')],
    [t.tbr2, show(r.time_below_54_percent, '%')],
    [t.tar, show(r.time_above_range_percent, '%')],
    [t.tar2, show(r.time_above_250_percent, '%')],
    [t.mean, show(r.mean_glucose_mg_dl, ' mg/dL')],
    [t.sd, show(r.std_dev_mg_dl, ' mg/dL')],
    [t.cv, show(r.coefficient_of_variation_percent, '%')],
    [t.gmi, show(r.gmi_percent, '%', 2)],
    [t.hypo, String(r.hypo_episodes)],
    [t.hyper, String(r.hyper_episodes)],
    [t.coverage, show(r.coverage_percent, '%')],
  ];
  return (
    <table className="report__table">
      <caption className="sr-only">{t.caption}</caption>
      <thead>
        <tr>
          <th scope="col">{t.measure}</th>
          <th scope="col">{t.value}</th>
        </tr>
      </thead>
      <tbody>
        {rows.map(([name, value]) => (
          <tr key={name}>
            <th scope="row">{name}</th>
            <td>{value}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}
