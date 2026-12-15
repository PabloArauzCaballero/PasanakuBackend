import { defineConfig } from '@playwright/test'

// L8 visual proof of the flow graph: the same dev server, session double and browser flags as
// apps/backoffice/playwright.config.ts (run from apps/backoffice), with only this folder as tests.
export default defineConfig({
  testDir: '.',
  testMatch: /.*\.e2e\.ts/,
  outputDir: '../../../../.playwright/backoffice/l8',
  reporter: [['list']],
  workers: 1,
  retries: 0,
  use: { baseURL: 'http://127.0.0.1:4300', colorScheme: 'light' },
  webServer: [
    { command: 'yarn workspace @aportaya/simulado mock', port: 4010, reuseExistingServer: true, timeout: 180_000 },
    {
      command: 'yarn workspace @aportaya/backoffice start --port 4300 --host 127.0.0.1 --proxy-config proxy.e2e.json',
      url: 'http://127.0.0.1:4300/tablero',
      reuseExistingServer: true,
      timeout: 180_000,
    },
  ],
  projects: [{ name: 'chromium', use: { browserName: 'chromium', launchOptions: { args: ['--disable-features=LocalNetworkAccessChecks'] } } }],
})
