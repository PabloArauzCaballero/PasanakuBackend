/** CU-134 · medidas sobre cuentas que esperan que conste el aviso (ALR-58), en voz de marca. */
export const textosMedidasSinAviso = {
  titulo: 'Medidas sin aviso',
  proposito: 'Medidas abiertas cuya persona todavía no quedó avisada. Mientras están acá, su plazo para defenderse no corre.',
  tabla: 'Medidas sin aviso',
  vacio: 'No hay medidas esperando aviso.',
  explicacionVacio: 'Aparecen acá las medidas en las que todavía no consta que la persona fue avisada.',
  busqueda: 'Busca por situación en la página cargada: el servidor no admite búsqueda.',
  columnas: { situacion: 'Qué falta', esperaDesde: 'Espera desde', cautelar: 'Cuenta' },
  situaciones: {
    FALTA_EL_TEXTO: 'Falta el texto para la persona',
    SIN_CONFIRMAR: 'Sin confirmación del aviso',
    CORREO_RECHAZADO: 'El correo fue rechazado',
    RECHAZADO_CON_DECISION: 'El correo fue rechazado después de decidir',
  } as Record<string, string>,
  frenada: 'Frenada mientras espera',
  sinFreno: 'Sin freno',
  dias: (n: number) => (n === 1 ? 'hace 1 día' : `hace ${n} días`),
  abrir: 'Abrir la ficha',
  abriendo: 'Abriendo…',
  noSePudoAbrir: 'No pudimos abrir la ficha de esa medida. Probá de nuevo.',
}
