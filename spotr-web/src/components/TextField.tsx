import { useId, type InputHTMLAttributes, type ReactNode } from 'react'

type Props = Omit<InputHTMLAttributes<HTMLInputElement>, 'prefix'> & {
  label: string
  error?: string
  helper?: ReactNode
  /** Fixed text before the input, e.g. "+91". */
  prefix?: string
  /** Something inside the right edge, e.g. a show/hide button. */
  suffix?: ReactNode
}

/** Label above, input, then the error (or helper) right under it (THEME.md §9). Inputs are 16px so iOS doesn't zoom. */
export default function TextField({ label, error, helper, prefix, suffix, className = '', ...input }: Props) {
  const id = useId()
  const noteId = `${id}-note`
  const hasNote = Boolean(error || helper)

  return (
    <div className={`flex flex-col gap-1.5 ${className}`}>
      <label htmlFor={id} className="text-sm font-medium text-text-muted">
        {label}
      </label>
      <div
        className={`flex min-h-11 items-center rounded-sm border bg-surface-2 focus-within:outline-2 focus-within:outline-offset-2 focus-within:outline-accent ${error ? 'border-danger' : 'border-text-faint'}`}
      >
        {prefix ? <span className="ps-3 text-base text-text-muted tabular-nums">{prefix}</span> : null}
        <input
          id={id}
          {...input}
          aria-invalid={error ? true : undefined}
          aria-describedby={hasNote ? noteId : undefined}
          className="min-w-0 flex-1 bg-transparent px-3 py-2 text-base text-text outline-none placeholder:text-text-faint read-only:text-text-muted"
        />
        {suffix}
      </div>
      {error ? (
        <p id={noteId} className="text-sm text-danger">
          {error}
        </p>
      ) : helper ? (
        <p id={noteId} className="text-sm text-text-muted">
          {helper}
        </p>
      ) : null}
    </div>
  )
}
