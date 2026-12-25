import { defineConfig } from '@playwright/test'

/**
 * Corrida contra el servicio `erp` REAL (puerto 8087), con su base y su rol `svc_erp`. No forma parte del CI. Lo único de
 * ensayo es quien emite el token (`e2e-real/erp/emisor.mjs`, puerto 9099): identidad y el gateway no participan.
 */
export default defineConfig({
  testDir: 'e2e-real/erp',
  testMatch: /.*\.real\.ts/,
  outputDir: '../../.playwright/backoffice-erp-real',
  reporter: [['list']],
  workers: 1,
  retries: 0,
  timeout: 60_000,
  use: { baseURL: 'http://127.0.0.1:4310', colorScheme: 'light', screenshot: 'only-on-failure' },
  webServer: {
    command: 'yarn workspace @aportaya/backoffice start --port 4310 --host 127.0.0.1 --proxy-config proxy.erp-local.json',
    url: 'http://127.0.0.1:4310/ingreso',
    reuseExistingServer: true,
    timeout: 180_000,
  },
  projects: [{ name: 'chromium', use: { browserName: 'chromium', viewport: { width: 1280, height: 900 } } }],
})
