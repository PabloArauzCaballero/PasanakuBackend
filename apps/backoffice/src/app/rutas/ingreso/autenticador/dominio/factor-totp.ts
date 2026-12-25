import { HttpClient } from '@angular/common/http'
import { inject, Injectable } from '@angular/core'
import { map, of, tap, type Observable } from 'rxjs'
import type { SalidaCodigosDeRespaldo, SalidaConfirmacionTotp, SalidaEstadoFactorTotp, SalidaInicioEnrolamientoTotp } from 'clientes/angular/identidad'
import { GATEWAY } from '../../../../nucleo/gateway'
import { Sesion } from '../../../../nucleo/sesion'

export type { SalidaInicioEnrolamientoTotp }

/**
 * CU-04 · L2 · the session holder's TOTP against `identidad.yaml` 2.4.0. The holder always comes from the token: no call
 * carries a user id. None of these operations takes an `Idempotency-Key` (the contract does not ask for one): starting
 * twice replaces the pending factor and confirming twice answers AP-CU04-08.
 */
export type PuertoDeFactorTotp = {
  estado: () => Observable<SalidaEstadoFactorTotp>
  iniciar: () => Observable<SalidaInicioEnrolamientoTotp>
  confirmar: (factorId: string, codigo: string) => Observable<SalidaConfirmacionTotp>
  /** `codigoActual`: the current TOTP or, if the phone is gone, a backup code (CU-195). */
  rotar: (codigoActual: string) => Observable<SalidaInicioEnrolamientoTotp>
  regenerarRespaldos: (codigo: string) => Observable<SalidaCodigosDeRespaldo>
}

export function crearFactorTotp(): PuertoDeFactorTotp {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const base = `${gateway}/sesion/factores/totp`
  return {
    estado: () => http.get<SalidaEstadoFactorTotp>(base),
    iniciar: () => http.post<SalidaInicioEnrolamientoTotp>(base, null),
    confirmar: (factorId, codigo) => http.post<SalidaConfirmacionTotp>(`${base}/${encodeURIComponent(factorId)}/confirmacion`, { codigo }),
    rotar: (codigoActual) => http.post<SalidaInicioEnrolamientoTotp>(`${base}/rotacion`, { codigoActual }),
    regenerarRespaldos: (codigo) => http.post<SalidaCodigosDeRespaldo>(`${gateway}/sesion/factores/respaldo`, { codigo }),
  }
}

/**
 * Whether THIS session's holder already confirmed a TOTP. Asked once per holder (`sub`) and remembered, so the guard does
 * not hit the network on every navigation; another holder in the same tab asks again. It is UX, not authorization
 * (rule 95.6.1): the server decides every operation on its own.
 */
@Injectable({ providedIn: 'root' })
export class EstadoDelAutenticador {
  private readonly sesion = inject(Sesion)
  private readonly api = crearFactorTotp()
  private recordado: { sujeto: string | null; confirmado: boolean } | null = null

  consultar(): Observable<boolean> {
    const sujeto = this.sesion.sujeto()
    if (this.recordado?.sujeto === sujeto && this.recordado.confirmado) return of(true)
    return this.api.estado().pipe(
      map((e) => e.confirmado === true),
      tap((confirmado) => (this.recordado = { sujeto, confirmado })),
    )
  }

  marcarConfirmado(): void {
    this.recordado = { sujeto: this.sesion.sujeto(), confirmado: true }
  }
}
