import { HttpClient, httpResource } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import type { CuentaDelNegocio, EntradaCuentaDelNegocio } from './tipos'

/**
 * CU-143 / CU-149 · La cuenta bancaria del negocio durante el KYB, contra `nucleo-financiero.yaml` 1.10.0:
 * `consultarCuentaBancariaDeSocio` (404 = sin cuenta), `registrarCuentaBancariaDeSocio` (PUT; deja PENDIENTE y arranca
 * el enfriamiento de 72 h) y `verificarCuentaBancariaDeSocio` (otro operador distinto de quien registró: 403
 * AP-CU149-04). El número completo viaja SOLO en el cuerpo del PUT; la respuesta trae el enmascarado.
 */
export function recursoDeCuenta(socioId: () => string | undefined) {
  const gateway = inject(GATEWAY)
  return httpResource<CuentaDelNegocio>(() => (socioId() ? `${gateway}/billeteras-de-socio/${socioId()}/cuenta-bancaria` : undefined))
}

export function accionesDeCuenta() {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/billeteras-de-socio`
  return {
    registrar(socioId: string, entrada: EntradaCuentaDelNegocio): Promise<CuentaDelNegocio> {
      return firstValueFrom(http.put<CuentaDelNegocio>(`${base}/${socioId}/cuenta-bancaria`, entrada, { context: contextoIdempotente() }))
    },
    verificar(socioId: string, decision: 'VERIFICAR' | 'RECHAZAR', motivo: string | null): Promise<CuentaDelNegocio> {
      const cuerpo = decision === 'VERIFICAR' ? { decision } : { decision, motivo }
      return firstValueFrom(http.post<CuentaDelNegocio>(`${base}/${socioId}/cuenta-bancaria/verificacion`, cuerpo, { context: contextoIdempotente() }))
    },
  }
}
