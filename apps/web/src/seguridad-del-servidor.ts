/**
 * F1.L6.M08 (SEG-002) · cabeceras de seguridad y reglas del proxy `/api` del SSR público.
 *
 * El sitio se sirve desde este Express (la imagen no tiene NGINX delante): las cabeceras tienen
 * que salir de acá. Funciones puras y sin Angular, para poder probarlas sin levantar el SSR.
 *
 * SUPUESTO a confirmar con Pablo: `script-src` lleva 'unsafe-inline' porque `withEventReplay()`
 * (app.config.ts) inyecta un script en línea; endurecerlo exige nonce por petición (`ngCspNonce`).
 */
export const CABECERAS_DE_SEGURIDAD: Readonly<Record<string, string>> = {
  'Content-Security-Policy':
    "default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'self'; base-uri 'self'; form-action 'self'; object-src 'none'; frame-ancestors 'none'",
  'Strict-Transport-Security': 'max-age=31536000; includeSubDomains',
  'X-Content-Type-Options': 'nosniff',
  'Referrer-Policy': 'strict-origin-when-cross-origin',
  'X-Frame-Options': 'DENY',
}

/** Cuánto espera el SSR al gateway antes de cortar: un gateway colgado no cuelga el sitio. */
export const PLAZO_DEL_GATEWAY_MS = 15_000

/** Lista BLANCA de cabeceras de la petición que se reenvían al gateway. Todo lo demás se descarta. */
export const CABECERAS_REENVIABLES: ReadonlySet<string> = new Set([
  'accept',
  'accept-language',
  'authorization',
  'content-type',
  'cookie',
  'idempotency-key',
  'if-none-match',
  'user-agent',
  'x-request-id',
  'traceparent',
])

/**
 * `conexion` es la IP de quien abrió la conexión con este servidor. Va SIEMPRE al final de `X-Forwarded-For`, detrás de lo
 * que traía la petición: Kong lee la lista de derecha a izquierda, saltea las redes privadas (`KONG_TRUSTED_IPS`) y se queda
 * con la primera pública, así que lo que un visitante escriba por su cuenta queda a la izquierda y no se usa. Sin esto Kong
 * ve a todos los visitantes con la IP de este servidor y comparten el tope por IP.
 */
export function cabecerasParaElGateway(entrantes: Record<string, string | string[] | undefined>, conexion?: string): Headers {
  const salida = new Headers()
  for (const [clave, valor] of Object.entries(entrantes)) {
    if (valor === undefined || !CABECERAS_REENVIABLES.has(clave.toLowerCase())) continue
    salida.set(clave, Array.isArray(valor) ? valor.join(', ') : valor)
  }
  if (conexion) {
    // Node escucha en IPv6 y nombra así a quien entra por IPv4.
    const ip = conexion.replace(/^::ffff:(?=\d+\.)/i, '')
    salida.set('x-forwarded-for', [entrantes['x-forwarded-for'] ?? [], ip].flat().join(', '))
  }
  return salida
}

/**
 * Qué guarda el navegador de un archivo del sitio. Solo lo que lleva huella en el nombre (lo que emite Angular) dura un
 * año: otro contenido es otro nombre. Lo demás —`robots.txt`, los `.md`, el ícono, las fuentes— se llama siempre igual y
 * se pregunta antes de usar: con un año, una corrección no le llegaba a quien ya había entrado. Las páginas prerenderizadas
 * también pasan por acá (`/descargar/index.html`).
 */
export function guardadoDe(ruta: string): string {
  const nombre = ruta.slice(ruta.lastIndexOf('/') + 1)
  const conHuella = /^(chunk|main|styles|polyfills|scripts)-[\w-]{8}\.(js|css)$/.test(nombre) || /\/media\/[^/]+-[\w-]{8}\.\w+$/.test(ruta)
  return conHuella ? 'public, max-age=31536000, immutable' : 'no-cache'
}
