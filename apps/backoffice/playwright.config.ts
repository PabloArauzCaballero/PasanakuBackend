import { defineConfig } from '@playwright/test'

/**
 * E2E del backoffice contra el servidor de desarrollo (`ng serve`) y el mock de
 * Prism (`@aportaya/simulado`, puerto 4010) — no hay backend real desplegado en este
 * sandbox (carril F12, informe `docs/planes/informes/carril-F12.md`).
 *
 * H5.S1.M1 (PR13-Ci.Frontend, kill-test #2 del carril): esto ANTES decía "se levanta
 * a mano" y no traía `webServer` — el CI, que no tiene manos, no podía correr esto
 * nunca, y por eso el paso ni existía en `.github/workflows/ci.yml`. Ahora levanta
 * los DOS procesos por configuración, igual que ya hacía
 * `apps/web/playwright.config.ts` para el sitio — el mismo patrón, no uno nuevo.
 *
 * `reuseExistingServer: !process.env.CI`: en CI NUNCA reutiliza un proceso que
 * hubiera quedado de una corrida anterior (regla del H5.S1.M1 — "en CI nunca
 * reutiliza"); en una máquina de desarrollo, sí, para no relanzar `ng serve` en cada
 * corrida de la suite mientras se itera.
 */
export default defineConfig({
  testDir: 'e2e',
  testMatch: /.*\.e2e\.ts/,
  // `produccion.e2e.ts` necesita el build de producción servido aparte: tiene su propia configuración.
  // `aceptacion/` también: corre con `e2e/aceptacion/playwright.aceptacion.config.ts`, que necesita el doble
  // con estado (puerto 5446) y los servidores que levanta `scripts/aceptacion.sh`. Bajo esta configuración
  // no tiene a quién hablarle y falla con ECONNREFUSED: no es una falla del producto.
  testIgnore: [/produccion\.e2e\.ts/, /aceptacion\//],
  outputDir: '../../.playwright/backoffice',
  reporter: [['list']],
  workers: 1,
  retries: 1,
  use: { baseURL: 'http://127.0.0.1:4300', colorScheme: 'light' },
  webServer: [
    {
      command: 'yarn workspace @aportaya/simulado mock',
      port: 4010,
      reuseExistingServer: !process.env.CI,
      timeout: 180_000,
    },
    {
      command: 'yarn workspace @aportaya/backoffice start --port 4300 --host 127.0.0.1 --proxy-config proxy.e2e.json',
      url: 'http://127.0.0.1:4300/tablero',
      reuseExistingServer: !process.env.CI,
      timeout: 180_000,
    },
  ],
  // `LocalNetworkAccessChecks` fuera: Chromium reciente bloquea el WebSocket de HMR de Vite entre 127.0.0.1 y 127.0.0.1 y llena la consola de
  // errores que no son del producto (se vio en la corrida del carril F2). Es del entorno de prueba, no del código.
  projects: [{ name: 'chromium', use: { browserName: 'chromium', viewport: { width: 1280, height: 900 }, launchOptions: { args: ['--disable-features=LocalNetworkAccessChecks'] } } }],
})
