import { HttpClient } from '@angular/common/http'
import { inject, Injectable } from '@angular/core'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoConClave } from './contrato-erp'

/** Las llamadas de las rendiciones de gastos. Un servicio por pantalla: cada una pide solo lo suyo. */
@Injectable({ providedIn: 'root' })
export class ApiDeRendiciones {
  private readonly http = inject(HttpClient)
  private readonly gateway = inject(GATEWAY)

  rendiciones<T>() {
    return this.http.get<T>(`${this.gateway}/erp/rendiciones`)
  }
  rendir(cuerpo: object) {
    return this.http.post(`${this.gateway}/erp/rendiciones`, cuerpo, { context: contextoConClave() })
  }
  resolver(rendicionId: string, cuerpo: object) {
    return this.http.post(`${this.gateway}/erp/rendiciones/${rendicionId}/resolucion`, cuerpo, { context: contextoConClave() })
  }
}
