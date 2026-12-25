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
  static const cargandoMas = 'Cargando más compras';
  static const verMasFallo = 'No pudimos traer más compras.';
  static const comoRetirarla = 'Ver cómo retirarla';
  static const calificar = 'Calificar';
  static const yaCalificaste = 'Ya la calificaste. ¡Gracias!';

  // Seguimiento de una compra
  static const pedido = 'Tu compra';
  static const noEstaTitulo = 'No encontramos esta compra';
  static const noEstaDetalle =
      'Volvé a «Mis compras» para ver las que hiciste.';
  static const volver = 'Ir a mis compras';
  static String compradaEl(String fecha) => 'Comprada el $fecha';
  static const verOferta = 'Ver la oferta';
  static const pasoAPagar = 'Apartando tu plata';
  static const pasoAPagarDetalle =
      'Todavía no está confirmada. Deslizá hacia abajo para ver cómo sigue.';
  static const retomar = 'Intentar de nuevo';
  static const retomarDetalle =
      'No terminó. Podés retomarla desde la oferta: es la misma compra y no se te cobra dos veces.';
  static const pasoApartada = 'Plata apartada';
  static const pasoApartadaDetalle =
      'Salió de tu saldo disponible, pero el comercio todavía no la cobró.';
  static const pasoRetiro = 'Retirala';
  static const pasoRetiroDetalle =
      'Revisá tu compra y recién ahí mostrá el código de entrega.';
  static const pasoRetiroPorMensaje =
      'Escribile al comercio para acordar dónde y cuándo te la entrega.';
  static const pasoEntrega = 'Entrega confirmada';
  static String entregadaEl(String fecha, {required bool pagada}) =>
      pagada ? 'El $fecha. El comercio ya cobró.' : 'El $fecha.';
  static String vuelve(String fecha) =>
      'Si no hay entrega antes del $fecha, la plata vuelve sola a tu saldo. '
      'Puede tardar hasta un día más.';
  static const rechazadaDetalle =
      'No se movió plata: tu saldo está como antes. Podés volver a intentar desde la oferta.';
  static const liberadaDetalle =
      'La plata volvió entera a tu saldo disponible.';

  // Código de entrega (CU-167)
  static const mostrarCodigo = 'Mostrar código de entrega';
  static const codigoTitulo = 'Código de entrega';
  static const codigoCuando =
      'Mostralo solo con la compra en la mano: con este código el comercio cobra. '
      'No lo mandes por mensaje.';
  static const codigoCargando = 'Pidiendo tu código';
  static const codigoVence = 'Vence en';
  static const codigoVencido = 'Este código venció. Pedí otro para retirar.';
  static const codigoOtro = 'Pedir otro código';
  static const codigoQr =
      'Código QR de entrega para que lo escanee el comercio';
  static const codigoCerrar = 'Listo';
  static const codigoListo = 'Entrega confirmada. ¡Que la disfrutes!';

  // Cancelar
  static const cancelar = 'Cancelar la compra';
  static const cancelarTitulo = '¿Querés cancelar esta compra?';
  static String cancelarDetalle(String importe) =>
      'Te devolvemos $importe a tu saldo disponible. El comercio deja de guardarte el producto.';
  static const cancelarConfirmar = 'Sí, cancelar la compra';
  static const cancelarNo = 'No, seguir con la compra';
  static const cancelada = 'Compra cancelada. La plata ya volvió a tu saldo.';
  static const cancelarFallo =
      'No pudimos cancelar la compra. Probá de nuevo en un momento.';

  static String estado(MiCompraEstadoEnum e) => switch (e) {
    MiCompraEstadoEnum.PENDIENTE_RETENCION => 'Sin terminar',
    MiCompraEstadoEnum.RETENIDA => 'Para retirar',
    MiCompraEstadoEnum.RECHAZADA => 'No se pudo comprar',
    MiCompraEstadoEnum.ENTREGA_CONFIRMADA => 'Entregada',
    MiCompraEstadoEnum.PAGADA => 'Entregada y pagada',
    // Se canceló o venció: el contrato no dice cuál.
    MiCompraEstadoEnum.LIBERADA => 'Sin entrega, plata devuelta',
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
