import { ActivatedRoute, convertToParamMap } from '@angular/router'
import type { Aviso, Medida, Politica, Publico } from '../dominio/cu180-avisos'

/** Filas SINTÉTICAS con la forma de `notificaciones.yaml`, para las pruebas. */
export const ID = 'e8000000-0000-4000-8000-000000000001'
export const aviso = (p: Partial<Aviso> = {}): Aviso => ({
  campanaId: ID, nombre: 'Novedades de enero', titulo: 'Hay novedades', cuerpo: 'Entrá a verlas.', ruta: '/pasanaku', publico: 'TODOS', objetivo: 'INFORMAR', estado: 'BORRADOR', edicion: 3, creadaEn: '2026-12-25T12:00:00Z', creadaPorMi: false, ...p,
})
export const POLITICA: Politica = { descansoDesde: '20:00', descansoHasta: '09:00', maximoEnvios: 2, ventanaDias: 7, provisoria: false }
export const CON_CAMBIO = (esPropia: boolean): Politica => ({ ...POLITICA, propuesta: { id: ID, descansoDesde: '21:00', descansoHasta: '08:00', maximoEnvios: 1, ventanaDias: 7, esPropia, propuestaEn: '2026-12-25T15:00:00Z' } })
export const PUBLICOS: Publico[] = [
  { codigo: 'TODOS', nombre: 'Todas las personas que aceptaron avisos', descripcion: 'Quienes dieron permiso.', personas: 1200 },
  { codigo: 'IOS', nombre: 'Quienes usan iPhone', descripcion: 'De esas personas, las que usan iPhone.', personas: 0 },
]
export const MEDIDAS: Medida[] = [
  { codigo: 'ACEPTADOS', nombre: 'Aceptados por el proveedor', definicion: 'No quiere decir que llegaron.', valor: 200 },
  { codigo: 'RECIBIDOS', nombre: 'Recibidos y vistos', definicion: 'Ni Firebase ni Apple lo informan de forma completa.' },
  { codigo: 'TOCADOS', nombre: 'Tocados', definicion: 'Cada persona cuenta una vez.', valor: 25 },
]
export const enLaRuta = (avisoId: string | null) => ({ provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap(avisoId ? { avisoId } : {}) } } })
