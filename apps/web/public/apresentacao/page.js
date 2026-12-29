// The JavaScript of the page starts here. Each piece has its own file and receives
// the elements it works with.
import { startFeatures } from './features.js';
import { startTheme } from './theme.js';
import { startValueForm } from './value.js';
import { startTranscript } from './video.js';

const find = (id) => document.getElementById(id);

startTheme(find('tema'));
startTranscript(find('transcricao'), document.querySelector('video'));
startFeatures(find('filtro'), find('lista'));
startValueForm(find('valor'), find('resultado'));
