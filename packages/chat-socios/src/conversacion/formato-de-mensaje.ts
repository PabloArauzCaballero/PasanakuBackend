import type { Mensaje, Ubicacion } from '../dominio/modelo'
import { REACCIONES } from '../dominio/modelo'

/** «0:14», «4:59»: duración de un mensaje de voz. */
export function duracion(ms: number | undefined): string {
  const total = Math.max(0, Math.round((ms ?? 0) / 1000))
  return `${Math.floor(total / 60)}:${String(total % 60).padStart(2, '0')}`
}

/** Duración dicha en palabras para el lector de pantalla («14 segundos», «1 minuto y 5 segundos»). */
export function duracionEnPalabras(ms: number | undefined): string {
  const total = Math.max(0, Math.round((ms ?? 0) / 1000))
  const min = Math.floor(total / 60)
  const seg = total % 60
  const s = seg === 1 ? '1 segundo' : `${seg} segundos`
  if (min === 0) return s
  const m = min === 1 ? '1 minuto' : `${min} minutos`
  return seg === 0 ? m : `${m} y ${s}`
}

/**
 * Enlace al mapa para una ubicación compartida: D10 dice «se abre en Google/Apple Maps». Se usa el enlace
 * universal de Google Maps (`/maps/search/?api=1`), que abre la app si está instalada y la web si no, en
 * cualquier sistema. Las coordenadas viajan como texto decimal (contrato `Ubicacion`): se validan como número
 * antes de armar la URL y van codificadas, nunca se interpolan crudas.
 */
export function enlaceAMapa(u: Ubicacion | undefined): string | null {
  if (!u) return null
  const lat = Number(u.latitud)
  const lon = Number(u.longitud)
  if (!Number.isFinite(lat) || !Number.isFinite(lon) || Math.abs(lat) > 90 || Math.abs(lon) > 180) return null
  return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(`${lat},${lon}`)}`
}

/** Estado de entrega de un mensaje propio, siempre en texto (nunca solo un tilde de color). */
export function estadoDeEntrega(m: Mensaje): string | null {
  if (!m.esMio || m.estado !== 'VISIBLE') return null
  if (m.visto) return 'Visto'
  if (m.entregado) return 'Entregado'
  return 'Enviado'
}

/** Lo que reemplaza al contenido cuando ya no se muestra (CU-157): solo que existió. */
export function textoDeAusente(m: Mensaje): string | null {
  switch (m.estado) {
    case 'BORRADO_PARA_TODOS':
      return m.esMio ? 'Borraste este mensaje' : 'Este mensaje fue borrado'
    case 'RETIRADO':
      return 'Mensaje retirado por moderación'
    case 'PURGADO':
      return 'Mensaje vencido: su contenido ya no se guarda'
    case 'EN_REVISION':
      return 'Mensaje en revisión'
    default:
      return null
  }
}

/** Reacciones visibles con su texto accesible («Me gusta: 1, tuya»). */
export function reaccionesDe(m: Mensaje): { simbolo: string; cantidad: number; mia: boolean; texto: string }[] {
  return m.reacciones
    .filter((r) => r.cantidad > 0)
    .map((r) => {
      const def = REACCIONES.find((x) => x.valor === r.reaccion)
      const nombre = def?.nombre ?? 'Reacción'
      return { simbolo: def?.simbolo ?? '•', cantidad: r.cantidad, mia: r.mia, texto: `${nombre}: ${r.cantidad}${r.mia ? ', tuya' : ''}` }
    })
}
