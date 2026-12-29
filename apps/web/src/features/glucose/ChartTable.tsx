import { useState } from 'react';

import { useCopy } from '../i18n/useLocale';

const copy = { pt: { show: 'Ver os valores numa tabela' }, en: { show: 'See the values in a table' } };

type Props = {
  caption: string;
  /** The names of the columns. */
  head: string[];
  /** One list for each line of the table; its first cell says which line it is. */
  rows: () => (string | number)[][];
};

/** The values of a chart, for whoever does not see its lines or wants the exact numbers. */
export function ChartTable({ caption, head, rows }: Props) {
  const t = useCopy(copy);
  // A day has almost 300 readings: they are only written when someone opens the table.
  const [open, setOpen] = useState(false);
  return (
    <details className="chart__table" onToggle={(event) => setOpen(event.currentTarget.open)}>
      <summary>{t.show}</summary>
      {open && (
        // What scrolls has to be reached with the keyboard too.
        // eslint-disable-next-line jsx-a11y/no-noninteractive-tabindex
        <div className="scroll" role="region" aria-label={caption} tabIndex={0}>
          <table>
            <caption className="sr-only">{caption}</caption>
            <thead>
              <tr>
                {head.map((name) => (
                  <th key={name} scope="col">
                    {name}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {rows().map(([name, ...values]) => (
                <tr key={name}>
                  <th scope="row">{name}</th>
                  {values.map((value, column) => (
                    <td key={head[column + 1]}>{value}</td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </details>
  );
}
