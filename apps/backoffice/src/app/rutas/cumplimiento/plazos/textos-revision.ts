/** CU-06 · los textos de registrar una revisión de conocimiento. */
export const textosRevision = {
  registrar: 'Registrar la revisión',
  titulo: 'Registrar una revisión de conocimiento',
  confirmar: 'Registrar la revisión',
  cargando: 'Cargando la revisión',
  noCargo: 'No se pudo abrir la revisión',
  riesgo: 'Riesgo',
  vence: 'Vence el',
  anterior: 'Revisión anterior',
  primera: 'Es la primera',
  ficha: 'Ver la ficha de la persona',
  niveles: { BAJO: 'Bajo', MEDIO: 'Medio', ALTO: 'Alto' } as Record<string, string>,
  resultado: 'Cómo terminó',
  resultados: [
    { valor: 'RATIFICADA', texto: 'Sin cambios', detalle: 'Lo que sabemos de la persona sigue siendo cierto.' },
    { valor: 'OBSERVADA', texto: 'Hace falta algo más', detalle: 'Se pide aparte, desde su ficha, y lo decide otra persona.' },
  ],
  fundamento: 'Qué miraste',
  fundamentoAyuda: 'Al menos 30 caracteres. No escribas nombres ni números de documento.',
  respaldo: 'Dónde queda la documentación',
  respaldoAyuda: 'El enlace o el código del expediente.',
  consecuencia: (meses: number) =>
    `Queda registrada a tu nombre y con la fecha de hoy, y no se puede cambiar. La próxima vence en ${meses} meses. No cambia el riesgo ni la cuenta de la persona.`,
  recibo: (proxima: string, yaExistia: boolean) => `${yaExistia ? 'Esa revisión ya estaba registrada.' : 'Revisión registrada.'} La próxima vence el ${proxima}.`,
  sigue: 'Dijiste que hace falta algo más. Pedilo desde su ficha.',
}
