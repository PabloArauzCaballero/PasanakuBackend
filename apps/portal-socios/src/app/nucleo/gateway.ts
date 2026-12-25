import { InjectionToken, isDevMode } from '@angular/core'
import { validarConfiguracion, type ModoGateway } from '@aportaya/dominio-cliente/configuracion'

/** Una sola base URL: el gateway. El prefijo de la ruta enruta al servicio (mismo patrón que el backoffice). */
export const GATEWAY = new InjectionToken<string>('aportaya.gateway')

/** Constante para las pruebas que esperan el gateway configurado. */
export const GW = 'http://gw/api/v1'

/**
 * La URL sale de `<meta name="aportaya-gateway">` (NGINX la inyecta en producción). Si falta o es inválida, vacío:
 * nunca `localhost` por omisión, que en el navegador de un socio sería su propia máquina.
 */
export function gatewayPorDefecto(): string {
  if (typeof document === 'undefined') return ''
  const cruda = document.querySelector('meta[name="aportaya-gateway"]')?.getAttribute('content') ?? null
  const modo: ModoGateway = isDevMode() ? 'desarrollo' : 'produccion'
  const r = validarConfiguracion(cruda, { modo, origenPropio: location.origin, hostsPermitidos: [] })
  return r.valida ? r.url : ''
}
