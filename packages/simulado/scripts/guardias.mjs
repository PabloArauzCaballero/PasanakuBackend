/**
 * Guardias de contrato del servidor simulado (dec11 lote8).
 *
 * El simulado responde con ejemplos del OpenAPI y por eso aceptaba cualquier cuerpo: la app móvil mandó durante
 * semanas el código de 6 dígitos en `factorMfa` de `POST /billetera/retiros` y NUNCA lo notó, porque el simulado decía
 * 201. `nucleo-financiero` exige la EVIDENCIA firmada por `identidad` (un JWT). Estas guardias rechazan, con el código
 * de error real del servicio, lo que el servicio real rechazaría. Las lee `servidor-mock.mjs` antes del mock y las usa
 * la prueba `pruebas/guardia-del-retiro.spec.ts`.
 *
 * Los códigos son los de `nucleo-financiero.yaml`: AP-CU11-02 MFA_REQUERIDO · AP-CU11-07 MFA_INVALIDO.
 */

const JWT = /^[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]*$/

/** @param {string} codigo @param {string} mensaje */
const rechazo = (codigo, mensaje) => ({
  estado: 422,
  cuerpo: { codigo, mensaje, trazaId: 'simulado-guardia' },
})

/**
 * @param {string} metodo
 * @param {string} ruta ruta sin query
 * @param {unknown} cuerpo el JSON del pedido, o `undefined` si no hay
 * @returns {{ estado: number, cuerpo: Record<string, string> } | null} el rechazo, o `null` si el pedido pasa
 */
export function guardiaDeEvidencia(metodo, ruta, cuerpo) {
  if (!['POST', 'PUT', 'PATCH'].includes(metodo.toUpperCase())) return null
  if (cuerpo === null || typeof cuerpo !== 'object') return null
  const c = /** @type {Record<string, unknown>} */ (cuerpo)

  if (/\/billetera\/retiros$/.test(ruta)) {
    // El campo del código crudo. Deprecado en el contrato; con él el servicio real rechaza porque no es un JWT.
    if (typeof c.factorMfa === 'string' && c.evidenciaMfa === undefined) {
      return rechazo(
        'AP-CU11-07',
        'factorMfa no es una evidencia: el segundo factor se manda como evidenciaMfa, el JWT que firma identidad al verificar el desafío del retiro.',
      )
    }
    if (c.evidenciaMfa === undefined) {
      return rechazo('AP-CU11-02', 'Falta la evidencia del segundo factor (evidenciaMfa).')
    }
  }

  // Cualquier evidencia, en cualquier ruta: es un JWT de tres partes, nunca un código de 6 dígitos.
  if (c.evidenciaMfa !== undefined && !(typeof c.evidenciaMfa === 'string' && JWT.test(c.evidenciaMfa))) {
    return rechazo('AP-CU11-07', 'evidenciaMfa tiene que ser el JWT que devuelve la verificación del desafío, no un código.')
  }
  return null
}
