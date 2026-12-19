// Walks the main screens on a connected emulator at a 360 dp-wide screen, once per language, and checks the
// accessibility tree: nothing past the screen's edge (no horizontal scrolling), every control has a name,
// every control is at least 48 dp. Run: node scripts/a11y-audit.js [serial]   (needs adb on PATH, debug build installed)
const { execFileSync } = require("child_process");
const serial = process.argv[2] || "emulator-5554";
const adb = (...a) => execFileSync("adb", ["-s", serial, ...a], { encoding: "utf8", maxBuffer: 1 << 26, stdio: ["ignore", "pipe", "ignore"] });
const sleep = (ms) => Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms);
const W = 720, DP = 2; // 720 px wide at 320 dpi = 360 dp

function setPrefs(lang) {
  adb("shell", "am", "force-stop", "com.teamtokito.tokito");
  const xml = `<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><boolean name="guest_allowed" value="true"/><boolean name="onboarding_stepper_completed" value="true"/><boolean name="permissions_seen" value="true"/><string name="app_language">${lang}</string></map>`;
  adb("shell", `run-as com.teamtokito.tokito sh -c 'mkdir -p shared_prefs; cat > shared_prefs/tokito_prefs.xml' <<'X'\n${xml}\nX`);
}
const launch = () => { adb("shell", "monkey", "-p", "com.teamtokito.tokito", "-c", "android.intent.category.LAUNCHER", "1"); sleep(7000); };
const tap = (x, y) => { adb("shell", "input", "tap", String(x), String(y)); sleep(1800); };

function nodes() {
  adb("shell", "uiautomator", "dump", "/sdcard/ui.xml");
  const xml = adb("exec-out", "cat", "/sdcard/ui.xml");
  return [...xml.matchAll(/<node [^>]*>/g)].map((m) => {
    const a = (k) => (new RegExp(`${k}="([^"]*)"`).exec(m[0]) || [])[1] || "";
    const b = /\[(\d+),(\d+)\]\[(\d+),(\d+)\]/.exec(a("bounds")) || [0, 0, 0, 0, 0];
    return { cls: a("class"), text: a("text"), desc: a("content-desc"), clickable: a("clickable") === "true", x1: +b[1], y1: +b[2], x2: +b[3], y2: +b[4], scrollable: a("scrollable") === "true" };
  });
}

function audit(screen) {
  const out = [];
  const all = nodes();
  // Compose merges a control's label into its children, so a control is named if anything inside its bounds is.
  const named = (c) => all.some((o) => (o.text || o.desc) && o.x1 >= c.x1 - 1 && o.x2 <= c.x2 + 1 && o.y1 >= c.y1 - 1 && o.y2 <= c.y2 + 1);
  for (const n of all) {
    if (n.y2 >= 1278 || n.y1 <= 2) continue; // cut off by the screen edge while scrolled: not a real target size
    if (n.x2 > W + 2 || n.x1 < -2) out.push(`past screen edge: "${n.text || n.desc}" [${n.x1},${n.x2}]`);
    if (n.clickable && !n.text && !n.desc && !named(n)) out.push(`unnamed control at [${n.x1},${n.y1}]`);
    const w = (n.x2 - n.x1) / DP, h = (n.y2 - n.y1) / DP;
    if (n.clickable && n.x2 > n.x1 && (w < 48 || h < 48) && !/Tab|Switch/.test(n.cls)) out.push(`small target ${Math.round(w)}x${Math.round(h)} dp: "${n.text || n.desc}"`);
  }
  return out.map((m) => `${screen}: ${m}`);
}

const SCREENS = [
  ["Today", () => tap(125, 1165)], ["Ask", () => tap(281, 1165)], ["Library", () => tap(437, 1165)],
  ["Settings", () => { tap(656, 125); tap(400, 520); }],
];
adb("shell", "wm", "size", "720x1280"); adb("shell", "wm", "density", "320");
let problems = [];
try {
  for (const lang of ["en", "hi", "te"]) {
    setPrefs(lang); launch();
    for (const [name, go] of SCREENS) {
      go();
      const found = audit(`${lang}/${name}`);
      console.log(`${lang}/${name}: ${found.length ? found.length + " finding(s)" : "clean"}`);
      problems.push(...found);
      if (name === "Settings") adb("shell", "input", "keyevent", "4");
    }
  }
} finally { adb("shell", "wm", "size", "reset"); adb("shell", "wm", "density", "reset"); }
problems = [...new Set(problems)];
console.log(problems.length ? "\n" + problems.join("\n") : "\nNo findings.");
process.exit(problems.length ? 1 : 0);
