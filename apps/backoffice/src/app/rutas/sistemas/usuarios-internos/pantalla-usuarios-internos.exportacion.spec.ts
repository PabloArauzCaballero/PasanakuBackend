import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { GATEWAY } from '../../../nucleo/gateway'
import { Sesion } from '../../../nucleo/sesion'
import { estabilizar, pulsar, texto } from '../compartido/pruebas.apoyo'
import { PantallaUsuariosInternos } from './pantalla-usuarios-internos'

/**
 * F1.L6.M09 · la exportación del personal la arma el servidor (`GET /usuarios-internos/exportacion`) con su permiso
 * propio: el botón solo aparece con `USUARIOS_INTERNOS_EXPORTAR`, el navegador no arma archivos de datos de personas y un
 * fallo del servidor se explica sin mostrar el error crudo. Servidor con doble (`HttpTestingController`).
 */
const GW = 'http://gw/api/v1'
const LISTA = `${GW}/usuarios-internos?limite=50`
const EXPORTACION = `${GW}/usuarios-internos/exportacion`

describe('PantallaUsuariosInternos · exportación por el servidor', () => {
  let http: HttpTestingController
  let f: ComponentFixture<PantallaUsuariosInternos>
  const montar = async (permisos: string[]) => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
    http = TestBed.inject(HttpTestingController)
    TestBed.inject(Sesion).abrir('token', permisos, 'PLATAFORMA')
    f = TestBed.createComponent(PantallaUsuariosInternos)
    f.detectChanges()
    http.expectOne(LISTA).flush([])
    return await estabilizar(f)
  }
  const botonDeExportar = (el: Element) => Array.from(el.querySelectorAll('button')).find((b) => texto(b).includes('Exportar personal'))
  beforeEach(() => vi.restoreAllMocks())
  afterEach(() => http.verify())

  it('correcto: con USUARIOS_INTERNOS_EXPORTAR el botón pide el CSV al servidor y lo baja', async () => {
    const el = await montar(['USUARIOS_INTERNOS_LEER', 'USUARIOS_INTERNOS_EXPORTAR'])
    const crear = vi.fn(() => 'blob:prueba')
    Object.assign(URL, { createObjectURL: crear, revokeObjectURL: vi.fn() })
    expect(botonDeExportar(el)).toBeDefined()
    pulsar(el, 'Exportar personal (CSV)')
    const pedido = http.expectOne(EXPORTACION)
    expect(pedido.request.method).toBe('GET')
    expect(pedido.request.responseType).toBe('text')
    pedido.flush('codigoPublico,nombres\n')
    await estabilizar(f)
    expect(crear).toHaveBeenCalledOnce()
  })

  it('límite: solo poder LEER no alcanza: no hay botón ni se pide nada', async () => {
    const el = await montar(['USUARIOS_INTERNOS_LEER'])
    expect(botonDeExportar(el)).toBeUndefined()
    expect(el.querySelector('ap-exportar-listado')).toBeNull()
  })

  it('inválido: el servidor responde 403 → mensaje accionable, sin error crudo y sin descargar nada', async () => {
    const el = await montar(['USUARIOS_INTERNOS_LEER', 'USUARIOS_INTERNOS_EXPORTAR'])
    const crear = vi.fn(() => 'blob:prueba')
    Object.assign(URL, { createObjectURL: crear, revokeObjectURL: vi.fn() })
    pulsar(el, 'Exportar personal (CSV)')
    http.expectOne(EXPORTACION).flush({ codigo: 'AP-CU08-99', mensaje: 'detalle interno', trazaId: 't' }, { status: 403, statusText: 'Forbidden' })
    await estabilizar(f)
    expect(texto(el)).toContain('No pudimos exportar el personal')
    expect(texto(el)).not.toContain('detalle interno')
    expect(crear).not.toHaveBeenCalled()
  })
})
