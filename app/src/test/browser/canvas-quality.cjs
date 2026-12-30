// Run with node canvas-quality.cjs. Drive the real player with a deterministic display clock.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const source = fs.readFileSync(require.resolve('../../main/assets/web/canvas-player.js'), 'utf8');

function playback(width, height, zoom, hz, cost = 0) {
  let tick, now = 0;
  const host = {clientWidth: width, clientHeight: height, replaceChildren() {},
    getBoundingClientRect: () => ({width: width * zoom, height: height * zoom})};
  const window = {devicePixelRatio: 1};
  vm.runInNewContext(source, {
    window, performance: {now: () => now}, requestAnimationFrame(fn) { tick = fn; return 1; },
    document: {createElement: () => ({setAttribute() {}, getContext: type =>
      type === '2d' ? {drawImage() { now += cost; }} : null})},
    EncodedVideoChunk: class { constructor(chunk) { this.timestamp = chunk.timestamp; } close() {} },
    VideoDecoder: class {
      constructor({output}) { this.decode = output; }
      configure() {}
    }
  });
  const player = window.TeslinkCanvasPlayer(host, {codedWidth: 1280, codedHeight: 720},
    {picture() {}, fallback() { assert.fail('Unexpected decoder fallback'); }});
  function push(i) {
    const packet = new DataView(new ArrayBuffer(18));
    packet.setUint32(0, 0x41564331);
    packet.setFloat64(4, i * 33333);
    packet.setUint32(12, 33333);
    packet.setUint8(16, i % 30 === 0 ? 1 : 0);
    player.push(packet.buffer);
  }
  let frame = 0;
  for (let i = 1; i <= 5 * hz; i++) {
    now = i * 1000 / hz;
    while (frame * 33333 <= now * 1000) push(frame++);
    tick(now);
  }
  return player.state();
}

const compact = playback(773, 481, 1280 / 773, 60);
assert.deepEqual([compact.renderWidth, compact.renderHeight], [1280, 720]);
const steady = playback(1280, 720, 1, 30);
assert.equal(steady.renderHeight, 720);
assert.ok(steady.shown >= 140);
assert.equal(playback(1280, 720, 1, 30, 18).renderHeight, 360);
assert.equal(playback(1920, 1080, 1, 60).renderHeight, 720);
