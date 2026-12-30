import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { EntradaPedidoAnulacion } from 'clientes/angular/tarifas/model/entradaPedidoAnulacion'
import type { PedidoAnulacion } from 'clientes/angular/tarifas/model/pedidoAnulacion'
import type { PedidosAnulacion } from 'clientes/angular/tarifas/model/pedidosAnulacion'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'

export type { EntradaPedidoAnulacion, PedidoAnulacion, PedidosAnulacion }

/** CU-32 · las operaciones de tarifas para anular una factura. Se crea en un contexto de inyección. */
export function crearAnulacionDeFacturas() {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/facturas/anulaciones`
  const acto = (id: string, cual: string, cuerpo: object) => http.post<PedidoAnulacion>(`${base}/${encodeURIComponent(id)}/${cual}`, cuerpo, { context: contextoIdempotente() })
  return {
    cargar: () => http.get<PedidosAnulacion>(base),
    pedir: (cuerpo: EntradaPedidoAnulacion) => http.post<PedidoAnulacion>(base, cuerpo, { context: contextoIdempotente() }),
    aprobar: (id: string) => acto(id, 'aprobacion', {}),
    rechazar: (id: string, motivo: string) => acto(id, 'rechazo', { motivo }),
  }
}

export interface FormularioDeAnulacion { numeroFactura: string; sucursal: string; puntoVenta: string; motivo: string }
export type ErroresDeAnulacion = Partial<Record<keyof FormularioDeAnulacion, string>>
export const FORMULARIO_VACIO: FormularioDeAnulacion = { numeroFactura: '', sucursal: '0', puntoVenta: '0', motivo: '' }

export const motivoDeAnulacionValido = (motivo: string, maximo: number): boolean => motivo.trim().length >= 10 && motivo.trim().length <= maximo

export function validarAnulacion(f: FormularioDeAnulacion, t: Record<keyof FormularioDeAnulacion, string>): ErroresDeAnulacion {
  const errores: ErroresDeAnulacion = {}
  if (!/^[1-9]\d{0,17}$/.test(f.numeroFactura.trim())) errores.numeroFactura = t.numeroFactura
  for (const campo of ['sucursal', 'puntoVenta'] as const) if (!/^\d{1,4}$/.test(f[campo].trim())) errores[campo] = t[campo]
  if (!motivoDeAnulacionValido(f.motivo, 200)) errores.motivo = t.motivo
  return errores
}
