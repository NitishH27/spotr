import { useEffect } from 'react'
import type { Colours } from './colours'
import { setActiveColours } from './theme'

/**
 * Shows these colours while the calling screen is open (PRD-010): the app shell for staff, the member area, the public
 * page. Leaving the screen goes back to spotr's default.
 */
export function useBrandColours(personal: Colours | null | undefined, gym: Colours | null | undefined) {
  // compare by value: a refetch returns new objects with the same colours
  const key = JSON.stringify([personal ?? null, gym ?? null])
  useEffect(() => {
    const [p, g] = JSON.parse(key) as [Colours | null, Colours | null]
    setActiveColours(p, g)
    return () => setActiveColours(null, null)
  }, [key])
}
