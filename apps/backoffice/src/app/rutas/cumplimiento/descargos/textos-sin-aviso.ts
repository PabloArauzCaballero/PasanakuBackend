/** R-GAR-21 · expedientes a los que nunca les constó el aviso (sin datos de personas ni de cuentas). */
export const textosSinAviso = {
  titulo: 'Expedientes sin aviso',
  proposito:
    'Son expedientes abiertos cuyo plazo ya habría vencido, pero no consta que la persona recibiera el aviso. No quedan firmes ni se ejecutan solos. Revisá cada uno y, si corresponde, pedí que se le avise de nuevo.',
  tabla: 'Expedientes sin aviso',
  vacio: 'No hay expedientes sin aviso.',
  explicacionVacio: 'A cada persona con un expediente abierto le consta su aviso. No hace falta hacer nada.',
  columnas: { codigo: 'Expediente', falta: 'Aviso que falta', desde: 'Desde', habriaVencido: 'Habría vencido', restringida: 'Restricción' },
  avisos: { DESCARGO_HABILITADO: 'Que se abrió el expediente', DESCARGO_RESUELTO: 'Que se rechazó su descargo' } as Readonly<Record<string, string>>,
  restringida: 'Tiene una restricción vigente',
  sinRestriccion: 'Sin restricción',
  avisar: 'Avisar de nuevo',
  avisando: 'Pidiendo…',
  pregunta: '¿Avisar de nuevo a la persona?',
  consecuencia: (codigo: string) =>
    `Se le vuelve a avisar del expediente ${codigo}. Cuando conste que recibió el aviso, empieza a correr un plazo entero para que responda. Queda registrado quién lo pidió.`,
  cancelar: 'Volver',
  pedido: (codigo: string) => `Se pidió avisar de nuevo por el expediente ${codigo}. Sale de esta lista cuando conste el aviso.`,
  yaPedido: (codigo: string) => `Hoy ya se había pedido avisar por el expediente ${codigo}. Se puede pedir una vez por día.`,
  errores: {
    yaNoFalta: 'A ese expediente ya no le falta ningún aviso. Actualizamos la lista.',
    imputado: 'Quien lo pide no puede ser la persona del expediente. Lo tiene que pedir otra persona de Cumplimiento.',
    sinPermiso: 'Tu rol no puede pedir avisos. Pedí el permiso a quien administra los accesos.',
    sinConfirmar: 'No sabemos si el aviso se pidió. Podés volver a pedirlo: no se envía dos veces el mismo día.',
    generico: 'No se pudo pedir el aviso. Probá de nuevo en un momento.',
  },
} as const
