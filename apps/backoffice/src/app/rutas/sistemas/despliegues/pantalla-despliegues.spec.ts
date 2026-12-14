import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { probarVistaDePuerto } from '../compartido/pruebas.apoyo'
import { PUERTO_DESPLIEGUES, type Despliegue, type DespliguesEInterruptores } from '../dominio/puertos'
import { PantallaDespliegues } from './pantalla-despliegues'

const DATOS: DespliguesEInterruptores = {
  despliegues: [
    { id: 'd-1', servicio: 'aportes', version: 'abc1234', desplegadoEl: '12 dic 2026', desplegadoPor: 'auto', estado: 'exitoso', terminadoIso: '2026-12-12T15:00:00Z' },
    { id: 'd-2', servicio: 'grupos', version: 'abc1235', desplegadoEl: '11 dic 2026', desplegadoPor: 'auto', estado: 'fallido', terminadoIso: '2026-12-11T15:00:00Z' },
  ],
  // A demo source may still bring switches: the screen must not draw them as if they worked.
  interruptores: [{ id: 'i-1', nombre: 'Habilitar retiros extraordinarios', tocaDinero: true, activo: false }],
  ventana: { desdeIso: '2026-11-12T16:00:00Z', hastaIso: '2026-12-12T16:00:00Z' },
}

async function montar(datos: DespliguesEInterruptores = DATOS) {
  TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), { provide: PUERTO_DESPLIEGUES, useValue: { obtener: () => Promise.resolve(datos) } }] })
  const fixture = TestBed.createComponent(PantallaDespliegues)
  fixture.detectChanges()
  await fixture.whenStable()
  fixture.detectChanges()
  return fixture.nativeElement as HTMLElement
}

describe('PantallaDespliegues · L6 sin interruptores simulados y con historial', () => {
  it('no dibuja interruptores ni el diálogo de doble confirmación: dice que no están disponibles', async () => {
    const el = await montar()
    expect(el.querySelector('ap-interruptor')).toBeNull()
    expect(el.querySelector('.pedir-cambio')).toBeNull()
    expect(el.textContent).toContain('Los interruptores no están disponibles')
  })

  it('con ventana dibuja el historial: una línea por servicio, leyenda con forma y tabla con los mismos números', async () => {
    const el = await montar()
    expect(el.querySelector('ap-historial-de-despliegues h2')?.textContent).toContain('Historial de')
    expect(el.querySelectorAll('ap-linea-de-tiempo-de-despliegues .marca')).toHaveLength(2)
    expect(el.querySelector('ap-linea-de-tiempo-de-despliegues .marca.fallido')).not.toBeNull()
    const filas = Array.from(el.querySelectorAll('ap-historial-de-despliegues tbody tr')).map((tr) => Array.from(tr.children).map((c) => c.textContent?.trim()).join(' '))
    expect(filas).toEqual(['aportes 1 1 0 0 1', 'grupos 1 0 1 0 1'])
  })

  it('sin ventana (fuente sin instantes) no inventa un historial', async () => {
    const el = await montar({ ...DATOS, ventana: undefined })
    expect(el.querySelector('ap-historial-de-despliegues section')).toBeNull()
  })
})

describe('PantallaDespliegues · listado de despliegues en los tres niveles (contra un doble del puerto)', () => {
  probarVistaDePuerto<Despliegue>({
    componente: PantallaDespliegues,
    puerto: PUERTO_DESPLIEGUES,
    respuesta: (despliegues) => ({ despliegues, interruptores: [] }),
    filas: (n) => Array.from({ length: n }, (_, i) => ({ id: `d-${i + 1}`, servicio: i % 2 ? 'aportes' : 'entregas', version: `1.${i}.0`, desplegadoEl: '2026-10-25', desplegadoPor: i === 11 ? 'María Ríos' : 'ci', estado: i % 5 === 0 ? 'fallido' : 'exitoso' })),
    textoVacio: 'No hay despliegues ni interruptores registrados.',
    busqueda: { termino: 'maria', esperadas: 1 },
    filtro: { etiqueta: 'Estado', valor: 'fallido', esperadas: 5 },
  })
})
