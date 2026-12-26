import type { Tono } from '@aportaya/ui/tono/tono'
import type { Anuncio, Desempeno, Imagen, Lugar, Publico } from '../dominio/cu183-anuncios'

/** Los textos de los anuncios (CU-183), para quien no es de sistemas: sin «CPM», «puja», «segmento» ni identificadores. */
export const textosAnuncios = {
  titulo: 'Anuncios',
  proposito: 'Subí una imagen, elegí dónde sale, a quién y cuánto se gasta, y mirá qué resultado tuvo. Nada sale hasta que otra persona lo apruebe.',
  nuevo: 'Armar un anuncio',
  tituloLista: 'Anuncios',
  vacio: 'Todavía no hay anuncios.',
  explicacionVacio: 'Armá el primero. Vas a necesitar una imagen: la revisa otra persona antes de poder usarla.',
  busqueda: 'Busca por nombre, anunciante o por lo que dice el anuncio, en los cargados.',
  volver: 'Volver a los anuncios',
  toqueSinCobro: 'Lo máximo por día se cumple siempre. Si alguien toca más tarde un anuncio que ya vio y lo del día se gastó, llega igual y ese toque no se cobra.',
  sinMedicion: 'Sin medición',
  sinAutor: 'No quedó registrado quién lo creó, así que no se puede aprobar ni volver a mostrar. Si está saliendo, sigue hasta su fecha. Para usarlo de nuevo, duplicalo: la copia guarda quién la arma.',
  pausaDeLaPlataforma: 'Lo puso en pausa la plataforma: quien anuncia no lo puede volver a mostrar.',
  pausaDeQuienAnuncia: 'Lo puso en pausa quien anuncia, y lo puede volver a mostrar cuando quiera. Si no tiene que salir, ponelo en pausa vos.',
  copiado: 'Copiamos lo que tenía el original. Elegí las fechas y revisá todo antes de mandarlo.',
  copiaSinImagen: 'La imagen del original no se puede volver a usar acá. Elegí otra o subí una.',
  estados: { BORRADOR: 'Borrador', EN_REVISION: 'Espera aprobación', ACTIVA: 'Saliendo', PAUSADA: 'En pausa', RECHAZADA: 'Rechazado', FINALIZADA: 'Terminado' } satisfies Record<Anuncio['estado'], string>,
  tonos: { BORRADOR: 'apagado', EN_REVISION: 'aviso', ACTIVA: 'ok', PAUSADA: 'neutro', RECHAZADA: 'error', FINALIZADA: 'apagado' } satisfies Record<Anuncio['estado'], Tono>,
  queSigue: {
    BORRADOR: 'Todavía no se mandó a revisar.',
    EN_REVISION: 'Lo tiene que aprobar otra persona. Mientras tanto no sale.',
    ACTIVA: 'Está aprobado. Sale entre las fechas elegidas, mientras le quede presupuesto del día.',
    PAUSADA: 'Está en pausa: no lo ve nadie ni gasta. Lo ya gastado no cambia.',
    RECHAZADA: 'No se aprobó. Armá uno nuevo con lo que haya que corregir.',
    FINALIZADA: 'Se gastó todo el presupuesto y no sale más.',
  } satisfies Record<Anuncio['estado'], string>,
  /** Aprobado, pero hoy no lo ve nadie: decir «Saliendo» sería mentir. */
  noSale: {
    EMPIEZA_DESPUES: { estado: 'Aprobado, todavía no empieza', sigue: 'Está aprobado. Empieza a salir en la fecha elegida.' },
    SIN_LUGAR: { estado: 'Espera lugar', sigue: 'Está aprobado, pero ese lugar ya tiene todos sus anuncios. Sale cuando termine o se pause alguno.' },
    LIMITE_DEL_MES: { estado: 'Sin saldo este mes', sigue: 'El anunciante llegó a su límite de gasto del mes. Vuelve a salir el mes que viene, si sigue dentro de sus fechas.' },
    TERMINO: { estado: 'Terminado', sigue: 'Ya pasó su último día. No sale más.' },
  } satisfies Record<NonNullable<Anuncio['noSalePor']>, { estado: string; sigue: string }>,
  revision: { PENDIENTE: 'Espera revisión', APROBADA: 'Lista para usar', RECHAZADA: 'No se aprobó' } satisfies Record<Imagen['estadoModeracion'], string>,
  tonosDeRevision: { PENDIENTE: 'aviso', APROBADA: 'ok', RECHAZADA: 'error' } satisfies Record<Imagen['estadoModeracion'], Tono>,
  cobros: { POR_MIL_VISTAS: 'Cada mil vistas', POR_TOQUE: 'Cada toque' } satisfies Record<Anuncio['cobro'], string>,
  detalleDePublico: {
    TODAS: 'Cualquier persona que use la app. Por ejemplo, para que se conozca un negocio nuevo.',
    ANDROID: 'Solo en teléfonos Android. Por ejemplo, un cargador que solo sirve para esos teléfonos.',
    IPHONE: 'Solo en iPhone. Por ejemplo, un accesorio que solo sirve para esos teléfonos.',
    COMPRO_EN_LA_TIENDA: 'Personas con al menos una compra pagada. Por ejemplo, un descuento para que vuelvan.',
    SIN_COMPRAS: 'Personas que todavía no hicieron una compra. Por ejemplo, una oferta para la primera.',
  } satisfies Record<Publico['codigo'], string>,
  ejemploDeLugar: {
    INICIO: 'Por ejemplo, una oferta para que la vea la mayoría.',
    GRUPOS: 'Por ejemplo, algo para quien ya está ahorrando en un pasanaku.',
  } satisfies Record<Lugar['codigo'], string>,
  /** El mensaje del servidor nunca llega a la pantalla (`errores.interceptor`): cada código dice acá qué revisar. */
  errores: {
    'AP-CU183-01': 'Esa imagen no se puede usar. Tiene que ser JPG o PNG, pesar hasta 2 MB y tener entre 600 y 4096 píxeles de lado.',
    'AP-CU183-03': 'Algo no cierra. Revisá las fechas, que lo máximo por día no pase del total y que el anunciante tenga página en la tienda si cobrás por toque.',
    'AP-CU183-02': 'Esa imagen todavía no está aprobada. Elegí otra o esperá la revisión.',
    'AP-CU183-04': 'Ese anuncio no existe. Volvé a la lista.',
    'AP-CU183-05': 'El anuncio cambió de estado mientras lo mirabas. Actualizá y volvé a probar.',
    'AP-CU183-06': 'Ese pedido ya se usó para otro anuncio. Volvé a apretar el botón.',
    'AP-CU183-07': 'No pudimos guardar o abrir la imagen. Probá de nuevo en unos minutos.',
    'AP-CU183-08': 'Lo puso en pausa la plataforma. Solo la plataforma lo puede volver a mostrar.',
    'AP-CU175-06': 'El paquete de ese negocio no incluye publicidad. Cambiale el paquete en Socios o elegí otro anunciante.',
    'AP-CU111-01': 'El presupuesto es mayor que lo que le queda al anunciante este mes.',
  } as Readonly<Record<string, string>>,
} as const

export const estadoEnPalabras = (a: Pick<Anuncio, 'estado' | 'noSalePor'>) => (a.noSalePor ? textosAnuncios.noSale[a.noSalePor].estado : textosAnuncios.estados[a.estado])
export const queSigueCon = (a: Pick<Anuncio, 'estado' | 'noSalePor'>) => (a.noSalePor ? textosAnuncios.noSale[a.noSalePor].sigue : textosAnuncios.queSigue[a.estado])
export const tonoDelEstado = (a: Pick<Anuncio, 'estado' | 'noSalePor'>): Tono => (!a.noSalePor ? textosAnuncios.tonos[a.estado] : a.noSalePor === 'TERMINO' ? 'apagado' : 'aviso')

const conMiles = (n: number) => String(n).replace(/\B(?=(\d{3})+(?!\d))/g, '.')
/** Cuánta gente es, o que no se sabe: nunca un cero que nadie midió. */
export const tamanoEnPalabras = (p: Pick<Publico, 'personasAproximadas'>) =>
  p.personasAproximadas ? `Unas ${conMiles(p.personasAproximadas)} personas en los últimos 30 días.` : 'Todavía no sabemos cuántas personas son.'
export const vistasEnPalabras = (d: Desempeno) => (d.medicion === 'SIN_MEDICION' ? textosAnuncios.sinMedicion : `${conMiles(d.vistas)} ${d.vistas === 1 ? 'vista' : 'vistas'}`)
/** El porcentaje viene calculado del servidor; acá solo se lo escribe como se lee. */
export const porcentajeEnPalabras = (d: Desempeno) => (d.porcentajeDeToques ? `${d.porcentajeDeToques.replace('.', ',')} %` : null)

/** El costo viene con cuatro decimales porque una vista cuesta menos de un centavo; los ceros de más no se muestran. */
export const gastoEnPalabras = (gastado: string) => gastado.replace(/(\.\d{2}\d*?)0+$/, '$1').replace('.', ',')

export type Resultado = { nombre: string; valor: string; definicion: string }
export function resultadosDe(d: Desempeno, moneda: string): Resultado[] {
  const medido = d.medicion === 'CON_DATOS'
  const porcentaje = porcentajeEnPalabras(d)
  return [
    { nombre: 'Vistas', valor: medido ? conMiles(d.vistas) : textosAnuncios.sinMedicion, definicion: 'Veces que la app lo mostró con el lugar en pantalla.' },
    { nombre: 'Personas', valor: medido ? conMiles(d.personas) : textosAnuncios.sinMedicion, definicion: 'Personas distintas que lo vieron.' },
    { nombre: 'Toques', valor: !d.admiteToques ? 'No se puede tocar' : medido ? conMiles(d.toques) : textosAnuncios.sinMedicion, definicion: d.admiteToques ? 'Cada vista cuenta un solo toque, aunque toquen varias veces.' : 'El anunciante no tiene página en la tienda a donde llevar.' },
    { nombre: 'Porcentaje de toques', valor: porcentaje ?? (d.admiteToques ? textosAnuncios.sinMedicion : 'No corresponde'), definicion: 'Toques sobre vistas.' },
    { nombre: 'Gastado', valor: `${gastoEnPalabras(d.gastado)} ${moneda}`, definicion: 'Lo que se le va a facturar por estas vistas y toques.' },
  ]
}
