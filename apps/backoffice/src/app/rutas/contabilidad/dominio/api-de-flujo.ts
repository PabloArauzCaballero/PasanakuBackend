import { HttpClient } from '@angular/common/http'
import { inject, Injectable } from '@angular/core'
import { GATEWAY } from '../../../nucleo/gateway'

/** Las llamadas de el flujo de caja. Un servicio por pantalla: cada una pide solo lo suyo. */
@Injectable({ providedIn: 'root' })
export class ApiDeFlujo {
  private readonly http = inject(HttpClient)
  private readonly gateway = inject(GATEWAY)

  flujo<T>(moneda: string) {
    return this.http.get<T>(`${this.gateway}/erp/flujo-de-caja`, { params: { moneda } })
  }
}
