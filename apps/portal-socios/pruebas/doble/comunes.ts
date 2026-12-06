/** Identificadores fijos y sintéticos (UUID v4 inventados para la prueba). */
export const SOCIO_A = '6f1c2a4e-1b7d-4c3a-9a51-0d2e3f4a5b61'
export const SOCIO_B = '7a2d3b5f-2c8e-4d4b-8b62-1e3f4a5b6c72'
export const PUB_1 = '8b3e4c6a-3d9f-4e5c-9c73-2f4a5b6c7d83'
export const PUB_2 = '9c4f5d7b-4eaf-4f6d-8d84-3a5b6c7d8e94'
export const PUB_3 = 'ad5a6e8c-5fb0-4a7e-9e95-4b6c7d8e9fa5'
export const TRAZA = 'traza-sintetica-0001'

/** El cuerpo de error del contrato (`Error`: codigo, mensaje, trazaId). El `mensaje` del backend nunca se muestra. */
export const error = (codigo: string, detalle?: Record<string, unknown>) => ({ codigo, mensaje: 'texto del servidor que la UI no muestra', trazaId: TRAZA, ...(detalle ? { detalle } : {}) })

/** El 501 de hoy: las 44 operaciones de la Ola 2 están declaradas pero no implementadas (controladores transitorios). */
export const NO_IMPLEMENTADO = { codigo: 'AP-CU00-01', mensaje: 'No implementado', trazaId: TRAZA }
