/// Los textos del reclamo del comercio por una entrega sin código.
abstract final class TextosDelReclamo {
  static const chip = 'Con un reclamo';
  static const titulo = 'El comercio dice que ya te la entregó';
  static String detalle(String? hasta, {bool vencido = false}) =>
      'Tu plata sigue apartada hasta que soporte lo resuelva. '
      '${vencido
          ? plazoVencido
          : hasta == null
          ? 'Contanos qué pasó.'
          : 'Contanos qué pasó hasta el $hasta.'} '
      'Si no respondés, igual lo revisamos: no perdés por eso.';
  static const plazoVencido =
      'El plazo para contarnos ya pasó, pero todavía podés hacerlo.';
  static const siLaTenes =
      'Si ya la tenés, mostrale el código al comercio y se cierra.';
  static const noLaRecibi = 'No la recibí';
  static const enRevision = 'Soporte está revisando esta compra';
  static const enRevisionDetalle =
      'Tu plata sigue apartada. Cuando lo resuelvan, lo vas a ver acá.';
  static const respondiste = 'Ya nos contaste qué pasó. ';
  static const aplicando = 'Soporte ya lo resolvió';
  static const aplicandoDetalle =
      'Estamos moviendo la plata. Deslizá hacia abajo para ver cómo quedó.';
  static const delNegocio =
      'Soporte revisó el reclamo y resolvió que la compra se entregó.';
  static const delCliente =
      'Soporte revisó el reclamo y lo resolvió a tu favor.';

  static const hojaTitulo = 'Contanos qué pasó';
  static const motivo = 'Qué pasó';
  static const motivoAyuda = 'Cuándo fuiste y qué te dijeron.';
  static const motivoVacio = 'Contanos qué pasó para poder revisarlo.';
  static const unaVez =
      'Lo lee soporte y se manda una sola vez: revisalo antes de enviarlo.';
  static const enviar = 'Enviar a soporte';
  static const enviado = 'Listo. Soporte lo va a revisar.';
}
