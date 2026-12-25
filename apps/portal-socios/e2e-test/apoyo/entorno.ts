/**
 * Las variables del E2E contra TEST. Solo se leen del entorno; el mensaje de error nombra la variable que falta y
 * NUNCA imprime un valor (la clave y la semilla TOTP son secretos, y el correo es de una cuenta de prueba).
 */
export function requerido(nombre: 'PORTAL_API_TEST' | 'PORTAL_TEST_CORREO' | 'PORTAL_TEST_CLAVE' | 'PORTAL_TEST_TOTP_SEMILLA'): string {
  const valor = process.env[nombre]?.trim()
  if (!valor) throw new Error(`Falta la variable de entorno ${nombre} (ver despliegue/TEST.md, «E2E del portal del socio»).`)
  return valor
}
