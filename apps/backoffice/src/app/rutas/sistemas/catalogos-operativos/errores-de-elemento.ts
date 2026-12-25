import type { ErrorParaVista } from '@aportaya/ui/error-de-envio/error-de-envio'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { textosCatalogos } from './textos-catalogos'

const E = textosCatalogos.errores

/** Los datos del formulario de un elemento, tal como los escribe la persona (el orden llega como texto). */
export type FormularioDeElemento = { codigo: string; nombre: string; descripcion: string; orden: string; motivo: string }
export type ErroresDeElemento = Partial<Record<keyof FormularioDeElemento, string>>

const CODIGO = /^[A-Z0-9][A-Z0-9_-]{1,59}$/

/** Las mismas reglas que `EntradaCrearElementoCatalogo`/`EntradaEditarElementoCatalogo` del contrato, campo por campo. */
export function validarElemento(f: FormularioDeElemento, conCodigo: boolean): ErroresDeElemento {
  const errores: ErroresDeElemento = {}
  if (conCodigo && !CODIGO.test(f.codigo.trim())) errores.codigo = E.codigo
  const nombre = f.nombre.trim().length
  if (nombre < 2 || nombre > 120) errores.nombre = E.nombre
  const descripcion = f.descripcion.trim().length
  if (descripcion < 1 || descripcion > 400) errores.descripcion = E.descripcion
  if (!/^\d{1,4}$/.test(f.orden.trim())) errores.orden = E.orden
  if (f.motivo.trim().length < 5) errores.motivo = E.motivo
  return errores
}

/**
 * Lleva el rechazo del servidor a su campo cuando lo tiene (código repetido) y, si no, a un mensaje accionable. Nunca
 * muestra el error crudo: los códigos `AP-CU130-1x` de `auditoria.yaml` tienen su texto acá.
 */
export function errorDelServidor(e: ErrorTraducido | null | undefined): { campos: ErroresDeElemento; general: ErrorParaVista | null } {
  const trazaId = e?.trazaId
  // Sin el interceptor (pruebas, o un error previo a él) llega el HttpErrorResponse crudo, con `status` en vez de `estado`.
  const crudo = e as { status?: number; error?: { codigo?: string } } | null | undefined
  const estado = e?.estado ?? crudo?.status
  switch (e?.codigo ?? crudo?.error?.codigo) {
    case 'AP-CU130-11':
      return { campos: { codigo: E.codigoRepetido }, general: null }
    case 'AP-CU130-12':
      return { campos: {}, general: { mensaje: E.versionVieja, trazaId } }
    case 'AP-CU130-13':
      return { campos: {}, general: { mensaje: E.dadoDeBaja, trazaId } }
  }
  if (estado === 403) return { campos: {}, general: { mensaje: E.sinPermiso, trazaId } }
  if (estado === 400 || estado === 422) return { campos: {}, general: { mensaje: E.rechazado, trazaId } }
  if (e?.sinConexion || e?.tiempoAgotado) return { campos: {}, general: { mensaje: e.mensaje, trazaId } }
  return { campos: {}, general: { mensaje: E.generico, trazaId } }
}
