// The captions of the video, and its transcript: each time is a button that takes the video there.

/**
 * Safari starts with the captions off, even with `default` in the <track>. This video
 * has no sound, so without them it says nothing. The player can still turn them off.
 */
export function showCaptions(video) {
  video.textTracks[0].mode = 'showing';
}

export function startTranscript(list, video) {
  // One listener for the whole list, instead of one for each button.
  list.addEventListener('click', (event) => {
    const button = event.target.closest('[data-time]');
    if (!button) return;
    video.currentTime = Number(button.dataset.time);
    video.play();
    video.scrollIntoView({ block: 'center' });
  });
}
