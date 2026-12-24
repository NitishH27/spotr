import { useEffect, useState } from 'react'

/** Returns {@code value} once it has stopped changing for {@code ms}, e.g. to check a link after typing pauses. */
export function useDebouncedValue<T>(value: T, ms: number): T {
  const [settled, setSettled] = useState(value)
  useEffect(() => {
    const timer = setTimeout(() => setSettled(value), ms)
    return () => clearTimeout(timer)
  }, [value, ms])
  return settled
}
