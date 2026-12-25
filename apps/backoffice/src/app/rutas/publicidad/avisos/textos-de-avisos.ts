import type { Aviso, Politica } from '../dominio/cu180-avisos'
import type { Tono } from '@aportaya/ui/tono/tono'

/** Los textos de los avisos comerciales al teléfono (CU-180 a CU-182), para quien no es de sistemas: sin «push», «token» ni «opt-in». */
export const textosAvisos = {
  titulo: 'Avisos al teléfono',
  proposito: 'Escribí un aviso, elegí a quién le llega y mirá qué pasó. No sale nada hasta que otra persona lo apruebe.',
  nuevo: 'Escribir un aviso',
  tituloLista: 'Avisos',
  vacio: 'Todavía no hay avisos.',
  explicacionVacio: 'Escribí el primero: lo vas a poder probar en tu teléfono antes de pedir que lo aprueben.',
  busqueda: 'Busca por nombre o por lo que dice el aviso, en los avisos cargados.',
  volver: 'Volver a los avisos',
  estados: {
    BORRADOR: 'Borrador', EN_REVISION: 'Espera aprobación', APROBADA: 'Aprobado', ENVIANDO: 'Enviando', PAUSADA: 'En pausa', ENVIADA: 'Enviado', RECHAZADA: 'Devuelto', CANCELADA: 'Cancelado',
  } satisfies Record<Aviso['estado'], string>,
  tonos: {
    BORRADOR: 'apagado', EN_REVISION: 'aviso', APROBADA: 'info', ENVIANDO: 'info', PAUSADA: 'neutro', ENVIADA: 'ok', RECHAZADA: 'error', CANCELADA: 'apagado',
  } satisfies Record<Aviso['estado'], Tono>,
  /** Qué pasa ahora y quién sigue: una línea por estado, en la ficha. */
  queSigue: {
    BORRADOR: 'Es un borrador. Probalo en tu teléfono y, cuando esté bien, pedí que lo aprueben.',
    EN_REVISION: 'Lo tiene que aprobar otra persona. Si lo cambiás, vuelve a borrador.',
    APROBADA: 'Está aprobado. Sale en la fecha elegida, fuera del horario de descanso.',
    ENVIANDO: 'Está saliendo de a poco. Si algo está mal, ponelo en pausa: lo que falta no sale.',
    PAUSADA: 'Está en pausa. Lo que ya salió no se puede traer de vuelta; lo que falta espera.',
    ENVIADA: 'Terminó de salir. Los toques se siguen contando.',
    RECHAZADA: 'Lo devolvieron. Corregilo y volvé a pedir que lo aprueben.',
    CANCELADA: 'Se canceló. Lo que faltaba no sale.',
  } satisfies Record<Aviso['estado'], string>,
  publicos: { TODOS: 'Todas las personas que aceptaron avisos', ANDROID: 'Quienes usan Android', IOS: 'Quienes usan iPhone', TOCARON_ANTES: 'Quienes ya se interesaron' } satisfies Record<Aviso['publico'], string>,
  objetivos: { INFORMAR: 'Contar una novedad', PAGAR_APORTE: 'Que paguen su aporte' } satisfies Record<Aviso['objetivo'], string>,
  errores: {
    'AP-CU180-01': 'Ese aviso no existe. Volvé a la lista.',
    'AP-CU180-02': 'Revisá el nombre, el texto, la pantalla que abre y que la fecha no haya pasado.',
    'AP-CU180-03': 'Quien escribió el aviso no lo puede aprobar. Lo tiene que revisar otra persona.',
    'AP-CU180-04': 'Para probarlo, entrá a la app con tu cuenta en tu teléfono y permití los avisos.',
    'AP-CU180-05': 'Contá por qué lo devolvés.',
    'AP-CU180-06': 'El aviso cambió mientras lo mirabas. Actualizá y volvé a probar.',
    'AP-CU181-01': 'Revisá los valores: el descanso empieza y termina a horas distintas, y el tope va de 1 a 30 avisos en 1 a 90 días.',
    'AP-CU181-03': 'Ya hay un cambio esperando aprobación. Primero hay que decidir ese: actualizá la página para verlo.',
    'AP-CU181-04': 'Lo tiene que aprobar otra persona: este cambio lo pediste vos.',
    'AP-CU181-05': 'Ese cambio ya se decidió. Actualizá la página para ver lo que rige.',
    'AP-CU181-06': 'Ese cambio ya no está. Actualizá la página para ver lo que rige.',
  } as Readonly<Record<string, string>>,
} as const

/** Las pantallas de la app que un aviso puede abrir: ninguna mueve dinero. La lista cerrada la valida el servidor. */
export const DESTINOS: readonly { valor: string; texto: string }[] = [
  { valor: '/pasanaku', texto: 'Mis pasanakus' },
  { valor: '/pasanaku/mi-estado', texto: 'Cómo voy en mis pasanakus' },
  { valor: '/pasanaku/mi-puntaje', texto: 'Mi puntaje' },
  { valor: '/notificaciones/bandeja', texto: 'Mis avisos' },
  { valor: '/conversaciones', texto: 'Mis conversaciones' },
  { valor: '/billetera/extracto', texto: 'Mis movimientos' },
  { valor: '/alianzas/tienda/mis-compras', texto: 'Mis compras' },
  { valor: '/identidad/perfil', texto: 'Mi perfil' },
  { valor: '/soporte/ayuda', texto: 'Ayuda' },
]
export const textoDeDestino = (ruta: string) => DESTINOS.find((d) => d.valor === ruta)?.texto ?? 'Otra pantalla de la app'

/** La política dicha en una frase. */
export const politicaEnPalabras = (p: Omit<Politica, 'provisoria' | 'propuesta'>) =>
  `No sale nada entre las ${p.descansoDesde} y las ${p.descansoHasta}. Cada persona recibe como máximo ${p.maximoEnvios} ${p.maximoEnvios === 1 ? 'aviso' : 'avisos'} cada ${p.ventanaDias === 1 ? 'día' : `${p.ventanaDias} días`}.`

/** ¿Esa hora («HH:mm») cae en el descanso? Puede cruzar la medianoche; al terminar en punto ya se puede. */
export const enDescanso = (hora: string, p: Pick<Politica, 'descansoDesde' | 'descansoHasta'>) =>
  p.descansoDesde < p.descansoHasta ? hora >= p.descansoDesde && hora < p.descansoHasta : hora >= p.descansoDesde || hora < p.descansoHasta

const dosCifras = (n: number) => String(n).padStart(2, '0')
/** Cada media hora del día: «00:00» … «23:30». */
export const HORAS = Array.from({ length: 48 }, (_, i) => `${dosCifras(Math.floor(i / 2))}:${i % 2 ? '30' : '00'}`)
export const comoOpciones = (valores: readonly string[]) => valores.map((v) => ({ valor: v, texto: v }))

/** Fecha y hora de La Paz (UTC-4, sin horario de verano) ↔ instante del contrato. */
export const aInstante = (dia: string, hora: string) => new Date(`${dia}T${hora}:00-04:00`).toISOString()
export function deInstante(iso: string): { dia: string; hora: string } {
  const laPaz = new Date(new Date(iso).getTime() - 4 * 3_600_000).toISOString()
  return { dia: laPaz.slice(0, 10), hora: laPaz.slice(11, 16) }
}

const conMiles = (n: number) => String(n).replace(/\B(?=(\d{3})+(?!\d))/g, '.')
export const cantidadDePersonas = (n: number) => `${conMiles(n)} ${n === 1 ? 'persona' : 'personas'}`
/** Lo que no se mide se dice; nunca se muestra como cero. */
export const valorDeMedida = (valor: number | null | undefined) => (valor === null || valor === undefined ? 'Sin medición' : conMiles(valor))

/** Los toques sobre los aceptados, con un decimal. Sin aceptados no hay porcentaje que decir. */
export function porcentajeDeToques(tocados: number | undefined, aceptados: number | undefined): string | null {
  if (tocados === undefined || !aceptados) return null
  const milesimas = Math.round((tocados * 1000) / aceptados)
  return `Es el ${Math.floor(milesimas / 10)},${milesimas % 10} % de los aceptados.`
}
