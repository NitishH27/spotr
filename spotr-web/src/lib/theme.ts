import { cssVars, resolveColours, type Colours } from './colours'

// Light / dark theme (PRD-009). The choice lives on this device; "system" follows the device setting.
// index.html runs the same logic in a tiny inline script before the first paint, so there's no flash.

export type ThemeChoice = 'system' | 'light' | 'dark'
export type Theme = 'light' | 'dark'

const KEY = 'spotr-theme'
type Store = Pick<Storage, 'getItem' | 'setItem'>

/** The saved choice; anything missing or unknown counts as "system". */
export function readTheme(store: Store = localStorage): ThemeChoice {
  try {
    const v = store.getItem(KEY)
    return v === 'light' || v === 'dark' ? v : 'system'
  } catch {
    return 'system' // storage blocked (private mode): follow the device
  }
}

export function saveTheme(choice: ThemeChoice, store: Store = localStorage) {
  try {
    store.setItem(KEY, choice)
  } catch {
    // storage blocked: the choice lasts until reload, which is fine
  }
}

export function resolveTheme(choice: ThemeChoice, deviceDark: boolean): Theme {
  return choice === 'system' ? (deviceDark ? 'dark' : 'light') : choice
}

const darkQuery = () => window.matchMedia('(prefers-color-scheme: dark)')

// The colours of whoever is signed in on this screen (PRD-010): personal and gym. Null = spotr's default.
let active: { personal: Colours | null; gym: Colours | null } = { personal: null, gym: null }
const COLOUR_VARS = ['--color-fr', '--color-on-fr', '--color-accent', '--shadow-fr']

/** Called by useBrandColours when the signed-in person or their gym's colours change. */
export function setActiveColours(personal: Colours | null, gym: Colours | null) {
  active = { personal, gym }
  applyTheme()
}

/**
 * Puts the theme on <html> (index.css switches every colour on it), then the person's or gym's colours for that theme
 * as inline variables (they win over index.css), and tints the phone's browser bar to match.
 */
export function applyTheme(choice: ThemeChoice = readTheme()) {
  const root = document.documentElement
  const theme = resolveTheme(choice, darkQuery().matches)
  root.dataset.theme = theme
  const vars = cssVars(resolveColours(active.personal, active.gym, theme), theme)
  for (const name of COLOUR_VARS) {
    if (vars?.[name]) root.style.setProperty(name, vars[name])
    else root.style.removeProperty(name)
  }
  const ink = getComputedStyle(root).getPropertyValue('--color-ink').trim()
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', ink)
}

/** Called once at start-up: when the choice is "system", follow the device live (e.g. phone switching to dark at night). */
export function followSystemTheme() {
  applyTheme()
  darkQuery().addEventListener('change', () => {
    if (readTheme() === 'system') applyTheme('system')
  })
}
