import { defineConfig } from '@playwright/test'

/**
 * E2E del portal del socio — «backend simulado». Levanta el simulado de los contratos (`@aportaya/simulado`, puerto
 * 4010) y `ng serve` con `proxy.e2e.json`; cada prueba fija sus tres niveles (datos, vacío, error/501) con
 * `page.route` sobre el simulado (`e2e/apoyo/doble.ts`), porque el simulado no trae ejemplos de `/socios` y
 * `packages/simulado` no es de L4. NO es integración real: el backend de la Ola 2 todavía no está en TEST (regla 65).
 *
 * Un worker y sin reintentos (regla 70.3 / 80.5.3): una prueba intermitente es un bug. En CI nunca reutiliza procesos.
 * `PORTAL_CHROMIUM` permite apuntar a un Chromium ya instalado (sandbox sin descarga de navegadores).
 */
export default defineConfig({
  testDir: 'e2e',
  testMatch: /.*\.e2e\.ts/,
  outputDir: '../../.playwright/portal-socios',
  reporter: [['list'], ['html', { outputFolder: '../../.playwright/portal-socios-informe', open: 'never' }]],
  workers: 1,
  retries: 0,
  fullyParallel: false,
  use: { baseURL: 'http://127.0.0.1:4400', trace: 'retain-on-failure', screenshot: 'only-on-failure', colorScheme: 'light', locale: 'es-BO', timezoneId: 'America/La_Paz' },
  webServer: [
    { command: 'yarn workspace @aportaya/simulado mock', port: 4010, reuseExistingServer: !process.env.CI, timeout: 180_000 },
    {
      command: 'yarn workspace @aportaya/portal-socios start --port 4400 --host 127.0.0.1 --proxy-config proxy.e2e.json',
      url: 'http://127.0.0.1:4400/ingreso',
      reuseExistingServer: !process.env.CI,
      timeout: 180_000,
    },
  ],
  projects: [
    {
      name: 'chromium',
      use: {
        browserName: 'chromium',
        viewport: { width: 1280, height: 800 },
        launchOptions: { args: ['--disable-features=LocalNetworkAccessChecks'], ...(process.env.PORTAL_CHROMIUM ? { executablePath: process.env.PORTAL_CHROMIUM } : {}) },
      },
    },
  ],
})
