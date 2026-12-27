import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, fallar, pedido, socioFijo } from '../../../../pruebas/entorno'
import { error, NO_IMPLEMENTADO, SOCIO_A } from '../../../../pruebas/doble/comunes'
import { analitica } from '../../../../pruebas/doble/publicidad'
import type { Rol } from '../../nucleo/roles'
import { porcentajes, rangoDe } from './dominio/analitica'
import { VistaDeAnalitica } from './vista-de-analitica'

const RUTA = `/socios/${SOCIO_A}/analitica`

async function montar(dato: object | null = analitica.ok, rol: Rol = 'ATENCION', todas = true) {
  const ctrl = configurar({ providers: [todas ? socioFijo(rol) : socioFijo(rol, true, { permisos: ['ANALITICA_VER'], todas })] })
  const f = TestBed.createComponent(VistaDeAnalitica)
  await estabilizar()
  const req = dato ? pedido(ctrl, 'GET', RUTA) : null
  req?.flush(dato!)
  await estabilizar()
  return { ctrl, el: f.nativeElement as HTMLElement, req }
}
const panel = (el: HTMLElement, titulo: string) => [...el.querySelectorAll('ap-panel-de-grafico')].find((p) => p.querySelector('h2')?.textContent?.trim() === titulo)! as HTMLElement

describe('Analítica y sentimiento (CU-150)', () => {
  it('porcentajes enteros que siempre suman 100, y 0 sin datos', () => {
    expect(porcentajes([41, 12, 7])).toEqual([68, 20, 12])
    expect(porcentajes([1, 1, 1]).reduce((a, b) => a + b, 0)).toBe(100)
    expect(porcentajes([0, 0, 0])).toEqual([0, 0, 0])
  })

  it('pide los últimos 90 días por defecto y cambia el rango al elegir otro período', async () => {
    const { ctrl, el, req } = await montar()
    const r90 = rangoDe(90)
    expect(req!.request.urlWithParams).toContain(`desde=${r90.desde}&hasta=${r90.hasta}`)
    const doce = [...el.querySelectorAll('ap-selector-segmentado')[0]!.querySelectorAll('button')].find((b) => b.textContent?.includes('12 meses'))!
    doce.click()
    await estabilizar()
    const r365 = rangoDe(365)
    expect(pedido(ctrl, 'GET', RUTA).request.urlWithParams).toContain(`desde=${r365.desde}`)
  })

  it('cargando → esqueleto', async () => {
    const { el } = await montar(null)
    expect(el.querySelector('ap-esqueleto')).not.toBeNull()
  })

  it('datos: tarjetas con el promedio del servidor (coma decimal) y el sentimiento con texto, ícono y porcentaje', async () => {
    const { el } = await montar()
    const kpis = el.querySelector('.kpis')!.textContent!
    expect(kpis).toContain('4,3 de 5')
    expect(kpis).toContain('64 reseñas')
    expect(kpis).toContain('68 %')
    const s = panel(el, 'Sentimiento')
    expect(s.textContent).toContain('Positivas')
    expect(s.textContent).toContain('Negativas')
    expect(s.querySelectorAll('.leyenda ap-icono').length).toBe(3)
  })

  it('cada gráfico tiene su tabla alternativa exacta, a un clic', async () => {
    const { el } = await montar()
    const t = panel(el, 'Tendencia semanal')
    const tabla = t.querySelector('ap-tabla-alternativa')!.closest('.vista') as HTMLElement
    expect(tabla.hidden).toBe(true)
    const conmutar = [...t.querySelectorAll('button')].find((b) => b.textContent?.includes('Ver como tabla'))!
    expect(conmutar.getAttribute('aria-pressed')).toBe('false')
    conmutar.click()
    await estabilizar()
    expect(tabla.hidden).toBe(false)
    expect(conmutar.getAttribute('aria-pressed')).toBe('true')
    expect(t.querySelectorAll('tbody tr').length).toBe(analitica.ok.tendencia.length)
    expect(t.querySelector('tbody')!.textContent).toContain('4,6')
    for (const titulo of ['Sentimiento', 'Estrellas del negocio', 'Lo que más destacan', 'Lo que piden mejorar']) expect(panel(el, titulo).querySelector('ap-tabla-alternativa table caption')).not.toBeNull()
  })

  it('el gráfico de tendencia tiene nombre accesible con el resumen, y términos separados por polaridad', async () => {
    const { el } = await montar()
    expect(el.querySelector('ap-grafico-de-tendencia svg')!.getAttribute('aria-label')).toContain('de 3,8')
    expect(panel(el, 'Lo que más destacan').textContent).toContain('entrega rápida')
    expect(panel(el, 'Lo que piden mejorar').textContent).toContain('caja dañada')
    expect(panel(el, 'Lo que piden mejorar').textContent).not.toContain('entrega rápida')
  })

  it('a quien trabaja en algunas sucursales le dice que los números son de esas; a quien las tiene todas, no', async () => {
    const aviso = 'solo las compras de las sucursales que tenés asignadas'
    expect((await montar(analitica.ok, 'VENTAS', false)).el.textContent).toContain(aviso)
    TestBed.resetTestingModule()
    expect((await montar(analitica.vacio, 'VENTAS', false)).el.textContent).toContain(aviso)
    TestBed.resetTestingModule()
    expect((await montar()).el.textContent).not.toContain(aviso)
  })

  it('vacío que orienta: explica el período y ofrece ver 12 meses', async () => {
    const { ctrl, el } = await montar(analitica.vacio)
    expect(el.textContent).toContain('Todavía no hay reseñas, sugerencias ni ventas confirmadas en los últimos 90 días')
    ;[...el.querySelectorAll('button')].find((b) => b.textContent?.includes('Ver los últimos 12 meses'))!.click()
    await estabilizar()
    pedido(ctrl, 'GET', RUTA).flush(analitica.vacio)
  })

  it('errores: 501 → «todavía no disponible»; AP-CU150-01 → período no válido, sin el texto del servidor', async () => {
    const { ctrl, el } = await montar(null)
    fallar(pedido(ctrl, 'GET', RUTA), 501, NO_IMPLEMENTADO)
    await estabilizar()
    expect(el.textContent).toContain('todavía no está disponible')
    // R0-637 H8: un 501 no se arregla repitiendo; la salida es otra vista.
    expect([...el.querySelectorAll('button')].some((b) => b.textContent?.includes('Volver a intentar'))).toBe(false)
    expect(el.querySelector('a[href="/resenas"]')?.textContent).toContain('Ir a Reseñas')
    ;[...el.querySelectorAll('ap-selector-segmentado')[0]!.querySelectorAll('button')].find((b) => b.textContent?.includes('12 meses'))!.click()
    await estabilizar()
    fallar(pedido(ctrl, 'GET', RUTA), 400, error('AP-CU150-01'))
    await estabilizar()
    expect(el.textContent).toContain('El período elegido no es válido')
    expect(el.textContent).not.toContain('texto del servidor')
  })

  describe('números honestos (R0-637 H6 y H7)', () => {
    const kpi = (el: HTMLElement, etiqueta: string) => el.querySelector(`ap-tarjeta-kpi[aria-label="${etiqueta}"]`)!.textContent!
    const sinTexto = { ...analitica.ok, sentimiento: { positivas: 0, neutras: 0, negativas: 0 }, calificacionSocio: { ...analitica.ok.calificacionSocio, cantidad: 1 } }

    it('H6: sin reseñas con texto, «Opiniones positivas» no dice 0 %: dice «—» y por qué', async () => {
      const { el } = await montar(sinTexto)
      expect(kpi(el, 'Opiniones positivas')).not.toContain('0 %')
      expect(kpi(el, 'Opiniones positivas')).toContain('—')
      expect(kpi(el, 'Opiniones positivas')).toContain('Todavía no hay reseñas con texto en el período')
    })

    it('H7: una sugerencia en singular', async () => {
      const { el } = await montar({ ...analitica.ok, sugerencias: { recibidas: 1, sinLeer: 1, promedioEstrellas: '4.0' } })
      expect(el.querySelector('a.sugerencias')!.textContent).toContain('1 sugerencia en el período')
    })

    it('H7: sin promedio dice «Sin calificaciones», nunca «— de 5»', async () => {
      const { el } = await montar({ ...analitica.ok, calificacionProductos: { ...analitica.ok.calificacionProductos, promedio: null } })
      expect(kpi(el, 'Calificación de productos')).toContain('Sin calificaciones')
      expect(el.textContent).not.toContain('— de 5')
    })

    it('H7: ventas confirmadas con separador de miles (es-BO)', async () => {
      const { el } = await montar({ ...analitica.ok, ventasConfirmadas: 123456789 })
      expect(kpi(el, 'Ventas confirmadas')).toContain('123.456.789')
    })
  })
})
