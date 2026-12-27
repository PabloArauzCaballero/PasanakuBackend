/** Copy of the «Nueva versión» form (lane L9). Lives here, not in the shared `configuracion/textos.ts`. */
export const textosNuevaVersion = {
  abrir: 'Nueva versión',
  titulo: (codigo: string, version: number) => `Nueva versión de ${codigo} (sale de la v${version})`,
  explicacion:
    'La versión vigente no se edita. Esta crea la versión siguiente: queda en preaviso con su fecha de entrada y la vigente sigue cobrando hasta que la pongas en vigencia.',
  sinConceptos:
    'La versión nueva conserva los conceptos, precios y reglas de la anterior. Los cobros históricos siguen ligados a la versión que los originó.',
  campos: {
    nombre: 'Nombre de la versión',
    tipoCambio: 'Tipo de cambio',
    diasPreaviso: 'Días de preaviso',
    diasAyuda: 'Entre 0 y 90. Un incremento o un concepto nuevo no rige hasta que vence.',
    sinPreaviso: 'Una reducción o una eliminación entra sin preaviso: queda lista para poner en vigencia ya.',
    actaComite: 'Acta del comité que la aprobó',
    urlPublicacion: 'Enlace al documento publicado',
    hashDocumento: 'Huella SHA-256 del documento',
    hashAyuda: '64 caracteres hexadecimales del documento publicado.',
    canalAviso: 'Canal por el que se avisa',
    canalAyuda: 'Por ejemplo, el canal de notificación usado con los usuarios afectados.',
    rescision: 'Permite rescindir sin costo',
    deltaIngresoEstimado: (moneda: string) => `Delta de ingreso estimado en ${moneda} (opcional)`,
    deltaAyuda: 'Con dos decimales, por ejemplo -150.00.',
    usuariosImpactados: 'Usuarios impactados (opcional)',
  },
  tipos: { INCREMENTO: 'Incremento', REDUCCION: 'Reducción', NUEVO_CONCEPTO: 'Concepto nuevo', ELIMINACION: 'Eliminación' },
  entraria: (fecha: string) => `Si la publicás ahora entraría en vigencia el ${fecha}.`,
  enviar: 'Publicar versión',
  enviando: 'Publicando…',
  cancelar: 'Cancelar',
  publicada: (codigo: string, version: number, fecha: string) =>
    `${codigo} v${version} quedó publicada en preaviso. Entra en vigencia el ${fecha}; hasta entonces sigue la versión anterior.`,
  revisarCampos: 'Revisá los campos señalados.',
  errores: {
    'AP-CU34-01': 'Un incremento o un concepto nuevo lleva al menos un día de preaviso.',
    'AP-CU34-02': 'La versión de base ya no existe. Actualizá la lista y volvé a intentar.',
    'AP-CU34-03': 'Falta el acta del comité: no se publica un tarifario sin acta.',
    'AP-CU34-07': 'Esta versión ya tiene una versión siguiente publicada. Actualizá la lista y publicá desde la última.',
    'AP-VAL-01': 'La moneda del delta no coincide con la del tarifario.',
  } as Record<string, string>,
  validacion: {
    obligatorio: 'Completá este campo.',
    largo: (n: number) => `Hasta ${n} caracteres.`,
    elegirTipo: 'Elegí el tipo de cambio.',
    dias: 'Un número entero entre 0 y 90.',
    acta: 'Indicá el acta del comité: sin acta no se publica.',
    url: 'Un enlace completo que empiece con https://.',
    hash: 'La huella tiene exactamente 64 caracteres.',
    delta: 'Un importe con dos decimales, por ejemplo 1200.00.',
    usuarios: 'Un número entero, 0 o más.',
  },
  ayudaDeAcciones:
    'En la versión vigente, «Nueva versión» crea la siguiente en preaviso. Las versiones en preaviso se ponen en vigencia cuando vence su preaviso.',
}
