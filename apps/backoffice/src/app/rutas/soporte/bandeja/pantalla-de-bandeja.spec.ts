import { TestBed } from '@angular/core/testing'
import { ActivatedRoute, convertToParamMap, Router } from '@angular/router'
import { BehaviorSubject } from 'rxjs'
import { describe, expect, it, vi } from 'vitest'
import { axe } from 'vitest-axe'
import { boton, elegir, esperar, montar, texto } from '../../publicidad/publicidad.apoyo'
import { A, BETO, configurar, SocketDePrueba, ticket, YO } from '../soporte.apoyo'
import { PantallaDeBandejaDeSoporte } from './pantalla-de-bandeja'
import { distancia } from './vencimiento'

const LISTA = `${A}/tickets`

/** CU-161 · la bandeja contra el cliente generado; el backend es un doble con la forma del contrato. */
describe('PantallaDeBandejaDeSoporte · CU-161', () => {
  function preparar(q: Record<string, string> = {}) {
    const params = new BehaviorSubject(convertToParamMap(q))
    const http = configurar(['TICKET_ATENDER'], [{ provide: ActivatedRoute, useValue: { queryParamMap: params } }])
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true)
    const lista = () => http.expectOne((r) => r.method === 'GET' && r.url === LISTA)
    return { http, params, navegar, lista }
  }

  it('correcto · abre en «Sin tomar», respeta el orden del servidor y dice el plazo con palabras', async () => {
    const { http, lista } = preparar()
    const f = await montar(PantallaDeBandejaDeSoporte)
    const pedido = lista()
    expect(pedido.request.params.get('asignacion')).toBe('SIN_ASIGNAR')
    pedido.flush({ elementos: [ticket({ ticketId: 'b', asunto: 'Vencido primero', vencido: true, proximoVencimientoEn: '2020-01-01T00:00:00Z' }), ticket({ ticketId: 'a', asunto: 'Después' })] })
    http.expectOne(`${A}/operadores`).flush({ elementos: [YO, BETO] })
    await esperar(f)
    const filas = [...(f.nativeElement as HTMLElement).querySelectorAll('a.fila')]
    expect(filas.map((x) => x.querySelector('.asunto')!.textContent)).toEqual(['Vencido primero', 'Después'])
    expect(filas[0]!.textContent).toContain('Vencido hace')
    expect(filas[0]!.getAttribute('href')).toBe('/soporte/tickets/b')
    expect(texto(f)).toContain('Ana')
    expect(texto(f)).not.toContain('0000-4000-8000')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('correcto · los filtros van a la URL y de ahí al servidor; un valor inventado en la URL se ignora', async () => {
    const { http, params, navegar, lista } = preparar({ vista: 'MIOS', prioridad: 'INVENTADA', plazo: 'vencidos' })
    const f = await montar(PantallaDeBandejaDeSoporte)
    const p = lista()
    expect(p.request.params.get('asignacion')).toBe('MIOS')
    expect(p.request.params.has('prioridad')).toBe(false)
    expect(p.request.params.get('soloVencidos')).toBe('true')
    p.flush({ elementos: [] })
    await esperar(f)
    expect(texto(f)).toContain('Ningún ticket coincide con los filtros.')
    await elegir(f, 'Prioridad', 'URGENTE')
    expect(navegar.mock.calls.at(-1)![1]).toMatchObject({ queryParams: { prioridad: 'URGENTE' } })
    params.next(convertToParamMap({ vista: 'MIOS', prioridad: 'URGENTE' }))
    await esperar(f)
    expect(lista().request.params.get('prioridad')).toBe('URGENTE')
    http.expectOne(`${A}/operadores`)
  })

  it('límite · vacío sin filtros orienta; hay más: agrega sin repetir y un fallo conserva lo cargado', async () => {
    const { lista } = preparar()
    const f = await montar(PantallaDeBandejaDeSoporte)
    lista().flush({ elementos: [ticket()], proximoCursor: 'c1' })
    await esperar(f)
    boton(f.nativeElement, 'Cargar más tickets')!.click()
    await esperar(f)
    lista().flush({ mensaje: 'x' }, { status: 503, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('No veo mi pago')
    boton(f.nativeElement, 'Cargar más tickets')!.click()
    await esperar(f)
    const p = lista()
    expect(p.request.params.get('cursor')).toBe('c1')
    p.flush({ elementos: [ticket(), ticket({ ticketId: 'z', asunto: 'Otro' })] })
    await esperar(f)
    expect((f.nativeElement as HTMLElement).querySelectorAll('a.fila')).toHaveLength(2)
  })

  it('en vivo · un ticket nuevo avisa y no mueve la lista hasta que el operador actualiza', async () => {
    const { http, lista } = preparar()
    const f = await montar(PantallaDeBandejaDeSoporte)
    lista().flush({ elementos: [] })
    await esperar(f)
    expect(texto(f)).toContain('No hay tickets sin tomar.')
    http.expectOne(`${A}/tiempo-real/boletos`).flush({ boleto: 'b', ruta: '/r', subprotocolo: 's' })
    await esperar(f)
    SocketDePrueba.ultimo!.marco({ tipo: 'novedad_soporte', ticketId: 'n', secuencia: 1, version: 1 })
    await esperar(f)
    http.expectNone((r) => r.url === LISTA)
    expect(texto(f)).toContain('Hay cambios en la bandeja.')
    boton(f.nativeElement, 'Actualizar')!.click()
    await esperar(f)
    lista().flush({ elementos: [ticket()] })
    await esperar(f)
    expect(texto(f)).toContain('No veo mi pago')
    expect(texto(f)).not.toContain('Hay cambios en la bandeja.')
  })

  it('en vivo · al conectar compara: un ticket abierto antes de la conexión se ofrece; sin cambios no dice nada', async () => {
    for (const nuevo of [true, false]) {
      TestBed.resetTestingModule()
      const { http, lista } = preparar()
      const f = await montar(PantallaDeBandejaDeSoporte)
      http.expectOne(`${A}/tiempo-real/boletos`).flush({ boleto: 'b', ruta: '/r', subprotocolo: 's' })
      await esperar(f)
      SocketDePrueba.ultimo!.marco({ tipo: 'listo' })
      await esperar(f)
      lista().flush({ elementos: [ticket()] })
      await esperar(f)
      lista().flush({ elementos: nuevo ? [ticket({ ticketId: 'n', asunto: 'Entró recién' }), ticket()] : [ticket()] })
      await esperar(f)
      expect(texto(f).includes('Hay cambios en la bandeja.')).toBe(nuevo)
      expect(texto(f)).not.toContain('Entró recién')
    }
  })

  it('inválido · 500: error accionable y el reintento vuelve a pedir', async () => {
    const { lista } = preparar()
    const f = await montar(PantallaDeBandejaDeSoporte)
    lista().flush({ mensaje: 'detalle interno' }, { status: 500, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('No pudimos cargar los tickets.')
    expect(texto(f)).not.toContain('detalle interno')
    boton(f.nativeElement, 'Volver a intentar')!.click()
    await esperar(f)
    lista().flush({ elementos: [] })
  })

  it('el alias se valida, se guarda y un fallo conserva lo escrito', async () => {
    const { http, lista } = preparar()
    const f = await montar(PantallaDeBandejaDeSoporte)
    lista().flush({ elementos: [] })
    http.expectOne(`${A}/operadores`).flush({ elementos: [{ ...YO, alias: 'Operador 0000' }] })
    await esperar(f)
    boton(f.nativeElement, /Cambiar nombre/)!.click()
    await esperar(f)
    const campo = (f.nativeElement as HTMLElement).querySelector('ap-mi-alias input') as HTMLInputElement
    const escribir = async (v: string) => {
      campo.value = v
      campo.dispatchEvent(new Event('input'))
      boton(f.nativeElement, 'Guardar nombre')!.click()
      ;(f.nativeElement as HTMLElement).querySelector('ap-mi-alias form')!.dispatchEvent(new Event('submit'))
      await esperar(f)
    }
    await escribir('A')
    expect(texto(f)).toContain('Escribí al menos 2 letras.')
    await escribir('Ana')
    http.expectOne(`${A}/operadores/yo`).flush({}, { status: 503, statusText: 'x' })
    await esperar(f)
    expect(campo.value).toBe('Ana')
    await escribir('Ana')
    const p = http.expectOne(`${A}/operadores/yo`)
    expect(p.request.body).toEqual({ alias: 'Ana' })
    p.flush(YO)
    await esperar(f)
    expect(boton(f.nativeElement, /Ana · Cambiar nombre/)).toBeDefined()
  })

  it('distancia · minutos, horas y días, hacia adelante y hacia atrás', () => {
    expect([distancia(40 * 60_000), distancia(3 * 3_600_000), distancia(-72 * 3_600_000), distancia(-1)]).toEqual(['en 40 min', 'en 3 h', 'hace 3 días', 'hace 1 min'])
  })
})
