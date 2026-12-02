import { expect, type Page } from '@playwright/test'

/**
 * R4-05 (regla 80.3.9) · consola y red vigiladas: toda respuesta >= 400 y todo error de consola hacen fallar la prueba,
 * salvo los que la prueba declara ESPERADOS, uno por uno y con su motivo. Nada se filtra por patrón genérico.
 */
export type RespuestaEsperada = { estado: number; metodo: string; ruta: RegExp; motivo: string }

/**
 * Los dos 4xx de todo ingreso REAL de operador (CU-04), y por qué no son defectos del front:
 * - `401 POST /sesion/refrescar`: al arrancar, el portal intenta restaurar la sesión con la cookie de refresco
 *   (`nucleo/restaurando-sesion`); en una pestaña nueva no hay cookie y el servidor responde 401: se muestra el ingreso.
 * - `422 POST /sesiones`: el ingreso es de dos pasos; el primero (clave sin factor) responde 422 AP-CU04-03 «falta el
 *   código» por contrato (`identidad.yaml`), y el formulario pide el TOTP.
 */
export const INGRESO_REAL: RespuestaEsperada[] = [
  { estado: 401, metodo: 'POST', ruta: /\/sesion\/refrescar$/, motivo: 'restaurar sesión sin cookie al arrancar' },
  { estado: 422, metodo: 'POST', ruta: /\/sesiones$/, motivo: 'primer paso de CU-04: falta el segundo factor (AP-CU04-03)' },
]

export type Vigilancia = { respuestas: { estado: number; metodo: string; ruta: string }[]; consola: string[] }

export function vigilarRed(page: Page): Vigilancia {
  const v: Vigilancia = { respuestas: [], consola: [] }
  page.on('response', (r) => {
    if (r.status() >= 400) v.respuestas.push({ estado: r.status(), metodo: r.request().method(), ruta: new URL(r.url()).pathname })
  })
  page.on('requestfailed', (r) => v.respuestas.push({ estado: 0, metodo: r.method(), ruta: new URL(r.url()).pathname }))
  page.on('console', (m) => {
    if (m.type() === 'error') v.consola.push(m.text())
  })
  return v
}

/**
 * Cada respuesta >= 400 tiene que coincidir con una esperada; y cada error de consola tiene que ser el aviso del
 * navegador por una de esas mismas respuestas («status of NNN» / corte de red), no otro error.
 */
export function afirmarRed(v: Vigilancia, esperadas: RespuestaEsperada[]): void {
  const inesperadas = v.respuestas.filter((r) => !esperadas.some((e) => e.estado === r.estado && e.metodo === r.metodo && e.ruta.test(r.ruta)))
  expect(inesperadas, 'respuestas >= 400 no declaradas').toEqual([])
  // Y al revés: una esperada que no ocurrió es una lista blanca vieja (o un vigilante que no mira), también falla.
  const ausentes = esperadas.filter((e) => !v.respuestas.some((r) => e.estado === r.estado && e.metodo === r.metodo && e.ruta.test(r.ruta)))
  expect(ausentes.map((e) => `${e.estado} ${e.metodo} ${e.ruta} (${e.motivo})`), 'respuestas esperadas que no ocurrieron').toEqual([])
  const estados = new Set(v.respuestas.map((r) => r.estado))
  const consola = v.consola.filter((t) => {
    const m = /status of (\d{3})/.exec(t)
    if (m) return !estados.has(Number(m[1]))
    if (/net::ERR_/.test(t)) return !estados.has(0)
    return true
  })
  expect(consola, 'errores de consola no explicados por una respuesta esperada').toEqual([])
}
