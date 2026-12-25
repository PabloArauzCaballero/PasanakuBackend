import type { OpcionDeRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import type { ListaDeUsuariosDelSocio } from 'clientes/angular/publicidad'
import type { Plano } from '../../../nucleo/plano'
import type { MiSocio } from '../../../nucleo/socio-activo'
import type { Acceso, MiAlcance, Plantilla } from './permisos'

export type Usuario = Plano<ListaDeUsuariosDelSocio>['items'][number]

export const NOMBRE_DE_PLANTILLA: Readonly<Record<Plantilla, string>> = { ADMIN: 'Administración', VENTAS: 'Ventas', ATENCION: 'Atención', A_MEDIDA: 'A medida' }

/** Qué puede hacer cada plantilla, dicho en el mismo lugar donde se elige (D14, CU-145). */
const ALCANCE: Readonly<Record<Plantilla, string>> = {
  ADMIN: 'Todo: productos, ventas, billetera, retiros, perfil y usuarios.',
  VENTAS: 'Productos, importación, ventas y billetera. No retira ni administra usuarios.',
  ATENCION: 'Conversaciones, reseñas, sugerencias y analítica. No ve productos ni dinero, ni confirma entregas.',
  A_MEDIDA: 'Elegís una por una las acciones que puede hacer.',
}
export const OPCIONES_DE_PLANTILLA: OpcionDeRadio[] = (['ADMIN', 'VENTAS', 'ATENCION', 'A_MEDIDA'] as const).map((r) => ({ valor: r, texto: NOMBRE_DE_PLANTILLA[r], detalle: ALCANCE[r] }))

export const plantillaDe = (u: Usuario): Plantilla => u.plantilla ?? u.rol

/** En qué está el acceso, con palabras. Que identidad no conteste no es «sin acceso». */
export type EstadoDeAcceso = NonNullable<Usuario['acceso']>['estado']
export const TEXTO_DE_ACCESO: Readonly<Record<EstadoDeAcceso, { texto: string; tono: 'ok' | 'info' | 'aviso' | 'apagado' | 'neutro' }>> = {
  ACTIVO: { texto: 'Con acceso', tono: 'ok' },
  INVITACION_PENDIENTE: { texto: 'Invitación enviada', tono: 'info' },
  INVITACION_VENCIDA: { texto: 'Invitación vencida', tono: 'aviso' },
  SIN_ACCESO: { texto: 'Sin acceso', tono: 'apagado' },
  SIN_DATO: { texto: 'No pudimos consultarlo', tono: 'neutro' },
}
export const accesoDe = (u: Usuario): EstadoDeAcceso => (u.estado === 'REVOCADO' ? 'SIN_ACCESO' : (u.acceso?.estado ?? 'SIN_DATO'))
export const porAbrir = (u: Usuario): boolean => ['INVITACION_PENDIENTE', 'INVITACION_VENCIDA'].includes(accesoDe(u))

/**
 * ¿Es la única persona ADMIN que puede entrar? Entonces ni revocarla ni bajarla: el negocio no puede quedarse sin
 * administración (AP-CU145-04). Quien todavía no abrió su invitación no cuenta. Se explica antes; el servidor lo exige igual.
 */
export function esUltimoAdmin(u: Usuario, todos: readonly Usuario[]): boolean {
  const entra = (x: Usuario) => plantillaDe(x) === 'ADMIN' && x.estado === 'ACTIVO' && !porAbrir(x)
  return entra(u) && todos.filter(entra).length === 1
}

export function alcanceDe(s: MiSocio | null): MiAlcance {
  return { permisos: new Set(s?.permisos ?? []), todas: s?.todasLasSucursales ?? true, sucursales: new Set(s?.sucursales ?? []) }
}

/** ¿Puede más que yo? Entonces no lo administro (AP-CU145-11). Sin el dato de los permisos, decide el servidor. */
export function puedeMas(u: Usuario, yo: MiAlcance): boolean {
  if (!yo.permisos.size || !u.permisos) return false
  return u.permisos.some((p) => !yo.permisos.has(p)) || (!yo.todas && (u.todasLasSucursales !== false || !!u.sucursales?.some((s) => !yo.sucursales.has(s))))
}

export const accesoDelUsuario = (u: Usuario): Acceso => ({ plantilla: plantillaDe(u), permisos: new Set(u.permisos ?? []), todas: u.todasLasSucursales ?? true, sucursales: new Set(u.sucursales ?? []) })
