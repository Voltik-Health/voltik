import { fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { expect, test, vi } from 'vitest';
import type { UseQueryResult } from '@tanstack/react-query';

import { ApiError, NetworkError } from '../../api/client';
import { axeViolations } from '../../test/axe';
import { Button } from './Button';
import { Chip } from './Chip';
import { DayPicker } from './DayPicker';
import { ConfirmDialog } from './Dialog';
import { ChoiceField, TextField } from './Field';
import { Segmented } from './Segmented';
import { Loaded } from './states';
import { useForm } from './useForm';

function Form({ save, answer }: { save: (values: object) => void; answer?: unknown }) {
  const { ref, field, onSubmit, showServerErrors } = useForm({ weight_kg: '', side: '' }, (v) => ({
    weight_kg: v.weight_kg ? undefined : 'Escreva o peso.',
    side: v.side ? undefined : 'Escolha um lado.',
  }));
  return (
    <form ref={ref} noValidate onSubmit={onSubmit(save)}>
      <TextField label="Peso" hint="Só o número." unit="kg" {...field('weight_kg')} />
      <ChoiceField label="Lado" options={[{ value: 'left', label: 'Esquerdo' }, { value: 'right', label: 'Direito' }]} {...field('side')} />
      <Button type="submit">Guardar</Button>
      <Button onClick={() => showServerErrors(answer, 'Não foi aceite.')}>Resposta</Button>
    </form>
  );
}

test('a form says what is wrong, in the field, and puts the focus on the first one', async () => {
  const save = vi.fn();
  const { container } = render(<Form save={save} />);
  await userEvent.click(screen.getByRole('button', { name: 'Guardar' }));

  const weight = screen.getByRole('textbox', { name: 'Peso' });
  expect(save).not.toHaveBeenCalled();
  expect(weight).toHaveFocus();
  expect(weight).toBeInvalid();
  expect(weight).toHaveAccessibleDescription('Escreva o peso. Só o número.');
  expect(screen.getByRole('radiogroup', { name: 'Lado' })).toHaveAccessibleDescription('Escolha um lado.');
  expect(await axeViolations(container)).toEqual([]);

  await userEvent.type(weight, '72');
  expect(weight).toBeValid();
  await userEvent.click(screen.getByRole('button', { name: 'Guardar' }));
  expect(screen.getByRole('radio', { name: 'Esquerdo' })).toHaveFocus();
  await userEvent.click(screen.getByRole('radio', { name: 'Direito' }));
  await userEvent.click(screen.getByRole('button', { name: 'Guardar' }));
  expect(save).toHaveBeenCalledWith({ weight_kg: '72', side: 'right' });
});

test('an error of the API lands in the field it is about', async () => {
  const answer = new ApiError(400, { code: 'validation_failed', details: [{ field: 'weight_kg', issue: 'must be between 2 and 500' }] });
  render(<Form save={vi.fn()} answer={answer} />);
  await userEvent.click(screen.getByRole('button', { name: 'Resposta' }));
  expect(screen.getByRole('textbox', { name: 'Peso' })).toHaveAccessibleDescription('Não foi aceite. Só o número.');
});

test('a button does not send twice while the API answers', async () => {
  const onClick = vi.fn();
  render(<Button busy onClick={onClick}>Guardar</Button>);
  await userEvent.click(screen.getByRole('button', { name: 'Guardar' }));
  expect(onClick).not.toHaveBeenCalled();
  expect(screen.getByRole('button')).toHaveAttribute('aria-busy', 'true');
});

test('one view of a few is chosen at a time, and says which', async () => {
  function Views() {
    const [view, setView] = useState<'day' | 'week'>('day');
    return <Segmented label="Período" options={[{ id: 'day', label: 'Dia' }, { id: 'week', label: 'Semana' }]} value={view} onChange={setView} />;
  }
  render(<Views />);
  await userEvent.click(screen.getByRole('button', { name: 'Semana' }));
  expect(screen.getByRole('button', { name: 'Semana', pressed: true })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Dia', pressed: false })).toBeInTheDocument();
});

test('a day is chosen in its week, in the weeks beside it or in the calendar', async () => {
  function Days() {
    const [day, setDay] = useState('2026-12-24'); // a Thursday
    return <DayPicker day={day} today="2026-12-30" min="2026-01-01" max="2026-12-31" onChange={setDay} />;
  }
  const { container } = render(<Days />);
  const week = within(screen.getByRole('group', { name: 'Dias da semana' }));
  const chosen = () => week.getByRole('button', { pressed: true }).firstChild;
  const press = (name: string) => userEvent.click(screen.getByRole('button', { name }));
  expect(week.getAllByRole('button')).toHaveLength(7);
  expect(chosen()).toHaveTextContent('quinta-feira, 24 de dezembro');

  await press('segunda-feira, 21 de dezembro');
  expect(chosen()).toHaveTextContent('segunda-feira, 21 de dezembro');
  await press('Semana seguinte');
  expect(chosen()).toHaveTextContent('segunda-feira, 28 de dezembro');
  expect(week.getByRole('button', { name: 'sexta-feira, 1 de janeiro' })).toBeDisabled(); // after the last one
  expect(screen.getByRole('button', { name: 'Semana seguinte' })).toBeDisabled();
  await press('Hoje');
  expect(chosen()).toHaveTextContent('Hoje, quarta-feira, 30 de dezembro');

  fireEvent.change(screen.getByLabelText('Outro dia'), { target: { value: '2026-12-26' } });
  await press('Semana seguinte'); // there is no Saturday 2 January: it stops at the last day
  expect(chosen()).toHaveTextContent('quinta-feira, 31 de dezembro');
  expect(await axeViolations(container)).toEqual([]);
});

test('a state has an icon, but it is the words that say it', () => {
  const { container } = render(<Chip tone="low">Muito baixo</Chip>);
  expect(container.querySelector('svg')).toHaveAttribute('aria-hidden', 'true');
  expect(container).toHaveTextContent(/^Muito baixo$/);
});

test('a confirmation has a name, a way out and one button that does it', async () => {
  const onYes = vi.fn();
  const onClose = vi.fn();
  const { container } = render(
    <ConfirmDialog title="Apagar esta refeição?" yes="Sim, apagar" onYes={onYes} onClose={onClose}>
      <p>Não é possível voltar atrás.</p>
    </ConfirmDialog>,
  );
  expect(screen.getByRole('dialog', { name: 'Apagar esta refeição?' })).toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Sim, apagar' }));
  expect(onYes).toHaveBeenCalledOnce();
  await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
  expect(onClose).toHaveBeenCalledOnce();
  expect(await axeViolations(container)).toEqual([]);
});

test('what comes from the API is loading, failed, empty or there', async () => {
  const refetch = vi.fn();
  const query = (over: object) => ({ data: undefined, isError: false, error: null, isFetching: false, refetch, ...over }) as unknown as UseQueryResult<string[]>;
  const show = (over: object) => (
    <Loaded query={query(over)} isEmpty={(list) => !list.length} empty={<p>Nada</p>}>
      {(list) => <p>{list.join(', ')}</p>}
    </Loaded>
  );
  const { rerender } = render(show({}));
  expect(screen.getByRole('status')).toHaveTextContent('A carregar…');
  rerender(show({ isError: true, error: new NetworkError(null) }));
  expect(screen.getByRole('alert')).toHaveTextContent('Sem ligação à Voltik');
  await userEvent.click(screen.getByRole('button', { name: 'Tentar novamente' }));
  expect(refetch).toHaveBeenCalledOnce();
  rerender(show({ isError: true, error: new ApiError(500) }));
  expect(screen.getByRole('alert')).toHaveTextContent('Não foi possível carregar agora');
  rerender(show({ data: [] }));
  expect(screen.getByText('Nada')).toBeInTheDocument();
  rerender(show({ data: ['a', 'b'], isError: true }));
  expect(screen.getByText('a, b')).toBeInTheDocument();
});
