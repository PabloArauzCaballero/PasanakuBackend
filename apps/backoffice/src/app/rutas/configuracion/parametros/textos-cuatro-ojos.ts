/**
 * L10 · Los textos del flujo de cuatro ojos visible. Viven acá, y no en `configuracion/textos.ts` (compartido por
 * varios carriles), para no tocar un archivo común: reemplazan solo los rótulos del flujo de propuesta y revisión.
 */
export const textosCuatroOjos = {
  flujo: 'Los cambios no se editan directo: los revisan dos personas. Vos proponés un valor con su fuente; otra persona con el mismo permiso lo aprueba o lo rechaza explicando por qué. Aprobado, se aplica desde su fecha de vigencia.',
  pasos: ['Proponé el cambio con su fuente.', 'Otra persona lo aprueba o lo rechaza con motivo.', 'Aprobado, se aplica desde su vigencia.'],
  pasosEtiqueta: 'Cómo se cambia un parámetro',
  soloConsulta: 'Estás en modo consulta. Proponer un cambio pide TARIFARIO_ADMINISTRAR y decidirlo, TARIFARIO_PARAMETRO_DECIDIR: pedíselo a quien administra los roles.',
  proponerCambio: 'Proponer cambio',
  sinUnidad: 'Todavía no tiene unidad decidida: no se pueden proponer valores hasta que se decida.',
  rechazar: 'Rechazar',
  aprobar: 'Aprobar',
  mia: 'La propusiste vos. Otra persona con el permiso TARIFARIO_PARAMETRO_DECIDIR tiene que aprobarla o rechazarla desde su sesión.',
  mismaPersona: 'No podés aprobar ni rechazar una propuesta tuya: la revisa otra persona con su propia sesión. Avisale a alguien con el permiso TARIFARIO_PARAMETRO_DECIDIR.',
  estados: { PENDIENTE: 'Pendiente', APROBADA: 'Aprobada · todavía no rige', APLICADA: 'Aplicada · rige', RECHAZADA: 'Rechazada' },
  resolucion: 'Resolución',
  rechazo: 'Rechazó',
  motivo: 'Motivo',
  bandeja: {
    titulo: 'Pendientes de mi aprobación',
    vacio: 'No tenés propuestas para revisar.',
    vacioAyuda: 'Cuando otra persona proponga un cambio, aparece acá para que lo apruebes o lo rechaces.',
    mias: 'Mis propuestas en espera',
    miasVacio: 'No tenés propuestas esperando revisión.',
    propuso: 'Propuso',
    vigenteDesde: 'Rige desde',
    nivel: 'Nivel',
    resumen: (paraMi: number, mias: number) =>
      `${paraMi} ${paraMi === 1 ? 'propuesta espera' : 'propuestas esperan'} tu revisión · ${mias} ${mias === 1 ? 'propuesta tuya espera' : 'propuestas tuyas esperan'} a otra persona`,
  },
  rechazoDialogo: {
    titulo: 'Rechazar la propuesta',
    descripcion: (codigo: string, valor: string, moneda: string | null) =>
      `Vas a rechazar ${codigo} con valor ${valor}${moneda ? ` ${moneda}` : ''}. No va a regir. Explicá qué hay que corregir: quien la propuso lo ve en el historial.`,
    etiqueta: 'Motivo del rechazo',
    ayuda: 'Entre 10 y 500 caracteres. Por ejemplo: la referencia del acta no coincide con el valor.',
    corto: 'Explicá el motivo con al menos 10 caracteres.',
    confirmar: 'Rechazar propuesta',
    hecho: 'La propuesta quedó rechazada con su motivo. Quien la propuso lo ve en el historial.',
    fallo: 'No se pudo registrar el rechazo. Tu motivo sigue escrito: revisá la conexión y volvé a intentar.',
  },
}

export type TextosCuatroOjos = typeof textosCuatroOjos
