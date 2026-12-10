import { defineConfig } from '@playwright/test'

/**
 * Corrida contra el backoffice DESPLEGADO en TEST (`BACKOFFICE_URL`), con sesion real del operador sintetico. No forma parte del
 * CI. Las credenciales llegan por variables del proceso (`OP_ADM_CORREO`, `OP_ADM_CLAVE`, `OP_ADM_SEMILLA`), nunca a disco.
 * El certificado de sslip.io de TEST no es de una autoridad publica: se ignora SOLO aca.
 */
export default defineConfig({
  testDir: 'e2e-real',
  testMatch: /.*\.real\.ts/,
  outputDir: '../../.playwright/backoffice-test-vivo',
  reporter: [['list']],
  workers: 1,
  retries: 0,
  timeout: 240_000,
  expect: { timeout: 30_000 },
  use: { baseURL: process.env['BACKOFFICE_URL'], ignoreHTTPSErrors: true, colorScheme: 'light', trace: 'off' },
  projects: [{ name: 'chromium', use: { browserName: 'chromium', viewport: { width: 1280, height: 900 } } }],
})
