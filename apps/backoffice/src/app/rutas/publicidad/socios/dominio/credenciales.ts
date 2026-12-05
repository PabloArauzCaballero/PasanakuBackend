import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import type { EntradaInvitacionAlPortal, UsuarioDelSocio } from './tipos'

/**
 * CU-145 · «Enviar credenciales»: el operador invita al PRIMER ADMIN del socio aprobado (`invitarUsuarioDelSocio`,
 * `publicidad.yaml` 1.4.0). Publicidad llama a identidad (`invitarUsuarioDeSocio`) y la persona recibe UN correo con el
 * enlace al portal de socios. La misma operación repetida (misma clave) no manda otro correo. 409 AP-CU145-02: el socio
 * todavía no tiene la versión inicial del catálogo/perfil lista; 503 AP-CU145-05: identidad no responde.
 */
export function accionesDeCredenciales() {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/socios`
  return {
    enviar(socioId: string, entrada: EntradaInvitacionAlPortal): Promise<UsuarioDelSocio> {
      return firstValueFrom(http.post<UsuarioDelSocio>(`${base}/${socioId}/usuarios`, entrada, { context: contextoIdempotente() }))
    },
  }
}
