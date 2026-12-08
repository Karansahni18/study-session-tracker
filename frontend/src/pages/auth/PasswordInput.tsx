import { useState, type InputHTMLAttributes } from 'react'
import { Eye, EyeOff } from 'lucide-react'
import { Input } from '../../components/ui'
import { cx, passwordStrength } from '../../lib/format'

/** A password box with a show/hide button and, optionally, a strength meter. */
export function PasswordInput({ meter, value, ...rest }: InputHTMLAttributes<HTMLInputElement> & { meter?: boolean; invalid?: boolean; value: string }) {
  const [visible, setVisible] = useState(false)
  const strength = passwordStrength(value)
  const colours = ['bg-border', 'bg-danger', 'bg-warning', 'bg-primary', 'bg-success']

  return (
    <div>
      <div className="relative">
        <Input {...rest} value={value} type={visible ? 'text' : 'password'} className="pr-10" />
        <button
          type="button"
          onClick={() => setVisible((current) => !current)}
          aria-label={visible ? 'Hide password' : 'Show password'}
          className="absolute right-1 top-1 flex size-8 items-center justify-center rounded-md text-muted hover:text-text"
        >
          {visible ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
        </button>
      </div>
      {meter && value && (
        <div className="mt-2 flex items-center gap-2" aria-live="polite">
          <div className="flex flex-1 gap-1">
            {[1, 2, 3, 4].map((step) => (
              <span key={step} className={cx('h-1 flex-1 rounded-full transition-colors', step <= strength.score ? colours[strength.score] : 'bg-border')} />
            ))}
          </div>
          <span className="w-16 text-right text-xs text-muted">{strength.label}</span>
        </div>
      )}
    </div>
  )
}
