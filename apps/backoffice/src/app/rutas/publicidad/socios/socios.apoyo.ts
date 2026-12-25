import type { Type } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { esperar } from '../publicidad.apoyo'
import type { ExpedienteDeSocio, ImportacionDeCatalogo, Paquete } from './dominio/tipos'

/**
 * Datos SINTÉTICOS con la forma exacta de `publicidad.yaml` 3.0.0 / `nucleo-financiero.yaml` 1.10.0 para las pruebas
 * del alta del socio (doble declarado del gateway, regla 65). Ningún dato es de una persona o empresa real.
 */
export const SOCIO = '6e7a3f12-8b4c-4d2e-9f1a-0c5b7d9e2a41'

export const expediente = (p: Partial<ExpedienteDeSocio> = {}): ExpedienteDeSocio => ({
  socioId: SOCIO,
  razonSocial: 'Panadería Sintética SRL',
  nit: '1234567',
  matriculaSeprec: 'SEP-0001',
  domicilioLegal: 'Calle Ficticia 123',
  estadoSocio: 'POSTULADO',
  estado: 'EN_REVISION',
  documentos: [],
  representanteLegal: { usuarioId: 'u-1', nombre: 'Ana P.', kycAprobado: true },
  cribado: null,
  cuentaBancaria: null,
  faltantes: ['DOCUMENTO_NIT', 'CRIBADO', 'CUENTA_BANCARIA_VERIFICADA'],
  motivoDecision: null,
  abiertoPorMi: false,
  cargadoPorMi: false,
  version: 3,
  rubro: 'Alimentos',
  emailContacto: 'contacto@ejemplo.invalid',
  telefonoContacto: null,
  beneficiarios: [{ beneficiarioId: 'b-1', nombre: 'Dueña Sintética', documentoEnmascarado: '***567', criterio: 'PARTICIPACION', porcentaje: '60.00', expuestoPoliticamente: false, resultadoCribado: null }],
  umbralDeParticipacion: '20',
  paquete: null,
  usuariosActivos: 0,
  pasoActual: 'DOCUMENTOS',
  resueltoEn: null,
  creadoEn: '2026-12-01T12:00:00Z',
  ...p,
})

export const paquete = (p: Partial<Paquete> = {}): Paquete => ({
  paqueteId: 'p-1', codigo: 'GENERAL', nombre: 'General', descripcion: 'Todo habilitado', maxProductos: null, maxSucursales: 1, maxUsuarios: 3,
  incluyeChat: true, incluyePublicidad: false, incluyeImportacion: true, todasLasCategorias: false, categorias: ['HOGAR'], estado: 'ACTIVO', version: 2, negocios: 4, ...p,
})
export const CATEGORIAS = [{ codigo: 'HOGAR', nombre: 'Hogar' }, { codigo: 'MODA', nombre: 'Moda' }]

export const importacion = (p: Partial<ImportacionDeCatalogo> = {}): ImportacionDeCatalogo => ({
  importacionId: 'i-1',
  socioId: SOCIO,
  formato: 'CSV',
  estado: 'CON_ERRORES',
  filasTotal: 2,
  filasValidas: 1,
  filasConError: 1,
  filas: [
    { numeroFila: 1, estado: 'VALIDA', datos: { titulo: 'Pan integral', precio: '12.50', stock: '10', categoria: 'ALIMENTOS' }, errores: [] },
    {
      numeroFila: 2,
      estado: 'CON_ERROR',
      datos: { titulo: 'Torta', precio: 'doce', stock: '3', categoria: 'ALIMENTOS' },
      errores: [{ columna: 'precio', codigo: 'FORMATO', mensaje: 'El precio va con punto y dos decimales, por ejemplo 12.50' }],
    },
  ],
  proximoCursor: null,
  creadaEn: '2026-12-02T12:00:00Z',
  confirmadaEn: null,
  ...p,
})

/** Un error del servidor con la forma del contrato (`ErrorApi`). */
export const errorApi = (codigo: string) => ({ codigo, mensaje: 'mensaje del servidor que la UI no muestra', trazaId: 'traza-1' })

/** Crea el componente con sus entradas fijadas ANTES del primer dibujo (las `input.required` lo exigen). */
export async function montarCon<T>(componente: Type<T>, entradas: Record<string, unknown>): Promise<ComponentFixture<T>> {
  olvidarIntentos()
  const f = TestBed.createComponent(componente)
  for (const [k, v] of Object.entries(entradas)) f.componentRef.setInput(k, v)
  f.detectChanges()
  await esperar(f)
  return f
}

/** Escribe en el `ap-campo` (o área de texto) cuyo rótulo contiene `etiqueta`. */
export async function escribir(f: ComponentFixture<unknown>, etiqueta: string, valor: string): Promise<void> {
  const caja = [...(f.nativeElement as HTMLElement).querySelectorAll('ap-campo, ap-area-de-texto')].find((c) => c.textContent?.includes(etiqueta))
  const campo = caja?.querySelector('input, textarea') as HTMLInputElement
  campo.value = valor
  campo.dispatchEvent(new Event('input'))
  await esperar(f)
}

/** Elige un archivo en el `<input type=file>` con ese id. */
export async function elegirArchivo(f: ComponentFixture<unknown>, selector: string, archivo: File): Promise<void> {
  const input = (f.nativeElement as HTMLElement).querySelector(selector) as HTMLInputElement
  Object.defineProperty(input, 'files', { value: [archivo], configurable: true })
  input.dispatchEvent(new Event('change'))
  await esperar(f)
}
