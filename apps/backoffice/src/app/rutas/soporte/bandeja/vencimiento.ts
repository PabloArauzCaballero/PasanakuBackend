import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import type { Tono } from '@aportaya/ui/tono/tono'
import type { Ticket } from '../dominio/cu161-tickets'

const MINUTO = 60_000
const PRONTO = 60 * MINUTO

/** «en 40 min», «en 3 h», «hace 2 días»: el tiempo que falta o que pasó. */
export function distancia(ms: number): string {
  const min = Math.max(1, Math.round(Math.abs(ms) / MINUTO))
  const texto = min < 60 ? `${min} min` : min < 48 * 60 ? `${Math.round(min / 60)} h` : `${Math.round(min / 1440)} días`
  return ms >= 0 ? `en ${texto}` : `hace ${texto}`
}

/**
 * CU-161 · El vencimiento que corre: primera respuesta o resolución. El plazo lo guardó el servidor en horario de atención; acá
 * solo se dice cuánto falta. Pausado, resuelto y cerrado lo dicen con palabras: el color nunca es la única señal.
 */
@Component({
  selector: 'ap-vencimiento',
  styles: ':host { display: inline-flex; }',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ChipEstado],
  template: `<ap-chip-estado [tono]="vista().tono" icono="reloj">{{ vista().texto }}</ap-chip-estado>`,
})
export class Vencimiento {
  readonly ticket = input.required<Ticket>()
  readonly ahora = input.required<number>()
  protected readonly vista = computed<{ texto: string; tono: Tono }>(() => {
    const t = this.ticket()
    if (!t.proximoVencimientoEn) {
      return { texto: t.estado === 'ESPERANDO_PERSONA' ? 'En pausa' : 'Sin plazo', tono: 'neutro' }
    }
    const falta = Date.parse(t.proximoVencimientoEn) - this.ahora()
    const que = t.reclamoDeEntrega?.estado === 'ESPERANDO_CLIENTE' ? 'Contesta el cliente' : t.primeraRespuestaEn ? 'Resolver' : 'Responder'
    if (t.vencido || falta < 0) return { texto: `Vencido ${distancia(Math.min(falta, -1))}`, tono: 'error' }
    return { texto: `${que} ${distancia(falta)}`, tono: falta < PRONTO ? 'aviso' : 'info' }
  })
}
