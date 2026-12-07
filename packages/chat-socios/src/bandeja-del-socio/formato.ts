import type { Mensaje } from '../dominio/modelo'

/** Largo máximo del nombre de una carpeta (contrato `EntradaCarpeta.nombre`, 1–40). */
export const LARGO_DE_CARPETA = 40

/**
 * Lo que la bandeja muestra como vista previa del último mensaje. Nunca el contenido de un
 * borrado o retirado: solo que existió (CU-157).
 */
export function vistaPrevia(m: Mensaje | undefined): string {
  if (!m) return 'Sin mensajes todavía'
  if (m.estado === 'BORRADO_PARA_TODOS') return 'Mensaje borrado'
  if (m.estado === 'RETIRADO') return 'Mensaje retirado por moderación'
  if (m.estado === 'PURGADO') return 'Mensaje vencido: su contenido ya no se guarda'
  const propio = m.esMio ? 'Vos: ' : ''
  switch (m.tipo) {
    case 'IMAGEN':
      return `${propio}Foto${m.texto ? ` · ${m.texto}` : ''}`
    case 'AUDIO':
      return `${propio}Mensaje de voz`
    case 'UBICACION':
      return `${propio}Ubicación${m.ubicacion?.etiqueta ? ` · ${m.ubicacion.etiqueta}` : ''}`
    case 'SISTEMA':
      return m.texto ?? 'Aviso del sistema'
    default:
      return `${propio}${m.texto ?? ''}`
  }
}

const HORA = new Intl.DateTimeFormat('es-BO', { hour: '2-digit', minute: '2-digit', timeZone: 'America/La_Paz' })
const DIA = new Intl.DateTimeFormat('es-BO', { day: 'numeric', month: 'short', timeZone: 'America/La_Paz' })
const DIA_CLAVE = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/La_Paz' })

/** Hora si es de hoy (en La Paz); si no, día y mes. `ahora` inyectable para probar sin reloj. */
export function cuando(iso: string | undefined, ahora: Date = new Date()): string {
  if (!iso) return ''
  const fecha = new Date(iso)
  if (Number.isNaN(fecha.getTime())) return ''
  return DIA_CLAVE.format(fecha) === DIA_CLAVE.format(ahora) ? HORA.format(fecha) : DIA.format(fecha)
}

/** Texto accesible del contador de no leídos: el número nunca va solo ni solo con color (regla 95.4.6). */
export function textoDeNoLeidos(n: number): string {
  return n === 1 ? '1 mensaje sin leer' : `${n} mensajes sin leer`
}
