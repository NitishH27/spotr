import { describe, expect, it } from 'vitest'
import { readTheme, resolveTheme, saveTheme } from './theme'

const memory = () => {
  const data = new Map<string, string>()
  return { getItem: (k: string) => data.get(k) ?? null, setItem: (k: string, v: string) => void data.set(k, v) }
}

describe('theme choice', () => {
  it('defaults to system, and ignores unknown values', () => {
    const store = memory()
    expect(readTheme(store)).toBe('system')
    store.setItem('spotr-theme', 'purple')
    expect(readTheme(store)).toBe('system')
  })

  it('remembers light and dark', () => {
    const store = memory()
    saveTheme('light', store)
    expect(readTheme(store)).toBe('light')
    saveTheme('dark', store)
    expect(readTheme(store)).toBe('dark')
  })

  it('follows the device only for system', () => {
    expect(resolveTheme('system', true)).toBe('dark')
    expect(resolveTheme('system', false)).toBe('light')
    expect(resolveTheme('light', true)).toBe('light')
    expect(resolveTheme('dark', false)).toBe('dark')
  })

  it('treats blocked storage as system', () => {
    const blocked = { getItem: () => { throw new Error('blocked') }, setItem: () => { throw new Error('blocked') } }
    expect(readTheme(blocked)).toBe('system')
    expect(() => saveTheme('dark', blocked)).not.toThrow()
  })
})
