import type { Page } from '@playwright/test'

/**
 * Espera a que el navegador dibuje dos cuadros. Causa probable, no demostrada, de «Unable to capture screenshot»: tras
 * cambiar el tamaño de la ventana, la captura llega antes de que haya un cuadro del tamaño nuevo. Se espera por una
 * condición, no por un tiempo. Medición y sus límites: docs/trabajo/2026-12-31-captura-intermitente.
 */
export async function esperarDibujo(page: Page): Promise<void> {
  await page.evaluate(() => new Promise<void>((listo) => requestAnimationFrame(() => requestAnimationFrame(() => listo()))))
}

/**
 * Detección de `Page.captureScreenshot: Unable to capture screenshot` (H6.S1.M10): en CI pasó cuatro veces y el trace no
 * siempre se puede bajar. Si la captura falla, deja en el LOG cómo estaba la página y vuelve a lanzar el mismo error.
 * No reintenta ni traga nada: la prueba sigue fallando igual.
 */
export async function capturaDiagnosticada(page: Page, ruta: string): Promise<void> {
  try {
    await esperarDibujo(page)
    await page.screenshot({ path: ruta, fullPage: true })
  } catch (error) {
    const estado = await page
      .evaluate(() => ({
        ancho: document.documentElement.scrollWidth,
        alto: document.documentElement.scrollHeight,
        visibilidad: document.visibilityState,
        escala: window.devicePixelRatio,
        carga: document.readyState,
        animaciones: document.getAnimations().length,
      }))
      .catch((e: unknown) => ({ sinRespuesta: String(e).slice(0, 120) }))
    console.log(`CAPTURA-FALLIDA ${JSON.stringify({ archivo: ruta.split('/').pop(), viewport: page.viewportSize(), ...estado })}`)
    throw error
  }
}
