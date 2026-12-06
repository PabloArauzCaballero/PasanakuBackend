/**
 * MKT Ola 2 · CU-143/144/145 · Las formas del contrato que consume el alta del socio en el backoffice.
 *
 * Copiadas de `publicidad.yaml` 1.4.0 (`ExpedienteDeSocio`, `PaginaDeExpedientes`, `ImportacionDeCatalogo`,
 * `EntradaInvitacionAlPortal`) y `nucleo-financiero.yaml` 1.10.0 (`CuentaBancariaDeSocio`), CONGELADOS en la Ola 2.
 * `clientes/angular` todavía no los genera (no es de este lote): cuando los genere, estos tipos se reemplazan por los
 * generados sin cambiar las pantallas.
 */
export type EstadoExpediente = 'BORRADOR' | 'EN_REVISION' | 'OBSERVADO' | 'APROBADO' | 'RECHAZADO'
export const ESTADOS_DE_EXPEDIENTE: readonly EstadoExpediente[] = ['BORRADOR', 'EN_REVISION', 'OBSERVADO', 'APROBADO', 'RECHAZADO']

export type ExpedienteEnLista = { socioId: string; razonSocial: string; estado: EstadoExpediente; faltantes: number; creadoEn: string }
export type PaginaDeExpedientes = { items: ExpedienteEnLista[]; proximoCursor?: string | null }

export type TipoDeDocumento = 'NIT' | 'MATRICULA_SEPREC' | 'PODER_REPRESENTANTE' | 'OTRO'
export type DocumentoDeSocio = {
  documentoId: string
  tipo: TipoDeDocumento
  tipoContenido: 'application/pdf' | 'image/jpeg' | 'image/png'
  tamanoBytes: number
  huellaSha256: string
  estado: 'VIGENTE' | 'REEMPLAZADO'
  creadoEn: string
}

export type ResultadoDeCribado = 'SIN_COINCIDENCIA' | 'COINCIDENCIA_POTENCIAL' | 'CONFIRMADA' | 'DESCARTADA'
export type EstadoDeVerificacion = 'PENDIENTE' | 'VERIFICADO' | 'RECHAZADO' | 'VENCIDO'

export type Faltante =
  | 'DOCUMENTO_NIT'
  | 'DOCUMENTO_MATRICULA_SEPREC'
  | 'DOCUMENTO_PODER_REPRESENTANTE'
  | 'REPRESENTANTE_LEGAL'
  | 'KYC_REPRESENTANTE'
  | 'CRIBADO'
  | 'CUENTA_BANCARIA_VERIFICADA'

export type ExpedienteDeSocio = {
  socioId: string
  razonSocial: string
  nit?: string
  matriculaSeprec?: string | null
  domicilioLegal?: string | null
  estadoSocio: 'POSTULADO' | 'ACTIVO' | 'SUSPENDIDO' | 'DADO_DE_BAJA'
  estado: EstadoExpediente
  documentos: DocumentoDeSocio[]
  representanteLegal?: { usuarioId: string; nombre: string; kycAprobado: boolean } | null
  cribado?: { cribadoId: string; resultado: ResultadoDeCribado } | null
  cuentaBancaria?: { enmascarado: string; estadoVerificacion: EstadoDeVerificacion } | null
  faltantes: Faltante[]
  motivoDecision?: string | null
  abiertoPorMi?: boolean
  resueltoEn?: string | null
  creadoEn: string
}

export type DecisionDeExpediente = 'APROBAR' | 'OBSERVAR' | 'RECHAZAR'

/** `CuentaBancariaDeSocio`: nunca el número completo. */
export type CuentaDelNegocio = {
  instrumentoId: string
  entidadFinanciera: string
  enmascarado: string
  titularNombre: string
  moneda: 'BOB'
  estadoVerificacion: EstadoDeVerificacion
  bloqueadoHasta?: string | null
  verificadoEn?: string | null
}
export type EntradaCuentaDelNegocio = { entidadFinanciera: string; numeroCuenta: string; titularNombre: string; titularDocumento: string }

export type ColumnaDeImportacion = 'titulo' | 'texto' | 'precio' | 'stock' | 'entregaEstimadaDias' | 'categoria' | 'imagen' | 'vigenteHasta'
export const COLUMNAS_DE_IMPORTACION: readonly ColumnaDeImportacion[] = ['titulo', 'texto', 'precio', 'stock', 'entregaEstimadaDias', 'categoria', 'imagen', 'vigenteHasta']
export type ErrorDeCelda = { columna: ColumnaDeImportacion; codigo: string; mensaje: string }
export type FilaDeImportacion = {
  numeroFila: number
  estado: 'VALIDA' | 'CON_ERROR' | 'CREADA'
  datos: Partial<Record<ColumnaDeImportacion, string | null>>
  errores: ErrorDeCelda[]
  publicacionId?: string | null
}
export type ImportacionDeCatalogo = {
  importacionId: string
  socioId: string
  formato: 'CSV' | 'XLSX'
  estado: 'CON_ERRORES' | 'LISTA' | 'CONFIRMADA' | 'DESCARTADA'
  filasTotal: number
  filasValidas: number
  filasConError: number
  filas: FilaDeImportacion[]
  proximoCursor?: string | null
  creadaEn: string
  confirmadaEn?: string | null
}

export type EntradaInvitacionAlPortal = { correo: string; nombre: string; rol: 'ADMIN' | 'VENTAS' | 'ATENCION' }
export type UsuarioDelSocio = {
  representanteId: string
  usuarioId: string
  nombre: string
  correoEnmascarado?: string | null
  rol: 'ADMIN' | 'VENTAS' | 'ATENCION'
  estado: 'ACTIVO' | 'REVOCADO'
  creadoEn: string
}
