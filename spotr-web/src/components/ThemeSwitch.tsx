import { Monitor, Moon, Sun } from 'lucide-react'
import { useState } from 'react'
import { applyTheme, readTheme, saveTheme, type ThemeChoice } from '../lib/theme'

const OPTIONS: { value: ThemeChoice; label: string; Icon: typeof Sun }[] = [
  { value: 'system', label: 'system', Icon: Monitor },
  { value: 'light', label: 'light', Icon: Sun },
  { value: 'dark', label: 'dark', Icon: Moon },
]

/** "appearance: system · light · dark" (PRD-009). Saved on this device and applied at once. */
export default function ThemeSwitch() {
  const [choice, setChoice] = useState<ThemeChoice>(readTheme)

  const pick = (value: ThemeChoice) => {
    setChoice(value)
    saveTheme(value)
    applyTheme(value)
  }

  return (
    <div className="flex flex-col gap-2">
      <span id="appearance-label" className="text-sm font-medium text-text-muted">appearance</span>
      <div role="group" aria-labelledby="appearance-label" className="flex gap-1 self-start rounded-lg border border-transparent bg-surface p-1 shadow-border">
        {OPTIONS.map(({ value, label, Icon }) => (
          <button key={value} type="button" aria-pressed={choice === value} onClick={() => pick(value)}
            className={`inline-flex min-h-11 items-center gap-2 rounded-md ps-3 pe-3.5 text-sm font-medium transition-colors duration-[120ms] ${choice === value ? 'bg-surface-2 text-text shadow-border' : 'text-text-muted hover:text-text'}`}>
            <Icon className="size-4" absoluteStrokeWidth strokeWidth={2} aria-hidden="true" />
            {label}
          </button>
        ))}
      </div>
    </div>
  )
}
