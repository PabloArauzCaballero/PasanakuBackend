import type { Plano } from './plano'
import type { PermisoDelSocio, RolDelSocio } from 'clientes/angular/publicidad'

export type Rol = Plano<RolDelSocio>
export type Permiso = Plano<PermisoDelSocio>

export type Vista = 'analitica' | 'productos' | 'importar' | 'ventas' | 'billetera' | 'retirar' | 'resenas' | 'sugerencias' | 'perfil' | 'usuarios' | 'chats' | 'sucursales'

/**
 * Qué vista ve cada rol del socio (D14, CU-145 a CU-150). **Oculta por comodidad**: el servidor rechaza igual
 * (403 `ROL_INSUFICIENTE`) y la guarda de cada ruta repite este mapa; ninguno de los dos es la barrera (regla 95.6.1).
 *
 * - VENTAS no ve Usuarios ni Retirar (CU-145 1c, CU-149).
 * - ATENCIÓN no ve Productos, Importar, Ventas ni Billetera (CU-147, CU-148 3b): reseñas, sugerencias, chats y analítica.
 * - Sucursales la ven todos; crear y editar es de ADMIN (CU-168).
 */
export const MATRIZ: Readonly<Record<Vista, readonly Rol[]>> = {
  analitica: ['ADMIN', 'VENTAS', 'ATENCION'],
  productos: ['ADMIN', 'VENTAS'],
  importar: ['ADMIN', 'VENTAS'],
  ventas: ['ADMIN', 'VENTAS'],
  billetera: ['ADMIN', 'VENTAS'],
  retirar: ['ADMIN'],
  resenas: ['ADMIN', 'VENTAS', 'ATENCION'],
  sugerencias: ['ADMIN', 'VENTAS', 'ATENCION'],
  perfil: ['ADMIN', 'VENTAS', 'ATENCION'],
  usuarios: ['ADMIN'],
  chats: ['ADMIN', 'ATENCION'],
  sucursales: ['ADMIN', 'VENTAS', 'ATENCION'],
}

/**
 * E7 (CU-145): el permiso que abre cada vista. Es lo que manda cuando el servidor informa `permisos`: con permisos a
 * medida el rol es solo una aproximación y la matriz de arriba mostraría de más o de menos.
 */
export const PERMISO_DE: Readonly<Record<Vista, Permiso>> = {
  analitica: 'ANALITICA_VER', productos: 'PRODUCTOS_VER', importar: 'PRODUCTOS_EDITAR', ventas: 'VENTAS_VER', billetera: 'BILLETERA_VER', retirar: 'BILLETERA_RETIRAR',
  resenas: 'RESENAS_VER', sugerencias: 'SUGERENCIAS_VER', perfil: 'PERFIL_VER', usuarios: 'USUARIOS_ADMINISTRAR', chats: 'CHAT_ATENDER', sucursales: 'SUCURSALES_VER',
}
export type AccesoDeVista = { rol: Rol; permisos?: readonly Permiso[]; todasLasSucursales?: boolean }

export function permite(vista: Vista, rol: Rol | null | undefined): boolean {
  return !!rol && MATRIZ[vista].includes(rol)
}

/** La analítica son los números de todo el negocio: no la ve quien trabaja solo en algunas sucursales (AP-CU150-02). */
export function abre(vista: Vista, acceso: AccesoDeVista | null | undefined): boolean {
  if (!acceso?.permisos) return permite(vista, acceso?.rol)
  return acceso.permisos.includes(PERMISO_DE[vista]) && (vista !== 'analitica' || acceso.todasLasSucursales !== false)
}

export const NOMBRE_DE_ROL: Readonly<Record<Rol, string>> = { ADMIN: 'Administración', VENTAS: 'Ventas', ATENCION: 'Atención' }

export const nombreDelAcceso = (a: { rol: Rol; plantilla?: string }): string => (a.plantilla === 'A_MEDIDA' ? 'A medida' : NOMBRE_DE_ROL[a.rol])
