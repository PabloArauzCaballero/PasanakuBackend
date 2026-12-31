/**
 * OpenAPI manda que una ruta literal gane a una con parametro (`/usuarios-internos/fichas-pendientes` antes que
 * `/usuarios-internos/{id}`), como hace el servicio real. El servidor simulado las prueba en el orden en que se declaran:
 * aca se ordenan, y entre rutas iguales de forma se conserva el orden del contrato.
 */
export function literalesPrimero(rutas) {
  const forma = (ruta) => ruta.split('/').map((s) => (s.includes('{') ? '1' : '0')).join('')
  return Object.fromEntries(
    Object.entries(rutas).sort(([a], [b]) => (forma(a) < forma(b) ? -1 : forma(a) > forma(b) ? 1 : 0)),
  )
}
