import type { CambioDeProveedor } from 'clientes/angular/notificaciones/model/cambioDeProveedor'
import type { OperacionDeProveedor } from 'clientes/angular/notificaciones/model/operacionDeProveedor'
import type { ClaveValor } from '@aportaya/ui/seccion-clave-valor/seccion-clave-valor'
import type { Tono } from '@aportaya/ui/tono/tono'
import { formatearMonto } from '@aportaya/ui/monto/formatear'
import type { Proveedor } from '../../dominio/puertos'

/** E6 · Lo que la pantalla dice de un proveedor, en palabras. Puro: sin red y sin inventar un número que nadie midió. */
export type AccionDeProveedor = 'ENCENDER' | 'APAGAR' | 'PRIORIDAD'
export type ProveedorConOperacion = Proveedor & { operacion?: OperacionDeProveedor }

export const SIN_MEDICION = 'Sin medición'
const CANAL: Readonly<Record<string, string>> = { CORREO: 'correo', SMS: 'SMS', WHATSAPP: 'WhatsApp', PUSH: 'avisos en el teléfono', LLAMADA_VOZ: 'llamadas de voz', IN_APP: 'la bandeja de la app' }
const ADAPTADOR: Readonly<Record<string, { nombre: string; explica: string }>> = {
  BANDEJA_INTERNA: { nombre: 'Bandeja de la app', explica: 'Es nuestra propia bandeja: no depende de ningún tercero.' },
  SIMULADO: { nombre: 'Simulador', explica: 'En este entorno no manda nada: los mensajes figuran como enviados, pero nadie los recibe.' },
  GMAIL_API: { nombre: 'Gmail', explica: 'Manda de verdad, por la cuenta de Gmail configurada en el servidor.' },
  FCM: { nombre: 'Firebase (Google)', explica: 'Manda de verdad, por Firebase.' },
  APNS: { nombre: 'Apple', explica: 'Manda de verdad, por el servicio de avisos de Apple.' },
  SIN_CONECTAR: { nombre: 'Sin conectar', explica: 'Este entorno no tiene conectada su integración: no lleva ningún mensaje.' },
}

const enPalabras = (canales: readonly string[]) => canales.map((c) => CANAL[c] ?? c).join(', ')
/** «97.50» → «97,5 %». Texto decimal del contrato: se recorta, no se redondea. */
export const porcentaje = (v: string) => `${v.replace(/\.?0+$/, '').replace('.', ',')} %`

export const adaptadorDe = (p: ProveedorConOperacion): string => (p.operacion ? (ADAPTADOR[p.operacion.adaptador]?.nombre ?? p.operacion.adaptador) : SIN_MEDICION)

/**
 * El estado que vale es el que enruta (`operacion.encendido`): la columna `activo` de la base no manda para Gmail. Por eso, sin la
 * operación, el de mensajería no se sabe; el de los demás es el de su servicio.
 */
export function estadoDe(p: ProveedorConOperacion): string {
  if (p.operacion) return p.operacion.encendido ? 'Encendido' : 'Apagado'
  if (p.mensajeria || p.activo === undefined) return SIN_MEDICION
  return p.activo === 'Activo' ? 'Encendido' : 'Apagado'
}

/** La salud nace en 100 sin haber mandado nada, y con el simulador siempre sube: ninguna de las dos mide a un tercero. */
export function saludDe(p: ProveedorConOperacion): string {
  if (!p.mensajeria || !p.operacion?.adaptadorReal || p.operacion.envios === 0) return SIN_MEDICION
  return porcentaje(p.mensajeria.salud)
}
export function tonoDeSalud(p: ProveedorConOperacion): Tono {
  if (saludDe(p) === SIN_MEDICION) return 'neutro'
  const salud = Number(p.mensajeria?.salud)
  return salud >= 90 ? 'ok' : salud >= 70 ? 'aviso' : 'error'
}
export const latenciaDe = (p: ProveedorConOperacion): string => {
  const ms = p.operacion?.latenciaP95Ms
  return ms === null || ms === undefined ? SIN_MEDICION : ms < 1000 ? `${ms} ms` : `${String(Math.round(ms / 100) / 10).replace('.', ',')} s`
}
export const errorDe = (p: ProveedorConOperacion): string => (p.operacion?.errorPorcentaje ? porcentaje(p.operacion.errorPorcentaje) : SIN_MEDICION)

const miles = (n: number) => String(n).replace(/\B(?=(\d{3})+$)/g, '.')
export function enviosDe(p: ProveedorConOperacion): string {
  const o = p.operacion
  if (!o) return SIN_MEDICION
  if (o.envios === 0) return 'Ninguno'
  return o.fallidos ? `${miles(o.envios)} (${miles(o.fallidos)} no ${o.fallidos === 1 ? 'salió' : 'salieron'})` : miles(o.envios)
}
/**
 * Por moneda, sin sumarlas nunca (regla 91.1.2). Es el precio cargado por mensaje, no una factura: siempre se dice «estimado».
 * Cero quiere decir que nadie cargó el precio (es el valor de fábrica de la columna), así que no se muestra como gratis.
 */
export function costoDe(p: ProveedorConOperacion): string {
  const o = p.operacion
  const costos = (o?.costos ?? []).filter((c) => /[1-9]/.test(c.monto))
  if (!o || !costos.length) return SIN_MEDICION
  const monto = costos.map((c) => formatearMonto({ monto: centavos(c.monto), moneda: c.moneda })).join(' y ')
  return `${monto} (${o.adaptadorReal ? 'estimado' : 'estimado: no se cobró'})`
}
/** El contrato trae 4 decimales y la moneda se lee con 2: se redondea medio hacia arriba sobre el texto, sin pasar por float. */
export function centavos(monto: string): string {
  const [entero, dec = ''] = monto.split('.') as [string, string?]
  const d = dec.padEnd(4, '0')
  const total = BigInt(entero + d.slice(0, 2)) + (d[2]! >= '5' ? 1n : 0n)
  const s = total.toString().padStart(3, '0')
  return `${s.slice(0, -2)}.${s.slice(-2)}`
}

/** Qué se puede pedir sobre este proveedor. Los de dinero, nada: `mensajeria` no viene y la pantalla es de solo lectura. */
export function accionesDe(p: ProveedorConOperacion): AccionDeProveedor[] {
  if (!p.mensajeria || !p.operacion || p.operacion.encendidoPor === 'FIJO') return []
  if (p.operacion.encendidoPor === 'ENTORNO') return ['PRIORIDAD']
  if (!p.operacion.encendido && !p.operacion.sePuedeEncender) return ['PRIORIDAD']
  return [p.operacion.encendido ? 'APAGAR' : 'ENCENDER', 'PRIORIDAD']
}
export function porQueNoSeCambia(p: ProveedorConOperacion): string | null {
  if (!p.mensajeria) return 'Los proveedores de dinero son de solo lectura: encenderlos o apagarlos desde acá es una decisión pendiente.'
  if (!p.operacion) return 'No pudimos saber cómo está trabajando este proveedor, así que no se ofrece cambiarlo. Actualizá en un momento.'
  if (p.operacion.encendidoPor === 'FIJO') return 'La bandeja de la app está siempre encendida: es donde queda guardado todo aviso.'
  if (p.operacion.encendidoPor === 'ENTORNO') return 'Se enciende o se apaga con la configuración del servidor. Desde acá solo se cambia su prioridad.'
  if (!p.operacion.encendido && !p.operacion.sePuedeEncender) return 'No se puede encender: en este entorno no tiene una conexión real, y sus mensajes figurarían como enviados sin salir.'
  return null
}

export const NOMBRE_DE_ACCION: Readonly<Record<AccionDeProveedor, string>> = { ENCENDER: 'Encender', APAGAR: 'Apagar', PRIORIDAD: 'Cambiar prioridad' }

/** Lo que provoca el cambio: lo lee quien lo pide y quien lo aprueba. */
export function consecuenciaDe(accion: AccionDeProveedor, p: ProveedorConOperacion, todos: readonly ProveedorConOperacion[]): string {
  if (accion === 'PRIORIDAD') return 'El número más bajo se prueba primero.'
  if (accion === 'ENCENDER') {
    return p.operacion?.adaptadorReal
      ? `Va a empezar a llevar mensajes de verdad por ${enPalabras(p.mensajeria?.canales ?? [])}.`
      : `En este entorno usa el simulador: los mensajes por ${enPalabras(p.mensajeria?.canales ?? [])} van a figurar como enviados sin que nadie los reciba.`
  }
  const cubiertos = new Set(todos.filter((o) => o.id !== p.id && o.operacion?.encendido).flatMap((o) => o.mensajeria?.canales ?? []))
  const solos = (p.mensajeria?.canales ?? []).filter((c) => !cubiertos.has(c))
  return solos.length ? `Nadie más lleva ${enPalabras(solos)}: esos avisos no van a salir hasta que se encienda otro.` : `Sus mensajes van a salir por otro proveedor del mismo canal.`
}
/** Lo mismo para quien lo pide, que además tiene que saber que todavía no se aplica. */
export const efectoDe = (...a: Parameters<typeof consecuenciaDe>): string => `${consecuenciaDe(...a)} No cambia nada hasta que otra persona lo apruebe.`

export function resumenDeCambio(c: CambioDeProveedor): string {
  if (c.accion === 'PRIORIDAD') return `Pasar la prioridad de ${c.proveedorNombre} de ${c.prioridadAnterior} a ${c.prioridadNueva}`
  return `${NOMBRE_DE_ACCION[c.accion]} ${c.proveedorNombre}`
}

/** Las secciones de la ficha. */
export function comoResponde(p: ProveedorConOperacion): ClaveValor[] {
  return [
    { etiqueta: 'Salud', valor: saludDe(p) },
    { etiqueta: 'Tarda (24 horas)', valor: latenciaDe(p) },
    { etiqueta: 'Llamadas que fallan (24 horas)', valor: errorDe(p) },
    { etiqueta: 'Mensajes (30 días)', valor: enviosDe(p) },
    { etiqueta: 'Costo (30 días)', valor: costoDe(p) },
  ]
}
export function comoTrabaja(p: ProveedorConOperacion): ClaveValor[] {
  const adaptador = p.operacion ? ADAPTADOR[p.operacion.adaptador] : undefined
  return [
    { etiqueta: 'Estado', valor: estadoDe(p) },
    { etiqueta: 'Prioridad', valor: p.prioridad ?? SIN_MEDICION },
    ...(p.mensajeria ? [{ etiqueta: 'Lleva', valor: enPalabras(p.mensajeria.canales) }] : []),
    { etiqueta: 'Conexión en uso', valor: adaptador ? `${adaptador.nombre}. ${adaptador.explica}` : `${SIN_MEDICION}: el servicio dueño todavía no informa qué conexión usa.` },
  ]
}

/** Solo https, o la propia máquina: un enlace que viene de la configuración no abre cualquier cosa. */
export const enlaceSeguro = (url: string | null | undefined): string | null => (url && /^(https:\/\/|http:\/\/(localhost|127\.0\.0\.1)(:|\/|$))/.test(url) ? url : null)
