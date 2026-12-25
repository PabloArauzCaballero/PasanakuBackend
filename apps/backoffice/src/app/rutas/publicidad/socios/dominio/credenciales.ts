import { HttpClient, httpResource } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import type { EntradaInvitacionAlPortal, UsuarioDelSocio } from './tipos'

/**
 * CU-145 · Los accesos del socio, del lado del operador (`publicidad.yaml` 3.0.0): invitar al primer administrador, ver en
 * qué está cada invitación, reenviarla y revocarla. A los demás los administra el negocio desde su portal. Publicidad llama
 * a identidad y la persona recibe UN correo; la misma operación repetida (misma clave) no manda otro. 409 AP-CU145-02: falta
 * el paquete; 422 AP-CU145-09: el correo no tiene cuenta y hacen falta teléfono y nacimiento; 503 AP-CU145-05: identidad no
 * responde.
 */
export function recursoDeAccesos(socioId: () => string | undefined) {
  const gateway = inject(GATEWAY)
  return httpResource<{ items: UsuarioDelSocio[] }>(() => (socioId() ? `${gateway}/socios/${socioId()}/usuarios` : undefined))
}

export function accionesDeCredenciales() {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/socios`
  const idem = () => ({ context: contextoIdempotente() })
  return {
    enviar(socioId: string, entrada: EntradaInvitacionAlPortal): Promise<UsuarioDelSocio> {
      return firstValueFrom(http.post<UsuarioDelSocio>(`${base}/${socioId}/usuarios`, entrada, idem()))
    },
    reenviar(socioId: string, representanteId: string): Promise<UsuarioDelSocio> {
      return firstValueFrom(http.post<UsuarioDelSocio>(`${base}/${socioId}/usuarios/${representanteId}/reenvio`, {}, idem()))
    },
    revocar(socioId: string, representanteId: string): Promise<UsuarioDelSocio> {
      return firstValueFrom(http.post<UsuarioDelSocio>(`${base}/${socioId}/usuarios/${representanteId}/revocacion`, {}, idem()))
    },
  }
}
