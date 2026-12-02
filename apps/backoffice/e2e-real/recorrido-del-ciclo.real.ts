import { expect, test, type Page } from '@playwright/test'
import { capturar3x2, ingresar, ir, operador, vigilar } from './apoyo'

/**
 * EJEC-4 · H2 · recorrido de las pantallas del ciclo central contra los servicios REALES locales (identidad, cumplimiento,
 * organizador, grupos, aportes, nucleo-financiero, auditoria + Postgres; sin gateway: proxy por prefijo). Datos de las
 * semillas de dev (sintéticos). Cada operador entra con su TOTP real y abre SOLO lo que su rol le habilita:
 * `OP_CUM_*` oficial de cumplimiento, `OP_ADM_*` administrador de plataforma, `OP_TES_*` tesorería.
 * Por pantalla: carga sin esqueleto, sin errores de consola, y se anotan las respuestas >= 400.
 */
const CAPTURAS = '../../docs/trabajo/2026-12-01-ejec4-portal-ciclo/evidencia/capturas-ciclo'

const RECORRIDO: { prefijo: string; pantallas: { ruta: string; nombre: string; titulo: RegExp }[] }[] = [
  { prefijo: 'OP_CUM', pantallas: [{ ruta: '/cumplimiento/verificaciones', nombre: 'h2-1-kyc-verificaciones', titulo: /verificaci/i }] },
  {
    prefijo: 'OP_ADM',
    pantallas: [
      { ruta: '/postulaciones-organizador', nombre: 'h2-2-postulaciones-organizador', titulo: /postulaci/i },
      { ruta: '/admisiones', nombre: 'h2-3-admisiones', titulo: /solicitudes de ingreso/i },
      { ruta: '/grupos', nombre: 'h2-4-grupos', titulo: /grupos/i },
    ],
  },
  {
    prefijo: 'OP_TES',
    pantallas: [
      { ruta: '/operacion/custodia', nombre: 'h2-5-custodia', titulo: /custodia/i },
      { ruta: '/operacion/cierres-diarios', nombre: 'h2-6-cierres-diarios', titulo: /cierre/i },
      { ruta: '/tablero/financiero', nombre: 'h2-7-tablero-financiero', titulo: /financiero/i },
    ],
  },
]

async function esperarCarga(page: Page, titulo: RegExp): Promise<void> {
  await expect(page.getByRole('heading', { level: 1, name: titulo }).first()).toBeVisible()
  await expect(page.locator('ap-esqueleto')).toHaveCount(0)
}

for (const grupo of RECORRIDO) {
  test(`recorrido real · ${grupo.prefijo}`, async ({ page }) => {
    const red = vigilar(page)
    await ingresar(page, operador(grupo.prefijo))
    for (const p of grupo.pantallas) {
      const antes = red.malas.length
      await ir(page, p.ruta)
      await esperarCarga(page, p.titulo)
      expect(new URL(page.url()).pathname).toBe(p.ruta)
      await capturar3x2(page, CAPTURAS, p.nombre)
      console.log(`${p.ruta} · respuestas >= 400: ${JSON.stringify(red.malas.slice(antes))}`)
    }
    console.log(`${grupo.prefijo} · errores de consola: ${JSON.stringify(red.errores)}`)
    expect(red.errores.filter((e) => !e.includes('status of 4'))).toEqual([])
  })
}
