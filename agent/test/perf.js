// Run: npm run perf. Measures the agent's sync round trip (verify, decrypt, apply, hosts-file write, encrypt reply).
const { start } = require("./helpers");
const { Phone } = require("./phone");
(async () => {
  const s = await start();
  const phone = new Phone("perf");
  await phone.pair(s.base, await s.login("alice"));
  const times = [];
  for (let i = 0; i < 100; i++) {
    const env = phone.envelope([phone.item("domain", `site${i}.example.com`)]);
    const t = process.hrtime.bigint();
    await phone.post(env);
    times.push(Number(process.hrtime.bigint() - t) / 1e6);
  }
  times.sort((a, b) => a - b);
  const p = (q) => times[Math.floor(q * (times.length - 1))].toFixed(1);
  console.log(`sync round trip over ${times.length} requests: p50 ${p(0.5)} ms, p95 ${p(0.95)} ms, max ${times.at(-1).toFixed(1)} ms`);
  await s.close();
  process.exit(0);
})();
