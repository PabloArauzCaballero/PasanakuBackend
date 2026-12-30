/** CU-134 · textos de lo que se le escribe a la persona, su revisión y el aviso de la medida. */
export const textosDeMedida = {
  relacion: '¿El caso tiene relación con Cumplimiento?',
  relaciones: { NINGUNA: 'Ninguna', TIENE: 'Sí tiene', NO_SE_SABE: 'No se sabe' },
  hechos: 'Hechos para la persona',
  ayudaHechos:
    'Los va a leer ella: qué pasó y cuándo, sin nombres de otros. Entre 50 y 2000 caracteres.',
  errorRelacion: 'Elegí si el caso tiene relación con Cumplimiento.',
  errorHechos: 'Escribí los hechos, con al menos 50 caracteres.',
  general: 'La persona lee el texto general.',
  ver: 'Textos y aviso',
  cargando: 'Cargando los textos…',
  falla: 'No se pudieron cargar los textos.',
  reintentar: 'Reintentar',
  vacio: 'Todavía no hay texto para la persona: sin texto revisado no se le puede avisar.',
  tipos: { HECHOS: 'Hechos', RAZONES: 'Razones' },
  revisiones: { APROBADO: 'Aprobado', DEVUELTO: 'Devuelto', PENDIENTE: 'Espera revisión' },
  escribir: 'Escribir hechos',
  aprobar: 'Aprobar texto',
  devolver: 'Devolver texto',
  avisar: 'Registrar aviso entregado',
  efectoAprobar: 'El texto queda aprobado y se pide avisar a la persona.',
  efectoDevolver: 'El texto vuelve a quien lo escribió, con lo que hay que corregir.',
  efectoAvisar:
    'Usalo solo si ya le entregaste el aviso. El plazo de descargo empieza a correr desde ahora.',
  observacion: 'Qué hay que corregir',
  errorObservacion: 'Escribí qué hay que corregir.',
  razones: 'Razones para la persona',
  ayudaRazones:
    'Las va a leer ella para poder apelar. Entre 50 y 2000 caracteres; quedan aprobadas con tu decisión.',
  ayudaRazonesSinDato: 'Solo si la persona no lee el texto general.',
  guardando: 'Guardando…',
  fallaAlGuardar: 'No se pudo guardar. Probá de nuevo.',
} as const;
