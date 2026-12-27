import type { Enlace } from 'clientes/angular/publicidad/model/enlace'
import type { PropuestaDeDestino } from 'clientes/angular/publicidad/model/propuestaDeDestino'

/** Datos SINTÉTICOS con la forma exacta de `publicidad.yaml` 2.1.0, para las pruebas y las capturas. */
export const propuesta = (p: Partial<PropuestaDeDestino> = {}): PropuestaDeDestino => ({
  propuestaId: 'p-1',
  destino: 'https://feria.example/entradas?origen=cartel',
  anfitrion: 'feria.example',
  motivo: 'Cambió la página de la feria',
  propuestaPor: 'u-2',
  propuestaEn: '2026-12-20T15:00:00Z',
  laPropuseYo: false,
  ...p,
})

export const enlace = (p: Partial<Record<keyof Enlace, unknown>> = {}): Enlace =>
  ({
    enlaceId: 'e-1',
    codigo: 'Kx7mPq2RtZ',
    nombre: 'Cartel de la feria',
    situacion: 'ACTIVO',
    destinoVigente: 'https://aportaya.example/feria',
    venceEn: null,
    urlCorta: 'https://ir.aportaya.example/e/Kx7mPq2RtZ',
    urlDelQr: 'https://ir.aportaya.example/q/Kx7mPq2RtZ',
    propuestaPendiente: null,
    version: 3,
    creadoPor: 'u-1',
    creadoEn: '2026-12-01T12:00:00Z',
    actualizadoEn: '2026-12-02T12:00:00Z',
    ...p,
  }) as Enlace
