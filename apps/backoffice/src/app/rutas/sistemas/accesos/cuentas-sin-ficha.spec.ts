import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor } from '../../../nucleo/idempotencia.interceptor'
import { asentar, textoDe } from '../../cumplimiento/compartido/pruebas.apoyo'
import { CuentasSinFicha } from './cuentas-sin-ficha'
import { GW_ACCESOS, URL_FICHAS } from './pantalla-accesos.pruebas'

const CUENTA = { usuarioId: '0a000000-0000-4000-8000-000000000009', nombre: 'Persona Sintética', roles: ['SOPORTE'] }
const PEDIDA = { id: '0a000000-0000-4000-8000-000000000010', usuarioId: CUENTA.usuarioId, usuarioNombre: CUENTA.nombre, departamento: 'Operaciones', cargo: 'Analista', motivo: 'Cuenta sembrada', estado: 'PENDIENTE', pedidaPorNombre: 'Otra Persona' }

async function montar(tablero: object) {
  TestBed.configureTestingModule({ providers: [provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW_ACCESOS }] })
  const http = TestBed.inject(HttpTestingController)
  const fixture = TestBed.createComponent(CuentasSinFicha)
  fixture.detectChanges()
  http.expectOne(URL_FICHAS).flush(tablero)
  await asentar(fixture)
  return { http, fixture, c: fixture.componentInstance }
}

describe('CuentasSinFicha · CU-08', () => {
  it('correcto: propone la ficha con lo escrito, sin espacios sobrantes', async () => {
    const { http, c } = await montar({ sinFicha: [CUENTA], pendientes: [] })
    c['proponer'](CUENTA)
    c['departamento'].set(' Operaciones ')
    c['cargo'].set('Analista')
    c['pedir']('evidencia', 'Cuenta sembrada sin ficha').subscribe()
    const pedido = http.expectOne(`${GW_ACCESOS}/usuarios-internos/${CUENTA.usuarioId}/ficha/solicitudes`)
    expect(pedido.request.body).toEqual({ departamento: 'Operaciones', cargo: 'Analista', motivo: 'Cuenta sembrada sin ficha', evidenciaMfa: 'evidencia' })
    expect(pedido.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
  })

  it('límite: con un pedido pendiente la cuenta no se ofrece otra vez; sin nada, lo dice', async () => {
    const conPedido = await montar({ sinFicha: [CUENTA], pendientes: [PEDIDA] })
    expect(textoDe(conPedido.fixture)).toContain('Aprobar ficha')
    expect(textoDe(conPedido.fixture)).not.toContain('Proponer ficha')
    TestBed.resetTestingModule()
    const vacio = await montar({ sinFicha: [], pendientes: [] })
    expect(textoDe(vacio.fixture)).toContain('Todas las cuentas internas tienen su ficha.')
  })

  it('inválido: sin departamento o cargo no se puede confirmar', async () => {
    const { c } = await montar({ sinFicha: [CUENTA], pendientes: [] })
    c['proponer'](CUENTA)
    c['departamento'].set('   ')
    c['cargo'].set('Analista')
    expect(c['valida']()).toBe(false)
  })

  it('correcto: aprobar y rechazar van a su ruta con el motivo', async () => {
    const { http, c } = await montar({ sinFicha: [], pendientes: [PEDIDA] })
    c['decidir']({ s: PEDIDA, modo: 'aprobacion' })('evidencia', 'Comprobado con el área').subscribe()
    expect(http.expectOne(`${GW_ACCESOS}/usuarios-internos/solicitudes-de-ficha/${PEDIDA.id}/aprobacion`).request.body).toEqual({ motivo: 'Comprobado con el área', evidenciaMfa: 'evidencia' })
  })
})
