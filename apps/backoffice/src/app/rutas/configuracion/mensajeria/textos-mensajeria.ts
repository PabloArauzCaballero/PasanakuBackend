import type { Tono } from '@aportaya/ui/tono/tono'

/**
 * L11 · Textos propios de Mensajería (estados reales, revisión de cuatro ojos y formularios). Viven acá y no en
 * `configuracion/textos.ts`, que comparten otros carriles. Ninguno dice «no disponible»: cada vacío dice qué significa.
 */
export const RUTA_PROVEEDORES = '/sistemas/proveedores'

export const CANALES: Readonly<Record<string, string>> = { CORREO: 'Correo', SMS: 'SMS', WHATSAPP: 'WhatsApp', PUSH: 'Notificación push', IN_APP: 'En la app', LLAMADA_VOZ: 'Llamada de voz' }
export const canalLegible = (canal: string) => CANALES[canal] ?? canal

/** Estado de un canal: chip (texto + tono, nunca solo color) y qué hacer. */
export const ESTADOS_DE_CANAL: Readonly<Record<string, { chip: string; tono: Tono }>> = {
  SIN_CONFIGURAR: { chip: 'Sin configurar', tono: 'error' },
  SIMULADO: { chip: 'Simulado', tono: 'aviso' },
  INACTIVO: { chip: 'Inactivo', tono: 'aviso' },
  ACTIVO: { chip: 'Activo', tono: 'ok' },
}

export function explicacionDeCanal(estado: string, inactivos: number): string {
  switch (estado) {
    case 'SIN_CONFIGURAR': return 'Sin configurar: no hay proveedor para este canal. Dalo de alta en Sistemas → Proveedores.'
    case 'SIMULADO': return 'Simulado: los envíos no salen de verdad; falta conectar la integración real.'
    case 'INACTIVO': return `Inactivo: hay ${inactivos} ${inactivos === 1 ? 'proveedor dado' : 'proveedores dados'} de alta pero ninguno activo.`
    case 'ACTIVO': return 'Activo'
    default: return 'Estado desconocido: actualizá la pantalla.'
  }
}

export const textosMensajeria = {
  proposito: 'Qué plantilla rige cada mensaje, quién la revisó y cómo salieron los envíos. No se muestran destinatarios ni contenido enviado.',
  aviso: 'Proponer una plantilla o una versión exige ADMIN_PLATAFORMA y la aprueba otra persona (cuatro ojos). No se muestran destinatarios ni contenido enviado.',
  estado: {
    titulo: 'Estado de la mensajería',
    cargando: 'Cargando el estado de la mensajería',
    vacio: 'No hay canales que informar.',
    vacioAyuda: 'El servicio de notificaciones no devolvió canales. Recargá la pantalla; si sigue vacío, revisá la configuración del servicio.',
    despachoApagado: 'El despachador está apagado: los mensajes quedan en cola. Se enciende con NOTIFICACIONES_DESPACHO_HABILITADO=true en el entorno.',
    despachoEncendido: 'Despachador encendido: los mensajes en cola salen por el proveedor activo de cada canal.',
    irAProveedores: 'Ir a Sistemas → Proveedores',
  },
  nulos: {
    vigenteHasta: 'Sin fecha de fin (vigente)',
    codigoError: 'Sin error',
    pendienteDeEntrega: 'Todavía sin entregar',
    noEntregado: 'No se entregó',
    porDefecto: 'Sin datos todavía',
  },
  revision: <Record<string, { texto: string; tono: Tono }>>{
    PENDIENTE: { texto: 'Pendiente de revisión', tono: 'aviso' },
    APROBADA: { texto: 'Aprobada', tono: 'ok' },
    RECHAZADA: { texto: 'Rechazada', tono: 'error' },
    SIN_FLUJO: { texto: 'Aprobada (anterior al flujo)', tono: 'neutro' },
  },
  acciones: { nuevaPlantilla: 'Nueva plantilla', nuevaVersion: 'Nueva versión', revisar: 'Revisar' },
  avisos: {
    propuesta: (codigo: string, version: number) => `Se propuso ${codigo} v${version}. Queda pendiente hasta que otra persona la revise.`,
    aprobada: (codigo: string, version: number) => `${codigo} v${version} quedó aprobada.`,
    rechazada: (codigo: string, version: number) => `${codigo} v${version} quedó rechazada con su motivo.`,
  },
  revisar: {
    titulo: (codigo: string, version: number) => `Revisar ${codigo} v${version}`,
    aprobar: 'Aprobar versión',
    rechazar: 'Rechazar versión',
    motivo: 'Motivo del rechazo',
    motivoAyuda: 'Entre 3 y 300 caracteres. Lo lee quien propuso la versión.',
    propia: 'No podés aprobar una versión que propusiste vos: tiene que revisarla otro operador.',
    yaRevisada: (estado: string) => `Esta versión ya fue revisada (${estado}). No queda nada por decidir.`,
    sinAsunto: 'Sin asunto (el canal no lo usa)',
    sinVariables: 'Sin variables: el texto es fijo.',
  },
  errores: {
    porCodigo: <Record<string, { mensaje: string; campo?: string }>>{
      'AP-CU80-08': { mensaje: 'Ya existe una plantilla con ese código. Elegí otro.', campo: 'codigo' },
      'AP-CU80-09': { mensaje: 'Ese evento no está en el catálogo de eventos notificables. Revisá cómo se escribe.', campo: 'evento' },
      'AP-CU80-10': { mensaje: 'No podés aprobar una versión que propusiste vos: tiene que revisarla otro operador.' },
      'AP-CU80-11': { mensaje: 'Ya la revisó otra persona; recargá la lista para ver cómo quedó.' },
      'AP-CU80-12': { mensaje: 'Las variables no coinciden con las marcas {{…}} del asunto y el cuerpo. Revisá que no falte ni sobre ninguna.', campo: 'variables' },
      'AP-CU80-13': { mensaje: 'Esa plantilla o versión ya no existe. Recargá la lista.' },
    },
    sinPermiso: 'Tu rol no puede modificar plantillas: hace falta ADMIN_PLATAFORMA. Pedíselo a quien administra los accesos.',
    invalido: 'El servidor rechazó algún dato. Revisá los campos y probá de nuevo.',
    generico: 'No se pudo completar. Probá de nuevo en un momento; lo que escribiste sigue acá.',
  },
}
