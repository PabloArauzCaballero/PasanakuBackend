import type { PlazoPendiente } from '../dominio/cu06-plazos'

/** Dónde se atiende cada uno y con qué códigos se abre: los mismos de su ruta. Sin `ruta`, todavía no hay pantalla. */
type Destino = { texto: string; ruta?: string; ir?: string; codigos?: readonly string[] }

export const textosPlazos = {
  titulo: 'Plazos de Cumplimiento',
  proposito: 'Lo que ya venció y lo que vence pronto, en un solo lugar. Que algo venza no cambia nada solo: lo atiende una persona.',
  tabla: 'plazos',
  vacio: 'No hay nada vencido ni por vencer.',
  explicacionVacio: 'Los plazos aparecen acá unos días antes de su fecha.',
  ayuda: 'Busca por tipo, detalle o situación en la página cargada: el servidor no admite búsqueda.',
  columnas: { tipo: 'Qué hay que hacer', referencia: 'Detalle', venceEl: 'Vence el', situacion: 'Situación' },
  sinPantalla: 'Se registra fuera de esta pantalla',
  sinDefinir: 'Cumplimiento todavía no definió cuánto puede esperar una alerta sin analista. Hasta que lo haga, se muestran sin fecha.',
  tipos: {
    REVISION_CONOCIMIENTO: { texto: 'Revisar a un participante' },
    RECLAMO: { texto: 'Responder un reclamo', ruta: '/operacion/reclamos', ir: 'Ir a reclamos', codigos: ['RECLAMO_VER'] },
    OFICIO: { texto: 'Responder a una autoridad', ruta: '/cumplimiento/uif/requerimientos', ir: 'Ir a requerimientos', codigos: ['REQUERIMIENTO_AUTORIDAD_VER', 'OFICIAL_CUMPLIMIENTO', 'AUDITORIA_LEER'] },
    REPORTE: { texto: 'Enviar un reporte', ruta: '/cumplimiento/uif/reportes', ir: 'Ir a reportes', codigos: ['CUMPLIMIENTO_REPORTAR', 'AUDITORIA_LEER'] },
    CONTINUIDAD: { texto: 'Probar un plan de continuidad', ruta: '/cumplimiento/continuidad', ir: 'Ir a continuidad', codigos: ['RESPONSABLE_RIESGOS', 'AUDITORIA_LEER'] },
    ALERTA_SIN_ANALISTA: { texto: 'Tomar una alerta', ruta: '/cumplimiento/alertas', ir: 'Ir a alertas', codigos: ['CUMPLIMIENTO_ALERTAS'] },
  } satisfies Record<PlazoPendiente['tipo'], Destino> as Record<PlazoPendiente['tipo'], Destino>,
  severidades: { CRITICA: 'Crítica', ALTA: 'Alta', MEDIA: 'Media', BAJA: 'Baja' } as Record<string, string>,
  resumen: (vencidos: number, porVencer: number) => `${vencidos === 1 ? '1 vencido' : `${vencidos} vencidos`} y ${porVencer} por vencer.`,
}
