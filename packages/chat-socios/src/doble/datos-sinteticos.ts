import type { Carpeta, Conversacion, Mensaje } from '../dominio/modelo'

/**
 * DATOS SINTÉTICOS (regla 97.6): nombres, textos e identificadores inventados y deterministas para
 * el doble de L1/L2. Ninguno es de una persona real. No se usan fuera de pruebas y de la página de
 * prueba del paquete.
 */
export const SOCIO_SINTETICO = '00000000-0000-4000-8000-00000000500c'

export const uuid = (prefijo: string, n: number): string => `${prefijo.padStart(8, '0').slice(0, 8)}-0000-4000-8000-${String(n).padStart(12, '0')}`

const ahora = Date.UTC(2026, 11, 5, 14, 30)
const hace = (minutos: number): string => new Date(ahora - minutos * 60_000).toISOString()

export function carpetasSinteticas(cantidad = 3): Carpeta[] {
  const nombres = ['Pedidos', 'Reclamos', 'Mayoristas']
  return Array.from({ length: cantidad }, (_, i) => ({
    carpetaId: uuid('ca', i + 1),
    nombre: nombres[i] ?? `Carpeta ${i + 1}`,
    orden: i,
    noLeidas: i === 0 ? 2 : i === 1 ? 1 : 0,
  }))
}

function mensaje(conversacionId: string, secuencia: number, parcial: Partial<Mensaje>): Mensaje {
  return {
    mensajeId: uuid('ee', Number(conversacionId.slice(-2)) * 100 + secuencia),
    conversacionId,
    secuencia,
    version: secuencia,
    lado: 'CLIENTE',
    esMio: false,
    tipo: 'TEXTO',
    estado: 'VISIBLE',
    reacciones: [],
    enviadoEn: hace(60 - secuencia * 5),
    ...parcial,
  }
}

export function mensajesSinteticos(conversacionId: string): Mensaje[] {
  return [
    mensaje(conversacionId, 1, { texto: 'Hola, ¿tienen el aporte semanal disponible para grupos de 10?' }),
    mensaje(conversacionId, 2, { lado: 'SOCIO', esMio: true, texto: 'Hola. Sí, desde esta semana. ¿Para cuántas personas sería?', entregado: true, visto: true, reacciones: [{ reaccion: 'ME_GUSTA', cantidad: 1, mia: false }] }),
    mensaje(conversacionId, 3, { tipo: 'IMAGEN', texto: 'Así es el local', adjunto: { adjuntoId: uuid('ad', 1), tipoDetectado: 'image/png', bytes: 2048, ancho: 320, alto: 200, estado: 'ADJUNTO' } }),
    mensaje(conversacionId, 4, { tipo: 'AUDIO', adjunto: { adjuntoId: uuid('ad', 2), tipoDetectado: 'audio/ogg', bytes: 4096, duracionMs: 14_000, estado: 'ADJUNTO' } }),
    mensaje(conversacionId, 5, { tipo: 'UBICACION', ubicacion: { latitud: '-16.50000', longitud: '-68.15000', etiqueta: 'Puerta principal' } }),
    mensaje(conversacionId, 6, { lado: 'SOCIO', esMio: true, estado: 'BORRADO_PARA_TODOS', tipo: 'TEXTO' }),
    mensaje(conversacionId, 7, { texto: 'Perfecto, paso mañana a las 10.', reacciones: [{ reaccion: 'GRACIAS', cantidad: 1, mia: true }] }),
  ]
}

export function conversacionesSinteticas(cantidad = 4): Conversacion[] {
  const clientes = ['Ana R.', 'Luis M.', 'Carla P.', 'Jorge T.', 'Rosa V.']
  return Array.from({ length: cantidad }, (_, i) => {
    const conversacionId = uuid('c0', i + 1)
    const mensajes = mensajesSinteticos(conversacionId)
    const ultimo = mensajes[mensajes.length - 1] as Mensaje
    return {
      conversacionId,
      socioId: SOCIO_SINTETICO,
      nombreSocio: 'Tienda de ejemplo',
      nombreCliente: clientes[i % clientes.length] as string,
      miLado: 'SOCIO',
      estado: 'ACTIVA',
      bloqueadaPorMi: false,
      bloqueadaPorElOtroLado: false,
      silencio: { silencio: 'NINGUNO', vistoDesactivado: false },
      carpetaId: i === 0 ? uuid('ca', 1) : i === 1 ? uuid('ca', 2) : undefined,
      ultimaSecuencia: ultimo.secuencia,
      ultimaVersion: ultimo.version,
      noLeidos: i === 0 ? 2 : i === 1 ? 1 : 0,
      ultimoMensaje: ultimo,
      ultimoMensajeEn: hace(i * 47),
      creadaEn: hace(600 + i),
    } satisfies Conversacion
  })
}
