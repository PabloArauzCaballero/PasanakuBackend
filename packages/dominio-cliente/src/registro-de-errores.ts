/**
 * CU-189 / ADR-090 · Qué se cuenta de un error y qué no. El **mensaje** del error no sale nunca de acá: «no se encontró a
 * Ana» es un mensaje válido. Salen la clase del error, la pantalla sin identificadores y los pasos del código. El servidor
 * limpia otra vez. Puro y sin framework: la red, el reloj y el identificador al azar los pone quien lo usa.
 */
export type Superficie = 'APP_WEB' | 'BACKOFFICE' | 'SITIO'

export interface ErrorParaRegistrar {
  superficie: Superficie
  version: string
  plataforma: string
  pantalla: string
  tipo: string
  codigo?: string
  pasos: string[]
  sesionId: string
  correlacion?: string
  veces: number
}

type Contexto = Pick<ErrorParaRegistrar, 'superficie' | 'version' | 'plataforma' | 'sesionId'>

const PASOS = 8

/** `/usuarios/4821934?ci=1` → `/usuarios/:id`: solo queda lo que es una palabra de la dirección. */
export function pantallaSinDatos(ruta: string): string {
  const tramos = (ruta.split(/[?#]/, 1)[0] ?? '').split('/').filter(Boolean).slice(0, 8)
  return `/${tramos.map((t) => (t.length <= 40 && /^[a-z]+(-[a-z]+)*$/.test(t) ? t : ':id')).join('/')}`
}

/** Los pasos, como `función (archivo:línea:columna)`. La primera línea de Chromium trae el mensaje: no tiene forma de paso. */
export function pasosDe(pila: string | undefined): string[] {
  const pasos: string[] = []
  for (const linea of (pila ?? '').split('\n')) {
    // Chromium: «at fn (url:1:2)» o «at url:1:2». Firefox y Safari: «fn@url:1:2».
    const m = /^\s*at (?:(?:async )?(\S+) (?:\[as \S+\] )?\()?(\S+?):(\d+):(\d+)\)?$/.exec(linea) ?? /^([^@\s]*)@(\S+?):(\d+):(\d+)$/.exec(linea)
    if (!m) continue
    const archivo = (m[2]!.split(/[?#]/, 1)[0] ?? '').split('/').pop() ?? ''
    if (!/^[A-Za-z0-9_.-]{1,100}$/.test(archivo)) continue
    const funcion = m[1] && /^[A-Za-z0-9_$.<>[\]-]{1,80}$/.test(m[1]) ? m[1] : 'anonimo'
    pasos.push(`${funcion} (${archivo}:${m[3]}:${m[4]})`)
    if (pasos.length === PASOS) break
  }
  return pasos
}

/** «Chrome 131», «Safari 18»: el navegador y su versión mayor. La cadena completa sirve para reconocer un equipo. */
export function plataformaDe(agente: string): string {
  const m = /(Edg|OPR|Firefox)\/(\d+)/.exec(agente) ?? /(Chrome)\/(\d+)/.exec(agente) ?? /(Version)\/(\d+).*Safari/.exec(agente)
  return m ? `${m[1] === 'Version' ? 'Safari' : m[1] === 'Edg' ? 'Edge' : m[1] === 'OPR' ? 'Opera' : m[1]} ${m[2]}` : 'Otro'
}

/** La versión es la huella del código que está corriendo: `main-RLQZIIUH.js` → `RLQZIIUH`. No hace falta configurarla. */
export function versionDe(scripts: readonly string[]): string {
  for (const s of scripts) {
    const m = /\/main-([\w-]{8})\.js$/.exec(s)
    if (m) return m[1]!.replaceAll('_', '.')
  }
  return 'desarrollo'
}

/** Chromium repite el mensaje al principio de la pila, y un mensaje de varias líneas podría parecer un paso. */
function pilaSinMensaje(e: Record<string, unknown>): string | undefined {
  if (typeof e['stack'] !== 'string') return undefined
  const mensaje = typeof e['message'] === 'string' ? e['message'] : ''
  return mensaje ? e['stack'].replace(mensaje, () => '') : e['stack']
}

/** Lo que este error aporta, sin su mensaje. Entiende también el error ya traducido de la API (`codigo`, `estado`, `trazaId`). */
export function describir(error: unknown, ruta: string, contexto: Contexto): ErrorParaRegistrar {
  const e = (typeof error === 'object' && error !== null ? error : {}) as Record<string, unknown>
  const texto = (clave: string, forma: RegExp) => (typeof e[clave] === 'string' && forma.test(e[clave]) ? e[clave] : undefined)
  const codigo = texto('codigo', /^AP-[A-Z0-9-]{2,17}$/)
  const correlacion = texto('trazaId', /^[0-9a-fA-F-]{16,36}$/)
  const nombre = texto('name', /^[A-Za-z_$][A-Za-z0-9_$.<>]{0,79}$/)
  return {
    ...contexto,
    pantalla: pantallaSinDatos(ruta),
    tipo: nombre ?? (typeof e['estado'] === 'number' ? `ErrorDeApi${e['estado']}` : 'ErrorSinClase'),
    ...(codigo ? { codigo } : {}),
    pasos: pasosDe(pilaSinMensaje(e)),
    ...(correlacion ? { correlacion } : {}),
    veces: 1,
  }
}

export interface OpcionesDelRegistro {
  enviar: (e: ErrorParaRegistrar) => void
  /** Programa el próximo envío; en producción, `setTimeout`. */
  luego: (hacer: () => void, ms: number) => void
  maximoDeEnvios?: number
}

/**
 * Junta los errores iguales y los manda de a uno cada tanto. Un error en bucle es **un** envío con su cuenta; una pestaña no
 * manda más de `maximoDeEnvios` en su vida. **Nunca lanza**: si algo falla acá, el error se pierde y la pantalla sigue.
 */
export class RegistroDeErrores {
  static readonly CADA_MS = 5_000
  private readonly pendientes = new Map<string, ErrorParaRegistrar>()
  private programado = false
  private enviados = 0

  constructor(private readonly opciones: OpcionesDelRegistro) {}

  anotar(armar: () => ErrorParaRegistrar): void {
    try {
      const e = armar()
      const clave = [e.tipo, e.codigo, e.pantalla, e.pasos[0]].join('|')
      const previo = this.pendientes.get(clave)
      if (previo) {
        previo.veces = Math.min(previo.veces + 1, 1000)
        return
      }
      if (this.enviados + this.pendientes.size >= (this.opciones.maximoDeEnvios ?? 20)) return
      this.pendientes.set(clave, e)
      if (!this.programado) {
        this.programado = true
        this.opciones.luego(() => this.vaciar(), RegistroDeErrores.CADA_MS)
      }
    } catch {
      // Registrar un error no puede causar otro.
    }
  }

  private vaciar(): void {
    this.programado = false
    const lote = [...this.pendientes.values()]
    this.pendientes.clear()
    for (const e of lote) {
      this.enviados++
      try {
        this.opciones.enviar(e)
      } catch {
        // Sin red o con el servidor caído: se pierde, no se reintenta.
      }
    }
  }
}
