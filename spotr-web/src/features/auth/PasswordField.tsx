import { Eye, EyeOff } from 'lucide-react'
import { useState, type InputHTMLAttributes } from 'react'
import TextField from '../../components/TextField'

type Props = InputHTMLAttributes<HTMLInputElement> & { label?: string; error?: string }

/** A password input with a show/hide button (used on sign-in and sign-up). */
export default function PasswordField({ label = 'password', error, ...input }: Props) {
  const [visible, setVisible] = useState(false)
  return (
    <TextField
      {...input}
      label={label}
      error={error}
      type={visible ? 'text' : 'password'}
      suffix={
        <button
          type="button"
          onClick={() => setVisible((v) => !v)}
          aria-label={visible ? 'hide password' : 'show password'}
          aria-pressed={visible}
          className="flex size-11 items-center justify-center text-text-muted hover:text-text"
        >
          {visible ? (
            <EyeOff className="size-5" absoluteStrokeWidth strokeWidth={1.5} aria-hidden="true" />
          ) : (
            <Eye className="size-5" absoluteStrokeWidth strokeWidth={1.5} aria-hidden="true" />
          )}
        </button>
      }
    />
  )
}
