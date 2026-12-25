/**
 * Nivel LÍMITE de una lista por cursor (R0-637 H2): la página del doble con `proximoCursor`, y la página siguiente
 * (la última) con un ítem nuevo de id sintético. Sirve a cualquier `{ items, proximoCursor }` del contrato.
 */
export const CURSOR_2 = 'cursor-sintetico-2'
export function paginado<I extends object, P extends { items: I[]; proximoCursor?: string | null }>(p: P, id: keyof I, nuevoId: string): { primera: P; segunda: P } {
  return { primera: { ...p, proximoCursor: CURSOR_2 }, segunda: { ...p, items: [{ ...p.items[0]!, [id]: nuevoId }], proximoCursor: null } }
}
export const verMas = (el: HTMLElement, texto: string): HTMLButtonElement | undefined => [...el.querySelectorAll('button')].find((b) => b.textContent?.includes(texto))
