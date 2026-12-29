import { describe, expect, it } from 'vitest'
import { readBody, realmOf } from './api'

describe('realmOf (which token a call uses)', () => {
  it('sends member paths with the member token', () => {
    expect(realmOf('/me')).toBe('member')
    expect(realmOf('/me/anything')).toBe('member')
    expect(realmOf('/auth/member/verify')).toBe('member')
  })

  it('sends everything else with the staff token', () => {
    expect(realmOf('/app/me')).toBe('staff')
    expect(realmOf('/app/members')).toBe('staff')
    expect(realmOf('/auth/staff/signin')).toBe('staff')
    expect(realmOf('/ping')).toBe('staff')
  })
})

describe('readBody', () => {
  it('reads JSON, and an empty body as undefined', async () => {
    expect(await readBody(new Response('{"a":1}', { status: 200 }))).toEqual({ a: 1 })
    expect(await readBody(new Response('', { status: 201 }))).toBeUndefined()
    expect(await readBody(new Response(null, { status: 204 }))).toBeUndefined()
  })
})
