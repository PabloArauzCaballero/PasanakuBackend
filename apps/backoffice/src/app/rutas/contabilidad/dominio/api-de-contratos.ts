import { HttpClient } from '@angular/common/http'
import { inject, Injectable } from '@angular/core'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoConClave } from './contrato-erp'

/** Las llamadas de los contratos con proveedores. Un servicio por pantalla: cada una pide solo lo suyo. */
@Injectable({ providedIn: 'root' })
export class ApiDeContratos {
  private readonly http = inject(HttpClient)
  private readonly gateway = inject(GATEWAY)

  contratos<T>() {
    return this.http.get<T>(`${this.gateway}/erp/contratos`)
  }
  registrarContrato(cuerpo: object) {
    return this.http.post(`${this.gateway}/erp/contratos`, cuerpo, { context: contextoConClave() })
  }
  proveedores<T>() {
    return this.http.get<T>(`${this.gateway}/erp/proveedores`, { params: { limite: 100 } })
  }
}
