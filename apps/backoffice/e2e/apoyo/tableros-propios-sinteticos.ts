import type { Page, Route } from '@playwright/test'

/** CU-240 y CU-241 · un DOBLE declarado del armador: guarda en memoria lo que la pantalla manda. No prueba el servidor. */
export type TableroDoble = { id: string; nombre: string; granularidad: string; propio: boolean; tarjetas: { codigo: string; forma: string; sinPermiso: boolean }[]; areas: string[]; version: number; actualizadoEn: string }

export const PROPIO: TableroDoble = {
  id: '00000000-0000-4000-8000-000000000001',
  nombre: 'Lo que miro cada lunes',
  granularidad: 'MES',
  propio: true,
  tarjetas: [
    { codigo: 'SALDO_CARGADO', forma: 'LINEA', sinPermiso: false },
    { codigo: 'COMISIONES_COBRADAS', forma: 'BARRAS', sinPermiso: false },
    { codigo: 'RETIROS_PENDIENTES', forma: 'CIFRA', sinPermiso: false },
    { codigo: 'USUARIOS_NUEVOS', forma: 'LINEA', sinPermiso: true },
  ],
  areas: [],
  version: 1,
  actualizadoEn: '2026-12-25T12:00:00Z',
}
export const COMPARTIDO: TableroDoble = { ...PROPIO, id: '00000000-0000-4000-8000-000000000002', nombre: 'Caja del área', propio: false, areas: ['FINANCIERO'], tarjetas: PROPIO.tarjetas.slice(0, 1) }

const disponible = (codigo: string, familia: string, areas: string[]) => ({ codigo, familia, formula: `Cómo se calcula ${codigo.toLowerCase().replaceAll('_', ' ')}, en palabras`, areas })
const DISPONIBLES = {
  items: [
    ...['SALDO_CARGADO', 'APORTES_COBRADOS', 'COMISIONES_COBRADAS', 'RETIROS_PENDIENTES', 'SALDO_RETIRADO'].map((c) => disponible(c, 'FINANZAS', ['FINANCIERO'])),
    disponible('TASA_MORA', 'RIESGO', ['FINANCIERO']),
    disponible('GRUPOS_NUEVOS', 'NEGOCIO', ['FINANCIERO', 'COMERCIAL']),
  ],
}

export async function servirTableros(page: Page, iniciales: TableroDoble[], r: { estado?: number; colgar?: boolean } = {}) {
  let tableros = [...iniciales]
  await page.route(
    (url) => /\/api\/v1\/indicadores\/(tableros|disponibles)/.test(url.pathname),
    async (route: Route) => {
      if (r.colgar) return
      const responder = (cuerpo: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(cuerpo) })
      if (r.estado) return responder({ codigo: 'AP-ERROR', mensaje: 'detalle interno' }, r.estado)
      const pedido = route.request()
      const [, id, sub] = /\/tableros(?:\/([^/]+))?(?:\/(\w+))?$/.exec(new URL(pedido.url()).pathname) ?? []
      if (pedido.url().includes('/disponibles')) return responder(DISPONIBLES)
      if (!id && pedido.method() === 'GET') return responder({ items: tableros, pagina: 1, limite: 20, total: tableros.length })
      const viejo = tableros.find((t) => t.id === id)
      if (id && !viejo) return responder({ codigo: 'AP-CU240-01' }, 404)
      if (pedido.method() === 'GET') return responder(viejo)
      const cuerpo = (pedido.postDataJSON() ?? {}) as Partial<TableroDoble>
      const nuevo: TableroDoble = {
        ...(viejo ?? { ...PROPIO, id: '00000000-0000-4000-8000-000000000009', areas: [], version: 0 }),
        ...cuerpo,
        ...(sub === 'copias' ? { id: '00000000-0000-4000-8000-000000000008', nombre: `Copia de ${viejo!.nombre}`, areas: [] } : {}),
        propio: true,
        version: (viejo?.version ?? 0) + 1,
      }
      nuevo.tarjetas = nuevo.tarjetas.map((t) => ({ ...t, sinPermiso: t.sinPermiso ?? false }))
      tableros = [...tableros.filter((t) => t.id !== nuevo.id), nuevo]
      return responder(nuevo, viejo ? 200 : 201)
    },
  )
}
