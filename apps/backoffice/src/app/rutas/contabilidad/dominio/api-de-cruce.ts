import { HttpClient } from '@angular/common/http'
import { inject, Injectable } from '@angular/core'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoConClave } from './contrato-erp'

/** Las llamadas de el cruce con el banco. Un servicio por pantalla: cada una pide solo lo suyo. */
@Injectable({ providedIn: 'root' })
export class ApiDeCruce {
  private readonly http = inject(HttpClient)
  private readonly gateway = inject(GATEWAY)

  extractos<T>() {
    return this.http.get<T>(`${this.gateway}/erp/banco/extractos`)
  }
  cruce<T>(extractoId: string) {
    return this.http.get<T>(`${this.gateway}/erp/banco/extractos/${extractoId}/cruce`)
  }
  cargarExtracto(moneda: string, contenido: string) {
    return this.http.post<{ extractoId: string; lineas: number }>(`${this.gateway}/erp/banco/extractos`, { moneda, contenido }, { context: contextoConClave() })
  }
}
