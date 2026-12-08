import type { ComponentFixture } from '@angular/core/testing'

/** Ayudantes de prueba de P-12. Datos SINTÉTICOS (regla 97.6): ningún dato real de personas ni de cuentas. */
export const ID = 'b3000000-0000-4000-8000-000000000011'
export const DESCARGO = 'b3000000-0000-4000-8000-000000000012'
export const EVIDENCIA = 'b3000000-0000-4000-8000-000000000013'

export const expediente = (sobre: Record<string, unknown> = {}) => ({
  expedienteId: ID,
  codigoExpediente: 'EXP-PRUEBA-0001',
  tipo: 'APORTE_IMPAGO',
  severidad: 'GRAVE',
  estado: 'NOTIFICADO',
  montoInvolucrado: { monto: '500.00', moneda: 'BOB' },
  diasMoraAlDetectar: 30,
  numeroReincidencia: 1,
  notificadoEn: '2026-12-01T10:00:00Z',
  fechaLimiteSubsanacion: '2026-12-06T10:00:00Z',
  descargo: { descargoId: DESCARGO, estado: 'PRESENTADO', argumento: 'Ya pagué, adjunto el comprobante', evidenciasJson: '["comprobante-0001"]', presentadoEn: '2026-12-02T10:00:00Z', resolucion: null, resueltoEn: null },
  evidencias: [{ evidenciaId: EVIDENCIA, tipo: 'LOG_SISTEMA', descripcion: 'Recordatorios acusados', urlArchivo: null, hashArchivo: 'ab12cd34', fechaHora: '2026-12-01T10:00:00Z' }],
  ...sobre,
})

const escribirEn = (i: HTMLInputElement | HTMLTextAreaElement, v: string) => {
  i.value = v
  i.dispatchEvent(new Event('input'))
}

/** Llena el formulario como lo haría la persona (por el DOM). */
export function llenar(f: ComponentFixture<unknown>, datos: { decision?: 'ACEPTAR' | 'RECHAZAR'; resolucion?: string }): void {
  const el = f.nativeElement as HTMLElement
  if (datos.decision) (el.querySelector(`input[type=radio][value=${datos.decision}]`) as HTMLInputElement).click()
  if (datos.resolucion !== undefined) escribirEn(el.querySelector('textarea') as HTMLTextAreaElement, datos.resolucion)
  f.detectChanges()
}

export const botonDe = (el: ParentNode, texto: string) => Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.trim() === texto) as HTMLButtonElement | undefined
