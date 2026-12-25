/// Los textos de la página del socio (CU-140 paso 5).
abstract final class TextosDelSocio {
  static const titulo = 'Comercio';
  static const verificado = 'Negocio verificado';
  static const cargando = 'Cargando el comercio';
  static const noEstaTitulo = 'Este comercio no está en la tienda';
  static const noEstaDetalle =
      'Puede que haya dejado de vender por ahora. Volvé a la tienda para ver otros.';
  static const volver = 'Volver a la tienda';
  static const ventas = 'Ventas entregadas';
  static const entrega = 'Entrega promedio';
  static String dias(String d) =>
      d == '1.0' ? '1 día' : '${d.replaceAll('.', ',')} días';
  static const sinEntregas = 'Sin datos todavía';
  static const activas = 'Ofertas a la venta';
  static const calificacion = 'Calificación del comercio';
  static String barra(int estrellas, int n) =>
      '$estrellas estrellas: ${n == 1 ? '1 reseña' : '$n reseñas'}';
  static const vistaOfertas = 'Ofertas';
  static const vistaRetiro = 'Retiro';
  static const vistaOpiniones = 'Opiniones';
  static String ventasHechas(int n) =>
      n == 1 ? '1 venta entregada' : '$n ventas entregadas';
  static const sinProductosTitulo = 'Este comercio no tiene ofertas ahora';
  static const sinProductosDetalle =
      'Cuando publique algo lo vas a ver acá. Mientras tanto mirá el resto de la tienda.';
  static const sugerir = 'Sugerirle algo';
  static String verComercio(String nombre) => 'Ver el comercio $nombre';
}
