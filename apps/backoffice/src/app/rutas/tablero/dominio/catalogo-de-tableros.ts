/**
 * Tableros por rol · el catálogo de lo que cada tablero espera ver, en su orden. Los códigos son los de las
 * definiciones de CU-98 (`infra/seeders/minimos/23-indicadores-tableros.json`). Un código que no llegó se muestra «sin datos».
 */
import type { NombreDeIcono } from '@aportaya/ui/icono/icono'

/** El ícono de cada grupo de indicadores: la tarjeta y su título lo comparten, así se reconoce el bloque de un vistazo. */
export const ICONO_DE_GRUPO: Readonly<Record<string, NombreDeIcono>> = {
  'Dinero de clientes': 'moneda',
  'Dinero entrante': 'aporte',
  'Dinero saliente': 'retiro',
  'Mora y fondo de garantía': 'mora',
  Ingresos: 'moneda',
  Resultado: 'moneda',
  'Turnos y entregas': 'entrega',
  Personas: 'persona',
  Grupos: 'grupo',
  Tráfico: 'actividad',
  Latencia: 'reloj',
}

/** Lo que cada tablero espera ver, en su orden. Un código que no llegó se muestra «sin datos», nunca como cero. */
export type Esperado = {
  codigo: string
  nombre: string
  grupo: string
  /** Un problema que solo ocupa lugar cuando existe: en cero o sin datos no se dibuja. */
  soloSiHay?: true
}

/**
 * Dinero que calcula otro servicio con sus propios registros (aportes, garantía, inversiones, grupos, ERP, publicidad): no sale del libro
 * contable, y la tarjeta lo dice. Una tarjeta es de un solo indicador, así que nunca se suma ni se compara con uno del libro.
 */
export const FUERA_DEL_LIBRO: ReadonlySet<string> = new Set([
  'DINERO_EN_MORA',
  'TASA_MORA',
  'PENDIENTES_COBRADOS_PROPIO',
  'PENDIENTES_COBRADOS_RECUPERADO',
  'IMPAGOS_CUBIERTOS',
  'RECUPERACION_CUBIERTO',
  'COBERTURA_FONDO',
  'SALDO_INVERTIDO',
  'POR_COBRAR_VENCIDO',
  'POR_PAGAR_VENCIDO',
  'PRESUPUESTO_CONSUMIDO',
  'VOLUMEN_COMPROMETIDO',
])

export const ESPERADOS_FINANCIERO: readonly Esperado[] = [
  { codigo: 'DINERO_DE_CLIENTES', nombre: 'Dinero de clientes', grupo: 'Dinero de clientes' },
  { codigo: 'DINERO_EN_CUSTODIA', nombre: 'Dinero en custodia', grupo: 'Dinero de clientes' },
  { codigo: 'DINERO_POR_LIQUIDAR', nombre: 'Dinero por liquidar', grupo: 'Dinero de clientes' },
  { codigo: 'DIAS_EN_CAMINO', nombre: 'Días de lo más viejo en camino', grupo: 'Dinero de clientes' },
  { codigo: 'DINERO_DE_NEGOCIOS', nombre: 'Dinero de negocios', grupo: 'Dinero de clientes' },
  { codigo: 'COMISIONES_RETENIDAS', nombre: 'Comisiones e impuestos retenidos', grupo: 'Dinero de clientes' },
  { codigo: 'DEUDA_AL_FONDO', nombre: 'Lo que los morosos le deben al fondo', grupo: 'Dinero de clientes' },
  { codigo: 'NEGATIVO_PERSONAS', nombre: 'Personas, en negativo', grupo: 'Dinero de clientes', soloSiHay: true },
  { codigo: 'NEGATIVO_GRUPOS', nombre: 'Grupos, en negativo', grupo: 'Dinero de clientes', soloSiHay: true },
  { codigo: 'NEGATIVO_FONDO', nombre: 'Fondo de garantía, en negativo', grupo: 'Dinero de clientes', soloSiHay: true },
  { codigo: 'NEGATIVO_SIN_IDENTIFICAR', nombre: 'Dinero sin identificar, en negativo', grupo: 'Dinero de clientes', soloSiHay: true },
  { codigo: 'NEGATIVO_NEGOCIOS', nombre: 'Negocios, en negativo', grupo: 'Dinero de clientes', soloSiHay: true },
  { codigo: 'COBERTURA_DE_CUSTODIA', nombre: 'Cobertura con lo ya en custodia', grupo: 'Dinero de clientes' },
  { codigo: 'DIFERENCIA_DE_CUSTODIA', nombre: 'Sin explicar, con lo ya en custodia', grupo: 'Dinero de clientes' },
  { codigo: 'COBERTURA_CON_LO_EN_CAMINO', nombre: 'Cobertura contando lo que está en camino', grupo: 'Dinero de clientes' },
  { codigo: 'DIFERENCIA_CON_LO_EN_CAMINO', nombre: 'Sin explicar, contando lo que está en camino', grupo: 'Dinero de clientes' },
  { codigo: 'SALDO_CARGADO', nombre: 'Saldo cargado', grupo: 'Dinero entrante' },
  { codigo: 'APORTES_COBRADOS', nombre: 'Aportes cobrados', grupo: 'Dinero entrante' },
  { codigo: 'PENDIENTES_COBRADOS_PROPIO', nombre: 'Pendientes cobrados (pagó tarde)', grupo: 'Dinero entrante' },
  { codigo: 'PENDIENTES_COBRADOS_RECUPERADO', nombre: 'Recuperado de lo cubierto', grupo: 'Dinero entrante' },
  { codigo: 'ENTREGADO_A_PARTICIPANTES', nombre: 'Entregado a participantes', grupo: 'Dinero saliente' },
  { codigo: 'SALDO_RETIRADO', nombre: 'Saldo retirado', grupo: 'Dinero saliente' },
  { codigo: 'RETIROS_PENDIENTES', nombre: 'Retiros pendientes', grupo: 'Dinero saliente' },
  { codigo: 'DIFERENCIAS_CON_PROVEEDOR', nombre: 'Diferencias con el proveedor', grupo: 'Dinero saliente' },
  { codigo: 'SALDO_INVERTIDO', nombre: 'Saldo invertido en el fondo de inversión', grupo: 'Dinero saliente' },
  { codigo: 'DINERO_EN_MORA', nombre: 'Dinero en mora', grupo: 'Mora y fondo de garantía' },
  { codigo: 'TASA_MORA', nombre: 'Tasa de mora', grupo: 'Mora y fondo de garantía' },
  { codigo: 'IMPAGOS_CUBIERTOS', nombre: 'Impagos cubiertos', grupo: 'Mora y fondo de garantía' },
  { codigo: 'RECUPERACION_CUBIERTO', nombre: 'Recuperación de lo cubierto', grupo: 'Mora y fondo de garantía' },
  { codigo: 'COBERTURA_FONDO', nombre: 'Cobertura del fondo', grupo: 'Mora y fondo de garantía' },
  { codigo: 'INTERESES_MORA_COBRADOS', nombre: 'Intereses por mora cobrados', grupo: 'Ingresos' },
  { codigo: 'COMISIONES_COBRADAS', nombre: 'Comisiones cobradas', grupo: 'Ingresos' },
  { codigo: 'INGRESOS_TOTALES', nombre: 'Ingresos asentados', grupo: 'Resultado' },
  { codigo: 'GASTOS_TOTALES', nombre: 'Gastos asentados', grupo: 'Resultado' },
  { codigo: 'RESULTADO', nombre: 'Resultado con lo asentado', grupo: 'Resultado' },
  { codigo: 'TURNOS_NORMALES', nombre: 'Turnos normales', grupo: 'Turnos y entregas' },
  { codigo: 'TURNOS_CIERRE_CICLO', nombre: 'Turnos que cierran ciclo', grupo: 'Turnos y entregas' },
  { codigo: 'ENTREGAS_PENDIENTES', nombre: 'Entregas pendientes', grupo: 'Turnos y entregas' },
  { codigo: 'TIEMPO_TURNO_DESEMBOLSO', nombre: 'Días del turno al desembolso', grupo: 'Turnos y entregas' },
]

export const ESPERADOS_COMERCIAL: readonly Esperado[] = [
  { codigo: 'USUARIOS_NUEVOS', nombre: 'Usuarios nuevos', grupo: 'Personas' },
  { codigo: 'USUARIOS_ACTIVOS', nombre: 'Usuarios activos', grupo: 'Personas' },
  { codigo: 'RETENCION_60D', nombre: 'Retención a 60 días', grupo: 'Personas' },
  { codigo: 'GRUPOS_NUEVOS', nombre: 'Grupos nuevos', grupo: 'Grupos' },
  { codigo: 'GRUPOS_COMPLETOS', nombre: 'Grupos completos', grupo: 'Grupos' },
  { codigo: 'DIAS_LLENADO_GRUPO', nombre: 'Días hasta llenar un grupo', grupo: 'Grupos' },
  { codigo: 'VOLUMEN_COMPROMETIDO', nombre: 'Volumen comprometido', grupo: 'Grupos' },
]

export const ESPERADOS_SISTEMAS: readonly Esperado[] = [
  { codigo: 'SOLICITUDES_TOTALES', nombre: 'Solicitudes', grupo: 'Tráfico' },
  { codigo: 'SOLICITUDES_EXITOSAS', nombre: 'Solicitudes exitosas', grupo: 'Tráfico' },
  { codigo: 'SOLICITUDES_FALLIDAS_4XX', nombre: 'Rechazadas (4xx)', grupo: 'Tráfico' },
  { codigo: 'SOLICITUDES_FALLIDAS_5XX', nombre: 'Fallidas (5xx)', grupo: 'Tráfico' },
  { codigo: 'TASA_ERROR', nombre: 'Tasa de error', grupo: 'Tráfico' },
  { codigo: 'LATENCIA_P50', nombre: 'Latencia p50', grupo: 'Latencia' },
  { codigo: 'LATENCIA_P95', nombre: 'Latencia p95', grupo: 'Latencia' },
  { codigo: 'LATENCIA_P99', nombre: 'Latencia p99', grupo: 'Latencia' },
  { codigo: 'USUARIOS_ACTIVOS_HOY', nombre: 'Usuarios activos', grupo: 'Personas' },
  { codigo: 'ADMINISTRADORES_SIN_CORREO', nombre: 'Administradores sin correo confirmado', grupo: 'Personas' },
]

/** Los pasos del embudo comercial, en orden. Cada servicio cuenta sus hechos del período: no es una cohorte. */
export const EMBUDO: readonly Esperado[] = [
  { codigo: 'USUARIOS_NUEVOS', nombre: 'Se registraron', grupo: 'Embudo' },
  { codigo: 'EMBUDO_KYC_APROBADO', nombre: 'Aprobaron su identidad', grupo: 'Embudo' },
  { codigo: 'EMBUDO_EN_GRUPO', nombre: 'Entraron a su primer grupo', grupo: 'Embudo' },
  { codigo: 'EMBUDO_PRIMER_APORTE', nombre: 'Pagaron su primer aporte', grupo: 'Embudo' },
]
