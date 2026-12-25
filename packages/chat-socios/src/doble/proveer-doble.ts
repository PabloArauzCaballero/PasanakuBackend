import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { provideZonelessChangeDetection, type Provider, type EnvironmentProviders } from '@angular/core'
import { FABRICA_DE_SOCKET, ORIGEN_DEL_SOCKET, PROGRAMADOR, SOCIO_DEL_PORTAL, type Programador } from '../dominio/puertos'
import { crearBackendDoble, type BackendDoble, type Escenario } from './backend-doble'
import { SOCIO_SINTETICO } from './datos-sinteticos'
import { crearFabricaDoble, type FabricaDoble } from './socket-doble'

/** Programador manual: nada pasa hasta que la prueba llama `correr()`. */
export class ProgramadorManual implements Programador {
  readonly esperas: { ms: number; accion: () => void }[] = []
  valorDeAzar = 0.5
  esperar(ms: number, accion: () => void): () => void {
    const e = { ms, accion }
    this.esperas.push(e)
    return () => this.esperas.splice(this.esperas.indexOf(e), 1)
  }
  azar(): number {
    return this.valorDeAzar
  }
  correr(): void {
    const e = this.esperas.shift()
    e?.accion()
  }
}

export interface Doble {
  readonly backend: BackendDoble
  readonly sockets: FabricaDoble
  readonly programador: ProgramadorManual
  readonly proveedores: (Provider | EnvironmentProviders)[]
}

/** Todo lo que el paquete necesita, contra los dobles declarados de L1 y L2 (regla 65). */
export function proveerDoble(escenario: Escenario = 'correcto', opciones: { responderListo?: boolean; abrirSolo?: boolean } = {}): Doble {
  const backend = crearBackendDoble(escenario)
  const sockets = crearFabricaDoble(opciones)
  const programador = new ProgramadorManual()
  return {
    backend,
    sockets,
    programador,
    proveedores: [
      provideZonelessChangeDetection(),
      provideHttpClient(withInterceptors([backend.interceptor])),
      { provide: SOCIO_DEL_PORTAL, useValue: SOCIO_SINTETICO },
      { provide: FABRICA_DE_SOCKET, useValue: sockets.fabrica },
      { provide: PROGRAMADOR, useValue: programador },
      { provide: ORIGEN_DEL_SOCKET, useValue: 'wss://portal.ejemplo' },
    ],
  }
}
