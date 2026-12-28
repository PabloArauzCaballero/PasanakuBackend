import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { GW, boton, configurar, esperar, texto } from '../../publicidad/publicidad.apoyo'
import { aperturas, pagina186, version186 } from '../enlaces.apoyo'
import { textosEnlaces } from '../textos'
import { FichaDePagina } from './ficha-de-pagina'
import { textosPaginas as t } from './textos-de-paginas'

async function abrir(permisos: string[], cuerpo = pagina186()) {
  const http = configurar(permisos)
  const f = TestBed.createComponent(FichaDePagina)
  f.componentRef.setInput('paginaId', 'pg-1')
  f.detectChanges()
  await esperar(f)
  http.expectOne(`${GW}/paginas-de-enlaces/pg-1`).flush(cuerpo)
  await esperar(f)
  http.expectOne((r) => r.url.endsWith('/versiones')).flush({ items: [] })
  http.expectOne((r) => r.url.endsWith('/estadisticas')).flush(aperturas())
  await esperar(f)
  return { f, http }
}

function escribirNombre(valor: string): void {
  const campo = document.querySelector('ap-ficha-de-pagina ap-campo input, ap-campo input') as HTMLInputElement
  campo.value = valor
  campo.dispatchEvent(new Event('input'))
}

describe('FichaDePagina · CU-186', () => {
  it('muestra la vista previa, la dirección y las aperturas sin los días en cero', async () => {
    const { f } = await abrir(['ENLACES_GESTIONAR'])
    expect(texto(f)).toContain('AportaYa en la feria')
    expect(texto(f)).toContain('/p/Kx7mPq2RtZ')
    expect(f.nativeElement.querySelectorAll('tbody tr')).toHaveLength(1)
    // Se cuentan aperturas, no personas, y la pantalla lo dice.
    expect(texto(f)).toContain('Aperturas de los últimos 30 días')
    expect(texto(f)).toContain('no personas')
  })

  it('con cambios sin guardar no publica; guardar manda la versión vista y marca el bloque rechazado', async () => {
    const { f, http } = await abrir(['ENLACES_GESTIONAR'])
    escribirNombre('Feria')
    await esperar(f)
    expect(texto(f)).toContain(t.sinGuardar)
    const guardar = boton(f.nativeElement, t.guardar)!
    guardar.click()
    guardar.click()
    await esperar(f)
    const pedido = http.expectOne((r) => r.method === 'PUT')
    expect(pedido.request.body.version).toBe(2)
    expect(pedido.request.body.nombre).toBe('Feria')
    expect(pedido.request.headers.get('Idempotency-Key')).toBeTruthy()
    pedido.flush({ codigo: 'AP-CU186-01', mensaje: 'x', detalle: { posicion: 1, razon: 'NO_ES_HTTPS' } }, { status: 422, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain(textosEnlaces.razones['NO_ES_HTTPS'])
    expect([...document.querySelectorAll('input')].map((i) => i.value)).toContain('Feria')
  })

  it('quien solo aprueba ve cada destino y aprueba; no ve el editor', async () => {
    const { f, http } = await abrir(['ENLACES_APROBAR'], pagina186({ pendiente: version186() }))
    expect(texto(f)).toContain(t.soloLectura)
    expect(texto(f)).toContain('https://feria.example/entradas')
    boton(f.nativeElement, t.aprobacion.aprobar)!.click()
    await esperar(f)
    const pedido = http.expectOne((r) => r.url.endsWith('/decision'))
    expect(pedido.request.body).toEqual({ decision: 'APROBAR' })
  })

  it('rechazar pide motivo; lo propio no se puede decidir', async () => {
    const { f, http } = await abrir(['ENLACES_APROBAR'], pagina186({ pendiente: version186() }))
    boton(f.nativeElement, t.aprobacion.rechazar)!.click()
    await esperar(f)
    expect(texto(f)).toContain(t.aprobacion.motivoObligatorio)
    http.expectNone((r) => r.method === 'POST')
    TestBed.resetTestingModule()
    const propia = await abrir(['ENLACES_APROBAR'], pagina186({ pendiente: version186({ esPropia: true }) }))
    expect(texto(propia.f)).toContain(t.aprobacion.esTuya)
    expect(boton(propia.f.nativeElement, t.aprobacion.aprobar)).toBeUndefined()
  })
})
