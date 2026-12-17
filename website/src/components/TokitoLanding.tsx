"use client"

import * as React from "react"
import { gsap } from "gsap"
import { ScrollTrigger } from "gsap/ScrollTrigger"

if (typeof window !== "undefined") gsap.registerPlugin(ScrollTrigger)

export type TokitoRollKind = "clear" | "print" | "masking" | "washi" | "duct"

type ScreenItem = {
  name: string
  kicker: string
  line: string
  tech: string
  kind: TokitoRollKind
  screenshot: string
}

type Scenario = {
  id: string
  label: string
  payload: string
  verdict: "BLOCKED" | "EXTRACTED"
  risk: number
  title: string
  detail: string
}

const FONT_HREF =
  "https://fonts.googleapis.com/css2?family=Anton&family=Bricolage+Grotesque:opsz,wdth,wght@12..96,75..100,200..800&family=Caveat:wght@500..700&display=swap"

const SCREENS: ScreenItem[] = [
  {
    name: "Today",
    kicker: "01 / Daily Plan",
    line: "Turns messy notifications and texts into a calm, simple list of what matters today.",
    tech: "Reminders",
    kind: "clear",
    screenshot: "/screenshots/today.png",
  },
  {
    name: "Ask AI",
    kicker: "02 / Private Chat",
    line: "Ask questions, use your voice, or point your camera at a page—even with no internet.",
    tech: "Offline AI",
    kind: "print",
    screenshot: "/screenshots/ask.png",
  },
  {
    name: "Library",
    kicker: "03 / ID Vault",
    line: "Store your ID cards and important documents safely behind your fingerprint or face.",
    tech: "Locked",
    kind: "masking",
    screenshot: "/screenshots/library.png",
  },
  {
    name: "ScanGuard",
    kicker: "04 / Scam Shield",
    line: "Checks links and payment QR codes for traps before anything opens on your phone.",
    tech: "Link Check",
    kind: "washi",
    screenshot: "/screenshots/scanguard.png",
  },
]

const SCENARIOS: Scenario[] = [
  {
    id: "scam",
    label: "Fake Power Bill Text",
    payload: "URGENT: Your power will be cut tonight! Pay now at http://bit.ly/pay-bill",
    verdict: "BLOCKED",
    risk: 96,
    title: "Blocked — Unsafe Link Stopped",
    detail: "This looks like a classic bill scam. Tokito stopped the link before it could open.",
  },
  {
    id: "flight",
    label: "Flight Reminder",
    payload: "Web check-in is open for your morning flight at 6:45 AM tomorrow.",
    verdict: "EXTRACTED",
    risk: 4,
    title: "Saved to Your Today List",
    detail: "Safe message! Tokito added a reminder for your morning flight automatically.",
  },
  {
    id: "upi",
    label: "Fake Refund QR",
    payload: "Scan this code to receive ₹4,999 instant cashback refund",
    verdict: "BLOCKED",
    risk: 92,
    title: "Blocked — Payment Trap Caught",
    detail: "Warning: this code actually asks you to pay ₹4,999 instead of sending you money.",
  },
]

const KIND_LABEL: Record<TokitoRollKind, string> = {
  clear: "Today",
  print: "Ask AI",
  masking: "Vault",
  washi: "Shield",
  duct: "Backup",
}

const useIso = typeof window !== "undefined" ? React.useLayoutEffect : React.useEffect
const REDUCE = "(prefers-reduced-motion: reduce)"
const FACETS = Array.from({ length: 32 }, (_, i) => i)
const REPEAT = 6
const v = (o: { [k: string]: string | number }) => o as React.CSSProperties

function scallop(r: number, bump: number, n: number) {
  const f = (a: number, rr: number) => (60 + rr * Math.cos(a)).toFixed(2) + " " + (60 + rr * Math.sin(a)).toFixed(2)
  let d = "M" + f(0, r)
  for (let i = 0; i < n; i++) {
    const a0 = (i / n) * Math.PI * 2
    const a1 = ((i + 1) / n) * Math.PI * 2
    d += " Q" + f((a0 + a1) / 2, r + bump * 2) + " " + f(a1, r)
  }
  return d + "Z"
}

const BADGE_OUT = scallop(51, 4.2, 14)
const BADGE_IN = scallop(46, 3.6, 14)
const MK_L = 2600
const MK_W = 92
const MK_STRIPS = [
  { cx: 800, cy: 285, a: -10 },
  { cx: 800, cy: 545, a: 6 },
  { cx: 800, cy: 790, a: -4 },
]

function TokitoMark({ size = 24, primary = "#c9f227", accent = "#ff7a1a" }: { size?: number; primary?: string; accent?: string }) {
  return (
    <svg width={size} height={size} viewBox="0 0 100 100" aria-hidden="true">
      <path
        d="M14.00,44.96 Q14.00,41.36 17.60,39.56 L63.32,16.70 Q66.56,15.08 66.56,18.32 L66.56,28.40 Q66.56,31.64 63.32,33.26 L35.17,47.34 Q33.44,48.20 33.44,49.93 L33.44,54.39 Q33.44,56.12 35.17,55.26 L42.22,51.73 Q44.96,50.36 44.96,53.10 L44.96,63.68 Q44.96,66.92 41.72,68.54 L17.60,80.60 Q14.00,82.40 14.00,78.80 Z"
        fill={primary}
      />
      <path
        d="M51.44,50.36 Q51.44,47.12 54.68,45.50 L82.76,31.46 Q86.00,29.84 86.00,33.08 L86.00,61.16 Q86.00,64.40 82.76,66.02 L54.68,80.06 Q51.44,81.68 51.44,78.44 Z"
        fill={accent}
      />
    </svg>
  )
}

function TokitoBadge({ size, className }: { size?: number; className?: string }) {
  return (
    <svg className={"tkp-badge" + (className ? " " + className : "")} width={size} height={size} viewBox="0 0 120 120" aria-hidden="true">
      <path d={BADGE_OUT} fill="#fffdf4" />
      <path d={BADGE_IN} fill="#0d4f20" />
      <circle cx="60" cy="60" r="37" fill="none" stroke="#c9f227" strokeWidth="1.6" strokeDasharray="2.5 3.5" />
      <g transform="translate(39 24) scale(0.42)">
        <path
          d="M14.00,44.96 Q14.00,41.36 17.60,39.56 L63.32,16.70 Q66.56,15.08 66.56,18.32 L66.56,28.40 Q66.56,31.64 63.32,33.26 L35.17,47.34 Q33.44,48.20 33.44,49.93 L33.44,54.39 Q33.44,56.12 35.17,55.26 L42.22,51.73 Q44.96,50.36 44.96,53.10 L44.96,63.68 Q44.96,66.92 41.72,68.54 L17.60,80.60 Q14.00,82.40 14.00,78.80 Z"
          fill="#c9f227"
        />
        <path
          d="M51.44,50.36 Q51.44,47.12 54.68,45.50 L82.76,31.46 Q86.00,29.84 86.00,33.08 L86.00,61.16 Q86.00,64.40 82.76,66.02 L54.68,80.06 Q51.44,81.68 51.44,78.44 Z"
          fill="#ff7a1a"
        />
      </g>
      <text x="60" y="79" textAnchor="middle" className="tkp-badge-word" fill="#fffdf4" fontSize="14" letterSpacing="1.2">
        TOKITO
      </text>
      <text x="60" y="90" textAnchor="middle" className="tkp-badge-sub" fill="#c9f227" fontSize="6.5" letterSpacing="1.8">
        ON-DEVICE
      </text>
    </svg>
  )
}

function RollFace({ kind }: { kind: TokitoRollKind }) {
  return (
    <div className={"tkp-face tkp-k-" + kind}>
      <div className="tkp-face-core" />
      <div className="tkp-face-label">
        <TokitoMark size={18} primary="currentColor" accent="#D96B2B" />
        <span className="tkp-face-kind">{KIND_LABEL[kind]}</span>
      </div>
      <div className="tkp-face-gloss" />
    </div>
  )
}

function Roll3D({ kind }: { kind: TokitoRollKind }) {
  return (
    <div className={"tkp-roll tkp-k-" + kind} aria-hidden="true">
      <div className="tkp-roll-shadow" />
      <div className="tkp-roll-body">
        {FACETS.map((i) => (
          <i key={i} className="tkp-roll-facet" style={v({ "--i": i })} />
        ))}
        <div className="tkp-roll-cap tkp-roll-cap-a">
          <RollFace kind={kind} />
        </div>
        <div className="tkp-roll-cap tkp-roll-cap-b">
          <RollFace kind={kind} />
        </div>
      </div>
    </div>
  )
}

function Tape({ kind, x, y, w, r, peel }: { kind: TokitoRollKind; x: string; y: string; w: string; r: number; peel?: boolean }) {
  const pos = v({ left: x, top: y, width: w, "--r": r + "deg" })
  return peel ? (
    <i className={"tkp-tp tkp-tp-" + kind + " tkp-peel"} style={pos} role="button" tabIndex={0} aria-label="Peel off tape">
      <b className="tkp-tp-in" />
    </i>
  ) : (
    <i className={"tkp-tp tkp-tp-" + kind} style={pos} aria-hidden="true">
      <b className="tkp-tp-in" />
    </i>
  )
}

function Daisy({ petals, color, center, className }: { petals: number; color: string; center: string; className: string }) {
  const angles = Array.from({ length: petals }, (_, i) => (i * 360) / petals)
  const rx = petals > 6 ? 11 : 15
  return (
    <svg className={"tkp-daisy " + className} viewBox="-62 -62 124 124" aria-hidden="true">
      <g fill="#fffdf4" stroke="#fffdf4" strokeWidth="10" strokeLinejoin="round">
        {angles.map((a) => (
          <ellipse key={a} cx="0" cy="-25" rx={rx} ry="25" transform={"rotate(" + a + ")"} />
        ))}
      </g>
      <g fill={color}>
        {angles.map((a) => (
          <ellipse key={a} cx="0" cy="-25" rx={rx} ry="25" transform={"rotate(" + a + ")"} />
        ))}
      </g>
      <circle r="15" fill={center} />
    </svg>
  )
}

export default function TokitoLanding() {
  const rootRef = React.useRef<HTMLDivElement>(null)
  const ctxRef = React.useRef<gsap.Context | null>(null)
  const uid = React.useId().replace(/[^a-zA-Z0-9]/g, "")

  const [scenario, setScenario] = React.useState<Scenario>(SCENARIOS[0])
  const [customInput, setCustomInput] = React.useState(SCENARIOS[0].payload)
  const [result, setResult] = React.useState<Scenario>(SCENARIOS[0])
  const [inspected, setInspected] = React.useState<number[]>([])

  const marquee = ["NO CLOUD TRACKING", "WORKS OFFLINE ON YOUR PHONE"]
  const items = React.useMemo(() => {
    const cycle: string[] = []
    for (const p of marquee) {
      for (const ch of p) cycle.push(ch)
      cycle.push(" ", "@", " ")
    }
    const out: string[] = []
    for (let r = 0; r < REPEAT; r++) out.push(...cycle)
    return out
  }, [])

  const go = (sec: string) => () => {
    const el = rootRef.current?.querySelector('[data-sec="' + sec + '"]')
    const smooth = !window.matchMedia(REDUCE).matches
    el?.scrollIntoView({ behavior: smooth ? "smooth" : "auto", block: "start" })
  }

  const runSentry = (sc?: Scenario) => {
    if (sc) {
      setScenario(sc)
      setCustomInput(sc.payload)
      setResult(sc)
      return
    }
    const lower = customInput.toLowerCase()
    const bad =
      lower.includes("urgent") ||
      lower.includes("bit.ly") ||
      lower.includes("cut tonight") ||
      lower.includes("refund") ||
      lower.includes("scan this")
    setResult(
      bad
        ? {
            id: "custom-bad",
            label: "Custom",
            payload: customInput,
            verdict: "BLOCKED",
            risk: 94,
            title: "Blocked — Looks Like a Scam",
            detail: "Tokito caught a suspicious link or payment trick and stopped it on your phone.",
          }
        : {
            id: "custom-ok",
            label: "Custom",
            payload: customInput,
            verdict: "EXTRACTED",
            risk: 5,
            title: "Saved to Your Today List",
            detail: "This message looks safe. Tokito added it as a reminder on your phone.",
          },
    )
  }

  const toggleInspect = (i: number) => () => {
    setInspected((prev) => (prev.includes(i) ? prev : [...prev, i]))
    const pill = rootRef.current?.querySelector(".tkp-bag-n")
    if (pill && ctxRef.current && !window.matchMedia(REDUCE).matches) {
      ctxRef.current.add(() => {
        gsap.fromTo(pill, { scale: 1.75, rotation: -18 }, { scale: 1, rotation: 0, duration: 0.65, ease: "elastic.out(1,.35)" })
      })
    }
  }

  useIso(() => {
    const root = rootRef.current
    if (!root) return
    const q = (s: string) => root.querySelector(s) as HTMLElement | null
    const qa = (s: string) => Array.from(root.querySelectorAll(s)) as HTMLElement[]
    const cleanups: (() => void)[] = []
    let alive = true

    const ctx = gsap.context(() => {
      // Wavy sine-wave ribbon
      const banner = q(".tkp-banner")
      const bsvg = q(".tkp-bn-svg")
      const glyphLayer = q(".tkp-bn-glyphs")
      const bClip = q(".tkp-bn-cliprect")
      const bRoll = q(".tkp-bn-roll")
      const glyphs = qa(".tkp-mq-i")
      const perCycle = glyphs.length / REPEAT
      const bn = { W: 0, H: 0, A: 0, A0: 0, k: 0, mid: 0, T: 0, ph: 0.9, X: [0], Y: [0], S: [0], w: [0], h: [0], cum: [0], cyc: 1, off: 0, reveal: 0, boost: 0 }

      const buildWave = (A: number) => {
        if (!bsvg) return
        const { W, H, T, mid, k, ph } = bn
        const X: number[] = []
        const Y: number[] = []
        const S: number[] = []
        let s = 0
        for (let x = -240; x <= W + 240; x += 4) {
          const y = mid + A * Math.sin(k * x + ph)
          if (X.length) s += Math.hypot(x - X[X.length - 1], y - Y[Y.length - 1])
          X.push(x)
          Y.push(y)
          S.push(s)
        }
        Object.assign(bn, { A, X, Y, S })
        let d = ""
        for (let i = 0; i < X.length; i += 2) d += (i ? " L" : "M") + X[i].toFixed(1) + " " + Y[i].toFixed(1)
        for (const p of Array.from(bsvg.querySelectorAll(".tkp-bn-line"))) {
          p.setAttribute("d", d)
          const f = Number(p.getAttribute("data-w"))
          p.setAttribute("stroke-width", (T * f).toFixed(1))
        }
        const fill = bsvg.querySelector(".tkp-bn-fill")
        if (fill) fill.setAttribute("d", d + " L" + (W + 240) + " " + (H + 0.5) + " L-240 " + (H + 0.5) + "Z")
      }

      const measureBanner = () => {
        if (!banner || !bsvg || !glyphLayer) return
        const W = banner.clientWidth
        const H = banner.clientHeight
        const T = H * 0.34
        Object.assign(bn, { W, H, T, A0: H * 0.12, mid: H * 0.5, k: (2 * Math.PI) / Math.max(620, W * 0.7) })
        bsvg.setAttribute("viewBox", "0 0 " + W + " " + H)
        buildWave(bn.A0)
        glyphLayer.style.setProperty("--fs", (T * 0.56).toFixed(1) + "px")
        if (bRoll) bRoll.style.setProperty("--d", (T * 1.9).toFixed(1) + "px")
        bn.w = glyphs.map((g) => g.offsetWidth)
        bn.h = glyphs.map((g) => g.offsetHeight)
        bn.cum = []
        let c = 0
        for (const w of bn.w) {
          bn.cum.push(c)
          c += w
        }
        bn.cyc = Math.max(1, perCycle ? bn.cum[perCycle] ?? c : c)
      }

      const drawBanner = () => {
        if (!bn.W || !glyphLayer) return
        const { X, Y, S, A, k, W, mid } = bn
        const xr = -240 + (W + 480) * bn.reveal
        if (bClip) bClip.setAttribute("width", Math.max(0, xr + 240).toFixed(1))
        glyphLayer.style.clipPath = "polygon(-10% -60%, " + xr.toFixed(1) + "px -60%, " + xr.toFixed(1) + "px 160%, -10% 160%)"
        const base = -(((bn.off % bn.cyc) + bn.cyc) % bn.cyc)
        const last = S[S.length - 1]
        let j = 0
        for (let i = 0; i < glyphs.length; i++) {
          const el = glyphs[i]
          const s = base + bn.cum[i] + bn.w[i] / 2 + 60
          if (s < 0 || s > last) {
            el.style.visibility = "hidden"
            continue
          }
          while (j < S.length - 2 && S[j + 1] < s) j++
          const t = (s - S[j]) / Math.max(0.001, S[j + 1] - S[j])
          const x = X[j] + (X[j + 1] - X[j]) * t
          const y = Y[j] + (Y[j + 1] - Y[j]) * t
          const ang = Math.atan(A * k * Math.cos(k * x + bn.ph))
          el.style.visibility = x > W + 60 ? "hidden" : "visible"
          el.style.transform =
            "translate(" + (x - bn.w[i] / 2).toFixed(1) + "px," + (y - bn.h[i] / 2).toFixed(1) + "px) rotate(" + ang.toFixed(4) + "rad)"
        }
        if (bRoll) {
          const d = bn.T * 1.9
          const y = mid + A * Math.sin(k * xr + bn.ph)
          bRoll.style.opacity = bn.reveal > 0.001 && bn.reveal < 0.999 ? "1" : "0"
          bRoll.style.transform =
            "translate(" + (xr - d / 2).toFixed(1) + "px," + (y - d / 2).toFixed(1) + "px) rotate(" + ((xr / (d / 2)) * 57.3).toFixed(1) + "deg)"
        }
      }

      // Masking stage
      const mask = q(".tkp-mask")
      const mkBodies = qa(".tkp-mk-body")
      const mkLeads = qa(".tkp-mk-lead")
      const mkCurls = qa(".tkp-mk-curl")
      const mkClip = q(".tkp-mk-cliprect")
      const mkRoller = q(".tkp-mk-roller")
      const mkFace = q(".tkp-mask-roll .tkp-face")
      const ms = { l0: 0, l1: 0, l2: 0, p0: 0, p1: 0, p2: 0, paint: 0, t: 0 }

      const drawMask = () => {
        const lays = [ms.l0, ms.l1, ms.l2]
        const peels = [ms.p0, ms.p1, ms.p2]
        for (let i = 0; i < 3; i++) {
          const xa = -MK_L / 2 + peels[i] * MK_L
          const xb = -MK_L / 2 + lays[i] * MK_L
          for (const r of Array.from(mkBodies[i]?.children || [])) {
            r.setAttribute("x", xa.toFixed(1))
            r.setAttribute("width", Math.max(0, xb - xa).toFixed(1))
          }
          const lead = mkLeads[i]
          if (lead) {
            const on = lays[i] > 0.001 && lays[i] < 0.999
            lead.setAttribute("opacity", on ? "1" : "0")
            lead.setAttribute("transform", "translate(" + xb.toFixed(1) + " -64) rotate(" + ((xb / 78) * 57.3).toFixed(1) + ")")
          }
          const curl = mkCurls[i]
          if (curl) {
            curl.setAttribute("opacity", peels[i] > 0.001 && peels[i] < 0.999 ? "1" : "0")
            curl.setAttribute("transform", "translate(" + xa.toFixed(1) + " 0)")
          }
        }
        const px = -200 + ms.paint * 2000
        if (mkClip) mkClip.setAttribute("width", Math.max(0, px + 200).toFixed(1))
        if (mkRoller) {
          mkRoller.setAttribute("opacity", ms.paint > 0.001 && ms.paint < 0.999 ? "1" : "0")
          mkRoller.setAttribute("transform", "translate(" + px.toFixed(1) + " 0)")
        }
        if (mkFace) mkFace.style.transform = "rotate(" + (ms.t * 620).toFixed(1) + "deg)"
      }

      const maskTimeline = (tl: gsap.core.Timeline) => {
        const e = "power1.inOut"
        tl.to(ms, { l0: 1, duration: 0.13, ease: e }, 0.02)
          .to(ms, { l1: 1, duration: 0.13, ease: e }, 0.12)
          .to(ms, { l2: 1, duration: 0.13, ease: e }, 0.22)
          .to(ms, { paint: 1, duration: 0.24, ease: "none" }, 0.37)
          .to(ms, { p0: 1, duration: 0.12, ease: e }, 0.64)
          .to(ms, { p1: 1, duration: 0.12, ease: e }, 0.73)
          .to(ms, { p2: 1, duration: 0.12, ease: e }, 0.82)
          .to(ms, { t: 1, duration: 1, ease: "none" }, 0)
          .fromTo(q(".tkp-mask-stamp"), { scale: 2.2, opacity: 0, rotation: -24 }, { scale: 1, opacity: 1, rotation: -9, duration: 0.05, ease: "power4.in" }, 0.95)
        return tl
      }

      // Peelable tape pieces
      const calm = () => window.matchMedia(REDUCE).matches
      for (const tp of qa(".tkp-peel")) {
        const bit = tp.querySelector(".tkp-tp-in")
        let sx = 0
        let sy = 0
        let held = false
        const peel = (dx: number, dy: number) => {
          tp.classList.add("tkp-peeled")
          tp.setAttribute("aria-hidden", "true")
          tp.tabIndex = -1
          const side = dx >= 0 ? 1 : -1
          ctx.add(() => {
            if (calm()) gsap.to(bit, { opacity: 0, duration: 0.3 })
            else gsap.to(bit, { x: dx * 3, y: dy * 3 + 280, rotation: side * 140, opacity: 0, duration: 0.95, ease: "power2.in" })
            const item = tp.closest("[data-drop]")
            if (item && !item.querySelector(".tkp-peel:not(.tkp-peeled)") && !calm()) {
              gsap.to(item, { y: "+=64", rotation: "+=" + side * 8, duration: 1.1, ease: "bounce.out" })
            }
          })
        }
        const onDown = (e: PointerEvent) => {
          held = true
          sx = e.clientX
          sy = e.clientY
          tp.setPointerCapture(e.pointerId)
          tp.classList.add("tkp-lifting")
        }
        const onMove = (e: PointerEvent) => {
          if (!held) return
          const dx = e.clientX - sx
          const dy = e.clientY - sy
          gsap.set(bit, { x: dx * 0.35, y: dy * 0.35, rotation: dx * 0.06, scale: 1.05 })
        }
        const onUp = (e: PointerEvent) => {
          if (!held) return
          held = false
          tp.classList.remove("tkp-lifting")
          const dx = e.clientX - sx
          const dy = e.clientY - sy
          if (Math.hypot(dx, dy) > 42) peel(dx, dy)
          else ctx.add(() => gsap.to(bit, { x: 0, y: 0, rotation: 0, scale: 1, duration: 0.6, ease: "elastic.out(1,.4)" }))
        }
        tp.addEventListener("pointerdown", onDown)
        tp.addEventListener("pointermove", onMove)
        tp.addEventListener("pointerup", onUp)
        tp.addEventListener("pointercancel", onUp)
        cleanups.push(() => {
          tp.removeEventListener("pointerdown", onDown)
          tp.removeEventListener("pointermove", onMove)
          tp.removeEventListener("pointerup", onUp)
          tp.removeEventListener("pointercancel", onUp)
        })
      }

      // Drag across hero to lay custom TOKITO tape strips
      const hero = q(".tkp-hero")
      const doodles = q(".tkp-doodles")
      if (hero && doodles && window.matchMedia("(pointer: fine)").matches) {
        let cur: HTMLElement | null = null
        let ox = 0
        let oy = 0
        const at = (e: PointerEvent) => {
          const r = hero.getBoundingClientRect()
          return [e.clientX - r.left, e.clientY - r.top]
        }
        const onDown = (e: PointerEvent) => {
          if (e.button !== 0 || (e.target as HTMLElement).closest("button,a,input,textarea")) return
          ;[ox, oy] = at(e)
          cur = document.createElement("i")
          cur.className = "tkp-doodle"
          cur.textContent = "TOKITO ✦ ".repeat(20)
          cur.style.left = ox + "px"
          cur.style.top = oy + "px"
          doodles.appendChild(cur)
          hero.setPointerCapture(e.pointerId)
        }
        const onMove = (e: PointerEvent) => {
          if (!cur) return
          const [x, y] = at(e)
          cur.style.width = Math.hypot(x - ox, y - oy).toFixed(1) + "px"
          cur.style.transform = "rotate(" + Math.atan2(y - oy, x - ox).toFixed(4) + "rad)"
        }
        const onUp = () => {
          const el = cur
          cur = null
          if (!el) return
          if (el.offsetWidth < 28) return el.remove()
          if (!calm()) ctx.add(() => gsap.fromTo(el, { scaleY: 1.6, opacity: 0.6 }, { scaleY: 1, opacity: 1, duration: 0.4, ease: "back.out(3)" }))
          while (doodles.children.length > 8) doodles.firstElementChild?.remove()
        }
        hero.addEventListener("pointerdown", onDown)
        hero.addEventListener("pointermove", onMove)
        hero.addEventListener("pointerup", onUp)
        hero.addEventListener("pointercancel", onUp)
        cleanups.push(() => {
          hero.removeEventListener("pointerdown", onDown)
          hero.removeEventListener("pointermove", onMove)
          hero.removeEventListener("pointerup", onUp)
          hero.removeEventListener("pointercancel", onUp)
        })
      }

      const mm = gsap.matchMedia()
      mm.add(REDUCE, () => {
        measureBanner()
        bn.reveal = 1
        drawBanner()
        maskTimeline(gsap.timeline({ paused: true, onUpdate: drawMask })).progress(1)
        drawMask()
      })

      mm.add("(prefers-reduced-motion: no-preference)", () => {
        measureBanner()
        drawBanner()

        const pre = q(".tkp-pre")
        const letters = qa(".tkp-l")
        gsap.set(letters, { opacity: 0, transformOrigin: "50% 100%" })
        const intro = gsap.timeline({ paused: true })
        let t0 = 0
        if (pre) {
          gsap.set(pre, { autoAlpha: 1 })
          const bands = qa(".tkp-pre-band")
          intro
            .to(q(".tkp-pre-label"), { opacity: 0, y: -30, duration: 0.3, ease: "power2.in" }, 0.1)
            .fromTo(bands, { yPercent: 64 }, { yPercent: -36, duration: 1.05, ease: "power3.inOut", stagger: 0.11 }, 0)
            .set(pre, { autoAlpha: 0 }, 1.2)
          t0 = 0.9
          const n = { v: 0 }
          const num = q(".tkp-pre-num")
          gsap.to(n, { v: 100, duration: 0.75, ease: "power2.out", onUpdate: () => num && (num.textContent = Math.round(n.v) + "%") })
        }

        gsap.utils.shuffle(letters.slice()).forEach((el, i) => {
          const t = t0 + 0.15 + i * 0.04
          intro
            .fromTo(el, { opacity: 0, scaleX: 1.5, scaleY: 0.15, y: 40 }, { opacity: 1, scaleX: 0.8, scaleY: 1.28, y: -36, duration: 0.18, ease: "power2.out" }, t)
            .to(el, { scaleX: 1.18, scaleY: 0.82, y: 0, duration: 0.14, ease: "power2.in" }, t + 0.18)
            .to(el, { scaleX: 1, scaleY: 1, duration: 0.65, ease: "elastic.out(1,.32)" }, t + 0.32)
        })

        let ready = false
        const fonts = document.fonts ? document.fonts.ready : Promise.resolve()
        Promise.race([fonts, new Promise((r) => setTimeout(r, 1400))]).then(() => {
          if (!alive) return
          ready = true
          measureBanner()
          ScrollTrigger.refresh()
          intro.play()
        })

        const h1 = q(".tkp-h1")
        const onOver = (e: Event) => {
          const el = (e.target as HTMLElement).closest(".tkp-l")
          if (!el || !ready || intro.isActive()) return
          ctx.add(() =>
            gsap.fromTo(el, { scaleX: 1.25, scaleY: 0.72 }, { scaleX: 1, scaleY: 1, duration: 0.75, ease: "elastic.out(1,.28)", overwrite: "auto" }),
          )
        }
        if (h1 && window.matchMedia("(pointer: fine)").matches) {
          h1.addEventListener("pointerover", onOver)
          cleanups.push(() => h1.removeEventListener("pointerover", onOver))
        }

        // Banner unroll + scroll velocity ripple
        gsap.to(bn, {
          reveal: 1,
          ease: "none",
          onUpdate: drawBanner,
          scrollTrigger: { trigger: banner, start: "top 92%", end: "top 30%", scrub: 0.6 },
        })
        const tick = (_t: number, dt: number) => {
          bn.off += (dt / 1000) * (70 + bn.boost)
          if (bn.boost > 2) {
            bn.ph += (dt / 1000) * bn.boost * 0.004
            buildWave(bn.A0 * (1 + Math.min(0.55, bn.boost / 900)))
          } else if (bn.A !== bn.A0) buildWave(bn.A0)
          bn.boost *= 0.93
          drawBanner()
        }
        ScrollTrigger.create({
          trigger: banner,
          start: "top bottom",
          end: "bottom top",
          onToggle: (self) => (self.isActive ? gsap.ticker.add(tick) : gsap.ticker.remove(tick)),
          onUpdate: (self) => {
            bn.boost = Math.min(700, Math.max(bn.boost, Math.abs(self.getVelocity()) * 0.35))
          },
        })
        cleanups.push(() => gsap.ticker.remove(tick))

        // Drop-in cards
        qa("[data-drop]").forEach((el, i) => {
          const s = i % 2 ? 1 : -1
          const tl = gsap.timeline({ scrollTrigger: { trigger: el, start: "top 88%", toggleActions: "play none none none" } })
          tl.from(el, { y: 120, x: s * 50, rotation: s * 10, opacity: 0, duration: 0.9, ease: "back.out(1.45)" })
          const bits = el.querySelectorAll(".tkp-tp-in")
          if (bits.length) tl.from(bits, { scale: 1.7, opacity: 0, duration: 0.25, ease: "power4.in", stagger: 0.08 }, 0.5)
        })

        // Masking stage scrub
        maskTimeline(
          gsap.timeline({
            onUpdate: drawMask,
            scrollTrigger: { trigger: mask, start: "top top", end: "bottom bottom", scrub: 0.6 },
          }),
        )
        gsap.from(qa(".tkp-daisy"), {
          scale: 0,
          rotation: -120,
          duration: 0.85,
          ease: "back.out(2.2)",
          stagger: 0.08,
          scrollTrigger: { trigger: mask, start: "top 55%", toggleActions: "play none none reverse" },
        })
        gsap.from(qa(".tkp-mask-h .tkp-ml"), {
          yPercent: 110,
          rotation: 6,
          duration: 0.85,
          ease: "back.out(1.6)",
          stagger: 0.1,
          scrollTrigger: { trigger: mask, start: "top 55%", toggleActions: "play none none reverse" },
        })
        for (const el of qa(".tkp-daisy")) {
          gsap.to(el, { yPercent: -55 * Number(el.getAttribute("data-depth") || 1), ease: "none", scrollTrigger: { trigger: mask, start: "top bottom", end: "bottom top", scrub: true } })
        }

        // Section tape seams
        for (const j of qa(".tkp-join")) {
          gsap.fromTo(
            j.querySelector(".tkp-join-in"),
            { scaleX: 0 },
            { scaleX: 1, ease: "none", scrollTrigger: { trigger: j, start: "top 95%", end: "top 55%", scrub: 0.5 } },
          )
        }

        // 4-screen cards
        const cards = qa(".tkp-prod")
        const shopTl = gsap.timeline({ scrollTrigger: { trigger: q(".tkp-shop-grid"), start: "top 82%", toggleActions: "play none none reverse" } })
        shopTl.from(cards, {
          y: 160,
          x: (i: number) => (1.5 - i) * 70,
          rotation: (i: number) => [-12, 9, -7, 11][i % 4],
          opacity: 0,
          duration: 0.95,
          ease: "back.out(1.4)",
          stagger: 0.09,
        })

        // Footer duct-taped wordmark
        const word = q(".tkp-word")
        const footTl = gsap.timeline({ scrollTrigger: { trigger: word, start: "top 86%", toggleActions: "play none none reverse" } })
        footTl
          .from(qa(".tkp-word-l"), { yPercent: 70, scaleY: 0.3, opacity: 0, duration: 0.75, ease: "back.out(2)", stagger: 0.06 })
          .from(qa(".tkp-word .tkp-tp-in"), { scale: 2, opacity: 0, duration: 0.25, ease: "power4.in", stagger: 0.06 }, 0.45)

        const ro = new ResizeObserver(() => {
          measureBanner()
          ScrollTrigger.refresh()
        })
        ro.observe(root)
        return () => ro.disconnect()
      })
    }, root)

    ctxRef.current = ctx
    return () => {
      alive = false
      ctx.revert()
      ctxRef.current = null
      for (const fn of cleanups) fn()
    }
  }, [])

  return (
    <div ref={rootRef} className="tkp-root">
      <link rel="stylesheet" href={FONT_HREF} />
      <style>{CSS}</style>

      {/* Multi-arc Preloader */}
      <div className="tkp-pre" aria-hidden="true">
        <div className="tkp-pre-label">
          <span className="tkp-pre-word">Getting Ready</span>
          <span className="tkp-pre-num">0%</span>
        </div>
        {["#ffd51f", "#56c6ff", "#2a5cff", "#1f9e3c", "#c9f227"].map((c) => (
          <i key={c} className="tkp-pre-band" style={{ background: c }} />
        ))}
      </div>

      {/* Sticky Navigation */}
      <header className="tkp-nav">
        <div className="tkp-nav-in">
          <button type="button" className="tkp-nav-brand" onClick={go("top")} aria-label="Tokito, back to top">
            <TokitoBadge />
          </button>
          <nav className="tkp-nav-links" aria-label="Sections">
            <button type="button" onClick={go("sentry")}>
              Scam Shield
            </button>
            <button type="button" onClick={go("vault")}>
              ID Vault
            </button>
            <button type="button" onClick={go("screens")}>
              App Tour
            </button>
          </nav>
          <button type="button" className="tkp-bag" onClick={go("screens")}>
            Viewed <span className="tkp-bag-n">{inspected.length}</span>
          </button>
        </div>
      </header>

      {/* Original Tokito Hero */}
      <section className="tkp-hero" data-sec="top">
        <svg className="tkp-hill" viewBox="0 0 1600 300" preserveAspectRatio="none" aria-hidden="true">
          <path d="M0 150 Q800 -10 1600 150 L1600 300 L0 300Z" fill="#26ad46" />
          <path d="M0 176 Q800 16 1600 176 L1600 300 L0 300Z" fill="#1f9e3c" />
        </svg>
        <div className="tkp-doodles" aria-hidden="true" />

        <div className="tkp-hero-inner">
          <div className="tkp-hero-left">
            <div className="tkp-kicker">
              <TokitoBadge size={68} />
              <span>Your private AI &amp; scam shield for Android</span>
            </div>

            <h1 className="tkp-h1" aria-label="PRIVATE AI, ON YOUR PHONE">
              <span className="tkp-h1-line" aria-hidden="true">
                {Array.from("PRIVATE AI,").map((ch, i) =>
                  ch === " " ? <span key={i} className="tkp-sp" /> : <span key={i} className="tkp-l">{ch}</span>,
                )}
              </span>
              <span className="tkp-h1-line" aria-hidden="true">
                {Array.from("ON YOUR PHONE").map((ch, i) =>
                  ch === " " ? <span key={i} className="tkp-sp" /> : <span key={i} className="tkp-l">{ch}</span>,
                )}
              </span>
            </h1>

            <p className="tkp-hero-desc">
              Tokito turns messy notifications into clear reminders, answers questions offline, spots fake links before you tap,
              and locks your IDs safely on your phone.
            </p>

            <div className="tkp-hero-actions">
              <button type="button" className="tkp-btn" onClick={go("screens")}>
                See the App &rarr;
              </button>
              <button type="button" className="tkp-btn tkp-btn-alt" onClick={go("sentry")}>
                Try Scam Shield
              </button>
            </div>
          </div>

          <div className="tkp-hero-right">
            <div className="tkp-hero-phone" data-drop>
              <img src="/screenshots/today.png" alt="Tokito Today screen" />
              <Tape kind="masking" x="22%" y="-1%" w="46%" r={-14} peel />
              <Tape kind="clear" x="85%" y="96%" w="38%" r={28} peel />
            </div>
            <div className="tkp-hero-roll">
              <Roll3D kind="clear" />
            </div>
          </div>
        </div>

        <p className="tkp-cue">Drag anywhere on the green to lay tape &middot; Scroll down &darr;</p>
      </section>

      {/* Wavy Velocity-Rippling Ribbon */}
      <div className="tkp-banner" aria-hidden="true">
        <svg className="tkp-bn-svg" preserveAspectRatio="none">
          <defs>
            <clipPath id={uid + "bc"}>
              <rect className="tkp-bn-cliprect" x="-240" y="-400" width="0" height="2000" />
            </clipPath>
          </defs>
          <path className="tkp-bn-fill" fill="#ff7a1a" />
          <g className="tkp-bn-band" clipPath={"url(#" + uid + "bc)"}>
            <path className="tkp-bn-line" data-w="1.06" fill="none" stroke="rgba(10,60,20,.28)" transform="translate(0 7)" />
            <path className="tkp-bn-line" data-w="1" fill="none" stroke="#c9f227" />
            <path className="tkp-bn-line" data-w="0.9" fill="none" stroke="#d6fa4a" />
          </g>
        </svg>
        <div className="tkp-bn-glyphs">
          {items.map((ch, i) =>
            ch === "@" ? (
              <span key={i} className="tkp-mq-i tkp-mq-logo">
                <TokitoBadge />
              </span>
            ) : (
              <span key={i} className="tkp-mq-i">
                {ch}
              </span>
            ),
          )}
        </div>
        <div className="tkp-bn-roll">
          <RollFace kind="print" />
        </div>
      </div>

      {/* Original Section 2: Live On-Device Sentry Pipeline + Peelable Screenshots */}
      <section className="tkp-sentry-sec tkp-grainy" data-sec="sentry" aria-label="Live Sentry Pipeline">
        <div className="tkp-sentry-grid">
          <div className="tkp-sentry-left">
            <div className="tkp-in" data-drop>
              <div className="tkp-card tkp-paper">
                <p className="tkp-label">02 &mdash; Try Scam Shield</p>
                <h2 className="tkp-sec-h">See how Tokito protects you</h2>
                <div className="tkp-presets">
                  {SCENARIOS.map((sc) => (
                    <button
                      key={sc.id}
                      type="button"
                      className={"tkp-preset" + (scenario.id === sc.id ? " is-on" : "")}
                      onClick={() => runSentry(sc)}
                    >
                      {sc.label}
                    </button>
                  ))}
                </div>
                <textarea
                  className="tkp-textarea"
                  rows={3}
                  value={customInput}
                  onChange={(e) => setCustomInput(e.target.value)}
                  placeholder="Or paste any text message here..."
                  aria-label="Message to check"
                />
                <div className="tkp-sentry-bar">
                  <button type="button" className="tkp-btn tkp-btn-sm" onClick={() => runSentry()}>
                    Check Message
                  </button>
                  <span className={"tkp-verdict " + (result.verdict === "BLOCKED" ? "is-bad" : "is-ok")}>
                    {result.verdict === "BLOCKED" ? "BLOCKED • UNSAFE" : "SAFE • SAVED"}
                  </span>
                </div>
                <div className="tkp-result">
                  <strong>{result.title}</strong>
                  <p>{result.detail}</p>
                </div>
              </div>
              <Tape kind="masking" x="88%" y="3%" w="28%" r={34} peel />
              <Tape kind="clear" x="10%" y="98%" w="28%" r={-24} peel />
            </div>
          </div>

          <div className="tkp-sentry-right">
            <div className="tkp-in" data-drop>
              <div className="tkp-note">
                <p className="tkp-note-h">how it works</p>
                <ul>
                  <li>1. Reads alerts locally</li>
                  <li>2. Blocks fake links</li>
                  <li className="tkp-done">3. Nothing leaves your phone</li>
                  <li>4. Keeps life organized</li>
                </ul>
              </div>
              <Tape kind="clear" x="50%" y="0%" w="56%" r={-4} peel />
            </div>

            <div className="tkp-in tkp-mini-shot" data-drop>
              <div className="tkp-shot">
                <img src="/screenshots/scanguard.png" alt="Tokito ScanGuard screen" />
              </div>
              <Tape kind="print" x="50%" y="0%" w="54%" r={6} peel />
            </div>
          </div>
        </div>
      </section>

      {/* Original Section 3: Masking-Tape Hardware Vault Reveal */}
      <section className="tkp-mask" data-sec="vault" aria-label="Hardware Vault">
        <div className="tkp-mask-stage">
          <svg className="tkp-mask-svg" viewBox="0 0 1600 1000" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
            <defs>
              <mask id={uid + "mm"} maskUnits="userSpaceOnUse" x="-400" y="-400" width="2400" height="1800">
                <rect x="-400" y="-400" width="2400" height="1800" fill="#fff" />
                {MK_STRIPS.map((s, i) => (
                  <rect key={i} x={-MK_L / 2} y={-MK_W / 2} width={MK_L} height={MK_W} fill="#000" transform={"translate(" + s.cx + " " + s.cy + ") rotate(" + s.a + ")"} />
                ))}
              </mask>
              <clipPath id={uid + "mc"}>
                <rect className="tkp-mk-cliprect" x="-200" y="-400" width="0" height="1800" />
              </clipPath>
              <pattern id={uid + "pt"} width="420" height="26" patternUnits="userSpaceOnUse">
                <rect width="420" height="26" fill="#ff5fa8" />
                <rect y="3" width="420" height="2" fill="#ff7cba" />
              </pattern>
              <pattern id={uid + "mt"} width="10" height="10" patternUnits="userSpaceOnUse" patternTransform="rotate(-62)">
                <rect width="10" height="10" fill="#ecdba9" />
                <rect width="10" height="1.2" fill="#d9c387" />
              </pattern>
            </defs>
            <g mask={"url(#" + uid + "mm)"}>
              <g clipPath={"url(#" + uid + "mc)"}>
                <rect x="-400" y="-400" width="2400" height="1800" fill={"url(#" + uid + "pt)"} />
              </g>
            </g>
            <g className="tkp-mk-roller" opacity="0">
              <rect x="-38" y="-400" width="76" height="1800" rx="38" fill="#ff5fa8" />
            </g>
            {MK_STRIPS.map((s, i) => (
              <g key={i} transform={"translate(" + s.cx + " " + s.cy + ") rotate(" + s.a + ")"}>
                <g className="tkp-mk-body">
                  <rect y={-MK_W / 2} height={MK_W} width="0" fill={"url(#" + uid + "mt)"} />
                </g>
                <g className="tkp-mk-curl" opacity="0">
                  <rect x="-18" y={-MK_W / 2 - 8} width="34" height={MK_W + 16} rx="17" fill="#f7ebc4" />
                </g>
                <g className="tkp-mk-lead" opacity="0">
                  <circle r="78" fill="#e8d39c" />
                  <circle r="42" fill="#ff7a1a" />
                  <text y="5" textAnchor="middle" fill="#fffdf4" fontSize="17" fontWeight="800">
                    TOKITO
                  </text>
                </g>
              </g>
            ))}
          </svg>

          <h2 className="tkp-mask-h" aria-label="SAFE ON YOUR PHONE">
            {["SAFE", "ON YOUR", "PHONE"].map((l) => (
              <span key={l} className="tkp-ml-wrap" aria-hidden="true">
                <span className="tkp-ml">{l}</span>
              </span>
            ))}
          </h2>

          <div className="tkp-mask-roll" aria-hidden="true">
            <RollFace kind="masking" />
          </div>

          <div className="tkp-mask-copy">
            <p className="tkp-label">03 &mdash; Your Private ID Vault</p>
            <p>
              Scan your ID cards once and lock them behind your fingerprint or face. Only you can open them—not even we can see
              what&rsquo;s inside.
            </p>
            <button type="button" className="tkp-btn tkp-btn-sm" onClick={go("screens")}>
              See the App
            </button>
          </div>

          <div className="tkp-mask-stamp" aria-hidden="true">
            LOCKED
            <br />
            BY YOU
          </div>

          <Daisy petals={8} color="#ffd51f" center="#ff7a1a" className="tkp-d1" />
          <Daisy petals={6} color="#56c6ff" center="#ffd51f" className="tkp-d2" />
          <Daisy petals={10} color="#ff6fb0" center="#fffdf4" className="tkp-d3" />
          <Daisy petals={6} color="#c9f227" center="#ff6fb0" className="tkp-d4" />
        </div>
      </section>

      {/* Original Section 4: 4-Screen Showcase */}
      <section className="tkp-shop tkp-grainy" data-sec="screens" aria-label="4 App Screens">
        <div className="tkp-join tkp-join-masking" aria-hidden="true">
          <i className="tkp-join-in" />
        </div>
        <div className="tkp-shop-head">
          <p className="tkp-label">04 &mdash; Inside Tokito</p>
          <h2 className="tkp-shop-h">Four simple screens</h2>
        </div>

        <div className="tkp-shop-grid">
          {SCREENS.map((s, i) => (
            <article key={s.name} className="tkp-prod">
              <Tape kind="washi" x="20%" y="0%" w="36%" r={-24} />
              <Tape kind="washi" x="82%" y="1%" w="30%" r={22} />
              <div className="tkp-prod-thumb">
                <img src={s.screenshot} alt={`Tokito ${s.name} screen`} />
              </div>
              <div className="tkp-prod-top">
                <span className="tkp-label">{s.kicker}</span>
                <div className="tkp-prod-roll">
                  <Roll3D kind={s.kind} />
                </div>
              </div>
              <h3 className="tkp-prod-name">{s.name}</h3>
              <p className="tkp-prod-line">{s.line}</p>
              <div className="tkp-prod-foot">
                <span className="tkp-prod-tech">{s.tech}</span>
                <button type="button" className="tkp-btn tkp-btn-sm" onClick={toggleInspect(i)}>
                  {inspected.includes(i) ? "Viewed ✓" : "Take a look"}
                </button>
              </div>
            </article>
          ))}
        </div>
      </section>

      {/* Duct-Taped Footer */}
      <footer className="tkp-foot tkp-grainy">
        <div className="tkp-join tkp-join-duct" aria-hidden="true">
          <i className="tkp-join-in" />
        </div>
        <div className="tkp-foot-meta">
          <span style={{ display: "inline-flex", alignItems: "center", gap: 10 }}>
            <TokitoMark size={22} primary="#0F2E35" accent="#D96B2B" />
            100% Private &bull; Works Offline &bull; Built for Android
          </span>
          <span>&copy; 2026 Tokito</span>
        </div>
        <div className="tkp-word" aria-label="TOKITO">
          {Array.from("TOKITO").map((ch, i) => (
            <span key={i} className="tkp-word-l" aria-hidden="true">
              {ch}
              <Tape kind="duct" x="50%" y="48%" w="72%" r={i % 2 ? 32 : -34} />
            </span>
          ))}
        </div>
      </footer>
    </div>
  )
}

const CSS = `
.tkp-root{--lime:#c9f227;--lime2:#dcff5c;--grass:#1f9e3c;--ink:#0d4f20;--brown:#7c3510;--cocoa:#3b1d0a;--peach:#ffc6a0;--orange:#ff7a1a;--pink:#ff6fb0;--blush:#ff9ccb;--yellow:#ffd51f;--paper:#fffaf0;--display:"Bricolage Grotesque",system-ui,sans-serif;--cond:"Anton",Impact,sans-serif;--hand:"Caveat",cursive;--noise:url("data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' width='180' height='180'><filter id='n'><feTurbulence type='fractalNoise' baseFrequency='.85' numOctaves='3' stitchTiles='stitch'/><feColorMatrix values='0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 .55 0'/></filter><rect width='180' height='180' filter='url(%23n)'/></svg>");position:relative;isolation:isolate;width:100%;overflow-x:clip;background:var(--lime);color:var(--ink);font-family:var(--display);-webkit-font-smoothing:antialiased}
.tkp-root *{box-sizing:border-box}
.tkp-root :where(p,h1,h2,h3,ul){margin:0}
.tkp-root button{font:inherit;color:inherit;cursor:pointer}
.tkp-badge{display:block;width:100%;height:auto;overflow:visible}
.tkp-badge-word{font-weight:800;font-stretch:75%}
.tkp-badge-sub{font-weight:700}
.tkp-label{font-weight:800;font-size:12px;letter-spacing:.14em;text-transform:uppercase}
.tkp-grainy{position:relative}
.tkp-grainy::before,.tkp-paper::after{content:"";position:absolute;inset:0;pointer-events:none;background-image:var(--noise);opacity:.13;mix-blend-mode:multiply;border-radius:inherit}
.tkp-btn{display:inline-flex;align-items:center;gap:8px;border:2.5px solid var(--cocoa);background:var(--yellow);color:var(--cocoa);border-radius:999px;padding:12px 22px;font-weight:800;text-transform:uppercase;letter-spacing:.04em;font-size:14px;box-shadow:0 4px 0 var(--cocoa);transition:transform .15s,box-shadow .15s}
.tkp-btn:hover{transform:translateY(-2px);box-shadow:0 6px 0 var(--cocoa)}
.tkp-btn:active{transform:translateY(3px);box-shadow:0 1px 0 var(--cocoa)}
.tkp-btn-alt{background:var(--paper)}
.tkp-btn-sm{font-size:12px;padding:9px 16px}

.tkp-pre{position:fixed;inset:0;z-index:50;overflow:hidden;background:var(--orange);pointer-events:none;visibility:hidden}
.tkp-pre-band{position:absolute;left:-35%;width:170%;top:0;height:165%;border-radius:50% 50% 0 0/22% 22% 0 0}
.tkp-pre-label{position:absolute;left:0;right:0;top:44%;display:flex;flex-direction:column;align-items:center;color:var(--cocoa);z-index:1}
.tkp-pre-word{font-weight:800;text-transform:uppercase;font-size:clamp(28px,4vw,52px)}
.tkp-pre-num{font-weight:700;font-size:14px;letter-spacing:.2em;margin-top:8px}

.tkp-nav{position:sticky;top:0;z-index:30;height:0}
.tkp-nav-in{display:flex;align-items:center;justify-content:space-between;gap:12px;padding:14px clamp(14px,3vw,40px)}
.tkp-nav-brand{width:56px;padding:0;border:0;background:none;filter:drop-shadow(0 4px 0 rgba(13,79,32,.3));transition:transform .25s}
.tkp-nav-brand:hover{transform:rotate(-12deg) scale(1.06)}
.tkp-nav-links{display:flex;gap:4px;background:var(--paper);border:2.5px solid var(--ink);border-radius:999px;padding:4px;box-shadow:0 4px 0 var(--ink)}
.tkp-nav-links button{border:0;background:transparent;padding:8px 16px;border-radius:999px;font-weight:800;text-transform:uppercase;font-size:13px}
.tkp-nav-links button:hover{background:var(--lime)}
.tkp-bag{display:inline-flex;align-items:center;gap:8px;border:2.5px solid var(--ink);background:var(--pink);border-radius:999px;padding:8px 10px 8px 16px;font-weight:800;text-transform:uppercase;font-size:13px;box-shadow:0 4px 0 var(--ink)}
.tkp-bag-n{display:grid;place-items:center;min-width:24px;height:24px;border-radius:99px;background:var(--ink);color:var(--lime);font-size:12px}

.tkp-hero{position:relative;min-height:100svh;padding:74px clamp(16px,4vw,56px) 52px;display:flex;flex-direction:column;justify-content:center;overflow:hidden;user-select:none;background:radial-gradient(120% 85% at 50% 38%,var(--lime2),var(--lime) 52%,#b6e11a)}
.tkp-hill{position:absolute;left:0;bottom:-1px;width:100%;height:22%;pointer-events:none}
.tkp-doodles{position:absolute;inset:0;z-index:3;pointer-events:none}
.tkp-doodle{position:absolute;display:block;height:38px;margin-top:-19px;transform-origin:0 50%;overflow:hidden;white-space:nowrap;padding:0 10px;font-style:normal;font-weight:800;font-size:13px;letter-spacing:.08em;line-height:38px;color:rgba(13,79,32,.35);background:rgba(240,250,220,.36);box-shadow:0 6px 10px rgba(0,50,10,.12)}
.tkp-hero-inner{position:relative;z-index:4;max-width:1260px;width:100%;margin:0 auto;display:grid;grid-template-columns:1.2fr .8fr;gap:40px;align-items:center}
.tkp-kicker{display:flex;align-items:center;gap:14px;font-weight:800;text-transform:uppercase;font-size:13px;letter-spacing:.08em;margin-bottom:12px}
.tkp-kicker .tkp-badge{width:58px;height:58px;flex:none}
.tkp-h1{display:flex;flex-direction:column;font-weight:800;font-stretch:75%;text-transform:uppercase;font-size:clamp(50px,7.4vw,108px);line-height:.84;color:var(--ink);text-shadow:0 .04em 0 #08391a}
.tkp-h1-line{display:flex;flex-wrap:wrap}
.tkp-l{display:inline-block}
.tkp-sp{display:inline-block;width:.2em}
.tkp-hero-desc{margin-top:20px;max-width:54ch;font-size:17px;line-height:1.5;font-weight:600}
.tkp-hero-actions{margin-top:24px;display:flex;flex-wrap:wrap;gap:12px}
.tkp-hero-right{position:relative;display:flex;justify-content:center;align-items:center}
.tkp-hero-phone{position:relative;width:min(280px,72vw);padding:10px;background:#0b1217;border-radius:28px;box-shadow:0 24px 44px rgba(0,40,10,.38);rotate:3deg}
.tkp-hero-phone img{display:block;width:100%;border-radius:20px}
.tkp-hero-roll{position:absolute;right:-20px;bottom:-26px;width:130px;height:130px}
.tkp-cue{position:relative;z-index:4;text-align:right;max-width:1260px;width:100%;margin:24px auto 0;font-weight:800;text-transform:uppercase;font-size:12px;letter-spacing:.08em;color:var(--paper)}

.tkp-banner{position:relative;z-index:6;height:clamp(150px,18vw,250px);margin-top:-64px;pointer-events:none}
.tkp-bn-svg{position:absolute;inset:0;width:100%;height:100%;overflow:visible}
.tkp-bn-glyphs{position:absolute;inset:0}
.tkp-mq-i{position:absolute;left:0;top:0;font-weight:800;font-stretch:75%;text-transform:uppercase;font-size:var(--fs,36px);line-height:1;white-space:pre;color:var(--ink)}
.tkp-mq-logo{width:1.05em;height:1em}
.tkp-bn-roll{position:absolute;left:0;top:0;opacity:0}
.tkp-bn-roll .tkp-face{--d:inherit}

.tkp-sentry-sec{background:var(--grass);padding:80px clamp(16px,4vw,56px) 110px}
.tkp-sentry-grid{max-width:1240px;margin:0 auto;display:grid;grid-template-columns:1.25fr .75fr;gap:36px;align-items:start}
.tkp-in{position:relative}
.tkp-card{position:relative;background:linear-gradient(160deg,#ffd2b3,var(--peach) 45%,#f6b48b);color:var(--brown);padding:28px;border-radius:10px;box-shadow:0 20px 34px -10px rgba(0,40,10,.45)}
.tkp-sec-h{font-family:var(--cond);text-transform:uppercase;font-size:clamp(34px,4.5vw,56px);line-height:.95;margin:8px 0 16px}
.tkp-presets{display:flex;flex-wrap:wrap;gap:8px;margin-bottom:14px}
.tkp-preset{border:2px solid var(--cocoa);background:var(--paper);border-radius:999px;padding:7px 14px;font-weight:700;font-size:13px}
.tkp-preset.is-on{background:var(--ink);color:var(--lime);border-color:var(--ink)}
.tkp-textarea{width:100%;padding:12px 14px;border-radius:12px;border:2px solid var(--cocoa);background:var(--paper);color:var(--cocoa);font:inherit;font-size:14px;font-weight:600;resize:vertical}
.tkp-sentry-bar{margin-top:12px;display:flex;flex-wrap:wrap;align-items:center;justify-content:space-between;gap:12px}
.tkp-verdict{padding:6px 12px;border-radius:999px;font-weight:800;font-size:12px;border:2px solid var(--cocoa)}
.tkp-verdict.is-bad{background:var(--orange);color:#fff}
.tkp-verdict.is-ok{background:var(--lime);color:var(--ink)}
.tkp-result{margin-top:14px;padding:14px;border-radius:12px;background:rgba(255,250,240,.75);border:2px dashed var(--cocoa)}
.tkp-result p{margin-top:4px;font-size:14px;line-height:1.45}
.tkp-sentry-right{display:flex;flex-direction:column;gap:28px}
.tkp-note{position:relative;background:linear-gradient(175deg,#fff27a,#ffe345);padding:24px;color:#3a3110;font-family:var(--hand);box-shadow:0 16px 26px -10px rgba(0,40,10,.5);rotate:-3deg}
.tkp-note-h{font-weight:700;font-size:32px;text-decoration:underline;margin-bottom:8px}
.tkp-note ul{list-style:none;padding:0;font-size:24px;line-height:1.3;font-weight:600}
.tkp-note li.tkp-done{text-decoration:line-through;opacity:.7}
.tkp-mini-shot{width:min(240px,70%);align-self:flex-end;rotate:4deg}
.tkp-shot{padding:8px;background:#0b1217;border-radius:20px;box-shadow:0 18px 30px -10px rgba(0,40,10,.5)}
.tkp-shot img{display:block;width:100%;border-radius:14px}

.tkp-mask{position:relative;height:240svh;background:var(--orange)}
.tkp-mask-stage{position:sticky;top:0;height:100svh;overflow:hidden}
.tkp-mask-svg{position:absolute;inset:0;width:100%;height:100%}
.tkp-mask-h{position:absolute;z-index:3;left:clamp(16px,5vw,80px);top:12%;display:flex;flex-direction:column;font-weight:800;font-stretch:75%;text-transform:uppercase;font-size:clamp(58px,12vw,180px);line-height:.82;color:var(--yellow);text-shadow:.03em .045em 0 var(--cocoa)}
.tkp-ml-wrap{overflow:hidden}
.tkp-ml{display:block}
.tkp-mask-roll{position:absolute;z-index:3;right:clamp(16px,7vw,110px);top:18%}
.tkp-mask-roll .tkp-face{--d:clamp(160px,24vw,320px)}
.tkp-mask-copy{position:absolute;z-index:3;left:clamp(16px,5vw,80px);bottom:8%;width:min(420px,86vw);padding:20px 22px;background:var(--paper);color:var(--cocoa);border-radius:8px;font-size:15px;line-height:1.45;box-shadow:0 18px 30px -12px rgba(80,20,0,.55);rotate:-2deg}
.tkp-mask-copy p:not(.tkp-label){margin:8px 0 14px}
.tkp-mask-stamp{position:absolute;z-index:4;right:clamp(24px,12vw,200px);bottom:12%;padding:10px 18px;border:5px solid var(--ink);border-radius:12px;color:var(--ink);background:rgba(201,242,39,.92);font-weight:800;font-size:clamp(24px,3vw,44px);line-height:.88;text-align:center;opacity:0}
.tkp-daisy{position:absolute;z-index:2;width:clamp(52px,6.5vw,100px)}
.tkp-d1{left:42%;top:8%}.tkp-d2{left:32%;top:62%}.tkp-d3{right:5%;top:8%}.tkp-d4{left:58%;bottom:8%}

.tkp-join{position:absolute;left:-6%;width:112%;top:0;height:48px;transform:translateY(-50%) rotate(-1.5deg);z-index:7;pointer-events:none}
.tkp-join-in{position:absolute;inset:0;display:block;transform-origin:0 50%}
.tkp-join-masking .tkp-join-in{background:linear-gradient(180deg,#f2e4bd,#d4bc80);box-shadow:0 6px 10px rgba(80,20,0,.28)}
.tkp-join-duct{transform:translateY(-50%) rotate(1.4deg)}
.tkp-join-duct .tkp-join-in{background:linear-gradient(180deg,#e7ebee,#9ea6ad);box-shadow:0 6px 10px rgba(60,20,0,.32)}

.tkp-shop{background:var(--blush);color:var(--cocoa);padding:90px clamp(16px,4vw,56px) 110px}
.tkp-shop-head{max-width:1280px;margin:0 auto 44px}
.tkp-shop-h{font-weight:800;font-stretch:75%;text-transform:uppercase;font-size:clamp(46px,7.5vw,112px);line-height:.86;margin-top:8px}
.tkp-shop-grid{max-width:1280px;margin:0 auto;display:grid;grid-template-columns:repeat(4,1fr);gap:24px}
.tkp-prod{position:relative;display:flex;flex-direction:column;padding:22px 18px 18px;background:var(--paper);border-radius:10px;box-shadow:0 22px 30px -14px rgba(120,0,50,.42);transition:transform .3s cubic-bezier(.3,1.6,.5,1)}
.tkp-prod:nth-child(odd){rotate:-1.4deg}
.tkp-prod:nth-child(even){rotate:1.5deg;margin-top:20px}
.tkp-prod:hover{transform:translateY(-6px) rotate(0deg)}
.tkp-prod-thumb{border-radius:12px;overflow:hidden;border:2px solid var(--cocoa);background:#0b1217;aspect-ratio:9/11}
.tkp-prod-thumb img{display:block;width:100%;height:100%;object-fit:cover;object-position:top}
.tkp-prod-top{display:flex;align-items:center;justify-content:space-between;margin-top:14px}
.tkp-prod-roll{position:relative;width:62px;height:62px}
.tkp-prod-roll .tkp-roll{--d:62px;top:50%}
.tkp-prod-roll .tkp-roll-body{--tilt:-56deg;--spin:-20deg;transition:transform 1s cubic-bezier(.25,1.2,.4,1)}
.tkp-prod:hover .tkp-roll-body{transform:rotateY(var(--tilt)) rotateX(calc(var(--spin) - 360deg))}
.tkp-prod-name{font-weight:800;text-transform:uppercase;font-size:32px;line-height:.95;margin-top:4px}
.tkp-prod-line{margin:8px 0 16px;font-size:14.5px;line-height:1.45;color:#6b3a1c;flex:1}
.tkp-prod-foot{display:flex;align-items:center;justify-content:space-between;gap:8px}
.tkp-prod-tech{font-family:var(--cond);font-size:19px}

.tkp-foot{background:var(--peach);color:var(--cocoa);padding:76px clamp(16px,4vw,56px) 28px;overflow:hidden}
.tkp-foot-meta{max-width:1280px;margin:0 auto;display:flex;flex-wrap:wrap;justify-content:space-between;gap:12px;font-weight:700;font-size:14px}
.tkp-word{position:relative;display:flex;justify-content:center;margin-top:28px;font-weight:800;font-stretch:75%;font-size:clamp(80px,22vw,340px);line-height:.8;color:var(--brown)}
.tkp-word-l{position:relative;display:inline-block}

.tkp-tp{position:absolute;z-index:3;height:28px;transform:translate(-50%,-50%) rotate(var(--r)) translateY(var(--lift,0px));pointer-events:none}
.tkp-peel{pointer-events:auto;cursor:grab;touch-action:none}
.tkp-lifting{cursor:grabbing;filter:drop-shadow(0 12px 8px rgba(0,40,10,.4))}
.tkp-peeled{pointer-events:none}
.tkp-tp-in{position:absolute;inset:0;display:block;clip-path:polygon(0 4%,3% 22%,0 40%,4% 58%,1% 78%,3% 100%,97% 96%,100% 78%,96% 60%,100% 42%,97% 22%,100% 0)}
.tkp-tp-clear .tkp-tp-in{background:rgba(240,250,220,.42);box-shadow:inset 0 0 0 1px rgba(255,255,255,.4)}
.tkp-tp-masking .tkp-tp-in{background:linear-gradient(180deg,#efe0b5,#dcc68c);opacity:.94}
.tkp-tp-print .tkp-tp-in{background:linear-gradient(180deg,#d9ff52,var(--lime));opacity:.92}
.tkp-tp-washi .tkp-tp-in{background:repeating-linear-gradient(90deg,#ffd51f 0 10px,#ffc22a 10px 20px);opacity:.9}
.tkp-tp-duct .tkp-tp-in{background:linear-gradient(180deg,#d5dade,#b4bbc1);box-shadow:0 3px 5px rgba(60,20,0,.3)}

.tkp-roll{--d:130px;--w:calc(var(--d) * .5);position:absolute;left:50%;top:0;width:var(--d);height:var(--d);margin:calc(var(--d) / -2) 0 0 calc(var(--d) / -2);perspective:1100px}
.tkp-roll-shadow{position:absolute;left:8%;right:8%;bottom:-8%;height:26%;border-radius:50%;background:radial-gradient(closest-side,rgba(0,40,10,.45),transparent);filter:blur(4px)}
.tkp-roll-body{position:absolute;inset:0;transform-style:preserve-3d;transform:rotateY(var(--tilt,-40deg)) rotateX(var(--spin,0deg))}
.tkp-roll-facet{position:absolute;left:calc(50% - var(--w) / 2);top:calc(50% - var(--d) * .051);width:var(--w);height:calc(var(--d) * .102);backface-visibility:hidden;transform:rotateX(calc(var(--i) * 11.25deg)) translateZ(calc(var(--d) / 2 - .5px));background:linear-gradient(90deg,var(--edge) 0 5%,var(--band) 14% 86%,var(--edge) 95%)}
.tkp-roll-cap{position:absolute;inset:0;transform:rotateY(90deg) translateZ(calc(var(--w) / 2))}
.tkp-roll-cap-b{transform:rotateY(-90deg) translateZ(calc(var(--w) / 2))}
.tkp-roll-cap .tkp-face{--d:100%;width:100%;height:100%}
.tkp-k-clear{--band:#f3f0e1;--edge:#d7cfae}
.tkp-k-print{--band:#c9f227;--edge:#9cc012}
.tkp-k-masking{--band:#eadaa8;--edge:#c6ab6a}
.tkp-k-washi{--band:#ffd02a;--edge:#e2a400}

.tkp-face{--d:140px;position:relative;width:var(--d);height:var(--d);border-radius:50%;container-type:size;background:repeating-radial-gradient(circle,var(--ring1) 0 1.2%,var(--ring2) 1.2% 2%);box-shadow:inset 0 0 0 2px rgba(255,255,255,.45)}
.tkp-face-core{position:absolute;inset:27%;border-radius:50%;background:#b88446}
.tkp-face-label{position:absolute;inset:31%;border-radius:50%;display:flex;flex-direction:column;align-items:center;justify-content:center;background:var(--lab);color:var(--labink);line-height:.9}
.tkp-face-brand{font-weight:800;font-size:8cqw}
.tkp-face-kind{font-weight:700;text-transform:uppercase;font-size:4.6cqw;margin-top:2px}
.tkp-face-gloss{position:absolute;inset:0;border-radius:50%;background:radial-gradient(60% 34% at 32% 18%,rgba(255,255,255,.55),transparent 70%)}
.tkp-face.tkp-k-clear{--ring1:#f7f5ea;--ring2:#e9e3c9;--lab:var(--lime);--labink:var(--ink)}
.tkp-face.tkp-k-print{--ring1:#d6fa4a;--ring2:#bfe623;--lab:var(--ink);--labink:var(--lime)}
.tkp-face.tkp-k-masking{--ring1:#efdfb1;--ring2:#e1cc92;--lab:var(--orange);--labink:var(--paper)}
.tkp-face.tkp-k-washi{--ring1:#ffd51f;--ring2:#ffbf1f;--lab:var(--pink);--labink:var(--paper)}

@media (max-width:960px){
.tkp-hero-inner,.tkp-sentry-grid{grid-template-columns:1fr}
.tkp-shop-grid{grid-template-columns:repeat(2,1fr)}
.tkp-prod:nth-child(even){margin-top:0}
}
@media (max-width:640px){
.tkp-nav-links{display:none}
.tkp-shop-grid{grid-template-columns:1fr}
}
@media (prefers-reduced-motion:reduce){
.tkp-pre{display:none}
.tkp-mask{height:auto}
.tkp-mask-stage{position:relative}
.tkp-mask-stamp{opacity:1;rotate:-9deg}
}
`
