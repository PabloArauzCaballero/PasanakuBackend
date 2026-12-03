/** EJEC-18 · textos de «Cargar pagos simulados» (solo entornos de prueba). */
export const textosPagosSimulados = {
  titulo: 'Cargar pagos simulados',
  proposito:
    'Solo en el entorno de prueba: simular que la pasarela avisa los pagos de un periodo. Cada aviso va firmado por el mismo camino que la pasarela real y repetirlo no acredita dos veces.',
  rotulo: 'Entorno de prueba: pagos simulados. Nada de esto mueve dinero real.',
  soloAdministracion: 'Simular pagos es de quien administra la plataforma.',
  noDisponible: 'Este entorno no tiene pasarela simulada: acá los pagos los avisa la pasarela real.',
  grupo: 'Grupo',
  elegirGrupo: 'Elegí un grupo',
  periodo: 'Periodo',
  elegirPeriodo: 'Elegí un periodo',
  periodoDe: (id: string) => `Periodo ${id.slice(0, 8)}`,
  sinGrupo: 'Elegí un grupo para ver sus pagos con orden simulada.',
  vacio: 'Este grupo no tiene pagos esperando a la pasarela simulada.',
  explicacionVacio: 'Aparecen cuando alguien paga una cuota con la pasarela simulada activa. Las cuotas sin pago no se simulan desde acá. Si aportes se reinició, los pagos anteriores ya no se pueden simular: pagá una cuota nueva.',
  tabla: 'Pagos del periodo',
  columnas: { pagoId: 'Pago', monto: 'Monto', estadoAviso: 'Aviso de la pasarela' },
  estados: { SIN_AVISO: 'Esperando aviso', PROCESADO: 'Confirmado', DESCARTADO: 'Rechazado' } as Readonly<Record<string, string>>,
  resultados: { PROCESADO: 'Confirmado', DUPLICADO: 'Ya tenía un aviso (no se duplicó): su estado real está en la tabla', DESCARTADO: 'Rechazado', NO_ES_DEL_PERIODO: 'No es de este periodo' } as Readonly<Record<string, string>>,
  simularElegidos: (n: number) => (n === 1 ? 'Simular el pago elegido' : `Simular los ${n} pagos elegidos`),
  simularTodos: 'Simular todos los pendientes',
  sinElegidos: 'Elegí al menos un pago, o simulá todos los pendientes.',
  sinPendientes: 'No queda ningún pago esperando aviso en este periodo.',
  resultadoTitulo: 'Resultado del último envío',
  fallo: 'No pudimos simular los avisos. Lo que ya se confirmó quedó confirmado; podés reintentar sin duplicar.',
  rechazos: {
    'AP-CU100-12': 'El aviso no pasó la verificación de firma: revisá que el proveedor de prueba esté activo con su webhook.',
    'AP-CU100-13': 'La selección no concuerda. Elegí pagos o simulá todos los pendientes.',
  } as Readonly<Record<string, string>>,
  /** R18-01 · la ruta pegada donde el simulador no existe (producción): neutra, sin rótulo de prueba. */
  noEncontrada: {
    titulo: 'No encontramos esta página',
    explicacion: 'La dirección no existe en este backoffice o ya no está disponible. Volvé al tablero y entrá desde el menú.',
    volver: 'Ir al tablero',
  },
} as const
