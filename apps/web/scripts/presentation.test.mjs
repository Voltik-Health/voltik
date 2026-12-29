import { existsSync, readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { fireEvent, screen, within } from '@testing-library/react';
import axe from 'axe-core';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { startFeatures } from '../public/apresentacao/features.js';
import { startTheme } from '../public/apresentacao/theme.js';
import { readValue, startValueForm, stateOf } from '../public/apresentacao/value.js';
import { showCaptions, startTranscript } from '../public/apresentacao/video.js';

// The presentation page is not built, so nothing else checks it: here it is opened
// as a file and used as a person would.

const publicFolder = resolve(import.meta.dirname, '../public');
const read = (path) => readFileSync(resolve(publicFolder, path), 'utf8');
const html = read('apresentacao/index.html');
const find = (id) => document.getElementById(id);

beforeEach(() => {
  const page = new DOMParser().parseFromString(html, 'text/html');
  document.title = page.title;
  document.body.innerHTML = page.body.innerHTML;
});

describe('the page', () => {
  it('has only our own files, and all of them exist', () => {
    const page = new DOMParser().parseFromString(html, 'text/html');
    const files = [...page.querySelectorAll('[src], [poster], link[href], use')]
      .flatMap((e) => [e.getAttribute('src'), e.getAttribute('poster'), e.getAttribute('href')])
      .filter(Boolean);
    expect(files.length).toBeGreaterThan(20);
    for (const file of files) {
      expect(file).toMatch(/^\//); // nothing from another site
      const [path, icon] = file.slice(1).split('#');
      expect(existsSync(resolve(publicFolder, path)), file).toBe(true);
      if (icon) expect(read(path), file).toContain(`id="${icon}"`);
    }
  });

  it('has one title, headings without jumps, and every link to a place that exists', () => {
    const levels = screen.getAllByRole('heading').map((h) => Number(h.tagName[1]));
    expect(levels.filter((level) => level === 1)).toHaveLength(1);
    levels.forEach((level, i) => expect(level - (levels[i - 1] ?? 0)).toBeLessThanOrEqual(1));
    for (const link of document.querySelectorAll('a[href^="#"]')) expect(find(link.hash.slice(1)), link.hash).not.toBeNull();
  });

  it('has nothing that axe finds wrong', async () => {
    startFeatures(find('filtro'), find('lista'));
    startTheme(find('tema'));
    const { violations } = await axe.run(document, { rules: { 'color-contrast': { enabled: false } } });
    expect(violations.map((v) => v.id)).toEqual([]);
  });
});

describe('the video', () => {
  /** The captions of a WebVTT file: from, to and the words, in one line. */
  const captions = (file) =>
    [...read(`apresentacao/${file}`).matchAll(/([\d:.]+) --> ([\d:.]+)\n([^]+?)\n(?:\n|$)/g)].map(([, from, to, words]) => ({
      from: seconds(from),
      to: seconds(to),
      words: words.replaceAll('\n', ' '),
    }));
  const seconds = (time) => time.split(':').reduce((all, part) => all * 60 + Number(part), 0);

  it('says the same in the captions and in the transcript', () => {
    const cues = captions('portal.pt.vtt');
    const lines = [...find('transcricao').children];
    expect(cues.length).toBeGreaterThan(5);
    expect(lines.map((line) => line.querySelector('p').textContent)).toEqual(cues.map((cue) => cue.words));
    lines.forEach((line, i) => {
      const button = line.querySelector('button');
      const time = Number(button.dataset.time);
      expect(time).toBeGreaterThanOrEqual(cues[i].from);
      expect(time).toBeLessThan(cues[i].to);
      expect(button.textContent).toBe(`${Math.floor(time / 60)}:${String(Math.floor(time % 60)).padStart(2, '0')}`);
    });
  });

  it('has the captions at the same times in English', () => {
    const times = (file) => captions(file).map(({ from, to }) => [from, to]);
    expect(times('portal.en.vtt')).toEqual(times('portal.pt.vtt'));
  });

  it('has the captions on from the start, in Portuguese', () => {
    expect(document.querySelector('video track').srclang).toBe('pt-PT'); // the first one
    const textTracks = [{ mode: 'disabled' }, { mode: 'disabled' }]; // as Safari leaves them
    showCaptions({ textTracks });
    expect(textTracks.map((track) => track.mode)).toEqual(['showing', 'disabled']);
  });

  it('goes to the moment that is chosen in the transcript', () => {
    const video = document.querySelector('video');
    video.play = vi.fn();
    video.scrollIntoView = vi.fn();
    startTranscript(find('transcricao'), video);
    const third = find('transcricao').querySelectorAll('button')[2];
    fireEvent.click(third);
    expect(video.currentTime).toBe(Number(third.dataset.time));
    expect(video.play).toHaveBeenCalledOnce();
    fireEvent.click(find('transcricao').querySelector('p')); // the words do nothing
    expect(video.play).toHaveBeenCalledOnce();
  });
});

describe('the filter', () => {
  const shown = () => [...find('lista').children].filter((item) => !item.hidden).map((item) => item.querySelector('h3').textContent);
  const count = () => find('filtro').querySelector('output').textContent;
  beforeEach(() => startFeatures(find('filtro'), find('lista')));

  it('shows everything at the start', () => {
    expect(find('filtro').hidden).toBe(false);
    expect(shown()).toHaveLength(12);
    expect(count()).toBe('12 funções');
  });

  it('shows what is for one person', () => {
    fireEvent.click(screen.getByRole('radio', { name: 'Cuidador' }));
    expect(shown()).toContain('As pessoas de quem cuido');
    expect(shown()).not.toContain('Notas clínicas');
    expect(count()).toBe(`${shown().length} funções`);
  });

  it('finds a word with or without its accents, inside the choice', () => {
    fireEvent.input(screen.getByRole('searchbox', { name: 'Procurar' }), { target: { value: ' PREVISAO ' } });
    expect(shown()).toEqual(['Previsão a 30 minutos']);
    expect(count()).toBe('1 função');
    fireEvent.click(screen.getByRole('radio', { name: 'Profissional' }));
    expect(shown()).toEqual([]);
    expect(count()).toBe('Nada encontrado. Experimente outra palavra.');
  });
});

describe('the value', () => {
  it.each([
    [40, 'Muito baixo'],
    [53, 'Muito baixo'],
    [54, 'Baixo'],
    [69, 'Baixo'],
    [70, 'No intervalo'],
    [180, 'No intervalo'],
    [181, 'Alto'],
    [250, 'Alto'],
    [251, 'Muito alto'],
  ])('%d mg/dL is "%s"', (mg, name) => expect(stateOf(mg).name).toBe(name));

  it('reads both units, with a comma or a dot', () => {
    expect(readValue('112', 'mg/dL')).toEqual({ mg: 112 });
    expect(readValue(' 6,2 ', 'mmol/L')).toEqual({ mg: 112 });
    expect(readValue('6.2', 'mmol/L')).toEqual({ mg: 112 });
  });

  it.each([
    ['', 'mg/dL', 'Escreva um valor.'],
    ['cem', 'mg/dL', 'Escreva só o número, por exemplo 112.'],
    ['6,2', 'mg/dL', 'Em mg/dL, o valor tem de estar entre 20 e 550.'],
    ['112', 'mmol/L', 'Em mmol/L, o valor tem de estar entre 1,1 e 30,5.'],
  ])('refuses "%s" in %s', (text, unit, problem) => expect(readValue(text, unit)).toEqual({ problem }));

  it('shows the message by the field, and then the state in words', () => {
    startValueForm(find('valor'), find('resultado'));
    const field = screen.getByRole('textbox', { name: 'Valor da glicemia' });
    const send = screen.getByRole('button', { name: 'Ver o que quer dizer' });

    fireEvent.click(send);
    expect(field).toHaveFocus();
    expect(field).toBeInvalid();
    expect(field).toHaveAccessibleDescription('Escreva um valor.');

    fireEvent.input(field, { target: { value: '3,1' } });
    expect(field).toBeValid();
    fireEvent.click(screen.getByRole('radio', { name: 'mmol/L' }));
    fireEvent.click(send);
    expect(within(find('resultado')).getByText('Baixo')).toBeInTheDocument();
    expect(find('resultado')).toHaveTextContent('56');
    expect(find('resultado').querySelector('.ring')).toHaveAttribute('data-state', 'low');
  });
});

describe('the theme', () => {
  it('changes, says what comes next, and is kept for the whole site', () => {
    const button = find('tema');
    startTheme(button);
    expect(button).toHaveAccessibleName('Mudar para o tema escuro');
    fireEvent.click(button);
    expect(document.documentElement.dataset.theme).toBe('dark');
    expect(localStorage.getItem('voltik-theme')).toBe('dark');
    expect(button).toHaveAccessibleName('Mudar para o tema claro');
  });
});
