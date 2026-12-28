/// Lo que dice la pantalla al elegir el período y descargar el extracto (CU-15).
abstract final class TextosDelExtracto {
  static const descargarPdf = 'Descargar en PDF';
  static const descargarPlanilla = 'Descargar en planilla';
  static const descargaLista = 'Tu extracto está listo';
  static const descargaExplicada =
      'Lleva un código para que quien lo reciba compruebe que es auténtico.';
  static const noSePudoEntregar =
      'No pudimos abrir el archivo en este equipo. Probá de nuevo.';
  static const extractoNoDisponible =
      'Los saldos de este período no coinciden y no podemos emitir el extracto. Ya avisamos para que lo revisen.';
  static const extractoMuyLargo =
      'El período no entra en un PDF. Pedilo por mes, o bajalo en planilla.';
  static const extractoRangoInvalido =
      'El extracto cubre hasta un año. Elegí un período más corto.';
  static const extractoOcupado =
      'Ya estamos preparando un extracto. Probá de nuevo en unos segundos.';
  static const extractoSinNombre =
      'No pudimos preparar tu extracto en este momento. Probá de nuevo más tarde.';
  static const extractoPorSoporte =
      'Por ahora no podés bajar tu extracto desde la app. Pedíselo a Soporte.';
  static const incluyeRetenido =
      'Incluye el saldo retenido, que todavía no podés usar.';
  static const diasSinCerrar =
      'Incluye días que Contabilidad todavía no cerró.';
  static const esteMes = 'Este mes';
  static const mesPasado = 'Mes pasado';
  static const elegirFechas = 'Elegir fechas';
}
