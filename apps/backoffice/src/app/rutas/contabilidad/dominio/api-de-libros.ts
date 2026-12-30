import { HttpClient } from '@angular/common/http'
import { inject, Injectable } from '@angular/core'
import { GATEWAY } from '../../../nucleo/gateway'

/** Las llamadas de el libro de compras y ventas. Un servicio por pantalla: cada una pide solo lo suyo. */
@Injectable({ providedIn: 'root' })
export class ApiDeLibros {
  private readonly http = inject(HttpClient)
  private readonly gateway = inject(GATEWAY)

  libro<T>(tipo: 'COMPRAS' | 'VENTAS', anio: number, mes: number) {
    return this.http.get<T>(`${this.gateway}/erp/libros/${tipo}`, { params: { anio, mes } })
  }
}
