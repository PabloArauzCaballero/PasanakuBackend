import { signal } from '@angular/core'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import type { VistaDeEntregaParaFirmar } from './cu22-cu28-mesa-de-entrega'

export type EstadoDeConsulta = 'inactiva' | 'cargando' | 'hallada' | 'noEsta' | 'noDisponible' | 'error'

/**
 * B-59 · la entrega que se firma, leída del SERVIDOR (`consultarEntrega`) antes de confirmar: su neto es el monto al
 * que se ata la firma. Cuatro estados (regla 95.2): cargando, hallada, no está (404) / no disponible (503 AP-CU22-20,
 * el servidor no puede registrar a quién afecta la lectura) y error. Sin entrega hallada no se firma.
 */
export class ConsultaDeEntrega {
  readonly vista = signal<VistaDeEntregaParaFirmar | null>(null)
  readonly estado = signal<EstadoDeConsulta>('inactiva')

  constructor(private readonly consultar: (entregaId: string) => Promise<VistaDeEntregaParaFirmar>) {}

  /** La entrega, o `null` si no se pudo traer. No vuelve a pedir la que ya se tiene. */
  async cargar(entregaId: string): Promise<VistaDeEntregaParaFirmar | null> {
    const actual = this.vista()
    if (actual?.entregaId === entregaId) return actual
    this.estado.set('cargando')
    this.vista.set(null)
    try {
      const v = await this.consultar(entregaId)
      this.vista.set(v)
      this.estado.set('hallada')
      return v
    } catch (e) {
      const estado = (e as ErrorTraducido).estado
      this.estado.set(estado === 404 ? 'noEsta' : estado === 503 ? 'noDisponible' : 'error')
      return null
    }
  }

  /** Al cambiar el identificador escrito, lo traído ya no describe lo que se va a firmar. */
  olvidar(): void {
    this.vista.set(null)
    this.estado.set('inactiva')
  }
}
