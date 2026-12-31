// The form "O que quer dizer um valor?": it checks what was written and says the state in words.

/** 1 mmol/L of glucose, in mg/dL. */
const MG_IN_MMOL = 18.0182;

/** What each unit accepts: the same limits as a finger-prick in the portal. */
export const UNITS = {
  'mg/dL': { min: 20, max: 550, example: '112', toMg: (value) => value },
  'mmol/L': { min: 1.1, max: 30.5, example: '6,2', toMg: (value) => value * MG_IN_MMOL },
};

/** From the lowest to the highest. `upTo` is the last value of each one, in mg/dL. */
export const STATES = [
  { id: 'very-low', upTo: 53, name: 'Muito baixo', range: 'Menos de 54 mg/dL.' },
  { id: 'low', upTo: 69, name: 'Baixo', range: 'Entre 54 e 69 mg/dL.' },
  { id: 'in-range', upTo: 180, name: 'No intervalo', range: 'Entre 70 e 180 mg/dL.' },
  { id: 'high', upTo: 250, name: 'Alto', range: 'Entre 181 e 250 mg/dL.' },
  { id: 'very-high', upTo: Infinity, name: 'Muito alto', range: 'Mais de 250 mg/dL.' },
];

export const stateOf = (mg) => STATES.find((state) => mg <= state.upTo);

/** Reads '6,2' or '6.2'. Gives back the value in whole mg/dL, or the message to show. */
export function readValue(text, unitName) {
  const unit = UNITS[unitName];
  const value = Number(text.trim().replace(',', '.'));
  if (text.trim() === '') return { problem: 'Escreva um valor.' };
  if (Number.isNaN(value)) return { problem: `Escreva só o número, por exemplo ${unit.example}.` };
  if (value < unit.min || value > unit.max) {
    const [min, max] = [unit.min, unit.max].map((limit) => limit.toLocaleString('pt-PT'));
    return { problem: `Em ${unitName}, o valor tem de estar entre ${min} e ${max}.` };
  }
  return { mg: Math.round(unit.toMg(value)) };
}

export function startValueForm(form, result) {
  const field = form.elements.value;
  const error = document.getElementById(field.getAttribute('aria-describedby'));

  function showProblem(problem) {
    field.setAttribute('aria-invalid', String(problem !== ''));
    error.textContent = problem;
  }

  function showState(mg) {
    const state = stateOf(mg);
    result.querySelector('.ring').dataset.state = state.id;
    result.querySelector('[data-value]').textContent = mg;
    result.querySelector('[data-name]').textContent = state.name;
    result.querySelector('[data-range]').textContent = state.range;
  }

  form.addEventListener('submit', (event) => {
    event.preventDefault(); // nothing is sent: the answer is on this page
    const data = new FormData(form);
    const { problem = '', mg } = readValue(data.get('value'), data.get('unit'));
    showProblem(problem);
    if (problem) field.focus();
    else showState(mg);
  });

  // The message goes away as soon as the person starts to correct.
  form.addEventListener('input', () => showProblem(''));
}
