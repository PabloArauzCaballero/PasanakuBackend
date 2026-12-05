/// Los textos de la tienda de aliados (CORR-C H4 y H5). El catálogo viene del servidor
/// (`GET /publicidad/catalogo`); la compra (`POST /publicidad/compras`, CU-139) retiene el
/// saldo 7 días y se le paga al aliado solo cuando confirma la entrega.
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
  static const sinBilletera =
      'Para comprar con saldo, tu billetera tiene que estar activa.';

  // Hoja de confirmación de la compra (CU-139)
  static const confirmarTitulo = 'Confirmá tu compra';
  static const confirmar = 'Comprar';
  static String retencion(int dias) =>
      'Apartamos este monto de tu saldo hasta $dias días. Se le paga al comercio '
      'solo cuando confirma que te entregó; si no entrega, vuelve solo a tu billetera.';
  static const comprando = 'Comprando…';
  static const listoTitulo = 'Compra hecha';
  static String listo(String aliado) =>
      'Tu saldo quedó apartado. Cuando $aliado te entregue, se le paga.';
  static const entendido = 'Entendido';
  static const yaNoEsta = 'Esta oferta ya no está disponible';
  static const yaNoEstaDetalle =
      'El comercio la retiró o venció. Volvé a la tienda para ver las que siguen.';
  static const volverALaTienda = 'Volver a la tienda';
}
