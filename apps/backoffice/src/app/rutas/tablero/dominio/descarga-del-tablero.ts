import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'

export type FormatoDeDescarga = 'CSV' | 'PDF'

/** CU-98 · trae el archivo del período. Trae todo lo que la sesión puede ver, con lo oculto sin número. */
export function descargaDelTablero(): (periodo: string, formato: FormatoDeDescarga) => Promise<Blob> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (periodo, formato) => firstValueFrom(http.get(`${gateway}/indicadores/archivo`, { params: { periodo, formato }, responseType: 'blob' }))
}
