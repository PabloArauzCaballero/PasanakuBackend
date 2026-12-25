import { TestBed } from '@angular/core/testing'
import { Router, UrlTree, type Route, type UrlSegment } from '@angular/router'
import { firstValueFrom, isObservable, type Observable } from 'rxjs'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, pedido } from '../../../pruebas/entorno'
import { aMedida, conRol } from '../../../pruebas/doble/publicidad'
import { paraRol } from './guardas'
import { SocioActivo } from './socio-activo'

type Salida = boolean | UrlTree | Observable<boolean | UrlTree>
const correr = (vista: Parameters<typeof paraRol>[0]): Salida => TestBed.runInInjectionContext(() => (paraRol(vista) as (...a: unknown[]) => Salida)({} as Route, [] as UrlSegment[], {}))

describe('paraRol (enlace directo mientras carga la lista de socios)', () => {
  it('espera la lista y manda a «sin acceso» a ATENCIÓN que entra directo a /billetera (no la muestra ni un instante)', async () => {
    const ctrl = configurar()
    TestBed.inject(SocioActivo)
    await estabilizar()
    const salida = correr('billetera')
    expect(isObservable(salida)).toBe(true)
    const decision = firstValueFrom(salida as Observable<boolean | UrlTree>)
    pedido(ctrl, 'GET', '/socios/mios').flush(conRol('ATENCION'))
    await estabilizar()
    expect(TestBed.inject(Router).serializeUrl((await decision) as UrlTree)).toBe('/sin-acceso')
  })

  it('con la lista ya cargada decide en el acto: ADMIN entra a /billetera', async () => {
    const ctrl = configurar()
    TestBed.inject(SocioActivo)
    await estabilizar()
    pedido(ctrl, 'GET', '/socios/mios').flush(conRol('ADMIN'))
    await estabilizar()
    expect(correr('billetera')).toBe(true)
  })

  it('con un acceso a medida mandan los permisos, no el rol: entra a Ventas y su llegada es la primera vista que puede', async () => {
    const ctrl = configurar()
    TestBed.inject(SocioActivo)
    await estabilizar()
    pedido(ctrl, 'GET', '/socios/mios').flush(aMedida(['VENTAS_VER', 'VENTAS_ENTREGAR']))
    await estabilizar()
    const destino = (v: Parameters<typeof paraRol>[0]) => TestBed.inject(Router).serializeUrl(correr(v) as UrlTree)
    expect(correr('ventas')).toBe(true)
    expect(destino('analitica')).toBe('/ventas')
    expect(destino('resenas')).toBe('/sin-acceso')
  })

  it('sin permisos en la respuesta no abre nada: falla cerrado', async () => {
    const ctrl = configurar()
    TestBed.inject(SocioActivo)
    await estabilizar()
    pedido(ctrl, 'GET', '/socios/mios').flush({ items: [{ ...conRol('ADMIN').items[0]!, permisos: undefined }] })
    await estabilizar()
    expect(TestBed.inject(Router).serializeUrl(correr('analitica') as UrlTree)).toBe('/sin-acceso')
  })
})
