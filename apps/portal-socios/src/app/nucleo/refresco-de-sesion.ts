import { HttpBackend, HttpClient } from '@angular/common/http'
import { inject, Injectable } from '@angular/core'
import { finalize, Observable, shareReplay } from 'rxjs'
import type { SalidaRenovacion } from 'clientes/angular/identidad'
import { GATEWAY } from './gateway'

/**
 * Un solo refresco en vuelo (single-flight): diez peticiones con 401 a la vez disparan UN `POST /sesion/refrescar`.
 * Va por `HttpBackend` (sin interceptores) para no entrar en bucle con el de sesión. En la web el refresco viaja en la
 * cookie HttpOnly (`withCredentials`), no en el cuerpo: mismo criterio que el backoffice.
 */
@Injectable({ providedIn: 'root' })
export class RefrescoDeSesion {
  private readonly http = new HttpClient(inject(HttpBackend))
  private readonly gateway = inject(GATEWAY)
  private enVuelo: Observable<SalidaRenovacion> | null = null

  refrescar(): Observable<SalidaRenovacion> {
    this.enVuelo ??= this.http.post<SalidaRenovacion>(`${this.gateway}/sesion/refrescar`, null, { withCredentials: true }).pipe(
      finalize(() => (this.enVuelo = null)),
      shareReplay(1),
    )
    return this.enVuelo
  }
}
