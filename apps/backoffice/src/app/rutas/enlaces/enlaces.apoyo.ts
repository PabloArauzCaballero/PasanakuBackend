import type { Enlace } from 'clientes/angular/publicidad/model/enlace'
import type { PaginaPublicable } from 'clientes/angular/publicidad/model/paginaPublicable'
import type { VersionDePagina } from 'clientes/angular/publicidad/model/versionDePagina'
import type { PropuestaDeDestino } from 'clientes/angular/publicidad/model/propuestaDeDestino'

/** Datos SINTÉTICOS con la forma exacta de `publicidad.yaml` 5.8.0, para las pruebas y las capturas. */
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
    sinApp: 'WEB',
    urlCorta: 'https://ir.aportaya.example/e/Kx7mPq2RtZ',
    urlDelQr: 'https://ir.aportaya.example/q/Kx7mPq2RtZ',
    propuestaPendiente: null,
    version: 3,
    creadoPor: 'u-1',
    creadoEn: '2026-12-01T12:00:00Z',
    actualizadoEn: '2026-12-02T12:00:00Z',
    ...p,
  }) as Enlace

export const pagina186 = (p: Partial<Record<keyof PaginaPublicable, unknown>> = {}): PaginaPublicable =>
  ({
    paginaId: 'pg-1',
    codigo: 'Kx7mPq2RtZ',
    nombre: 'Feria de diciembre',
    borrador: [
      { tipo: 'TITULO', texto: 'AportaYa en la feria' },
      { tipo: 'ENLACE', texto: 'Cómo funciona', destino: 'https://aportaya.example/como' },
    ],
    version: 2,
    publicada: null,
    pendiente: null,
    urlPublica: 'https://aportaya.example/p/Kx7mPq2RtZ',
    creadoPor: 'u-1',
    creadoEn: '2026-12-01T12:00:00Z',
    actualizadoEn: '2026-12-02T12:00:00Z',
    ...p,
  }) as PaginaPublicable

export const version186 = (p: Partial<VersionDePagina> = {}): VersionDePagina =>
  ({
    versionId: 'v-1',
    numero: 1,
    estado: 'PENDIENTE',
    via: 'OTRA_PERSONA',
    bloques: [{ tipo: 'ENLACE', texto: 'Entradas', destino: 'https://feria.example/entradas' }],
    propuestaPor: 'u-2',
    propuestaEn: '2026-12-20T15:00:00Z',
    esPropia: false,
    ...p,
  }) as VersionDePagina

export const aperturas = () => ({
  desde: '2026-11-28',
  hasta: '2026-12-27',
  dias: [
    { dia: '2026-12-26', vistas: 40, clics: 12, escaneos: 0, robots: 3 },
    { dia: '2026-12-27', vistas: 0, clics: 0, escaneos: 0, robots: 0 },
  ],
})
