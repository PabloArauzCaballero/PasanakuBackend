import { HttpClient } from '@angular/common/http'
import { inject, signal } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import { DefaultService } from 'clientes/angular/conversaciones/api/default.service'
import { GATEWAY } from '../../../nucleo/gateway'
import type { Operador } from './cu161-tickets'

/** CU-161 · Quién usa la bandeja y cómo me ven. Debe llamarse en contexto de inyección. */
export function equipoDeSoporte() {
  const api = new DefaultService(inject(HttpClient), inject(GATEWAY))
  const operadores = signal<readonly Operador[]>([])
  return {
    operadores: operadores.asReadonly(),
    async cargar(): Promise<void> {
      operadores.set((await firstValueFrom(api.listarOperadoresDeSoporte())).elementos)
    },
    async nombrarme(alias: string): Promise<void> {
      const yo = await firstValueFrom(api.presentarmeComoOperador({ alias }))
      operadores.update((l) => [...l.filter((o) => !o.soyYo), yo])
    },
  }
}
