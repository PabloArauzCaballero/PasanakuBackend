import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor } from '../../../nucleo/idempotencia.interceptor'
import { asentar, textoDe } from '../../cumplimiento/compartido/pruebas.apoyo'
import { ConstanciaDeRevision } from './constancia-de-revision'
import { GW_ACCESOS, URL_REVISIONES } from './pantalla-accesos.pruebas'

const REVISION = { id: 'r1', revisadaPorNombre: 'Persona Sintética', revisadaEn: '2026-12-30T10:00:00Z', asignacionesVivas: 4, asignacionesSinUso: 1, diasSinUso: 30, observacion: 'trimestre' }

async function montar(puedeFirmar: boolean, items: object[] = []) {
  TestBed.configureTestingModule({ providers: [provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW_ACCESOS }] })
  const http = TestBed.inject(HttpTestingController)
  const fixture = TestBed.createComponent(ConstanciaDeRevision)
  fixture.componentRef.setInput('puedeFirmar', puedeFirmar)
  fixture.detectChanges()
  http.expectOne(URL_REVISIONES).flush({ items })
  await asentar(fixture)
  return { http, fixture, c: fixture.componentInstance }
}

describe('ConstanciaDeRevision · CU-08', () => {
  it('correcto: dice quién revisó y qué había; sin permiso de gestión no ofrece firmar', async () => {
    const { fixture } = await montar(false, [REVISION])
    expect(textoDe(fixture)).toContain('Persona Sintética')
    expect(textoDe(fixture)).toContain('4 accesos vivos, 1 sin uso hace más de 30 días')
    expect(textoDe(fixture)).not.toContain('Dejar constancia')
  })

  it('límite: sin constancias lo dice; firmar manda la observación con su clave y vuelve a cargar', async () => {
    const { fixture, http, c } = await montar(true)
    expect(textoDe(fixture)).toContain('Todavía nadie dejó constancia')
    c['observacion'].set('  trimestre  ')
    void c.firmar()
    const pedido = http.expectOne(URL_REVISIONES)
    expect(pedido.request.method).toBe('POST')
    expect(pedido.request.body).toEqual({ observacion: 'trimestre' })
    expect(pedido.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
    pedido.flush(REVISION, { status: 201, statusText: 'Created' })
    await asentar(fixture)
    http.expectOne(URL_REVISIONES).flush({ items: [REVISION] })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('Persona Sintética')
  })

  it('inválido: un 403 no borra lo escrito', async () => {
    const { fixture, http, c } = await montar(true)
    c['observacion'].set('algo')
    void c.firmar()
    http.expectOne(URL_REVISIONES).flush({ codigo: 'AP-SEG-01' }, { status: 403, statusText: 'Forbidden' })
    await asentar(fixture)
    expect(c['observacion']()).toBe('algo')
    expect(textoDe(fixture)).toContain('No tenés acceso')
  })
})
