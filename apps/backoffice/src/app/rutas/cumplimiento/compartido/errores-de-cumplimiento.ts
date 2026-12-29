import type { ErrorTraducido } from '../../../nucleo/errores'

/**
 * Los rechazos de `cumplimiento.yaml` que esta sección distingue. `nucleo/errores.ts` todavía
 * no los tiene en su CATALOGO (pedido en el reporte del lote L2): sin esto, un 422 de regla
 * de negocio se mostraría como «algo salió mal de nuestro lado», que es falso y no dice qué
 * hacer. Cuando el CATALOGO los incorpore, este mapa se borra y queda `error.mensaje`.
 */
const FILTRO_INVALIDO = 'El filtro de la lista no es válido. Quitá los filtros y volvé a cargar.'

export const MENSAJES_DE_CUMPLIMIENTO: Readonly<Record<string, string>> = {
  'AP-CU17-04': 'Quien registró el bloqueo no puede levantarlo. Lo tiene que levantar otra persona.',
  'AP-CU17-05': 'Este bloqueo ya no está vigente: ya se levantó o venció. Actualizá la lista.',
  'AP-CU17-06': FILTRO_INVALIDO,
  'AP-CU41-05': FILTRO_INVALIDO,
  'AP-CU43-01': 'No hay catálogo activo con ese código, o el período todavía no se generó. Revisá el período y el código.',
  'AP-CU43-02': 'Quien aprueba no puede ser quien generó el reporte. Lo tiene que aprobar otra persona.',
  'AP-CU43-03': 'El reporte ya no está en estado Generado: no se puede aprobar ni registrar su envío otra vez. Actualizá la lista.',
  'AP-CU43-04': 'El reporte está fuera de plazo: se registra igual y se abre un hallazgo.',
  'AP-CU43-05': FILTRO_INVALIDO,
  'AP-CU44-01': 'Falta la conclusión: no se cierra un caso sin justificarlo.',
  'AP-CU44-02': 'La revisión tiene que ser independiente: quien analizó el caso no puede decidirlo. Lo decide otra persona.',
  'AP-CU44-03': 'Para reportar, el reporte de operación sospechosa tiene que estar radicado. Revisá su identificador.',
  'AP-CU44-04': 'Se pasó el plazo de investigación de este caso.',
  'AP-CU44-05': FILTRO_INVALIDO,
  'AP-CU44-06': 'Ese caso no existe. Actualizá la bandeja.',
  'AP-CU44-07': 'Este caso ya tiene otra decisión. Actualizá la bandeja antes de repetir.',
  'AP-CU44-08': 'Alguna alerta no existe, es de otro titular o ya está en otro caso. Revisá la selección.',
  'AP-CU45-01': 'Ese oficio ya fue registrado o ya se respondió.',
  'AP-CU45-02': 'Sin el oficio y su hash no se actúa. Cargá el enlace al documento y su hash.',
  'AP-CU45-03': 'El alcance es ambiguo: pedí una aclaración a la autoridad antes de entregar información.',
  'AP-CU45-04': 'El plazo de respuesta ya venció: se responde igual y se abre un hallazgo.',
  'AP-CU45-05': FILTRO_INVALIDO,
  'AP-CU45-06': 'Vos preparaste esta respuesta: la tiene que aprobar otra persona.',
  'AP-CU45-07': 'Todavía no hay una respuesta preparada para este oficio.',
  'AP-CU45-08': 'La respuesta cambió después de que la abriste. Cerrá y volvé a abrirla antes de aprobar.',
  'AP-CU54-04': FILTRO_INVALIDO,
  'AP-CU55-03': 'Ese incidente no existe o no tocó datos personales: no hay a quién avisar.',
  'AP-CU55-04': FILTRO_INVALIDO,
  'AP-CU55-05': 'No se cargó a nadie: hay un identificador que no existe o que ya estaba en otra lista, la fecha es posterior al incidente, o hay otra lista sin confirmar.',
  'AP-CU55-06': 'Esa lista ya la resolvió otra persona. Mirá cómo quedó.',
  'AP-CU55-07': 'Eso lo hiciste vos: lo tiene que confirmar otra persona.',
  'AP-CU55-11': 'No se pudo: es la misma cantidad, ya hay una baja por confirmar, esa ya se resolvió o la cantidad cambió. Mirá cómo quedó.',
  'AP-CU55-10': 'No se pudo: ya hay un pedido de cierre, ese ya se resolvió o los números cambiaron. Mirá cómo quedó.',
  'AP-CU55-09': 'No se registró: esa persona ya no figura «no le llegó» o la fecha no puede ser. Tiene que ser posterior al incidente y no futura.',
  'AP-CU55-08': 'Todavía no se puede cerrar: no le llegó a nadie, hay avisos en camino o hay una lista sin confirmar.',
  'AP-CU56-01': 'Una prueba exitosa exige el acta del comité que la reporta.',
  'AP-CU56-02': 'El RTO obtenido supera el comprometido en el plan.',
  'AP-CU56-03': 'Ese proceso crítico no tiene plan de continuidad.',
  'AP-CU56-04': FILTRO_INVALIDO,
  'AP-CU94-07': FILTRO_INVALIDO,
  'AP-CU143-10': 'Esta coincidencia ya la decidió otra persona. Volvé a la lista.',
  'AP-CU143-11': 'Esto ya no tiene nada que decidir. Volvé a la lista.',
  'AP-CU143-19': 'Primero hay que decidir que es otra persona. Actualizá la página.',
  'AP-CU143-20': 'Tiene que hacerlo otra persona de Cumplimiento: vos ya firmaste el paso anterior.',
  'AP-CU143-21': 'No hay nada que decidir ahora: actualizá el control.',
  'AP-CU143-22': FILTRO_INVALIDO,
}

/** Lo que la vista muestra: el error ya traducido por el interceptor, con el texto propio si el código es de acá. */
export function traducirError(error: unknown): ErrorTraducido {
  const e = (error ?? {}) as Partial<ErrorTraducido>
  const base: ErrorTraducido = { ...e, mensaje: e.mensaje ?? 'Algo salió mal de nuestro lado. Probá de nuevo en un momento.' }
  const propio = e.codigo ? MENSAJES_DE_CUMPLIMIENTO[e.codigo] : undefined
  return propio ? { ...base, mensaje: propio } : base
}
