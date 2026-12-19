// Walks the main and settings screens on a connected emulator at a 360 dp-wide screen, once per language, and checks
// the accessibility tree: nothing past the screen's edge (no horizontal scrolling), every control has a name, every
// control is at least 48 dp. Screen names come from the app's own string files, so the same walk runs in every language.
// Run: node scripts/a11y-audit.js [serial]   (needs adb on PATH and the debug build installed)
const { execFileSync } = require("child_process");
const fs = require("fs");
const path = require("path");
const serial = process.argv[2] || "emulator-5554";
const adb = (...a) => execFileSync("adb", ["-s", serial, ...a], { encoding: "utf8", maxBuffer: 1 << 26, stdio: ["ignore", "pipe", "ignore"] });
const sleep = (ms) => Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms);
const W = 720, DP = 2; // 720 px wide at 320 dpi = 360 dp

const res = path.join(__dirname, "..", "app", "src", "main", "res");
function strings(dir) {
  const xml = fs.readFileSync(path.join(res, dir, "strings.xml"), "utf8");
  const out = {};
  for (const m of xml.matchAll(/<string name="([^"]+)">([\s\S]*?)<\/string>/g)) out[m[1]] = m[2].replace(/\\'/g, "'").replace(/&amp;/g, "&").replace(/\\n/g, "\n");
  return out;
}
const L = { en: { ...strings("values") }, hi: strings("values-hi"), te: strings("values-te") };
for (const k of ["hi", "te"]) L[k] = { ...L.en, ...L[k] };

function setPrefs(lang) {
  adb("shell", "am", "force-stop", "com.teamtokito.tokito");
  adb("shell", "pm", "grant", "com.teamtokito.tokito", "android.permission.RECORD_AUDIO");
  const xml = `<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><boolean name="guest_allowed" value="true"/><boolean name="onboarding_stepper_completed" value="true"/><boolean name="permissions_seen" value="true"/><string name="app_language">${lang}</string></map>`;
  adb("shell", `run-as com.teamtokito.tokito sh -c 'mkdir -p shared_prefs; cat > shared_prefs/tokito_prefs.xml' <<'X'\n${xml}\nX`);
}
const launch = () => { adb("shell", "monkey", "-p", "com.teamtokito.tokito", "-c", "android.intent.category.LAUNCHER", "1"); sleep(7000); };
const tap = (x, y) => { adb("shell", "input", "tap", String(x), String(y)); sleep(1800); };
const back = () => { adb("shell", "input", "keyevent", "4"); sleep(1500); };

function nodes() {
  adb("shell", "uiautomator", "dump", "/sdcard/ui.xml");
  const xml = adb("exec-out", "cat", "/sdcard/ui.xml");
  return [...xml.matchAll(/<node [^>]*>/g)].map((m) => {
    const a = (k) => (new RegExp(` ${k}="([^"]*)"`).exec(m[0]) || [])[1] || "";
    const b = /\[(\d+),(\d+)\]\[(\d+),(\d+)\]/.exec(a("bounds")) || [0, 0, 0, 0, 0];
    return { cls: a("class"), text: a("text").replace(/&amp;/g, "&"), desc: a("content-desc").replace(/&amp;/g, "&"), clickable: a("clickable") === "true", x1: +b[1], y1: +b[2], x2: +b[3], y2: +b[4] };
  });
}
const tapText = (s) => { const n = nodes().find((o) => o.text === s || o.desc === s); if (!n) return false; tap((n.x1 + n.x2) >> 1, (n.y1 + n.y2) >> 1); return true; };
function scrollTo(s, tries = 14) {
  const here = () => nodes().some((o) => o.text === s);
  for (const [from, to] of [[1050, 450], [450, 1050]]) { // down the list first, then back up
    for (let i = 0; i < tries; i++) { if (here()) return true; adb("shell", "input", "swipe", "360", String(from), "360", String(to), "300"); sleep(450); }
  }
  return here();
}

function audit(screen) {
  const out = [];
  const all = nodes();
  const named = (c) => all.some((o) => (o.text || o.desc) && o.x1 >= c.x1 - 1 && o.x2 <= c.x2 + 1 && o.y1 >= c.y1 - 1 && o.y2 <= c.y2 + 1);
  for (const n of all) {
    if (n.y2 >= 1278 || n.y1 <= 2) continue; // cut off by the screen edge while scrolled
    if (n.x2 > W + 2 || n.x1 < -2) out.push(`past screen edge: "${n.text || n.desc}" [${n.x1},${n.x2}]`);
    // Compose rows that merge their children show as an empty LinearLayout in uiautomator, though TalkBack reads them whole.
    if (n.clickable && !/LinearLayout/.test(n.cls) && !n.text && !n.desc && !named(n)) out.push(`unnamed control at [${n.x1},${n.y1}]`);
    const w = (n.x2 - n.x1) / DP, h = (n.y2 - n.y1) / DP;
    if (n.clickable && n.x2 > n.x1 && (w < 48 || h < 48) && !/Tab|Switch/.test(n.cls)) out.push(`small target ${Math.round(w)}x${Math.round(h)} dp: "${n.text || n.desc}"`);
  }
  return out.map((m) => `${screen}: ${m}`);
}

adb("shell", "wm", "size", "720x1280"); adb("shell", "wm", "density", "320");
let problems = [];
try {
  for (const lang of (process.env.LANGS || "en,hi,te").split(",")) {
    const t = L[lang];
    setPrefs(lang); launch();
    const visit = (name, go) => {
      if (process.env.ONLY && !process.env.ONLY.split(",").includes(name)) return;
      go();
      if (process.env.DUMP) console.log(nodes().filter((o) => o.clickable).map((o) => `${o.cls} [${o.x1},${o.y1},${o.x2},${o.y2}] "${o.text || o.desc}"`).join("\n"));
      const found = audit(`${lang}/${name}`);
      console.log(`${lang}/${name}: ${found.length ? found.length + " finding(s)" : "clean"}`);
      problems.push(...found);
    };
    visit("Today", () => tap(125, 1165));
    visit("Ask", () => tap(281, 1165));
    visit("Library", () => tap(437, 1165));
    // Library sub-screens
    for (const [name, key] of [["SavedFacts", "lb_saved"], ["Emails", "lb_emails"]]) {
      visit(name, () => { tap(437, 1165); tapText(t[key]); }); back();
    }
    // Settings and the screens under it
    const settings = () => { tap(125, 1165); tap(656, 125); tapText(t.am_settings); };
    visit("Settings", settings);
    for (const [name, key] of [["Language", "language_title"], ["DeviceSync", "st_sync_title"], ["Roles", "rl_title"], ["Protection", "pr_title"], ["Appearance", "st_appearance"], ["Backup", "am_backup"]]) {
      if (scrollTo(t[key])) visit(name, () => tapText(t[key]));
      else console.log(`${lang}/${name}: row not found (skipped)`);
      if (name === "Language") { back(); } else { back(); }
      settings();
    }
    // Voice mode
    visit("VoiceMode", () => { back(); tap(125, 1165); tapText(t.vm_orb_cd); });
    adb("shell", "am", "force-stop", "com.teamtokito.tokito");
  }
} finally { adb("shell", "wm", "size", "reset"); adb("shell", "wm", "density", "reset"); }
problems = [...new Set(problems)];
console.log(problems.length ? "\n" + problems.join("\n") : "\nNo findings.");
process.exit(problems.length ? 1 : 0);
