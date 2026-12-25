/**
 * La pestaña que quedó abierta durante un despliegue. Sus archivos llevan la huella de la versión anterior y el
 * servidor ya no los tiene: abrir una sección falla al bajar su código. No es un error de la persona ni se arregla
 * reintentando; se arregla recargando, que trae el `index.html` nuevo.
 *
 * Se recarga **una** vez por destino cada `ENTRE_RECARGAS_MS`: si después de recargar vuelve a fallar, la causa es otra
 * (sin conexión, un despliegue incompleto) y una página que se recarga sola sin fin es peor que el error a la vista.
 */
export const ENTRE_RECARGAS_MS = 60_000
const CLAVE = 'aportaya.recarga-por-version'

/** Cómo dice cada navegador que no pudo bajar un módulo: Chromium, Firefox y Safari, en ese orden. */
const NO_SE_PUDO_BAJAR = [/Failed to fetch dynamically imported module/i, /error loading dynamically imported module/i, /Importing a module script failed/i]

export function esCodigoQueYaNoEsta(error: unknown): boolean {
  const mensaje = error instanceof Error ? error.message : typeof error === 'string' ? error : ''
  return NO_SE_PUDO_BAJAR.some((r) => r.test(mensaje))
}

type Almacen = Pick<Storage, 'getItem' | 'setItem'>

/**
 * Va a `destino` recargando la página, salvo que ya lo haya hecho hace poco. Devuelve si recargó. Sin almacén (modo
 * privado, almacenamiento bloqueado) no recarga: no habría cómo saber si es la segunda vez.
 */
export function recargarPorVersionNueva(destino: string, almacen: Almacen | undefined, ahora: number, ir: (url: string) => void): boolean {
  try {
    if (!almacen) return false
    const [cuando, donde] = (almacen.getItem(CLAVE) ?? '').split('|', 2)
    if (donde === destino && ahora - Number(cuando) < ENTRE_RECARGAS_MS) return false
    almacen.setItem(CLAVE, `${ahora}|${destino}`)
  } catch {
    return false
  }
  ir(destino)
  return true
}
