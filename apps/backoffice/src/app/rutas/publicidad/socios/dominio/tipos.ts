/**
 * MKT Ola 2 · CU-143/144/145 · Las formas del contrato que consume el alta del socio en el backoffice.
 *
 * Copiadas de `publicidad.yaml` 3.0.0 (`ExpedienteDeSocio`, `PaginaDeExpedientes`, `ImportacionDeCatalogo`,
 * `EntradaInvitacionAlPortal`) y `nucleo-financiero.yaml` 1.10.0 (`CuentaBancariaDeSocio`), escritas a mano.
 * `clientes/angular` todavía no los genera (no es de este lote): cuando los genere, estos tipos se reemplazan por los
 * generados sin cambiar las pantallas.
 */
export type EstadoExpediente = 'BORRADOR' | 'EN_REVISION' | 'OBSERVADO' | 'APROBADO' | 'RECHAZADO'
export const ESTADOS_DE_EXPEDIENTE: readonly EstadoExpediente[] = ['BORRADOR', 'EN_REVISION', 'OBSERVADO', 'APROBADO', 'RECHAZADO']

export type ExpedienteEnLista = { socioId: string; razonSocial: string; estado: EstadoExpediente; faltantes: number; creadoEn: string; sinAdministrador: boolean }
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
  reservado: boolean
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
  | 'BENEFICIARIOS_FINALES'
  | 'CRIBADO_BENEFICIARIOS'
  | 'COINCIDENCIA_SIN_RESOLVER'
  | 'COINCIDENCIA_CONFIRMADA'
  | 'CUENTA_BANCARIA_VERIFICADA'

/** E7 · D.S. 4904, art. 17: en este orden; el siguiente solo si no hay nadie en el anterior. */
export type CriterioDeBeneficiario = 'PARTICIPACION' | 'CONTROL' | 'ALTA_GERENCIA'
export type BeneficiarioFinal = {
  beneficiarioId: string
  nombre: string
  documentoEnmascarado: string
  criterio: CriterioDeBeneficiario
  porcentaje?: string | null
  expuestoPoliticamente: boolean
  resultadoCribado?: ResultadoDeCribado | null
}
export type EntradaBeneficiario = { nombre: string; documento: string; criterio: CriterioDeBeneficiario; porcentaje?: string | null; expuestoPoliticamente: boolean }

/** El primer paso pendiente, según el servidor: ahí retoma el asistente quien vuelve otro día u otra persona. */
export type PasoActual = 'DATOS' | 'DOCUMENTOS' | 'PERSONAS' | 'CUENTA' | 'DECISION' | 'PAQUETE' | 'ACCESOS' | 'LISTO' | 'RECHAZADO'

export type DatosDelNegocio = {
  razonSocial: string
  nit: string
  matriculaSeprec: string
  domicilioLegal: string
  rubro?: string | null
  emailContacto: string
  telefonoContacto?: string | null
}

/** Lo que encontró un control en listas. Sigue aunque esa persona ya no figure en el alta (R-PUB-35). */
export type CoincidenciaDelExpediente = {
  cribadoId: string
  sobre: 'NEGOCIO' | 'BENEFICIARIO'
  nombre: string
  estado: 'SIN_RESOLVER' | 'CONFIRMADA' | 'LIBERADA' | 'DESCARTADA'
  /** `false`: es de un control anterior. */
  vigente: boolean
  hechaEn: string
  resueltaEn?: string | null
  liberadaEn?: string | null
}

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
  /** Algún control en listas se hizo contra registros inventados (TEST). */
  listasSimuladas?: boolean
  coincidencias?: CoincidenciaDelExpediente[]
  cuentaBancaria?: { enmascarado: string; estadoVerificacion: EstadoDeVerificacion } | null
  faltantes: Faltante[]
  motivoDecision?: string | null
  abiertoPorMi?: boolean
  /** Quien cargó algo del expediente no lo resuelve (R-PUB-30). */
  cargadoPorMi?: boolean
  version?: number
  rubro?: string | null
  emailContacto?: string
  telefonoContacto?: string | null
  beneficiarios?: BeneficiarioFinal[]
  umbralDeParticipacion?: string
  paquete?: { paqueteId: string; nombre: string } | null
  usuariosActivos?: number
  pasoActual?: PasoActual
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

export type PlantillaDeAcceso = 'ADMIN' | 'VENTAS' | 'ATENCION' | 'A_MEDIDA'
/** Teléfono y nacimiento: solo si el correo todavía no tiene cuenta (422 AP-CU145-09 los pide). */
export type EntradaInvitacionAlPortal = { correo: string; nombre: string; rol: PlantillaDeAcceso; telefono?: string; fechaNacimiento?: string }
export type EstadoDeAcceso = 'INVITACION_PENDIENTE' | 'INVITACION_VENCIDA' | 'ACTIVO' | 'SIN_ACCESO' | 'SIN_DATO'
/** Vinculada al negocio antes de que existieran los roles: no entra hasta que alguien le asigne uno. */
export type PersonaSinRol = { representanteId: string; nombre: string; correoEnmascarado?: string | null; desde: string; version: number }

export type UsuarioDelSocio = {
  representanteId: string
  usuarioId: string
  nombre: string
  correoEnmascarado?: string | null
  /** El rol de 1.4.0; para mostrar vale `plantilla`, que distingue «a medida». */
  rol: PlantillaDeAcceso
  plantilla?: PlantillaDeAcceso
  estado: 'ACTIVO' | 'REVOCADO'
  creadoEn: string
  version?: number
  acceso?: { estado: EstadoDeAcceso; invitacionVenceEn?: string | null }
  invitacionEnviada?: boolean | null
}

/** CU-175 · Un tope vacío es «sin tope». Sin precio: es una decisión comercial pendiente. */
export type ContenidoDePaquete = {
  nombre: string
  descripcion: string
  maxProductos?: number | null
  maxSucursales?: number | null
  maxUsuarios?: number | null
  incluyeChat: boolean
  incluyePublicidad: boolean
  incluyeImportacion: boolean
  todasLasCategorias: boolean
  categorias: string[]
}
export type Paquete = ContenidoDePaquete & { paqueteId: string; codigo: string; estado: 'ACTIVO' | 'RETIRADO'; version: number; negocios: number }
export type ListaDePaquetes = { items: Paquete[]; categoriasDisponibles: { codigo: string; nombre: string }[] }
export type PaqueteDelSocio = { paquete: Paquete; vigenteDesde: string; uso: { productos: number; usuarios: number } }
