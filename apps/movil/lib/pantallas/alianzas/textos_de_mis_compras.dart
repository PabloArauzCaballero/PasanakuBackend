import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';

/// Los textos de «Mis compras», calificar (CU-141) y sugerir (CU-142).
abstract final class TextosDeMisCompras {
  static const titulo = 'Mis compras';
  static const abrir = 'Ver mis compras';
  static const cargando = 'Cargando tus compras';
  static const vacioTitulo = 'Todavía no compraste en la tienda';
  static const vacioDetalle =
      'Cuando compres una oferta con tu saldo, la vas a seguir desde acá hasta que te llegue.';
  static const irALaTienda = 'Ir a la tienda';
  static const verMas = 'Ver más compras';
  static const verMasFallo =
      'No pudimos traer más compras. Probá de nuevo en un momento.';
  static const calificar = 'Calificar';
  static const yaCalificaste = 'Ya la calificaste. ¡Gracias!';
  static const esperandoEntrega =
      'Vas a poder calificarla cuando el comercio la entregue.';

  static String estado(MiCompraEstadoEnum e) => switch (e) {
    MiCompraEstadoEnum.PENDIENTE_RETENCION => 'Procesando',
    MiCompraEstadoEnum.RETENIDA => 'Esperando la entrega',
    MiCompraEstadoEnum.RECHAZADA => 'No se pudo comprar',
    MiCompraEstadoEnum.ENTREGA_CONFIRMADA => 'Entregada',
    MiCompraEstadoEnum.PAGADA => 'Entregada y pagada',
    MiCompraEstadoEnum.LIBERADA => 'Cancelada, saldo devuelto',
    MiCompraEstadoEnum.PAGO_FALLIDO => 'Entregada, pago en revisión',
  };

  // Calificar
  static const calificarTitulo = 'Calificá tu compra';
  static const estrellasProducto = 'El producto';
  static const estrellasSocio = 'El comercio';
  static const faltanEstrellas = 'Elegí de 1 a 5 estrellas.';
  static const resena = 'Tu reseña (opcional)';
  static const resenaAyuda =
      'Se publica con tu nombre de pila. No escribas teléfonos, correos ni documentos.';
  static const enviar = 'Publicar';
  static const listoTitulo = 'Tu reseña ya está publicada';
  static const listoDetalle = 'Gracias: ayuda a otras personas a elegir.';
  static const listoTextoFiltrado =
      'Tapamos algunos datos o palabras de tu texto antes de publicarlo.';
  static const entendido = 'Listo';
  static const yaNoSePuede = 'Volvé a «Mis compras» para ver cómo está.';

  // Sugerir
  static String sugerirTitulo(String socio) => 'Sugerile algo a $socio';
  static const tipo = '¿Sobre qué?';
  static const tipoProducto = 'Un producto';
  static const tipoMejora = 'Una mejora';
  static const tipoOtro = 'Otra cosa';
  static const estrellas = '¿Cómo te fue con el comercio?';
  static const sugerencia = 'Tu sugerencia';
  static const sugerenciaVacia = 'Contale qué le sugerís.';
  static const sugerenciaAyuda =
      'La lee solo el comercio. No escribas teléfonos, correos ni documentos.';
  static const enviarSugerencia = 'Enviar sugerencia';
  static String sugerenciaLista(String socio) =>
      'Tu sugerencia le llegó a $socio';
  static String contador(int n, int max) => '$n de $max';
}
