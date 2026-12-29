import { useState, type ReactNode } from 'react';

import { useCopy } from '../i18n/useLocale';
import { explainReport, IrisError, type IrisRequest } from './api';
import './iris.css';

const pt = {
  label: 'Linguagem do relatório',
  simple: 'Linguagem simples',
  technical: 'Linguagem técnica',
  none: 'Este relatório ainda não tem um resumo simples.',
  explain: 'Pedir resumo simples à Iris',
  writing: 'A Iris está a escrever…',
  consent: 'Autorize primeiro a Iris, no separador Iris.',
  failed: 'Não foi possível agora. Tente daqui a pouco.',
};

const en: typeof pt = {
  label: 'Language of the report',
  simple: 'Plain language',
  technical: 'Technical language',
  none: 'This report has no plain summary yet.',
  explain: 'Ask Iris for a plain summary',
  writing: 'Iris is typing…',
  consent: 'Let Iris read your records first, in the Iris tab.',
  failed: 'It is not possible right now. Try again in a moment.',
};

const copy = { pt, en };

/** A report in plain words (Iris) or in clinical ones (`children`, from the portal). */
export function ReportSummary({ request, reportId, irisSummary, children }: { request: IrisRequest; reportId: string; irisSummary: string | null; children: ReactNode }) {
  const t = useCopy(copy);
  const [technical, setTechnical] = useState(false);
  const [asked, setAsked] = useState<{ id: string; text: string | null }>();
  const [state, setState] = useState<'writing' | 'consent' | 'failed'>();
  const summary = irisSummary ?? (asked?.id === reportId ? asked.text : null);

  async function explain() {
    setState('writing');
    try {
      setAsked({ id: reportId, text: (await explainReport(request, reportId)).iris_summary });
      setState(undefined);
    } catch (e) {
      setState(e instanceof IrisError && e.code === 'consent_required' ? 'consent' : 'failed');
    }
  }

  return (
    <div className="iris">
      <div className="iris__suggestions" role="group" aria-label={t.label}>
        <button type="button" aria-pressed={!technical} onClick={() => setTechnical(false)}>
          {t.simple}
        </button>
        <button type="button" aria-pressed={technical} onClick={() => setTechnical(true)}>
          {t.technical}
        </button>
      </div>
      {technical && children}
      {!technical && (summary ? <p lang="pt-PT">{summary}</p> : <p>{t.none}</p>)}
      {!technical && !summary && (
        <button type="button" className="iris__primary" disabled={state === 'writing'} onClick={() => void explain()}>
          {t.explain}
        </button>
      )}
      {!technical && state && <p role={state === 'writing' ? 'status' : 'alert'}>{t[state]}</p>}
    </div>
  );
}
