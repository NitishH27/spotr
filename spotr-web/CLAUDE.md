# spotr-web

React 19 · TypeScript · Vite 8 · Tailwind 4 · TanStack Query · React Router. Full rules: [../docs/ARCHITECTURE.md](../docs/ARCHITECTURE.md) §7, look and copy: [../docs/THEME.md](../docs/THEME.md). The development gate in [../CLAUDE.md](../CLAUDE.md) applies.

## Commands
```
npm run dev      # :5173, proxies /api to :8080
npm run build    # typecheck + bundle (must pass)
npm run lint     # oxlint (must pass)
```

## Quick rules
- Two apps in one: the **owner dashboard** (`/app/...`, laptop and phone) and the **member pages** (`/me/...`, phone-first). Public gym pages live at `/g/<gym-slug>`.
- Feature folders: `src/features/<feature>/` with its own `api.ts` hooks. Shared UI goes in `src/components/` only once 2+ features use it.
- Server state in TanStack Query only; HTTP only through `src/lib/api.ts`.
- Tokens from THEME.md via Tailwind classes (`bg-surface`, `text-fr`, `font-display`). No raw hex in components.
- Money arrives as `amountMinor` (paise); format it only through `src/lib/money.ts`, always `tabular-nums`.
- No barrel files, no components defined inside components, ternaries not `&&` for conditional JSX.
- Check UI in the browser preview at 375px and at 1280px.
