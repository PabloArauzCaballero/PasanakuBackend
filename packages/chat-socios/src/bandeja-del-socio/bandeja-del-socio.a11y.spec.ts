import { afterEach, describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { boton, dialogoAbierto, elegirOpcion, estable, montar, pulsar, texto } from '../../pruebas/dom'
import type { Escenario } from '../doble/backend-doble'
import { BandejaDelSocioComponent } from './bandeja-del-socio'

/**
 * Accesibilidad de la bandeja y la conversación (regla 95.4, WCAG 2.2 AA) contra el DOBLE de L1/L2.
 * jsdom no calcula contraste: lo miden las capturas de la página de prueba en claro y oscuro.
 */
const SIN_CONTRASTE = { rules: { 'color-contrast': { enabled: false } } }

/**
 * Veinte segundos, no los cinco de vitest por omisión, para las pruebas que pasan axe (mismo patrón
 * que `packages/ui/src/catalogo/catalogo.a11y.spec.ts`). El tiempo es de axe, no del montaje: medido
 * en docs/trabajo/2026-12-06-fix-a11y-bandeja-socio/evidencia/01-medicion.txt, «30 carpetas» monta
 * en 15-25 ms y axe tarda 0,8 s sobre sus 761 nodos sin carga; con la CPU compartida (como en CI, con
 * turbo corriendo varios workspaces a la vez) axe sube a 5,1-5,5 s y en CI se midió 5,3 s. Con el
 * límite corto el gate fallaba por el cronómetro, no por una violación. Las de teclado y foco no
 * pasan axe y se quedan con el límite por omisión.
 */
const PLAZO_CON_AXE_MS = 20_000

async function sinViolaciones(raiz: Element): Promise<void> {
  expect(await axe(raiz, SIN_CONTRASTE)).toHaveNoViolations()
}

afterEach(() => document.documentElement.removeAttribute('data-theme'))

describe('BandejaDelSocioComponent · axe en claro y oscuro', () => {
  for (const tema of ['light', 'dark'] as const) {
    const casos: [string, Escenario][] = [
      ['datos', 'correcto'],
      ['vacía', 'vacia'],
      ['sin permiso', 'ventas'],
      ['error de red', 'caida'],
      ['30 carpetas', 'tope'],
    ]
    for (const [nombre, escenario] of casos) {
      it(`${tema} · bandeja ${nombre}`, async () => {
        document.documentElement.setAttribute('data-theme', tema)
        const { raiz } = await montar(BandejaDelSocioComponent, escenario)
        await sinViolaciones(raiz)
      }, PLAZO_CON_AXE_MS)
    }

    it(`${tema} · conversación abierta con los seis tipos y el selector de reacciones`, async () => {
      document.documentElement.setAttribute('data-theme', tema)
      const { raiz } = await montar(BandejaDelSocioComponent)
      await pulsar(raiz, 'Ana R.')
      await estable()
      await pulsar(raiz, 'Acciones del mensaje de las')
      await pulsar(raiz, 'Reaccionar al mensaje de las')
      await sinViolaciones(raiz)
    }, PLAZO_CON_AXE_MS)

    it(`${tema} · diálogos «Mover a…», borrar mensaje y bloquear`, async () => {
      document.documentElement.setAttribute('data-theme', tema)
      const { raiz } = await montar(BandejaDelSocioComponent)
      await pulsar(raiz, 'Mover la conversación con Ana R.')
      await sinViolaciones(raiz)
      await pulsar(dialogoAbierto(raiz)!, 'Cancelar')
      await pulsar(raiz, 'Ana R.')
      await estable()
      await pulsar(raiz, 'Acciones del mensaje de las')
      await pulsar(raiz, 'Borrar el mensaje de las')
      await sinViolaciones(raiz)
      await pulsar(dialogoAbierto(raiz)!, 'Cancelar')
      await pulsar(raiz, 'Bloquear')
      await sinViolaciones(raiz)
    }, PLAZO_CON_AXE_MS)
  }
})

describe('BandejaDelSocioComponent · teclado y foco', () => {
  it('«Mover a…» es un botón (sin arrastrar), alcanzable con Tab y con nombre que dice qué conversación mueve', async () => {
    const { raiz } = await montar(BandejaDelSocioComponent)
    const mover = boton(raiz, 'Mover la conversación con Luis M.')
    expect(mover.tabIndex).toBe(0)
    expect(raiz.querySelector('[draggable="true"]')).toBeNull()
  })

  it('el foco vuelve al botón que abrió «Mover a…» al cancelar', async () => {
    const { fixture, raiz } = await montar(BandejaDelSocioComponent)
    document.body.appendChild(raiz)
    const mover = boton(raiz, 'Mover la conversación con Luis M.')
    mover.focus()
    mover.click()
    await estable()
    expect(dialogoAbierto(raiz)).not.toBeNull()
    mover.blur() // el navegador real saca el foco del botón mientras el modal está abierto
    await pulsar(dialogoAbierto(raiz)!, 'Cancelar')
    await estable()
    expect(dialogoAbierto(raiz)).toBeNull()
    expect(document.activeElement).toBe(mover)
    fixture.destroy()
    raiz.remove()
  })

  it('tras mover una conversación fuera de la carpeta filtrada, el foco queda en el título de la lista (no en <body>)', async () => {
    const { fixture, raiz } = await montar(BandejaDelSocioComponent)
    document.body.appendChild(raiz)
    await pulsar(raiz, 'Pedidos')
    const mover = boton(raiz, 'Mover la conversación con Ana R.')
    mover.focus()
    mover.click()
    await estable()
    mover.blur() // el navegador real saca el foco del botón mientras el modal está abierto
    await elegirOpcion(raiz, 'Carpeta destino', 'Reclamos')
    await pulsar(dialogoAbierto(raiz)!, 'Mover')
    await estable()
    expect(raiz.querySelector('ap-chat-lista-de-conversaciones li')).toBeNull()
    expect(document.activeElement).toBe(raiz.querySelector('#ap-chat-titulo-lista'))
    fixture.destroy()
    raiz.remove()
  })

  it('el historial de mensajes es un registro con nombre y enfocable para desplazarlo con teclado', async () => {
    const { raiz } = await montar(BandejaDelSocioComponent)
    await pulsar(raiz, 'Carla P.')
    await estable()
    const log = raiz.querySelector('[role="log"]') as HTMLElement
    expect(log.getAttribute('aria-label')).toBe('Mensajes con Carla P.')
    expect(log.tabIndex).toBe(0)
  })

  it('cada mensaje tiene UN botón «Acciones» (aria-expanded) y recién al abrirlo aparecen Reaccionar y Borrar: el registro no anuncia acciones con cada mensaje (R0 · 11)', async () => {
    const { raiz } = await montar(BandejaDelSocioComponent)
    await pulsar(raiz, 'Ana R.')
    const log = raiz.querySelector('[role="log"]') as HTMLElement
    const disparadores = [...log.querySelectorAll('button')].filter((b) => texto(b).includes('Acciones del mensaje de las'))
    expect(disparadores.length).toBe(log.querySelectorAll('ap-chat-burbuja .acciones').length)
    expect(disparadores.length).toBeGreaterThan(0)
    expect([...log.querySelectorAll('button')].some((b) => /Reaccionar al mensaje|Borrar el mensaje/.test(texto(b)))).toBe(false)
    expect(disparadores[0]!.getAttribute('aria-expanded')).toBe('false')
    disparadores[0]!.click()
    await estable()
    expect(disparadores[0]!.getAttribute('aria-expanded')).toBe('true')
    expect(boton(raiz, 'Reaccionar al mensaje de las')).toBeTruthy()
    expect(boton(raiz, 'Borrar el mensaje de las')).toBeTruthy()
  })

  it('los botones de reacción tienen nombre propio y estado alternable (no solo un emoji)', async () => {
    const { raiz } = await montar(BandejaDelSocioComponent)
    await pulsar(raiz, 'Ana R.')
    await estable()
    await pulsar(raiz, 'Acciones del mensaje de las')
    await pulsar(raiz, 'Reaccionar al mensaje de las')
    for (const nombre of ['Me gusta', 'Me encanta', 'Me divierte', 'Me sorprende', 'Me entristece', 'Gracias']) {
      expect(boton(raiz, nombre).getAttribute('aria-pressed')).not.toBeNull()
    }
  })
})
