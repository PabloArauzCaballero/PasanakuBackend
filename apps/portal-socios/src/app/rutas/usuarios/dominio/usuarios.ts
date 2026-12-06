import type { OpcionDeRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import type { ListaDeUsuariosDelSocio } from 'clientes/angular/publicidad'
import type { Plano } from '../../../nucleo/plano'
import { NOMBRE_DE_ROL, type Rol } from '../../../nucleo/roles'

export type Usuario = Plano<ListaDeUsuariosDelSocio>['items'][number]

/** Qué puede hacer cada rol, dicho en el mismo lugar donde se elige (D14, CU-145). */
export const ALCANCE_DE_ROL: Readonly<Record<Rol, string>> = {
  ADMIN: 'Todo: productos, ventas, billetera, retiros, perfil y usuarios.',
  VENTAS: 'Productos, importación, ventas y billetera. No retira ni administra usuarios.',
  ATENCION: 'Reseñas, sugerencias y analítica. No ve productos, ventas ni dinero.',
}

export const OPCIONES_DE_ROL: OpcionDeRadio[] = (['ADMIN', 'VENTAS', 'ATENCION'] as const).map((r) => ({ valor: r, texto: NOMBRE_DE_ROL[r], detalle: ALCANCE_DE_ROL[r] }))

/**
 * ¿Es la única persona ADMIN activa? Entonces ni revocarla ni bajarle el rol: el negocio no puede quedarse sin
 * administración (AP-CU145-04). Se explica antes de intentarlo; el servidor lo vuelve a exigir igual.
 */
export function esUltimoAdmin(u: Usuario, todos: readonly Usuario[]): boolean {
  return u.rol === 'ADMIN' && u.estado === 'ACTIVO' && todos.filter((x) => x.rol === 'ADMIN' && x.estado === 'ACTIVO').length === 1
}
