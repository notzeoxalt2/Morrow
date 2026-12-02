const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const playerDir = path.resolve('composeApp/src/desktopMain/resources/player-ui');
const controlsSource = fs.readFileSync(path.join(playerDir, 'controls.js'), 'utf8');
const controlsHtml = fs.readFileSync(path.join(playerDir, 'controls.html'), 'utf8');
const css = fs.readFileSync(path.join(playerDir, 'controls.css'), 'utf8');
const start = controlsSource.indexOf('const formatTime = milliseconds => {');
const end = controlsSource.indexOf('\nconst setText =', start);
assert.notEqual(start, -1, 'time formatting function should exist');
assert.notEqual(end, -1, 'progress renderer should have a stable end marker');

const context = {
  seek: { value: '', style: { setProperty() {} } },
  positionLabel: { textContent: '' },
  durationLabel: { textContent: '' },
  timeLabel: { textContent: '' },
  state: { bufferedPositionMs: 0 },
  syncVolumeControl() {},
};
vm.runInNewContext(
  `${controlsSource.slice(start, end)}\nsetProgress(18 * 60_000 + 46_000, 24 * 60_000);`,
  context,
);

assert.equal(context.timeLabel.textContent, '18:46 / 24:00');
vm.runInNewContext('setProgress(7_000, 2 * 60 * 60_000 + 17 * 60_000);', context);
assert.equal(context.timeLabel.textContent, '00:07 / 2:17:00',
  'desktop player should show Netflix-style elapsed and total time for feature-length titles');
assert.match(css, /#e50914/i, 'desktop seek progress should use the Netflix red accent');
assert.match(css, /\.action\[data-command="resize"\]\s*\{\s*display:\s*none;/,
  'desktop toolbar should omit the nonessential Fit action');
const metadataIndex = controlsHtml.indexOf('<section class="metadata"');
const seekRowIndex = controlsHtml.indexOf('<div class="seek-row"');
const actionRowIndex = controlsHtml.indexOf('<div class="action-row">');
const progressIndex = controlsHtml.indexOf('<section class="progress"');
const timeLabelIndex = controlsHtml.indexOf('<div class="time-label"');
assert.ok(progressIndex !== -1 && metadataIndex > progressIndex && seekRowIndex > metadataIndex && actionRowIndex > seekRowIndex,
  'desktop metadata should remain grouped ahead of the timeline and transport markup');
assert.ok(seekRowIndex < timeLabelIndex && timeLabelIndex < actionRowIndex,
  'desktop elapsed and total time should sit at the right end of the timeline row');
assert.match(css, /@media\s*\(min-width:\s*761px\)[\s\S]*?\.progress\s*>\s*\.metadata\s*\{[^}]*text-align:\s*left;/,
  'narrow desktop layouts should keep metadata left-aligned above the timeline');
assert.match(css, /@media\s*\(min-width:\s*1001px\)[\s\S]*?\.progress\s*>\s*\.metadata\s*\{[^}]*left:\s*50%;[^}]*bottom:\s*-8px;[^}]*align-items:\s*center;[^}]*text-align:\s*center;[^}]*transform:\s*translateX\(-50%\);/,
  'wide desktop metadata should center in the lower control row like the Netflix reference');
assert.match(css, /@media\s*\(min-width:\s*1001px\)[\s\S]*?\.progress\s*>\s*\.metadata\s*\.episode-metadata\s*\{[^}]*justify-content:\s*center;/,
  'wide desktop episode metadata should share the centered title alignment');
assert.match(css, /@media\s*\(min-width:\s*761px\)[\s\S]*?\.action-row\s*\{[^}]*display:\s*flex;\s*justify-content:\s*space-between;/,
  'desktop action row should keep transport at left and playback options at right');
assert.match(css, /@media\s*\(min-width:\s*761px\)[\s\S]*?\.progress\s*\{[^}]*bottom:\s*clamp\(36px,\s*5vh,\s*56px\);/,
  'desktop transport should sit high enough from the bottom edge for the video image to breathe');
assert.match(css, /font-family:\s*"Netflix Sans",\s*"Helvetica Neue",\s*Arial,\s*sans-serif;/,
  'desktop player typography should use a clean Netflix-like sans-serif stack');
assert.match(controlsHtml, /<header class="header">\s*<button[^>]*id="backButton"[^>]*>[\s\S]*?<nav class="header-actions"/,
  'the desktop back action should occupy the left header slot before the right-side actions');
assert.match(css, /@media\s*\(min-width:\s*761px\)[\s\S]*?\.header\s*\{[^}]*justify-content:\s*space-between;/,
  'desktop player should keep back on the upper-left and window actions on the upper-right');
assert.match(css, /\.player\.chrome-hidden #backButton,/,
  'the back action should fade with the rest of the player chrome when playback is idle');
assert.match(css, /\.progress\s*\{\s*left:\s*clamp\(28px,\s*3\.3vw,\s*64px\);\s*right:\s*clamp\(28px,\s*3\.3vw,\s*64px\);/,
  'desktop controls should use the wider movie-viewing side gutters');
assert.match(controlsHtml, /data-command="subtitles"[^>]*aria-label="Audio &amp; Subtitles"/,
  'the single language button should be labeled Audio & Subtitles');
assert.match(css, /#submitIntroButton,\s*#videoSettingsButton\s*\{\s*display:\s*none;/,
  'desktop chrome should omit internal intro submission and tuning controls');
assert.match(controlsHtml, /data-command="audio" hidden/,
  'the separate audio button should stay hidden beside the combined language control');
assert.match(controlsSource, /subtitlesLabel\.textContent = state\.subtitlesLabel \|\| "Audio & Subtitles"/,
  'the combined language button should keep its label even before native state arrives');
assert.match(controlsHtml, /id="sourcesButton" data-command="sources"/,
  'the server/source selector should remain available in the desktop player');
assert.match(controlsHtml, /id="episodesButton" data-command="episodes"/,
  'the episode picker should remain available in the desktop player');
assert.match(controlsHtml, /class="center-controls" id="centerControls"[\s\S]*?data-command="seekBack"[\s\S]*?data-command="toggle"[\s\S]*?data-command="seekForward"/,
  'paused desktop playback should have centered back, play/pause, and forward controls');
assert.match(controlsSource, /const showCenterControls = Boolean\([\s\S]*?!isPlaying[\s\S]*?!state\.isLoading[\s\S]*!activeModal[\s\S]*?!showError[\s\S]*?!showOpening/,
  'center controls should only appear while playback is paused and ready');
assert.match(controlsSource, /centerToggleIcon\.setAttribute\("href", isPlaying \? "#icon-pause" : "#icon-play"\)/,
  'the center playback control should track the current play/pause state');
assert.match(css, /\.center-controls\.visible\s*\{[^}]*pointer-events:\s*auto;/s,
  'center controls should become interactive while visible');
assert.match(controlsSource, /setVisible\(sourcesButton, Boolean\(state\.showSources\)\)/,
  'the server/source selector should follow the runtime visibility state');
assert.match(controlsSource, /setVisible\(episodesButton, Boolean\(state\.showEpisodes\)\)/,
  'the episode picker should follow the runtime visibility state');
assert.match(controlsHtml, /class="pause-state-label" id="pauseStateLabel">Paused<\/div>/,
  'the pause screen should identify that playback is paused');
assert.match(controlsSource, /pauseStateLabel\.textContent = state\.pauseOverlayPausedLabel \|\| "Paused"/,
  'the pause screen should render the paused state label');
assert.match(css, /@media \(min-width: 761px\)[\s\S]*?\.pause-metadata-content\s*\{[^}]*justify-content:\s*center;/,
  'desktop pause metadata should sit in the middle-left region like the reference');
assert.match(css, /\.action-row \.action:not\(\[data-command="speed"\]\):hover span[\s\S]*?opacity:\s*1;/,
  'desktop transport and option icons should reveal their labels on hover');
assert.match(css, /\.action-row \.action:not\(\[data-command="speed"\]\):focus-visible span[\s\S]*?opacity:\s*1;/,
  'desktop transport and option icons should reveal their labels on keyboard focus');

const classificationStart = controlsSource.indexOf('const renderEpisodeClassification = state => {');
const classificationEnd = controlsSource.indexOf('\n};', classificationStart) + 3;
assert.notEqual(classificationStart, -1, 'desktop player should render episode classification metadata');
assert.ok(classificationEnd > classificationStart, 'episode classification renderer should have a stable end marker');
const badge = {
  textContent: '',
  hidden: true,
  classes: new Set(),
  classList: {
    toggle(name, force) {
      if (force) badge.classes.add(name);
      else badge.classes.delete(name);
    },
  },
};
const classificationContext = { episodeClassification: badge };
vm.runInNewContext(
  `${controlsSource.slice(classificationStart, classificationEnd)}\nrenderEpisodeClassification({ episodeClassificationLabel: 'Recap', episodeClassificationIsFiller: false });`,
  classificationContext,
);
assert.equal(badge.textContent, 'Recap', 'desktop player should show recap labels like the shared player UI');
assert.equal(badge.hidden, false);
assert.equal(badge.classes.has('filler'), false, 'recaps should keep the neutral badge style');
vm.runInNewContext(
  `renderEpisodeClassification({ episodeClassificationLabel: 'Filler', episodeClassificationIsFiller: true });`,
  classificationContext,
);
assert.equal(badge.textContent, 'Filler');
assert.equal(badge.classes.has('filler'), true, 'fillers should retain the gold badge style');
assert.match(css, /\.episode-classification\s*\{[^}]*background:\s*rgba\(255, 255, 255,\s*\.16\)/s,
  'recap badge should use the shared player neutral treatment');
assert.match(css, /\.episode-classification\.filler\s*\{[^}]*background:\s*#ffd54f/s,
  'filler badge should retain its distinct gold treatment');
console.log('Desktop player short/feature-length timecodes, seek accent, filler/recap badges, pause overlay, responsive centered metadata, header placement, paused center controls, combined language control, compact toolbar, and transport/action labels passed');
