/// Los textos de la tienda de aliados (CORR-C H4). El catálogo viene del servidor
/// (`GET /publicidad/catalogo`); la compra todavía no existe (decisión de Pablo 2026-12-04:
/// el catálogo entra en TestFlight 4 y la compra en el build siguiente), así que nada acá
/// promete que se pueda pagar.
abstract final class TextosDeLaTienda {
  static const pestana = 'Tienda';
  static const titulo = 'Tienda de aliados';
  static const intro =
      'Lo que ofrecen los comercios aliados de AportaYa, con su precio en bolivianos.';
  static const cargando = 'Cargando la tienda';
  static const vacioTitulo = 'Todavía no hay ofertas de aliados';
  static const vacioDetalle =
      'Cuando un comercio aliado publique algo, lo vas a ver acá. Mientras tanto, '
      'si querés ceder tu turno, entrá a tu grupo y tocá «Traspasar mi cupo».';
  static const irAMisGrupos = 'Ir a mis grupos';
  static const cargarMas = 'Ver más ofertas';
  static const cargarMasFallo =
      'No pudimos traer más ofertas. Probá de nuevo en un momento.';
  static String de(String aliado) => 'De $aliado';
  static String entrega(int dias) =>
      dias == 1 ? 'Entrega estimada: 1 día' : 'Entrega estimada: $dias días';
  static String hasta(String fecha) => 'Disponible hasta el $fecha';

  // Detalle
  static const tituloDetalle = 'Oferta';
  static const imagenDe = 'Imagen de la oferta';
  static const precio = 'Precio';
  static const comprar = 'Comprar con mi saldo';
  // La compra va en el build siguiente (Pablo, 2026-12-04); en voseo, REV-C R-C-12.
  static const compraProxima = 'Muy pronto vas a poder comprar con tu saldo';
  static const yaNoEsta = 'Esta oferta ya no está disponible';
  static const yaNoEstaDetalle =
      'El comercio la retiró o venció. Volvé a la tienda para ver las que siguen.';
  static const volverALaTienda = 'Volver a la tienda';
}
