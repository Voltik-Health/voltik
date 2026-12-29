// The filter of the list "O que cada pessoa pode fazer".

/** 'Previsão' and 'previsao' are the same word for someone who is searching. */
const plain = (text) => text.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();

function countText(number) {
  if (number === 0) return 'Nada encontrado. Experimente outra palavra.';
  return number === 1 ? '1 função' : `${number} funções`;
}

export function startFeatures(form, list) {
  const items = [...list.children];

  function show() {
    const data = new FormData(form);
    const who = data.get('who');
    const word = plain(data.get('word').trim());

    for (const item of items) {
      const isForThem = who === 'all' || item.dataset.who.split(' ').includes(who);
      const hasTheWord = plain(item.textContent).includes(word);
      item.hidden = !(isForThem && hasTheWord);
    }
    // An <output> is read out loud when it changes.
    form.querySelector('output').textContent = countText(items.filter((item) => !item.hidden).length);
  }

  // One listener for the four options and the text: the event goes up from each one to the form.
  form.addEventListener('input', show);
  form.addEventListener('submit', (event) => event.preventDefault());
  form.hidden = false;
  show();
}
