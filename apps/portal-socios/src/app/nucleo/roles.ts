import type { Plano } from './plano'
import type { RolDelSocio } from 'clientes/angular/publicidad'

export type Rol = Plano<RolDelSocio>

export type Vista = 'analitica' | 'productos' | 'importar' | 'ventas' | 'billetera' | 'retirar' | 'resenas' | 'sugerencias' | 'perfil' | 'usuarios' | 'chats' | 'sucursales'

/**
 * Qué vista ve cada rol del socio (D14, CU-145 a CU-150). **Oculta por comodidad**: el servidor rechaza igual
 * (403 `ROL_INSUFICIENTE`) y la guarda de cada ruta repite este mapa; ninguno de los dos es la barrera (regla 95.6.1).
 *
 * - VENTAS no ve Usuarios ni Retirar (CU-145 1c, CU-149).
 * - ATENCIÓN no ve Productos, Importar, Ventas ni Billetera (CU-147, CU-148 3b): reseñas, sugerencias, chats y analítica.
 * - Sucursales la ven todos; crear y editar es de ADMIN (CU-161).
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

export function permite(vista: Vista, rol: Rol | null | undefined): boolean {
  return !!rol && MATRIZ[vista].includes(rol)
}

export const NOMBRE_DE_ROL: Readonly<Record<Rol, string>> = { ADMIN: 'Administración', VENTAS: 'Ventas', ATENCION: 'Atención' }
