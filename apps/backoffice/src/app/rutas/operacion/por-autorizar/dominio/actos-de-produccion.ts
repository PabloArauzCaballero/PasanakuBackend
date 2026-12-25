import type { CorridaPorAprobar } from 'clientes/angular/inversiones/model/corridaPorAprobar'
import type { ProveedorPorActivar } from 'clientes/angular/aportes/model/proveedorPorActivar'
import type { SustitucionPendiente } from 'clientes/angular/grupos/model/sustitucionPendiente'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { textosDeActos as T } from '../textos-de-actos'
import type { Pendiente } from './pendientes'

/** Los tres actos sin importe propio (R-TAR-31, R-INV-20 y R-GRP-23), con cómo está hoy y cómo queda si se aprueba. */
export const deProveedor = (r: ProveedorPorActivar): Pendiente => ({
  id: r.proveedorId, titulo: r.nombre, moneda: 'BOB', motivo: T.tipos[r.tipo], detalle: r.motivo, solicitadoPor: r.solicitadoPor, solicitadoEn: r.solicitadoEn, impedimento: r.impedimento,
  cambio: T.proveedor.cambio(r.prioridad),
  datos: [
    { nombre: T.proveedor.codigo, texto: r.codigo },
    { nombre: T.proveedor.direccion, texto: r.urlBase },
    { nombre: T.proveedor.comision, texto: T.proveedor.porcentaje(r.comisionPorcentual) },
    { nombre: T.proveedor.avisa, texto: r.soportaWebhook ? T.si : T.no },
    { nombre: T.proveedor.consulta, texto: r.soportaConsultaEstado ? T.si : T.no },
  ],
  cifras: [{ nombre: T.proveedor.fija, monto: r.comisionFija }],
})

export const deCorrida = (r: CorridaPorAprobar): Pendiente => ({
  id: r.corridaId, titulo: T.corrida[r.operacion].titulo, motivo: '', detalle: r.motivo, solicitadoPor: r.solicitadaPor, solicitadoEn: r.solicitadaEn, impedimento: r.impedimento,
  cambio: T.corrida[r.operacion].cambio(r.alcance),
  datos: r.fecha ? [{ nombre: T.corrida.dia, texto: r.fecha.split('-').reverse().join('/') }] : [],
  cifras: [],
})

export const deSustitucion = (r: SustitucionPendiente): Pendiente => ({
  id: r.pedidoId, dentroDe: r.grupoId, titulo: r.grupoNombre, motivo: '', detalle: r.motivo, solicitadoPor: r.solicitadaPor, solicitadoEn: r.solicitadaEn, impedimento: r.impedimento,
  cambio: T.sustitucion.cambio,
  datos: [
    { nombre: T.sustitucion.vence, texto: formatearFecha(r.venceEn) },
    { nombre: T.sustitucion.sale, id: r.salienteUsuarioId },
    { nombre: T.sustitucion.entra, id: r.entranteUsuarioId },
    { nombre: T.sustitucion.grupo, id: r.grupoId },
  ],
  cifras: [],
})
