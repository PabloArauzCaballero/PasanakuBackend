import { AREAS } from '../../src/app/rutas/usuarios/dominio/permisos'
import type { Permiso, Rol } from '../../src/app/nucleo/roles'

const TODOS: Permiso[] = AREAS.flatMap((a) => a.filas).map((f) => f.permiso)

/** Lo que trae cada plantilla en `listarMisSocios` (servidor: `RolDelSocio`, publicidad 4.0.0). */
export const PERMISOS_DE: Readonly<Record<Rol, Permiso[]>> = {
  ADMIN: TODOS,
  VENTAS: ['PRODUCTOS_VER', 'PRODUCTOS_EDITAR', 'PRODUCTOS_PUBLICAR', 'SUCURSALES_VER', 'VENTAS_VER', 'VENTAS_ENTREGAR', 'BILLETERA_VER', 'RESENAS_VER', 'SUGERENCIAS_VER', 'SUGERENCIAS_GESTIONAR', 'ANALITICA_VER', 'PERFIL_VER'],
  ATENCION: ['RESENAS_VER', 'RESENAS_RESPONDER', 'SUGERENCIAS_VER', 'SUGERENCIAS_GESTIONAR', 'CHAT_ATENDER', 'ANALITICA_VER', 'PERFIL_VER'],
}
