import { inject } from '@angular/core'
import { GATEWAY } from './gateway'
import { SocioActivo } from './socio-activo'

export type Consulta = Readonly<Record<string, string | number | boolean | null | undefined>>

/**
 * Las URL de lectura de una vista, siempre del socio elegido. Devuelve `undefined` mientras no haya socio (el
 * `httpResource` no pide nada). Los valores vacíos, `false` o nulos no viajan; el resto va codificado. Nunca viaja un
 * dato personal en la URL (regla 90.2.2): solo identificadores, filtros de estado y fechas.
 */
export function crearUrlDelSocio(base: 'socios' | 'billeteras-de-socio' = 'socios'): (sufijo: string, consulta?: Consulta) => string | undefined {
  const gateway = inject(GATEWAY)
  const socio = inject(SocioActivo)
  return (sufijo, consulta = {}) => {
    const id = socio.elegidoId()
    if (!id) return undefined
    const q = Object.entries(consulta)
      .filter(([, v]) => v !== undefined && v !== null && v !== '' && v !== false)
      .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(String(v))}`)
      .join('&')
    return `${gateway}/${base}/${encodeURIComponent(id)}${sufijo}${q ? `?${q}` : ''}`
  }
}
