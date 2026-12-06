import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import { GATEWAY } from '../../nucleo/gateway'

/** CU-04 · cerrar la sesión en el servidor (`DELETE /sesion`). Quien pide salir sale aunque el servidor no conteste. */
export function crearSalir(): () => Observable<unknown> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return () => http.delete(`${gateway}/sesion`, { withCredentials: true })
}
