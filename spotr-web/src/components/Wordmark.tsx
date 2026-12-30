/** The lowercase "spotr" wordmark with the lime dot (THEME.md §3). */
export default function Wordmark({ size = 'lg' }: { size?: 'lg' | 'sm' }) {
  const cls =
    size === 'lg'
      ? 'text-[40px] leading-[44px] font-extrabold tracking-[-0.02em]'
      : 'text-2xl leading-8 font-extrabold tracking-[-0.02em]'
  return (
    <span className={`font-display ${cls}`}>
      spotr<span className="text-accent">.</span>
    </span>
  )
}
