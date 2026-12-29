import { useId, type ReactNode, type SelectHTMLAttributes } from 'react'

type Props = SelectHTMLAttributes<HTMLSelectElement> & { label: string; error?: string; helper?: ReactNode }

/** A dropdown with the same label / error / helper layout as TextField. */
export default function SelectField({ label, error, helper, className = '', children, ...select }: Props) {
  const id = useId()
  const noteId = `${id}-note`
  return (
    <div className={`flex flex-col gap-1.5 ${className}`}>
      <label htmlFor={id} className="text-sm font-medium text-text-muted">
        {label}
      </label>
      <select
        id={id}
        {...select}
        aria-invalid={error ? true : undefined}
        aria-describedby={error || helper ? noteId : undefined}
        className={`min-h-11 rounded-sm border bg-surface-2 px-3 text-base text-text [color-scheme:dark] ${error ? 'border-danger' : 'border-text-faint'}`}
      >
        {children}
      </select>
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
