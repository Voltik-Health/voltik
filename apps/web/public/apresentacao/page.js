// The JavaScript of the page starts here. Each piece has its own file and receives
// the elements it works with.
import { startFeatures } from './features.js';
import { startTheme } from './theme.js';
import { startValueForm } from './value.js';
import { showCaptions, startTranscript } from './video.js';

const find = (id) => document.getElementById(id);
const video = document.querySelector('video');

startTheme(find('tema'));
showCaptions(video);
startTranscript(find('transcricao'), video);
startFeatures(find('filtro'), find('lista'));
startValueForm(find('valor'), find('resultado'));
