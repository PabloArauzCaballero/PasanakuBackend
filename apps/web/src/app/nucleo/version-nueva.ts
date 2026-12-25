import { type NavigationError, withNavigationErrorHandler } from '@angular/router'
import { esCodigoQueYaNoEsta, recargarPorVersionNueva } from '@aportaya/dominio-cliente/version-nueva'

/** Abrir una sección después de un despliegue recarga la página en esa sección. Ver `version-nueva.ts` de dominio-cliente. */
export function alFallarLaNavegacion(e: NavigationError, ventana: Window | undefined = typeof window === 'undefined' ? undefined : window): void {
  if (!ventana || !esCodigoQueYaNoEsta(e.error)) return
  recargarPorVersionNueva(e.url, almacenDe(ventana), Date.now(), (url) => ventana.location.assign(url))
}

/** Leer `sessionStorage` puede lanzar por sí solo cuando el navegador bloquea el almacenamiento. */
function almacenDe(ventana: Window): Storage | undefined {
  try {
    return ventana.sessionStorage
  } catch {
    return undefined
  }
}

export const conRecargaPorVersionNueva = () => withNavigationErrorHandler((e) => alFallarLaNavegacion(e))
