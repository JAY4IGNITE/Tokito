// Run: npm run perf. Measures the agent's sync round trip (encrypt, apply, hosts-file write, encrypt reply).
const { start } = require("./helpers");
const { seal, open } = require("../src/crypto");
(async () => {
  const s = await start();
  const times = [];
  for (let i = 0; i < 100; i++) {
    const body = { pairId: s.store.pairId, data: seal(s.store.key, { ts: Date.now(), nonce: "n" + i, block: [`site${i}.example.com`] }, s.store.pairId) };
    const t = process.hrtime.bigint();
    const r = await s.call("POST", "/sync", { body });
    times.push(Number(process.hrtime.bigint() - t) / 1e6);
    open(s.store.key, r.body.data, s.store.pairId);
  }
  times.sort((a, b) => a - b);
  const p = (q) => times[Math.floor(q * (times.length - 1))].toFixed(1);
  console.log(`sync round trip over ${times.length} requests: p50 ${p(0.5)} ms, p95 ${p(0.95)} ms, max ${times.at(-1).toFixed(1)} ms`);
  await s.close();
  process.exit(0);
})();
