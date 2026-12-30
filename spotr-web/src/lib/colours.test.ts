import { describe, expect, it } from 'vitest'
import { accentOn, contrast, cssVars, fillFor, NO_COLOURS, onColour, readableOn, resolveColours, suggestAccents } from './colours'

// A spread that includes the hard cases: pale, very dark, pure black and white, greys, brand-like colours.
const SPREAD = ['#000000', '#ffffff', '#fff7a1', '#ffff00', '#0b1a3a', '#1d3557', '#c6f432', '#c8102e', '#ff4d5e',
  '#3a86ff', '#2a9d8f', '#808080', '#f4a261', '#7209b7', '#e9c46a', '#06d6a0', '#ffd6e0', '#222226']
const HARDEST = { light: '#eeeee9', dark: '#222226' } as const

describe('readability (PRD-010 Q3a)', () => {
  it('makes any colour readable as text in both themes, same hue', () => {
    for (const c of SPREAD) {
      expect(contrast(readableOn(c, HARDEST.light), HARDEST.light)).toBeGreaterThanOrEqual(4.5)
      expect(contrast(readableOn(c, HARDEST.dark), HARDEST.dark)).toBeGreaterThanOrEqual(4.5)
    }
  })

  it('leaves an already readable colour alone', () => {
    expect(readableOn('#1d3557', HARDEST.light)).toBe('#1d3557')
  })

  it('puts readable text on any button fill', () => {
    for (const c of SPREAD) expect(contrast(onColour(c), c)).toBeGreaterThanOrEqual(4.5)
  })

  it('gives every variable set readable text, and rings a fill that vanishes into the page', () => {
    for (const theme of ['light', 'dark'] as const) {
      for (const main of SPREAD) {
        const vars = cssVars({ main, accent: null }, theme)!
        expect(vars['--color-fr']).toBe(main)   // the exact picked colour on buttons
        expect(contrast(vars['--color-on-fr'], main)).toBeGreaterThanOrEqual(4.5)
        expect(contrast(vars['--color-accent'], HARDEST[theme])).toBeGreaterThanOrEqual(4.5)
      }
    }
    expect(cssVars({ main: '#ffffff', accent: null }, 'light')!['--shadow-fr']).toMatch(/^0 0 0 1px #/)
    expect(cssVars({ main: '#000000', accent: null }, 'light')!['--shadow-fr']).toBe('0 0 0 0 transparent')
  })
})

describe('button text in the accent colour (PRD-010 Q10)', () => {
  it('reads on the button for every main × accent pair, in both themes', () => {
    for (const theme of ['light', 'dark'] as const) {
      for (const main of SPREAD) {
        for (const accent of SPREAD) {
          const vars = cssVars({ main, accent }, theme)!
          expect(contrast(vars['--color-on-fr'], main)).toBeGreaterThanOrEqual(4.5)
        }
      }
    }
  })

  it('uses the accent exactly when it already reads, shades it when it does not', () => {
    expect(accentOn('#c6f432', '#0f0f10')).toBe('#c6f432')          // lime on black: as picked
    const onRed = accentOn('#ff4d5e', '#c8102e')                         // light red on red: shaded
    expect(onRed).not.toBe('#ff4d5e')
    expect(contrast(onRed, '#c8102e')).toBeGreaterThanOrEqual(4.5)
  })

  it('offers a nearby main colour that keeps the accent as picked (Q11)', () => {
    // the case from the user's screenshot: white on pure red is only 4.0:1
    expect(accentOn('#ffffff', '#ff0000')).not.toBe('#ffffff')
    const fix = fillFor('#ffffff', '#ff0000')!
    expect(contrast('#ffffff', fix)).toBeGreaterThanOrEqual(4.5)
    expect(accentOn('#ffffff', fix)).toBe('#ffffff')           // white kept exactly
    expect(parseInt(fix.slice(1, 3), 16)).toBeGreaterThan(0xd0)        // still clearly red, only a touch deeper
    expect(fix.slice(3)).toBe('0000')
    // for every pair, the fix (when there is one) makes the picked accent readable
    for (const main of SPREAD) {
      for (const accent of SPREAD) {
        const f = fillFor(accent, main)
        if (f) expect(contrast(accent, f)).toBeGreaterThanOrEqual(4.5)
      }
    }
  })

  it('keeps black/white text when no accent is set', () => {
    expect(cssVars({ main: '#c8102e', accent: null }, 'light')!['--color-on-fr']).toBe(onColour('#c8102e'))
  })
})

describe('suggestions (PRD-010 Q3)', () => {
  it('suggests readable accents for any colour, including black', () => {
    for (const theme of ['light', 'dark'] as const) {
      for (const c of SPREAD) {
        const s = suggestAccents(c, theme)
        expect(s.length).toBeGreaterThanOrEqual(3)
        for (const a of s) expect(contrast(a, HARDEST[theme])).toBeGreaterThanOrEqual(4.5)
      }
    }
    // black gets the classic partners (lime first in dark, where lime already reads)
    expect(suggestAccents('#000000', 'dark')[0]).toBe('#c6f432')
  })
})

describe('which colours win (PRD-010 Q1a, Q8, Q9)', () => {
  const gym = { lightMain: '#c8102e', lightAccent: '#1d3557', darkMain: '#ff4d5e', darkAccent: null }

  it('default when nobody set anything', () => {
    expect(resolveColours(null, null, 'light')).toBeNull()
    expect(resolveColours(NO_COLOURS, NO_COLOURS, 'dark')).toBeNull()
    expect(cssVars(null, 'light')).toBeNull()
  })

  it('gym colours, with an unset slot reusing the other theme', () => {
    expect(resolveColours(null, gym, 'light')).toEqual({ main: '#c8102e', accent: '#1d3557' })
    expect(resolveColours(null, gym, 'dark')).toEqual({ main: '#ff4d5e', accent: '#1d3557' })
  })

  it('personal colours win in both themes once any is set', () => {
    const mine = { ...NO_COLOURS, darkMain: '#3a86ff' }
    expect(resolveColours(mine, gym, 'dark')).toEqual({ main: '#3a86ff', accent: null })
    expect(resolveColours(mine, gym, 'light')).toEqual({ main: '#3a86ff', accent: null })   // reused, not the gym's red
  })
})
