import { defineConfig } from '@playwright/test'

/**
 * Corrida CONTRA EL SERVICIO REAL de `identidad` (GU-F4), no contra Prism ni `page.route`. No forma parte del CI: necesita
 * identidad + Postgres locales y un operador sintético con TOTP (ver docs/trabajo/2026-11-26-gu-f4/PLAN.md). Se corre con
 * `yarn playwright test -c playwright.real.config.ts`. El proxy `proxy.real-local.json` apunta directo a identidad (8081):
 * el gateway no participa y se declara.
 */
export default defineConfig({
  testDir: 'e2e-real',
  testMatch: /.*\.real\.ts/,
  outputDir: '../../.playwright/backoffice-real',
  reporter: [['list']],
  workers: 1,
  retries: 0,
  timeout: 240_000,
  expect: { timeout: 30_000 },
  use: { baseURL: 'http://127.0.0.1:4300', colorScheme: 'light' },
  webServer: {
    command: 'yarn workspace @aportaya/backoffice start --port 4300 --host 127.0.0.1 --proxy-config ' + (process.env['PROXY_REAL'] ?? 'proxy.real-local.json'),
    url: 'http://127.0.0.1:4300/tablero',
    reuseExistingServer: true,
    timeout: 180_000,
  },
  projects: [{ name: 'chromium', use: { browserName: 'chromium', viewport: { width: 1280, height: 900 }, launchOptions: { args: ['--disable-features=LocalNetworkAccessChecks'] } } }],
})
