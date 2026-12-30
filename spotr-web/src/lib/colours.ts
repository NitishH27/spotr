// Brand and personal colours (PRD-010). Pure functions: which colours win, and how any picked colour is made
// readable. Contrast follows WCAG 2 (the same formula THEME.md's table uses).
import type { Theme } from './theme'

export type Colours = { lightMain: string | null; lightAccent: string | null; darkMain: string | null; darkAccent: string | null }
export const NO_COLOURS: Colours = { lightMain: null, lightAccent: null, darkMain: null, darkAccent: null }

/** Backgrounds from THEME.md §2 that coloured text sits on; text must read on the hardest one of each theme. */
const PAGE: Record<Theme, string> = { light: '#f6f6f2', dark: '#0f0f10' }
const HARDEST_BG: Record<Theme, string> = { light: '#eeeee9', dark: '#222226' }   // surface-2: closest to text colour
/** Page, card and text colours per theme (THEME.md §2), for the picker's preview of a theme that isn't showing. */
export const PREVIEW: Record<Theme, { page: string; card: string; text: string }> = {
  light: { page: '#f6f6f2', card: '#ffffff', text: '#0f0f10' },
  dark: { page: '#0f0f10', card: '#18181b', text: '#fafafa' },
}
/** spotr's default (black + lime, PRD-010 Q5): what an unset pick shows. */
export const DEFAULT_PICK: Record<Theme, { main: string; onMain: string; accent: string }> = {
  light: { main: '#0f0f10', onMain: '#c6f432', accent: '#4d6b00' },
  dark: { main: '#c6f432', onMain: '#0f0f10', accent: '#c6f432' },
}
const INK = '#0f0f10'
const WHITE = '#ffffff'

// ---- colour maths ----
type Rgb = [number, number, number]
const rgb = (hex: string): Rgb => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16)) as Rgb
const hex = ([r, g, b]: Rgb) => '#' + [r, g, b].map((c) => Math.round(Math.min(255, Math.max(0, c))).toString(16).padStart(2, '0')).join('')

function luminance(colour: string): number {
  const [r, g, b] = rgb(colour).map((c) => {
    const s = c / 255
    return s <= 0.03928 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4
  })
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

export function contrast(a: string, b: string): number {
  const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x)
  return (hi + 0.05) / (lo + 0.05)
}

function toHsl(colour: string): [number, number, number] {
  const [r, g, b] = rgb(colour).map((c) => c / 255)
  const max = Math.max(r, g, b), min = Math.min(r, g, b), l = (max + min) / 2
  if (max === min) return [0, 0, l]
  const d = max - min
  const s = l > 0.5 ? d / (2 - max - min) : d / (max + min)
  const h = max === r ? (g - b) / d + (g < b ? 6 : 0) : max === g ? (b - r) / d + 2 : (r - g) / d + 4
  return [h * 60, s, l]
}

function fromHsl(h: number, s: number, l: number): string {
  const k = (n: number) => (n + h / 30) % 12
  const a = s * Math.min(l, 1 - l)
  const f = (n: number) => l - a * Math.max(-1, Math.min(k(n) - 3, Math.min(9 - k(n), 1)))
  return hex([f(0) * 255, f(8) * 255, f(4) * 255])
}

/**
 * The colour, made darker (on a light background) or lighter (on a dark one) in small steps, same hue, until it
 * reaches {@code min} contrast. Already readable → returned unchanged (Q3a: only text is ever adjusted).
 */
export function readableOn(colour: string, bg: string, min = 4.5): string {
  if (contrast(colour, bg) >= min) return colour
  const [h, s, l] = toHsl(colour)
  const darker = luminance(bg) > 0.18
  for (let step = 1; step <= 100; step++) {
    const next = fromHsl(h, s, darker ? Math.max(0, l - step / 100) : Math.min(1, l + step / 100))
    if (contrast(next, bg) >= min) return next
  }
  return darker ? INK : WHITE
}

/**
 * Button text in the accent colour (PRD-010 Q10): shaded, same hue, until it reads at 4.5:1 on that exact fill; if no
 * shade of it can, black or white instead.
 */
export function accentOn(accent: string, fill: string): string {
  const shaded = readableOn(accent, fill)
  return contrast(shaded, fill) >= 4.5 ? shaded : onColour(fill)
}

/**
 * The one-tap fix in the picker (PRD-010 Q11): the main colour, nudged lighter or darker in small steps (same hue),
 * until the accent reads on it at 4.5:1 exactly as picked. The smallest nudge wins; null if no shade of the main can.
 */
export function fillFor(accent: string, main: string): string | null {
  if (contrast(accent, main) >= 4.5) return main
  const [h, s, l] = toHsl(main)
  for (let step = 1; step <= 100; step++) {
    for (const next of [fromHsl(h, s, Math.max(0, l - step / 100)), fromHsl(h, s, Math.min(1, l + step / 100))]) {
      if (contrast(accent, next) >= 4.5) return next
    }
  }
  return null
}

/** Text on a filled button: near-black or white, whichever reads better on that exact fill. */
export function onColour(fill: string): string {
  return contrast(INK, fill) >= contrast(WHITE, fill) ? INK : WHITE
}

// ---- suggestions (Q3) ----
const NEUTRAL_PARTNERS = ['#c6f432', '#ff6b6b', '#f4c430', '#4cc9f0']   // lime, coral, gold, sky: classic with black/white/grey

/** 4 accents that go with {@code main}, each already readable as text in that theme. */
export function suggestAccents(main: string, theme: Theme): string[] {
  const [h, s, l] = toHsl(main)
  const raw = s < 0.15
    ? NEUTRAL_PARTNERS
    : [180, 150, 210, 30].map((turn) => fromHsl((h + turn) % 360, Math.max(s, 0.55), Math.min(Math.max(l, 0.45), 0.6)))
  return [...new Set(raw.map((c) => readableOn(c, HARDEST_BG[theme])))]
}

// ---- which colours win (Q8, Q9, Q1a) ----
export type Pick = { main: string | null; accent: string | null }

const slot = (c: Colours, theme: Theme): Pick =>
  theme === 'light' ? { main: c.lightMain, accent: c.lightAccent } : { main: c.darkMain, accent: c.darkAccent }
const other = (theme: Theme): Theme => (theme === 'light' ? 'dark' : 'light')
const anySet = (c: Colours | null | undefined): c is Colours => !!c && Object.values(c).some(Boolean)

/** A level's colours for one theme; a slot left empty reuses the other theme's (Q8). */
function forTheme(c: Colours, theme: Theme): Pick {
  const mine = slot(c, theme), theirs = slot(c, other(theme))
  return { main: mine.main ?? theirs.main, accent: mine.accent ?? theirs.accent }
}

/** Personal colours if the person set any (Q9), else the gym's (Q1a), else null = spotr's default (Q5). */
export function resolveColours(personal: Colours | null | undefined, gym: Colours | null | undefined, theme: Theme): Pick | null {
  if (anySet(personal)) return forTheme(personal, theme)
  if (anySet(gym)) return forTheme(gym, theme)
  return null
}

/**
 * The CSS variables for a pick (null = keep index.css defaults). Fill = the exact main colour; text on it is the accent
 * made readable on that fill (Q10), or black/white when there's no accent; accent (or main) as text on the page is made
 * readable; a fill that vanishes into the page gets a ring.
 */
export function cssVars(pick: Pick | null, theme: Theme): Record<string, string> | null {
  if (!pick || (!pick.main && !pick.accent)) return null
  const vars: Record<string, string> = {}
  if (pick.main) {
    vars['--color-fr'] = pick.main
    vars['--color-on-fr'] = pick.accent ? accentOn(pick.accent, pick.main) : onColour(pick.main)
    vars['--shadow-fr'] = contrast(pick.main, PAGE[theme]) < 1.5
      ? `0 0 0 1px ${readableOn(pick.main, PAGE[theme], 3)}`
      : '0 0 0 0 transparent'
  }
  const textColour = pick.accent ?? pick.main
  if (textColour) vars['--color-accent'] = readableOn(textColour, HARDEST_BG[theme])
  return vars
}
