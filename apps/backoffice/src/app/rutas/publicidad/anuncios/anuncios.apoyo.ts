import { convertToParamMap, ActivatedRoute } from '@angular/router'
import type { Anuncio, Desempeno, Imagen, Lugar, Publico } from '../dominio/cu183-anuncios'

/** Filas SINTÉTICAS con la forma de `publicidad.yaml` (`/anuncios`), para las pruebas. */
export const ID = 'a1870000-0000-4000-8000-0000000000aa'
export const SIN_VISTAS: Desempeno = { medicion: 'SIN_MEDICION', vistas: 0, personas: 0, admiteToques: true, toques: 0, porcentajeDeToques: null, gastado: '0.0000' }
export const CON_VISTAS: Desempeno = { medicion: 'CON_DATOS', vistas: 1250, personas: 900, admiteToques: true, toques: 50, porcentajeDeToques: '4.00', gastado: '25.0000' }
export const anuncio = (p: Partial<Anuncio> = {}): Anuncio => ({
  campanaId: ID, cuentaPublicitariaId: 'cp-1', sinAutor: false, pausadoPorLaPlataforma: false, publico: 'TODAS', nombre: 'Semana del dos por uno', anunciante: 'Socio SRL', piezaCreativaId: 'p-1', titulo: 'Llevate dos', texto: 'Solo esta semana', lugar: 'INICIO', nombreDelLugar: 'Pantalla de inicio', nombreDelPublico: 'Todas las personas',
  estado: 'ACTIVA', fechaInicio: '2026-12-26T04:00:00Z', fechaFin: '2027-01-10T04:00:00Z', presupuestoTotal: { monto: '500.00', moneda: 'BOB' }, presupuestoDiario: { monto: '50.00', moneda: 'BOB' }, cobro: 'POR_MIL_VISTAS', precio: { monto: '20.00', moneda: 'BOB' }, topePorPersonaDia: 3, desempeno: SIN_VISTAS, ...p,
})
export const imagen = (p: Partial<Imagen> = {}): Imagen => ({ piezaCreativaId: 'p-1', titulo: 'Llevate dos', texto: 'Solo esta semana', estadoModeracion: 'APROBADA', motivo: null, creadaEn: '2026-12-25T12:00:00Z', ...p })
export const LUGARES: Lugar[] = [
  { codigo: 'INICIO', nombre: 'Pantalla de inicio', descripcion: 'Una tarjeta debajo del resumen, al abrir la app.', capacidad: 3, ocupados: 1 },
  { codigo: 'GRUPOS', nombre: 'Lista de grupos', descripcion: 'Una tarjeta entre los grupos para sumarse.', capacidad: 5, ocupados: 5 },
]
export const PUBLICOS: Publico[] = [{ codigo: 'TODAS', nombre: 'Todas las personas', personasAproximadas: 1200 }, { codigo: 'ANDROID', nombre: 'Quienes usan un teléfono Android' }]
export const enLaRuta = (anuncioId: string | null, consulta: Record<string, string> = {}) => ({ provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap(anuncioId ? { anuncioId } : {}), queryParamMap: convertToParamMap(consulta) } } })
