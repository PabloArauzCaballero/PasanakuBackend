import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { PUERTO_SERVICIOS, type EstadoServicio } from '../dominio/puertos'
import type { FilaDeServicio } from '../dominio/salud-de-servicios'
import { PUERTO_FICHA_DE_SERVICIO, type Ficha } from '../dominio/ficha-de-servicio'
import { PantallaServicios } from './pantalla-servicios'
import { probarVistaDePuerto } from '../compartido/pruebas.apoyo'

const SERVICIO: EstadoServicio = {
  id: 's-1',
  nombre: 'nucleo-financiero',
  estado: 'operativo',
  disponibilidad30d: '99.95%',
  presupuestoErrorRestante: '68%',
  ultimaInterrupcion: '2026-07-02',
}

function montar(obtener: () => Promise<EstadoServicio[]>, ficha: (id: string) => Promise<Ficha> = () => new Promise(() => {})) {
  TestBed.configureTestingModule({
    providers: [provideZonelessChangeDetection(), { provide: PUERTO_SERVICIOS, useValue: { obtener } }, { provide: PUERTO_FICHA_DE_SERVICIO, useValue: { obtener: ficha } }],
  })
  return TestBed.createComponent(PantallaServicios)
}

describe('PantallaServicios · los cuatro estados', () => {
  it('cargando: se ve el estado de carga antes de que resuelva la promesa', () => {
    const fixture = montar(() => new Promise(() => {}))
    fixture.detectChanges()
    expect(fixture.nativeElement.querySelector('[role="status"]')).toBeTruthy()
  })

  it('datos: pinta la tabla con las filas que trae el puerto', async () => {
    const fixture = montar(() => Promise.resolve([SERVICIO]))
    fixture.detectChanges()
    await fixture.whenStable()
    fixture.detectChanges()
    expect(fixture.nativeElement.textContent).toContain('nucleo-financiero')
  })

  it('vacío: sin servicios, muestra el mensaje de vacío del dominio (nunca la tabla)', async () => {
    const fixture = montar(() => Promise.resolve([]))
    fixture.detectChanges()
    await fixture.whenStable()
    fixture.detectChanges()
    expect(fixture.nativeElement.textContent).toContain('Todavía no hay servicios reportando estado.')
  })

  it('sin fuente: lo dice en un estado neutro, nunca con datos de ejemplo', async () => {
    const fixture = montar(() => Promise.reject({ tipo: 'fuente-no-disponible', mensaje: 'Ningún servicio publica todavía «Estado de servicios».' }))
    fixture.detectChanges()
    await fixture.whenStable()
    fixture.detectChanges()
    expect(fixture.nativeElement.querySelector('ap-estado-vacio')?.textContent).toContain('Ningún servicio publica todavía')
    expect(fixture.nativeElement.textContent).not.toContain('99.95')
  })
})

const KYC: FilaDeServicio = { ...SERVICIO, id: 'kyc', nombre: 'kyc', presupuestoErrorRestante: '-500 %', sloIncumplido: true }

async function conDatos(filas: EstadoServicio[], ficha?: (id: string) => Promise<Ficha>) {
  const fixture = montar(() => Promise.resolve(filas), ficha)
  fixture.detectChanges()
  await fixture.whenStable()
  fixture.detectChanges()
  return fixture
}

describe('PantallaServicios · L7: estado combinado y ficha del servicio', () => {
  it('correcto: operativo con presupuesto negativo dice «Operativo · SLO incumplido» y lo cuenta en las cifras', async () => {
    const el: HTMLElement = (await conDatos([KYC, SERVICIO])).nativeElement
    const chips = [...el.querySelectorAll('ap-chip-estado')].map((c) => c.textContent?.trim())
    expect(chips).toContain('Operativo · SLO incumplido')
    expect(chips).toContain('Operativo')
    expect(el.querySelector('[aria-label="Resumen de servicios"]')?.textContent).toContain('SLO incumplido')
  })

  it('límite: una fila sin veredicto (otra fuente) sigue diciendo solo «Operativo», aunque el texto del presupuesto sea negativo', async () => {
    const el: HTMLElement = (await conDatos([{ ...SERVICIO, presupuestoErrorRestante: '-500 %' }])).nativeElement
    expect([...el.querySelectorAll('ap-chip-estado')].map((c) => c.textContent?.trim())).not.toContain('Operativo · SLO incumplido')
  })

  it('el nombre es un botón con nombre accesible que abre la ficha de ese servicio', async () => {
    const pedidos: string[] = []
    const ficha = { id: 'kyc', icono: 'escudo', proposito: 'Sintético', lenguaje: 'Java 21', stack: [], identidad: [], contrato: [], salud: [], incidentes: [] } satisfies Ficha
    const fixture = await conDatos([KYC], (id) => (pedidos.push(id), Promise.resolve(ficha)))
    const boton = fixture.nativeElement.querySelector('button[aria-label="Ver la ficha de kyc"]') as HTMLButtonElement
    expect(boton).toBeTruthy()
    boton.click()
    fixture.detectChanges()
    await fixture.whenStable()
    expect(pedidos).toEqual(['kyc'])
    expect(fixture.nativeElement.querySelector('ap-cajon-lateral h2')?.textContent).toContain('Ficha de kyc')
  })
})

const ESTADOS: EstadoServicio['estado'][] = ['operativo', 'degradado', 'caido']

describe('PantallaServicios · listado del kit en los tres niveles (contra un doble del puerto)', () => {
  probarVistaDePuerto<EstadoServicio>({
    componente: PantallaServicios,
    puerto: PUERTO_SERVICIOS,
    filas: (n) => Array.from({ length: n }, (_, i) => ({ ...SERVICIO, id: `s-${i + 1}`, nombre: i === 3 ? 'pasarela-qr' : `servicio-${i + 1}`, estado: ESTADOS[i % 3]! })),
    textoVacio: 'Todavía no hay servicios reportando estado.',
    busqueda: { termino: 'pasarela', esperadas: 1 },
    filtro: { etiqueta: 'Estado', valor: 'caido', esperadas: 8 },
  })
})
