import type { PermisoDelSocio, PlantillaDeAcceso } from 'clientes/angular/publicidad'
import type { Plano } from '../../../nucleo/plano'

export type Permiso = Plano<PermisoDelSocio>
export type Plantilla = Plano<PlantillaDeAcceso>

/** Lo que se le da a una persona: una plantilla o permisos a medida, en todas las sucursales o en algunas. */
export type Acceso = { plantilla: Plantilla; permisos: ReadonlySet<Permiso>; todas: boolean; sucursales: ReadonlySet<string> }
/** Lo que tiene quien administra: nadie da lo que no tiene (AP-CU145-11); acá se muestra, el servidor lo exige. */
export type MiAlcance = { permisos: ReadonlySet<string>; todas: boolean; sucursales: ReadonlySet<string> }

type Fila = { permiso: Permiso; texto: string; requiere?: Permiso }
export const AREAS: readonly { area: string; filas: readonly Fila[] }[] = [
  { area: 'Productos', filas: [
    { permiso: 'PRODUCTOS_VER', texto: 'Ver los productos' },
    { permiso: 'PRODUCTOS_EDITAR', texto: 'Crear y editar productos', requiere: 'PRODUCTOS_VER' },
    { permiso: 'PRODUCTOS_PUBLICAR', texto: 'Publicar, pausar y retirar', requiere: 'PRODUCTOS_VER' },
  ] },
  { area: 'Ventas y dinero', filas: [
    { permiso: 'VENTAS_VER', texto: 'Ver las ventas' },
    { permiso: 'VENTAS_ENTREGAR', texto: 'Confirmar entregas', requiere: 'VENTAS_VER' },
    { permiso: 'BILLETERA_VER', texto: 'Ver la billetera' },
    { permiso: 'BILLETERA_RETIRAR', texto: 'Retirar dinero', requiere: 'BILLETERA_VER' },
    { permiso: 'CUENTA_BANCARIA_GESTIONAR', texto: 'Cambiar la cuenta bancaria del negocio', requiere: 'BILLETERA_VER' },
  ] },
  { area: 'Atención', filas: [
    { permiso: 'CHAT_ATENDER', texto: 'Conversar con clientes' },
    { permiso: 'RESENAS_VER', texto: 'Ver las reseñas' },
    { permiso: 'RESENAS_RESPONDER', texto: 'Responder reseñas', requiere: 'RESENAS_VER' },
    { permiso: 'SUGERENCIAS_VER', texto: 'Ver las sugerencias' },
    { permiso: 'SUGERENCIAS_GESTIONAR', texto: 'Gestionar las sugerencias', requiere: 'SUGERENCIAS_VER' },
  ] },
  { area: 'Negocio', filas: [
    { permiso: 'ANALITICA_VER', texto: 'Ver la analítica' },
    { permiso: 'PERFIL_VER', texto: 'Ver el perfil' },
    { permiso: 'PERFIL_EDITAR', texto: 'Editar el perfil', requiere: 'PERFIL_VER' },
    { permiso: 'SUCURSALES_VER', texto: 'Ver las sucursales' },
    { permiso: 'SUCURSALES_GESTIONAR', texto: 'Administrar las sucursales', requiere: 'SUCURSALES_VER' },
    { permiso: 'PUBLICIDAD_GESTIONAR', texto: 'Gestionar la publicidad' },
    { permiso: 'USUARIOS_ADMINISTRAR', texto: 'Administrar a los usuarios' },
  ] },
]
/** El dinero es de todo el negocio: solo para quien trabaja en todas las sucursales (AP-CU145-17). */
export const DE_DINERO: ReadonlySet<Permiso> = new Set<Permiso>(['BILLETERA_VER', 'BILLETERA_RETIRAR', 'CUENTA_BANCARIA_GESTIONAR'])
export const sinDinero = (p: ReadonlySet<Permiso>): ReadonlySet<Permiso> => new Set([...p].filter((x) => !DE_DINERO.has(x)))

const REQUIERE = new Map(AREAS.flatMap((a) => a.filas).flatMap((f) => (f.requiere ? [[f.permiso, f.requiere] as const] : [])))

/** Marcar «editar» marca «ver»; desmarcar «ver» desmarca lo que lo necesita: lo mismo que completa el servidor. */
export function conPermiso(actuales: ReadonlySet<Permiso>, permiso: Permiso, si: boolean): ReadonlySet<Permiso> {
  const s = new Set(actuales)
  if (si) {
    s.add(permiso)
    const previo = REQUIERE.get(permiso)
    if (previo) s.add(previo)
  } else {
    s.delete(permiso)
    for (const [p, necesita] of REQUIERE) if (necesita === permiso) s.delete(p)
  }
  return s
}

export type Falta = 'permisos' | 'sucursales'
export function faltaDe(a: Acceso): Falta | null {
  if (a.plantilla === 'A_MEDIDA' && a.permisos.size === 0) return 'permisos'
  return !a.todas && a.sucursales.size === 0 ? 'sucursales' : null
}

/** El cuerpo del contrato: los permisos solo con A_MEDIDA y las sucursales solo si no son todas. */
export function cuerpoDe(a: Acceso): { rol: Plantilla; permisos?: Permiso[]; todasLasSucursales: boolean; sucursales?: string[] } {
  return {
    rol: a.plantilla,
    todasLasSucursales: a.todas,
    ...(a.plantilla === 'A_MEDIDA' ? { permisos: [...a.permisos].sort() } : {}),
    ...(a.todas ? {} : { sucursales: [...a.sucursales].sort() }),
  }
}

export const mismoAcceso = (a: Acceso, b: Acceso): boolean => JSON.stringify(cuerpoDe(a)) === JSON.stringify(cuerpoDe(b))
