import { expect, type Locator, type Page } from '@playwright/test'
import path from 'node:path'

/**
 * Apoyo de las pruebas de accesibilidad WCAG 2.2 AA (H12.S1.M4). axe-core se inyecta directo: `@axe-core/playwright` no
 * está en el lockfile y `axe-core` ya es dependencia del repo (sin dependencia nueva).
 *
 * El árbol de accesibilidad de Chromium (`locator.ariaSnapshot()`) es el DOBLE DECLARADO del lector de pantalla (regla 65):
 * demuestra el nombre y el rol que el navegador expone a un lector, NO lo que TalkBack/VoiceOver anuncian en un teléfono.
 */
const AXE = path.resolve(__dirname, '../../../../node_modules/axe-core/axe.min.js')

/** Etiquetas de reglas WCAG 2.x A/AA (incluye 2.2 AA que axe 4.10 conoce). */
const ETIQUETAS = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice']

/** Espera a que terminen las animaciones y transiciones: axe mide el contraste con el color calculado en ese instante. */
async function esperarAnimaciones(page: Page): Promise<void> {
  await page.evaluate(() => Promise.all(document.getAnimations().map((a) => a.finished.catch(() => undefined))))
}

export async function violacionesGraves(page: Page): Promise<string[]> {
  await esperarAnimaciones(page)
  await page.addScriptTag({ path: AXE })
  return page.evaluate(async (tags) => {
    // @ts-expect-error inyectado por addScriptTag
    const res = await window.axe.run(document, { runOnly: { type: 'tag', values: tags }, resultTypes: ['violations'] })
    return (res.violations as { id: string; impact: string; nodes: { target: string[] }[] }[])
      .filter((v) => v.impact === 'serious' || v.impact === 'critical')
      .map((v) => `${v.id} (${v.impact}) en ${v.nodes.map((n) => n.target.join(' ')).slice(0, 3).join(' | ')}`)
  }, ETIQUETAS)
}

export async function sinViolacionesGraves(page: Page, donde: string): Promise<void> {
  const graves = await violacionesGraves(page)
  expect(graves, `${donde}: ${graves.join('\n')}`).toEqual([])
}

export interface FocoActual {
  nombre: string
  rol: string
  visible: boolean
  enDialogo: boolean
}

/** El elemento con foco, su nombre accesible aproximado y si el indicador de foco se ve (outline o sombra, vía :focus-visible). */
export async function foco(page: Page): Promise<FocoActual> {
  return page.evaluate(() => {
    const el = document.activeElement as HTMLElement | null
    if (!el || el === document.body) return { nombre: '', rol: '', visible: false, enDialogo: false }
    // El indicador puede vivir en el propio control (outline) o en la caja que lo envuelve (`:focus-within` + sombra, como el campo).
    const indicador = (n: Element) => {
      const e = getComputedStyle(n)
      return (e.outlineStyle !== 'none' && parseFloat(e.outlineWidth) > 0) || (e.boxShadow !== 'none' && e.boxShadow !== '')
    }
    let visible = false
    for (let n: Element | null = el, i = 0; n && i < 4 && !visible; n = n.parentElement, i++) {
      if (n.matches(':focus-within') && indicador(n)) visible = el.matches(':focus-visible')
    }
    const etiquetaPor = el.getAttribute('aria-labelledby')?.split(' ').map((i) => document.getElementById(i)?.textContent ?? '').join(' ')
    const nombre = (el.getAttribute('aria-label') ?? etiquetaPor ?? (el as HTMLInputElement).labels?.[0]?.textContent ?? el.textContent ?? '').replace(/\s+/g, ' ').trim()
    return { nombre, rol: el.getAttribute('role') ?? el.tagName.toLowerCase(), visible, enDialogo: !!el.closest('dialog, [role="dialog"]') }
  })
}

/** Tab (o Shift+Tab) hasta que el foco cumpla la condición; cada paso exige indicador de foco visible. Devuelve los pasos recorridos. */
export async function tabularHasta(page: Page, cumple: (f: FocoActual) => boolean, opciones: { atras?: boolean; tope?: number } = {}): Promise<FocoActual[]> {
  const pasos: FocoActual[] = []
  for (let i = 0; i < (opciones.tope ?? 80); i++) {
    await page.keyboard.press(opciones.atras ? 'Shift+Tab' : 'Tab')
    const f = await foco(page)
    pasos.push(f)
    if (cumple(f)) {
      expect(f.visible, `foco sin indicador visible en «${f.nombre}» (${f.rol})`).toBe(true)
      return pasos
    }
  }
  throw new Error(`el foco no llegó a la condición en ${opciones.tope ?? 80} pasos; recorrió: ${pasos.map((p) => p.nombre || p.rol).join(' → ')}`)
}

/** Árbol de accesibilidad de la región (doble del lector de pantalla). */
export async function arbol(region: Locator): Promise<string> {
  return region.ariaSnapshot()
}
