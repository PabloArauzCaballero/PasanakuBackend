import type { Plano } from './plano'
import type { PermisoDelSocio, PlantillaDeAcceso, RolDelSocio } from 'clientes/angular/publicidad'

export type Rol = Plano<RolDelSocio>
export type Permiso = Plano<PermisoDelSocio>
export type Plantilla = Plano<PlantillaDeAcceso>

export type Vista = 'analitica' | 'productos' | 'importar' | 'ventas' | 'billetera' | 'retirar' | 'resenas' | 'sugerencias' | 'perfil' | 'usuarios' | 'chats' | 'sucursales'

/**
 * El permiso que abre cada vista (CU-145): lo da el servidor en `listarMisSocios`, no el nombre del rol, porque un acceso
 * a medida puede tener cualquier combinación. **Oculta por comodidad**: el servidor rechaza igual (403
 * `ROL_INSUFICIENTE`) y la guarda de cada ruta repite este mapa; ninguno de los dos es la barrera (regla 95.6.1).
 */
export const PERMISO_DE: Readonly<Record<Vista, Permiso>> = {
  analitica: 'ANALITICA_VER',
  productos: 'PRODUCTOS_VER',
  importar: 'PRODUCTOS_EDITAR',
  ventas: 'VENTAS_VER',
  billetera: 'BILLETERA_VER',
  retirar: 'BILLETERA_RETIRAR',
  resenas: 'RESENAS_VER',
  sugerencias: 'SUGERENCIAS_VER',
  perfil: 'PERFIL_VER',
  usuarios: 'USUARIOS_ADMINISTRAR',
  chats: 'CHAT_ATENDER',
  sucursales: 'SUCURSALES_VER',
}

export function permite(vista: Vista, permisos: ReadonlySet<Permiso>): boolean {
  return permisos.has(PERMISO_DE[vista])
}

export const NOMBRE_DE_PLANTILLA: Readonly<Record<Plantilla, string>> = { ADMIN: 'Administración', VENTAS: 'Ventas', ATENCION: 'Atención', A_MEDIDA: 'A medida' }
