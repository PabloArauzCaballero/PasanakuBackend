import { defineConfig } from "@playwright/test";

/**
 * E2E del portal del socio contra el STACK LOCAL real (H2.S4.M5 y H2.S6.M6 de la Ola 2). No es el
 * «backend simulado» de `playwright.config.ts`: acá no hay simulado ni `page.route`; `ng serve` apunta, por
 * `proxy.local-env.js`, al gateway que dice `PORTAL_API_TEST`. Lo corre quien tenga acceso a TEST
 * (`yarn workspace @aportaya/portal-socios test:e2e:test-env`); variables en `despliegue/TEST.md`.
 *
 * Secretos: la clave y la semilla TOTP vienen del entorno y no se imprimen nunca. Por eso `trace`, `screenshot` y
 * `video` están APAGADOS (una captura o un trace mostraría el código de 6 dígitos o el campo de clave) y el informe
 * es solo la lista de consola. Un worker, sin reintentos (regla 70.3 / 80.5.3): una prueba intermitente es un bug.
 * `PORTAL_CHROMIUM` permite apuntar a un Chromium ya instalado.
 */
export default defineConfig({
  // Stack LOCAL con datos sintéticos de dev: trace y captura ENCENDIDOS (el código TOTP es de una semilla local descartable).
  testDir: "e2e-test",
  testMatch: /.*\.e2e\.ts/,
  outputDir: "../../.playwright/portal-socios-local-env",
  reporter: [["list"]],
  workers: 1,
  retries: 0,
  fullyParallel: false,
  timeout: 120_000,
  expect: { timeout: 15_000 },
  use: {
    baseURL: "http://127.0.0.1:4401",
    trace: "on",
    screenshot: "on",
    video: "off",
    colorScheme: "light",
    locale: "es-BO",
    timezoneId: "America/La_Paz",
  },
  webServer: {
    command:
      "yarn workspace @aportaya/portal-socios start --port 4401 --host 127.0.0.1 --proxy-config proxy.local-env.js",
    url: "http://127.0.0.1:4401/ingreso",
    reuseExistingServer: true,
    timeout: 240_000,
  },
  projects: [
    {
      name: "chromium",
      use: {
        browserName: "chromium",
        viewport: { width: 1280, height: 800 },
        launchOptions: {
          args: ["--disable-features=LocalNetworkAccessChecks"],
          ...(process.env["PORTAL_CHROMIUM"]
            ? { executablePath: process.env["PORTAL_CHROMIUM"] }
            : {}),
        },
      },
    },
  ],
});
