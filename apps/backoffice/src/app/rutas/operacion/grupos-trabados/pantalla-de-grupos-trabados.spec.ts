import type { HttpTestingController } from '@angular/common/http/testing'
import { describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { boton, configurar, esperar, montar, texto } from '../../publicidad/publicidad.apoyo'
import { PantallaDeGruposTrabados } from './pantalla-de-grupos-trabados'

const GRUPO = 'b5000000-0000-4000-8000-000000000001'
const dinero = (monto: string) => ({ monto, moneda: 'BOB' })
const atraso = (p = {}) => ({ expedienteId: 'e-1', codigo: 'EXP-1', estado: 'NOTIFICADO', situacion: 'FIRME', diasDeAtraso: 36, monto: dinero('300.00'), frenaLaEntrega: true, ...p })
const pagina = (p = {}) => ({ items: [{ grupoId: GRUPO, desde: '2026-11-01T12:00:00Z', atrasos: [atraso()] }], pagina: 1, limite: 20, total: 1, accionesHabilitadas: false, ...p })
const previa = (p = {}) => ({
  masaARepartir: dinero('200.00'), totalADevolver: dinero('400.00'), totalACobrar: dinero('200.00'), diferencia: dinero('0.00'), alcanza: true, alcanzaConLoQueHay: false,
  liquidaciones: [
    { participanteId: 'p-1', aportado: dinero('100.00'), recibido: dinero('300.00'), aDevolver: dinero('0.00'), aCobrarle: dinero('200.00') },
    { participanteId: 'p-2', aportado: dinero('400.00'), recibido: dinero('0.00'), aDevolver: dinero('400.00'), aCobrarle: dinero('0.00') },
  ],
  ...p,
})

/** CU-66 y CU-67 · solo mirar: la situación en palabras, sin botones que no funcionan (doble del gateway, regla 65). */
describe('PantallaDeGruposTrabados', () => {
  let http: HttpTestingController
  const lista = () => http.expectOne((r) => r.url.endsWith('/garantia/grupos-trabados'))
  const cifras = () => http.expectOne((r) => r.url.endsWith(`/garantia/grupos/${GRUPO}/disolucion/vista-previa`))

  it('muestra días, situación y a quién frena; avisa que las acciones están apagadas y no ofrece reemplazar ni disolver', async () => {
    http = configurar(['PARTICIPANTES_LEER'])
    const f = await montar(PantallaDeGruposTrabados)
    const pedido = lista()
    expect(pedido.request.params.get('limite')).toBe('20')
    pedido.flush(pagina())
    await esperar(f)
    expect(texto(f)).toContain('36 días de atraso')
    expect(texto(f)).toContain('Firme')
    expect(texto(f)).toContain('Frena la entrega de otra persona')
    expect(texto(f)).toContain('Por ahora solo se puede mirar')
    expect(f.nativeElement.querySelectorAll('button').length, 'sin acciones ni cifras para quien no puede').toBe(0)
    expect(f.nativeElement.querySelector('a')).toBeNull()
    http.verify()
  })

  it.each([
    ['30.00', 'Hay más plata'],
    ['-0.01', 'Hay menos plata'],
  ])('si el libro no coincide (%s) lo dice con su cifra; si coincide, no aparece', async (diferencia, aviso) => {
    http = configurar(['PARTICIPANTES_LEER', 'BILLETERA_VER_TERCEROS'])
    const f = await montar(PantallaDeGruposTrabados)
    lista().flush(pagina())
    await esperar(f)
    boton(f.nativeElement, 'Ver cuánto recibiría cada uno')!.click()
    await esperar(f)
    cifras().flush({ ...previa(), diferencia: dinero(diferencia) })
    await esperar(f)
    expect(texto(f)).toContain(aviso)
    expect(texto(f)).toContain('No coincide con el libro')
  })

  it('la vista previa se pide recién al abrirla y distingue a quien recibiría de quien debería', async () => {
    http = configurar(['PARTICIPANTES_LEER', 'BILLETERA_VER_TERCEROS', 'INCUMPLIMIENTO_RESOLVER'])
    const f = await montar(PantallaDeGruposTrabados)
    lista().flush(pagina())
    await esperar(f)
    expect(f.nativeElement.querySelector('a')!.getAttribute('href')).toBe('/cumplimiento/descargos/e-1')
    http.expectNone((r) => r.url.includes('vista-previa'))
    boton(f.nativeElement, 'Ver cuánto recibiría cada uno')!.click()
    await esperar(f)
    cifras().flush(previa())
    await esperar(f)
    expect(texto(f)).toContain('primero hay que cobrarles a quienes ya recibieron de más')
    const filas = [...f.nativeElement.querySelectorAll('ap-vista-previa-de-disolucion li')].map((l) => (l as HTMLElement).textContent)
    expect(texto(f)).not.toContain('No coincide con el libro')
    expect(filas[0]).toContain('Debería')
    expect(filas[1]).toContain('Recibiría')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('límite · si nadie aportó todavía, lo dice en lugar de mostrar ceros o un error', async () => {
    http = configurar(['PARTICIPANTES_LEER', 'BILLETERA_VER_TERCEROS'])
    const f = await montar(PantallaDeGruposTrabados)
    lista().flush(pagina())
    await esperar(f)
    boton(f.nativeElement, 'Ver cuánto recibiría cada uno')!.click()
    await esperar(f)
    const cero = { monto: '0.00', moneda: 'BOB' }
    cifras().flush({ ...previa(), masaARepartir: cero, totalADevolver: cero, totalACobrar: cero, liquidaciones: [] })
    await esperar(f)
    expect(texto(f)).toContain('Nadie aportó ni recibió nada todavía')
  })

  it('si no se pueden leer las cifras lo dice y deja reintentar; no muestra ceros', async () => {
    http = configurar(['PARTICIPANTES_LEER', 'BILLETERA_VER_TERCEROS'])
    const f = await montar(PantallaDeGruposTrabados)
    lista().flush(pagina())
    await esperar(f)
    boton(f.nativeElement, 'Ver cuánto recibiría cada uno')!.click()
    await esperar(f)
    cifras().flush({ codigo: 'AP-CU67-05', mensaje: 'x' }, { status: 503, statusText: 'x' })
    await esperar(f)
    expect(f.nativeElement.querySelector('ap-vista-previa-de-disolucion [role=alert]')).not.toBeNull()
    expect(texto(f)).not.toContain('Hay que devolver')
  })

  it('vacío: explica cuándo aparece un grupo', async () => {
    http = configurar(['PARTICIPANTES_LEER'])
    const f = await montar(PantallaDeGruposTrabados)
    lista().flush(pagina({ items: [], total: 0 }))
    await esperar(f)
    expect(texto(f)).toContain('Ningún grupo está frenado por falta de pago')
  })
})
