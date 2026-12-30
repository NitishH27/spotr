import { Check, Circle } from 'lucide-react'

/** The live password rules under the password field (PRD-001 §5.1). Ticks are icon + text, never colour alone. */
export default function PasswordChecklist({ password }: { password: string }) {
  const rules = [
    { label: 'at least 8 characters', met: password.length >= 8 },
    { label: '72 characters or fewer', met: password.length > 0 && password.length <= 72 },
  ]
  return (
    <ul className="flex flex-col gap-1 text-sm" aria-label="password rules">
      {rules.map((rule) => (
        <li key={rule.label} className={`flex items-center gap-2 ${rule.met ? 'text-text' : 'text-text-muted'}`}>
          {rule.met ? (
            <Check className="size-4 text-accent" absoluteStrokeWidth strokeWidth={2} aria-hidden="true" />
          ) : (
            <Circle className="size-4" absoluteStrokeWidth strokeWidth={1.5} aria-hidden="true" />
          )}
          {rule.label}
          <span className="sr-only">{rule.met ? '(done)' : '(not yet)'}</span>
        </li>
      ))}
    </ul>
  )
}
