import { describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { boton, configurar, esperar, GW, montar } from '../publicidad.apoyo'
import { denuncia } from './chat.apoyo'
import { PantallaDeDenunciasDelChat } from './pantalla-de-denuncias-del-chat'

const LISTA = `${GW}/conversaciones/denuncias`

describe('PantallaDeDenunciasDelChat · accesibilidad', () => {
  it('sin violaciones con la lista cargada', async () => {
    const http = configurar(['CONVERSACIONES_MODERAR'])
    const f = await montar(PantallaDeDenunciasDelChat)
    http.expectOne((r) => r.url === LISTA).flush({ elementos: [denuncia(1)] })
    await esperar(f)
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('sin violaciones con la lista vacía y con el error', async () => {
    const http = configurar(['CONVERSACIONES_MODERAR'])
    const f = await montar(PantallaDeDenunciasDelChat)
    http.expectOne((r) => r.url === LISTA).flush({ elementos: [] })
    await esperar(f)
    expect(await axe(f.nativeElement)).toHaveNoViolations()
    f.destroy()
    const g = await montar(PantallaDeDenunciasDelChat)
    http.expectOne((r) => r.url === LISTA).flush({ mensaje: 'x' }, { status: 500, statusText: 'x' })
    await esperar(g)
    expect(await axe(g.nativeElement)).toHaveNoViolations()
  })

  it('sin violaciones con la ficha abierta, y la acción de la fila tiene nombre accesible', async () => {
    const http = configurar(['CONVERSACIONES_MODERAR'])
    const f = await montar(PantallaDeDenunciasDelChat)
    http.expectOne((r) => r.url === LISTA).flush({ elementos: [denuncia(1)] })
    await esperar(f)
    const revisar = boton(f.nativeElement, /Revisar la denuncia por spam/i)!
    expect(revisar.getAttribute('aria-label')).toBe('Revisar la denuncia por spam')
    revisar.click()
    await esperar(f)
    const ficha = document.querySelector('ap-ficha-de-denuncia dialog')!
    expect(ficha.getAttribute('aria-labelledby')).toBeTruthy()
    expect(await axe(document.querySelector('ap-ficha-de-denuncia') as HTMLElement)).toHaveNoViolations()
  })

  it('sin violaciones con el diálogo de resolución abierto: el motivo tiene etiqueta', async () => {
    const http = configurar(['CONVERSACIONES_MODERAR'])
    const f = await montar(PantallaDeDenunciasDelChat)
    http.expectOne((r) => r.url === LISTA).flush({ elementos: [denuncia(1)] })
    await esperar(f)
    boton(f.nativeElement, /Revisar la denuncia por spam/i)!.click()
    await esperar(f)
    boton(document.querySelector('ap-ficha-de-denuncia')!, 'Procedente: retirar el mensaje')!.click()
    await esperar(f)
    const dialogo = document.querySelector('ap-dialogo-de-resolucion') as HTMLElement
    const area = dialogo.querySelector('textarea')!
    expect(dialogo.querySelector(`label[for="${area.id}"]`)?.textContent).toContain('Motivo de tu decisión')
    expect(await axe(dialogo)).toHaveNoViolations()
  })
})
