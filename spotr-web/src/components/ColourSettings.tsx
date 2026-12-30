import { useState, type CSSProperties } from 'react'
import Button from './Button'
import { accentOn, cssVars, DEFAULT_PICK, fillFor, NO_COLOURS, PREVIEW, resolveColours, suggestAccents, type Colours } from '../lib/colours'
import type { Theme } from '../lib/theme'

type Props = {
  value: Colours
  /** Shown in the preview when this level has nothing set: the gym's colours under a personal picker, else none. */
  fallback?: Colours | null
  saving: boolean
  error?: string
  saved?: boolean
  resetLabel: string
  onSave: (colours: Colours) => void
}

const SLOTS = { light: { main: 'lightMain', accent: 'lightAccent' }, dark: { main: 'darkMain', accent: 'darkAccent' } } as const

/**
 * Pick a main and an accent colour for light and for dark (PRD-010): a free picker, suggested accents that go with the
 * main colour, and a live preview of that theme. Gym brand colours and personal colours both use it.
 */
export default function ColourSettings({ value, fallback = null, saving, error, saved, resetLabel, onSave }: Props) {
  const [tab, setTab] = useState<Theme>('light')
  const [draft, setDraft] = useState<Colours>(value)
  const slot = SLOTS[tab]
  const main = draft[slot.main]
  const accent = draft[slot.accent]
  const set = (key: keyof Colours, v: string | null) => setDraft((d) => ({ ...d, [key]: v }))
  const changed = JSON.stringify(draft) !== JSON.stringify(value)
  const isSet = Object.values(value).some(Boolean)

  return (
    <div className="flex flex-col gap-4">
      <div role="group" aria-label="theme" className="flex gap-1 self-start rounded-lg border border-transparent bg-surface p-1 shadow-border">
        {(['light', 'dark'] as const).map((t) => (
          <button key={t} type="button" aria-pressed={tab === t} onClick={() => setTab(t)}
            className={`min-h-11 rounded-md px-4 text-sm font-medium ${tab === t ? 'bg-surface-2 text-text shadow-border' : 'text-text-muted hover:text-text'}`}>
            {t}
          </button>
        ))}
      </div>

      <ColourRow label="main colour" help="buttons, selected tabs and chips, switches, tags" value={main} onChange={(v) => set(slot.main, v)} />
      {main ? (
        <div className="flex flex-col gap-2">
          <span className="text-sm font-medium text-text-muted">goes well with</span>
          <div className="flex flex-wrap gap-2">
            {suggestAccents(main, tab).map((c) => (
              <button key={c} type="button" onClick={() => set(slot.accent, c)} aria-label={`use ${c} as accent`} aria-pressed={accent === c}
                className={`size-11 rounded-full border border-transparent shadow-border ${accent === c ? 'outline-2 outline-offset-2 outline-accent' : ''}`}
                style={{ background: c }} />
            ))}
          </div>
        </div>
      ) : null}
      <ColourRow label="accent colour" help="text on buttons, links, active menu item, highlights" value={accent} onChange={(v) => set(slot.accent, v)} />
      {main && accent ? <ButtonTextHint main={main} accent={accent} onUseFill={(v) => set(slot.main, v)} /> : null}

      <Preview colours={draft} fallback={fallback} theme={tab} />

      {error ? <p role="alert" className="text-sm text-danger">{error}</p> : null}
      <div className="flex flex-wrap items-center gap-3">
        <Button onClick={() => onSave(draft)} loading={saving} disabled={!changed}>save colours</Button>
        {isSet ? (
          <Button variant="ghost" onClick={() => { setDraft(NO_COLOURS); onSave(NO_COLOURS) }}>{resetLabel}</Button>
        ) : null}
        {saved && !changed ? <span role="status" className="text-sm text-text-muted">saved</span> : null}
      </div>
    </div>
  )
}

/**
 * When the accent can't be used as picked on buttons (PRD-010 Q11): say so, show what buttons use instead, and offer a
 * main colour a touch lighter or darker that keeps the accent exactly.
 */
function ButtonTextHint({ main, accent, onUseFill }: { main: string; accent: string; onUseFill: (v: string) => void }) {
  const shown = accentOn(accent, main)
  if (shown === accent) return null
  const fix = fillFor(accent, main)
  const chip = (c: string) => <span aria-hidden="true" className="inline-block size-3.5 rounded-full border border-transparent align-[-2px] shadow-border" style={{ background: c }} />
  return (
    <div aria-live="polite" className="flex flex-col gap-3 rounded-lg border border-transparent bg-surface-2 p-3 text-sm shadow-border">
      <p>
        {chip(accent)} <span className="tabular-nums">{accent}</span> is hard to read on {chip(main)} <span className="tabular-nums">{main}</span>,
        so buttons use {chip(shown)} <span className="tabular-nums">{shown}</span> text instead.
      </p>
      {fix && fix !== main ? (
        <Button variant="secondary" className="self-start ps-3" onClick={() => onUseFill(fix)}>
          {chip(fix)} use {fix} for buttons
        </Button>
      ) : (
        <p className="text-text-muted">pick a lighter or darker main colour to keep it.</p>
      )}
    </div>
  )
}

function ColourRow({ label, help, value, onChange }: { label: string; help: string; value: string | null; onChange: (v: string | null) => void }) {
  return (
    <div className="flex items-center gap-3">
      <label className="relative size-11 shrink-0 cursor-pointer overflow-hidden rounded-full border border-transparent shadow-border"
        style={value ? { background: value } : undefined}>
        {/* the native picker: works with touch, keyboard and screen readers on every phone */}
        <input type="color" value={value ?? '#808080'} onChange={(e) => onChange(e.target.value)} aria-label={label}
          className="absolute inset-0 size-full cursor-pointer opacity-0" />
        {value ? null : <span aria-hidden="true" className="absolute inset-0 grid place-items-center text-xs text-text-muted">+</span>}
      </label>
      <span className="flex flex-1 flex-col">
        <span className="text-sm font-medium">{label} <span className="font-normal text-text-muted tabular-nums">{value ?? 'not set'}</span></span>
        <span className="text-xs text-text-muted">{help}</span>
      </span>
      {value ? <Button variant="ghost" onClick={() => onChange(null)}>clear</Button> : null}
    </div>
  )
}

/** That theme's page with these colours, even while the app shows the other theme. */
function Preview({ colours, fallback, theme }: { colours: Colours; fallback: Colours | null; theme: Theme }) {
  const d = DEFAULT_PICK[theme]
  const vars = cssVars(resolveColours(colours, fallback, theme), theme) ?? {}
  const style = {
    background: PREVIEW[theme].page,
    color: PREVIEW[theme].text,
    '--color-fr': vars['--color-fr'] ?? d.main,
    '--color-on-fr': vars['--color-on-fr'] ?? d.onMain,
    '--color-accent': vars['--color-accent'] ?? d.accent,
    '--shadow-fr': vars['--shadow-fr'] ?? '0 0 0 0 transparent',
  } as CSSProperties
  return (
    <div aria-label={`${theme} preview`} role="img" style={style} className="flex flex-col gap-3 rounded-xl border border-transparent p-4 shadow-border">
      <span className="text-xs opacity-70">{theme} preview</span>
      <div className="flex flex-wrap items-center gap-3">
        <span className="inline-flex min-h-11 items-center rounded-md bg-fr px-4 font-semibold text-on-fr shadow-fr">primary button</span>
        <span className="rounded-full bg-fr px-3.5 py-1.5 text-sm font-medium text-on-fr shadow-fr">active</span>
        <span className="text-accent underline underline-offset-4">a link</span>
      </div>
      <span className="rounded-lg p-3 text-sm" style={{ background: PREVIEW[theme].card }}>
        a card with <span className="font-medium text-accent">highlighted</span> text
      </span>
    </div>
  )
}
