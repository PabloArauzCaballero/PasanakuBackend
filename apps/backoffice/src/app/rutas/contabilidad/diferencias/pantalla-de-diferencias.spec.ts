import { HttpTestingController } from '@angular/common/http/testing'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { Sesion } from '../../../nucleo/sesion'
import { configurarListado, esperar, GW, textoDe } from '../listado/listado.apoyo'
import { pasosPosibles, type CasoContable } from '../dominio/cu230-diferencias'
import { PantallaDeDiferencias } from './pantalla-de-diferencias'

/** CU-230 contra `HttpTestingController` (doble declarado, regla 65), con datos sintéticos y la forma del contrato. */
const CONTROL = `${GW}/contabilidad/control-diario`
const CASOS = `${GW}/contabilidad/casos?limite=10&soloSinCerrar=true`
const YO = 'eeeeeeee-0000-4000-8000-000000000001'
const OTRA = 'eeeeeeee-0000-4000-8000-000000000002'

const caso = (p: Partial<CasoContable> = {}): CasoContable =>
  ({
    casoId: 'caso-1',
    comparacion: 'MASA',
    clave: 'PERSONAS',
    moneda: 'BOB',
    diferenciaAlAbrir: '-10.00',
    estado: 'ABIERTO',
    abiertoEn: '2026-12-25T08:50:00Z',
    pasos: [{ paso: 'ABIERTO', ocurridoEn: '2026-12-25T08:50:00Z' }],
    ...p,
  }) as CasoContable

const explicado = (por: string) =>
  caso({
    estado: 'EXPLICADO',
    explicadoPor: por,
    pasos: [
      { paso: 'ABIERTO', ocurridoEn: '2026-12-25T08:50:00Z' },
      { paso: 'EXPLICADO', hechoPor: por, nota: 'Falto el asiento de una recarga.', ocurridoEn: '2026-12-25T13:00:00Z' },
    ],
  } as Partial<CasoContable>)

const control = (p: object = {}) => ({
  control: {
    corridoEn: '2026-12-25T08:50:00Z',
    comparaciones: 2,
    distintas: 1,
    sinDato: 1,
    resultados: [
      { comparacion: 'MASA', clave: 'PERSONAS', moneda: 'BOB', segunLibro: '90.00', segunOrigen: '100.00', resultado: 'DISTINTO', confirmada: false },
      { comparacion: 'CUSTODIA', clave: 'BANCO', moneda: 'BOB', segunLibro: '500.00', resultado: 'SIN_DATO', confirmada: false },
    ],
    ...p,
  },
})

const boton = (texto: string) => Array.from(document.querySelectorAll('button')).find((b) => b.textContent?.includes(texto)) as HTMLButtonElement

describe('PantallaDeDiferencias · CU-230', () => {
  let http: HttpTestingController
  let f: ComponentFixture<PantallaDeDiferencias>

  beforeEach(() => {
    http = configurarListado([])
    TestBed.inject(Sesion).abrir('t', ['CONTABILIDAD', 'AUDITORIA_LEER', 'CONTABILIDAD_CASOS_EXPLICAR', 'CONTABILIDAD_CASOS_RESOLVER'], 'CONTABILIDAD', YO)
  })

  async function montar(respuesta: object, casos: CasoContable[]) {
    f = TestBed.createComponent(PantallaDeDiferencias)
    document.body.appendChild(f.nativeElement)
    f.detectChanges()
    await esperar(f)
    http.expectOne(CONTROL).flush(respuesta)
    http.expectOne(CASOS).flush({ items: casos })
    await esperar(f)
    await esperar(f)
  }

  async function abrirElCaso() {
    boton('Ver el caso').click()
    await esperar(f)
  }

  async function escribir(texto: string) {
    const area = document.querySelector('textarea')!
    area.value = texto
    area.dispatchEvent(new Event('input'))
    await esperar(f)
  }

  it('dice qué difiere y qué quedó sin comparar, con palabras, y sin violaciones de accesibilidad', async () => {
    await montar(control(), [caso()])
    const texto = textoDe(f)
    expect(texto).toContain('Hay 1 diferencia.')
    expect(texto).toContain('1 comparación quedó sin dato')
    expect(texto).toContain('Se confirma en la próxima corrida')
    expect(texto).toContain('Falta la conciliación')
    expect(texto).not.toContain('coincide.')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('todo igual lo dice; si nunca corrió no afirma que coincide', async () => {
    await montar(control({ distintas: 0, sinDato: 0, resultados: [] }), [])
    expect(textoDe(f)).toContain('Todo lo que se pudo comparar coincide.')
    expect(textoDe(f)).toContain('No hay casos.')
    f.destroy()
    await montar({}, [])
    expect(textoDe(f)).toContain('El control todavía no corrió')
    expect(textoDe(f)).not.toContain('coincide.')
  })

  it('error al leer el control: lo dice y se puede reintentar, sin tapar los casos', async () => {
    f = TestBed.createComponent(PantallaDeDiferencias)
    f.detectChanges()
    await esperar(f)
    http.expectOne(CONTROL).flush({ mensaje: 'interno', trazaId: 'tz-1' }, { status: 500, statusText: 'x' })
    http.expectOne(CASOS).flush({ items: [caso()] })
    await esperar(f)
    await esperar(f)
    expect(textoDe(f)).toContain('No se pudo cargar el último control.')
    expect(textoDe(f)).not.toContain('interno')
    expect(textoDe(f)).toContain('Saldo de las personas')
    ;(f.nativeElement.querySelector('ap-estado-de-error button') as HTMLButtonElement).click()
    http.expectOne(CONTROL).flush(control())
  })

  it('explica un caso: exige texto, no manda dos veces y recarga la lista', async () => {
    await montar(control(), [caso()])
    await abrirElCaso()
    boton('Guardar la explicación').click()
    await esperar(f)
    expect(document.body.textContent).toContain('Escribí al menos 10 letras.')
    http.expectNone(`${GW}/contabilidad/casos/caso-1/explicacion`)

    await escribir('Falto el asiento de una recarga.')
    boton('Guardar la explicación').click()
    boton('Guardar la explicación').click()
    const pedido = http.expectOne(`${GW}/contabilidad/casos/caso-1/explicacion`)
    expect(pedido.request.body).toEqual({ explicacion: 'Falto el asiento de una recarga.' })
    pedido.flush(null, { status: 204, statusText: 'x' })
    await esperar(f)
    http.expectOne(CASOS).flush({ items: [explicado(YO)] })
    await esperar(f)
    await esperar(f)
    expect(textoDe(f)).toContain('Ahora la revisa otra persona.')
    expect(textoDe(f)).toContain('Falta cerrar')
  })

  it('un rechazo del servidor se explica y no borra lo escrito', async () => {
    await montar(control(), [caso()])
    await abrirElCaso()
    await escribir('Falto el asiento de una recarga.')
    boton('Guardar la explicación').click()
    http.expectOne(`${GW}/contabilidad/casos/caso-1/explicacion`).flush({ codigo: 'AP-CU230-02', mensaje: 'x' }, { status: 409, statusText: 'x' })
    await esperar(f)
    expect(document.body.textContent).toContain('Este caso ya cambió.')
    expect(document.querySelector('textarea')!.value).toBe('Falto el asiento de una recarga.')
  })

  it('otra persona cierra, o devuelve con un motivo', async () => {
    await montar(control(), [explicado(OTRA)])
    await abrirElCaso()
    expect(document.body.textContent).toContain('Falto el asiento de una recarga.')
    boton('Cerrar el caso').click()
    http.expectOne(`${GW}/contabilidad/casos/caso-1/cierre`).flush({ codigo: 'AP-CU230-04', mensaje: 'x' }, { status: 422, statusText: 'x' })
    await esperar(f)
    expect(document.body.textContent).toContain('El último control todavía no da igual.')

    const devolver = Array.from(document.querySelectorAll('input[type=radio]')).at(1) as HTMLInputElement
    devolver.click()
    devolver.dispatchEvent(new Event('change'))
    await esperar(f)
    await escribir('Falta decir cuál asiento.')
    boton('Devolver la explicación').click()
    expect(http.expectOne(`${GW}/contabilidad/casos/caso-1/devolucion`).request.body).toEqual({ motivo: 'Falta decir cuál asiento.' })
  })

  it('a quien lo explicó no le ofrece cerrarlo y le dice por qué', async () => {
    await montar(control(), [explicado(YO)])
    await abrirElCaso()
    expect(document.body.textContent).toContain('lo tiene que revisar otra persona')
    expect(document.querySelector('input[type=radio]')).toBeNull()
  })

  it('los pasos según quién mira', () => {
    const quien = (sujeto: string, ...permisos: string[]) => ({ sujeto, puede: (p: string) => permisos.includes(p) })
    expect(pasosPosibles(caso(), quien(YO, 'CONTABILIDAD_CASOS_EXPLICAR')).pasos).toEqual(['explicar'])
    expect(pasosPosibles(caso(), quien(YO, 'AUDITORIA_LEER')).motivo).toBe('sinPermiso')
    expect(pasosPosibles(explicado(OTRA), quien(YO, 'CONTABILIDAD_CASOS_EXPLICAR')).motivo).toBe('sinPermiso')
    expect(pasosPosibles(explicado(OTRA), quien(YO, 'CONTABILIDAD_CASOS_RESOLVER')).pasos).toEqual(['cerrar', 'devolver'])
    expect(pasosPosibles(caso({ estado: 'CERRADO' } as Partial<CasoContable>), quien(YO, 'CONTABILIDAD_CASOS_RESOLVER')).motivo).toBe('cerrado')
  })
})
