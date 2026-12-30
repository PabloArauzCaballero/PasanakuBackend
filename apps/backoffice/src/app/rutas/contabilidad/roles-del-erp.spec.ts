import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { provideHttpClient } from '@angular/common/http'
import { provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter, Router } from '@angular/router'
import { beforeEach, describe, expect, it } from 'vitest'
import { leerCatalogoDeRoles } from '../../nucleo/catalogo-de-roles.pruebas'
import { GATEWAY } from '../../nucleo/gateway'
import { Sesion } from '../../nucleo/sesion'
import { PantallaDeCompras } from './compras/pantalla-de-compras'
import { rutasContabilidad } from './contabilidad.routes'

const { roles, tokenDe } = leerCatalogoDeRoles(readFileSync(join(process.cwd(), '../../sql/60_semillas/10-roles-y-permisos.sql'), 'utf8'))

/** Qué pestañas de Compras abre cada rol SEMBRADO. Ninguno junta todos los permisos: probar con todos juntos escondía que Tesorería no entraba. */
const PESTANAS: Record<string, string[]> = {
  CONTABILIDAD: ['Proveedores', 'Órdenes de compra', 'Facturas de proveedor', 'Anulaciones', 'Por reconfirmar', 'Compras grandes'],
  TESORERIA: ['Facturas de proveedor', 'Anulaciones', 'Compras grandes'],
  FINANCE_MANAGER: ['Facturas de proveedor', 'Anulaciones', 'Compras grandes'],
  // Quien solo da la segunda firma (CU-211): las facturas que la piden y el tope.
  DIRECCION: ['Facturas de proveedor', 'Compras grandes'],
}

describe('Compras · con los permisos de cada rol sembrado', () => {
  beforeEach(() => {
    if (!Element.prototype.scrollTo) Element.prototype.scrollTo = () => {}
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([{ path: 'tablero', children: [] }, { path: 'contabilidad', children: rutasContabilidad }]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: GATEWAY, useValue: 'http://gw/api/v1' },
      ],
    })
  })

  for (const rol of [...roles].sort()) {
    const esperadas = PESTANAS[rol] ?? []
    it(`${rol}: ${esperadas.join(', ') || 'no entra'}`, async () => {
      TestBed.inject(Sesion).abrir('t', tokenDe(rol), 'OPERADOR')
      const router = TestBed.inject(Router)
      await router.navigateByUrl('/contabilidad/compras')
      expect(router.url).toBe(esperadas.length ? '/contabilidad/compras' : '/tablero')
      if (!esperadas.length) return
      const f = TestBed.createComponent(PantallaDeCompras)
      f.detectChanges()
      const vistas = Array.from((f.nativeElement as HTMLElement).querySelectorAll('[role=tab]')).map((t) => t.textContent?.trim())
      expect(vistas).toEqual(esperadas)
    })
  }
})
