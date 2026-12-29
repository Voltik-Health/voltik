// The transcript of the video: each time is a button that takes the video there.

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
