import { Button } from '../../components/ui/Button';
import { TextField } from '../../components/ui/Field';
import { useForm } from '../../components/ui/useForm';
import { useCopy } from '../i18n/useLocale';
import { datesProblem, MAX_DAYS } from './period';

const pt = {
  from: 'De',
  to: 'Até',
  show: 'Ver estes dias',
  problems: {
    missing: 'Escolha os dois dias.',
    order: 'O primeiro dia tem de ser antes do último.',
    future: 'Escolha dias que já passaram, ou hoje.',
    long: `No máximo ${MAX_DAYS} dias de cada vez.`,
  },
};
const en: typeof pt = {
  from: 'From',
  to: 'To',
  show: 'See these days',
  problems: { missing: 'Choose both days.', order: 'The first day has to come before the last.', future: 'Choose days that have passed, or today.', long: `At most ${MAX_DAYS} days at a time.` },
};

type Props = {
  from: string;
  to: string;
  today: string;
  /** What the button says, when it does more than show the days. */
  action?: string;
  busy?: boolean;
  onChange: (from: string, to: string) => void;
};

/** Two days, checked before they are used. */
export function DatesForm({ from, to, today, action, busy, onChange }: Props) {
  const t = useCopy({ pt, en });
  const { ref, field, onSubmit } = useForm({ from, to }, (v) => {
    const problem = datesProblem(v.from, v.to, today);
    return { from: problem ? t.problems[problem] : undefined };
  });
  return (
    <form ref={ref} className="dates" noValidate onSubmit={onSubmit((v) => onChange(v.from, v.to))}>
      <TextField label={t.from} type="date" max={today} {...field('from')} />
      <TextField label={t.to} type="date" max={today} {...field('to')} />
      <Button type="submit" look={action ? 'primary' : 'soft'} busy={busy}>
        {action ?? t.show}
      </Button>
    </form>
  );
}
