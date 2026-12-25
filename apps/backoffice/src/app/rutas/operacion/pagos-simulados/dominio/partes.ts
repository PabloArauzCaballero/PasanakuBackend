/** Lo que se puede simular, cada cosa con el permiso que le exige el servidor. */
export type ParteSimulable = 'cuotas' | 'recargas' | 'retiros'
export const PERMISO_DE_PARTE: Readonly<Record<ParteSimulable, string>> = {
  cuotas: 'ADMIN_PLATAFORMA',
  recargas: 'RECARGA_ACREDITAR',
  retiros: 'ENTREGA_EJECUTAR',
}
