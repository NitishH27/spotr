import type { ReactNode } from 'react'
import Wordmark from '../../components/Wordmark'

/** Centred single column for sign-in and sign-up. */
export default function AuthLayout({ title, children }: { title: string; children: ReactNode }) {
  return (
    <main className="mx-auto flex min-h-dvh w-full max-w-md flex-col justify-center gap-8 px-4 py-10 md:px-6">
      <div className="flex flex-col gap-2">
        <Wordmark />
        <h1 className="font-display text-[28px] leading-[34px] font-semibold">{title}</h1>
      </div>
      {children}
    </main>
  )
}
