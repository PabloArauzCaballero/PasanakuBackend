import { expect, type Page } from '@playwright/test'

/**
 * R4-05 / R4-20 (regla 80.3.9) · consola y red vigiladas: toda respuesta >= 400 y todo error de consola hacen fallar la
 * prueba, salvo los que la prueba declara ESPERADOS uno por uno —método, ruta, estado y CÓDIGO de error del cuerpo— con
 * su motivo. Y cada esperado tiene que ocurrir: una lista blanca que no se usa también falla.
 * `codigo: null` = respuesta sin cuerpo de error del contrato (p. ej. un corte de red, estado 0).
 */
export type RespuestaEsperada = { estado: number; metodo: string; ruta: RegExp; codigo: string | null; motivo: string }

/**
 * Los dos 4xx de todo ingreso REAL de operador (CU-04), y por qué no son defectos del front:
 * - `401 POST /sesion/refrescar` AP-SES-01: al arrancar, el portal intenta restaurar la sesión con la cookie de refresco
 *   (`nucleo/restaurando-sesion`); en una pestaña nueva no hay cookie, el servidor responde 401 y se muestra el ingreso.
 * - `422 POST /sesiones` AP-CU04-03: el ingreso es de dos pasos; el primero (clave sin factor) responde «falta el código»
 *   por contrato (`identidad.yaml`), y el formulario pide el TOTP.
 */
export const INGRESO_REAL: RespuestaEsperada[] = [
  { estado: 401, metodo: 'POST', ruta: /\/sesion\/refrescar$/, codigo: 'AP-SES-01', motivo: 'restaurar sesión sin cookie al arrancar' },
  { estado: 422, metodo: 'POST', ruta: /\/sesiones$/, codigo: 'AP-CU04-03', motivo: 'primer paso de CU-04: falta el segundo factor' },
]

type Observada = { estado: number; metodo: string; ruta: string; codigo: Promise<string | null> }
export type Vigilancia = { respuestas: Observada[]; consola: string[] }

export function vigilarRed(page: Page): Vigilancia {
  const v: Vigilancia = { respuestas: [], consola: [] }
  page.on('response', (r) => {
    if (r.status() < 400) return
    const codigo = r.json().then((c: { codigo?: string }) => c?.codigo ?? null, () => null)
    v.respuestas.push({ estado: r.status(), metodo: r.request().method(), ruta: new URL(r.url()).pathname, codigo })
  })
  page.on('requestfailed', (r) => v.respuestas.push({ estado: 0, metodo: r.method(), ruta: new URL(r.url()).pathname, codigo: Promise.resolve(null) }))
  page.on('console', (m) => {
    if (m.type() === 'error') v.consola.push(m.text())
  })
  return v
}

/** Compara lo observado con lo esperado en los dos sentidos, y la consola contra las respuestas esperadas. */
export async function afirmarRed(v: Vigilancia, esperadas: RespuestaEsperada[]): Promise<void> {
  const observadas = await Promise.all(v.respuestas.map(async (r) => ({ ...r, codigo: await r.codigo })))
  const coincide = (e: RespuestaEsperada, r: (typeof observadas)[number]) => e.estado === r.estado && e.metodo === r.metodo && e.ruta.test(r.ruta) && e.codigo === r.codigo
  const inesperadas = observadas.filter((r) => !esperadas.some((e) => coincide(e, r)))
  expect(inesperadas, 'respuestas >= 400 no declaradas (método, ruta, estado, código)').toEqual([])
  const ausentes = esperadas.filter((e) => !observadas.some((r) => coincide(e, r)))
  expect(ausentes.map((e) => `${e.estado} ${e.metodo} ${e.ruta} ${e.codigo} (${e.motivo})`), 'respuestas esperadas que no ocurrieron').toEqual([])
  const estados = new Set(observadas.map((r) => r.estado))
  const consola = v.consola.filter((t) => {
    const m = /status of (\d{3})/.exec(t)
    if (m) return !estados.has(Number(m[1]))
    if (/net::ERR_/.test(t)) return !estados.has(0)
    return true
  })
  expect(consola, 'errores de consola no explicados por una respuesta esperada').toEqual([])
}
