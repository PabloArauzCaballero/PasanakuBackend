import type { NombreDeIcono } from '@aportaya/ui/icono/icono'

/** Los textos del tablero, en voz de marca. */
export const textosTablero = {
  titulo: 'Tablero',
  proposito: 'Qué requiere tu acción hoy, según tu rol, y a qué sección podés entrar.',
  accion: {
    titulo: 'Requiere tu acción',
    explicacion: 'Miramos la primera fila de cada bandeja que tu rol puede atender. Decimos si hay algo pendiente; la cantidad la ves en la bandeja.',
    actualizar: 'Actualizar',
    sinBandejas: 'Tu rol no atiende ninguna bandeja con pendientes. Usá los accesos de abajo para entrar a tu sección.',
    cargando: 'Consultando la bandeja',
    pendientes: 'Hay pendientes',
    alDia: 'Al día',
    error: 'No pudimos consultarla',
    reintentar: 'Reintentar',
    abrir: 'Abrir bandeja',
    consultadaEl: 'Consultada',
    intentoEl: 'Último intento',
    traza: 'Código de seguimiento',
  },
  monitoreo: {
    titulo: 'Monitoreo',
    explicacion: 'Indicadores de la plataforma. Solo mostramos los que un servicio publica; el resto lo decimos.',
    noDisponible: 'Indicador no disponible',
    indicadores: <{ id: string; icono: NombreDeIcono; titulo: string; motivo: string }[]>[
      { id: 'integraciones', icono: 'enlace', titulo: 'Salud de integraciones', motivo: 'Todavía no se registra el estado de los proveedores externos; cuando se registre, aparece acá.' },
      { id: 'conciliacion', icono: 'balanza', titulo: 'Conciliación del día', motivo: 'No hay proyección de la conciliación diaria: el resultado se ve en la bandeja de operación.' },
    ],
  },
  accesos: { titulo: 'Accesos' },
  porRol: {
    financiero: {
      titulo: 'Tablero financiero',
      proposito: 'Lo que entró, lo que salió, la mora y el fondo de garantía, calculado desde el mayor y cada servicio dueño.',
    },
    sistemas: {
      titulo: 'Tablero de sistemas',
      proposito: 'Cuánto se usó la plataforma, cuánto falló y cuánto tardó, desde OpenTelemetry.',
    },
    comercial: {
      titulo: 'Tablero comercial',
      proposito: 'Cuántas personas llegan, cuántas se quedan y cuánto dinero comprometen los grupos.',
    },
    granularidad: 'Ver por',
    segmentos: [
      { valor: 'dia', texto: 'Día' },
      { valor: 'mes', texto: 'Mes' },
      { valor: 'anio', texto: 'Año' },
    ],
    campo: { dia: 'Día', mes: 'Mes', anio: 'Año' },
    cargando: 'Consultando los indicadores',
    vacio:
      'Todavía no hay indicadores de este período. Se calculan cada día de madrugada para el día anterior, y el mes y el año recién al terminar: elegí un período cerrado.',
    enCurso: 'Elegiste un período que todavía no terminó: sus indicadores se publican cuando cierre.',
    provisorio: 'Algún indicador de este período es provisorio: puede cambiar.',
    sinDatos: 'Sin datos en el período',
    sinDatosExplicacion: 'El servicio dueño todavía no lo informó.',
    motivos: {
      SIN_DATOS: 'No hubo nada que medir en este período.',
      MUESTRA_INSUFICIENTE: 'Hay muy pocos casos para publicarlo.',
      NO_IMPLEMENTADO: 'Todavía no se puede calcular.',
      FUENTE_NO_CONFIGURADA: 'La fuente de este dato no está disponible.',
      SIN_HISTORIA: 'Es una foto del momento y no se tomó al cerrar el período. No se puede reconstruir.',
    },
    corregido: 'Corregido después de publicarse.',
    diferencia: {
      falta: { titulo: 'Falta plata', explicacion: 'Hay menos de lo que tendría que haber.' },
      sobra: { titulo: 'Sobra plata', explicacion: 'Hay que explicarla: puede tapar un faltante del mismo tamaño.' },
      negativo: { titulo: 'En negativo', explicacion: 'Salió de esta cuenta más de lo que tenía. No paga lo que se debe en otra.' },
      cuadra: { titulo: 'Cuadra', explicacion: 'Hay exactamente lo que tendría que haber.' },
    },
    suprimido: 'Oculto por privacidad',
    ocultoPor: {
      POCAS_PERSONAS: (minimo?: number) =>
        minimo ? `Hay menos de ${minimo} personas detrás: mostrarlo las identificaría.` : 'Hay muy pocas personas detrás: mostrarlo las identificaría.',
      UNA_PARTE_DOMINA: () => 'Casi todo este importe es de una sola persona: mostrarlo diría cuánto movió.',
      SIN_MEDIR: () => 'No sabemos cuántas personas hay detrás, así que no se va a publicar.',
      SOLO_LIBRO: () => 'Lo ven solo Tesorería, Contabilidad y Auditoría.',
      SOLO_POR_MES: () => 'Se publica por mes, no por día. Elegí un mes que haya cerrado hace más de una semana.',
      FALTAN_MESES: () => 'El año se muestra cuando están publicados sus doce meses.',
      TODAVIA_NO: () => 'Se publica una semana después del cierre, y desde ahí no cambia.',
      FUERA_DE_PLAZO: () => 'No estaba listo cuando se publicó el mes. Lo publicado no cambia después.',
    },
    verLista: (pantalla: string) => `Ver ${pantalla.charAt(0).toLowerCase()}${pantalla.slice(1)}`,
    listasSinPeriodo: 'Las listas muestran todo lo registrado, no solo el período elegido.',
    datosDesde: (periodo: string) => `Hay datos desde ${periodo}`,
    haceUnAnio: (valor: string) => `Mismo mes del año pasado: ${valor}`,
    casos: (n: number) => (n === 1 ? 'Sobre 1 caso' : `Sobre ${n} casos`),
    embudo: {
      titulo: 'Embudo de alta',
      explicacion: 'Cuántas personas dieron cada paso en el período. Cada paso cuenta sus propios hechos: no es la misma cohorte.',
    },
    calculo: 'Cada número sale del servicio dueño del dato y declara su fórmula en el catálogo de indicadores.',
    endpoints: {
      titulo: 'Endpoints de hoy',
      explicacion: 'Desde la medianoche hasta ahora: cuántas veces se llamó cada ruta, cuántas fallaron y cuánto tardó el 95 % de las llamadas.',
      cargando: 'Consultando el tráfico de hoy',
      vacio: 'Todavía nadie llamó a la plataforma hoy.',
      ayudaBusqueda: 'Busca por servicio, método o ruta plantilla.',
      sinFuente: 'No pudimos leer el tráfico: el colector de métricas no respondió. Esto no significa que no haya habido llamadas.',
    },
  },
}
