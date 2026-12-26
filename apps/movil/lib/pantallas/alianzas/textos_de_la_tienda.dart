import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';

/// Los textos de la tienda de aliados (CORR-C H4 y H5). El catálogo viene del servidor
/// (`GET /publicidad/catalogo`); la compra (`POST /publicidad/compras`, CU-139) retiene el
/// saldo 7 días y se le paga al aliado solo cuando confirma la entrega.
abstract final class TextosDeLaTienda {
  static const pestana = 'Tienda';
  static const titulo = 'Tienda';
  static const cargando = 'Cargando la tienda';
  static const vacioTitulo = 'Todavía no hay ofertas de aliados';
  static const vacioDetalle =
      'Cuando un comercio aliado publique algo, lo vas a ver acá.';
  static const irAMisGrupos = 'Ir a mis grupos';
  static const cargandoMas = 'Cargando más ofertas';
  static const probarDeNuevo = 'Probar de nuevo';
  static const cargarMasFallo = 'No pudimos traer más ofertas.';
  static String de(String aliado) => 'De $aliado';

  /// «a 3 km · La Paz». Son los kilómetros del contrato: enteros hacia arriba, desde un punto
  /// aproximado. No se afina: sería una precisión que nadie midió.
  static String cerca(int km, String ciudad) =>
      '${km == 1 ? 'a 1 km o menos' : 'a $km km'} · $ciudad';
  static const noDisponible = 'Ya no está a la venta';

  static String entrega(int dias) =>
      dias == 1 ? 'Entrega estimada: 1 día' : 'Entrega estimada: $dias días';
  static String hasta(String fecha) => 'Disponible hasta el $fecha';

  // Detalle
  static const tituloDetalle = 'Oferta';
  static const cargandoFicha = 'Cargando la oferta';
  static const imagenDe = 'Imagen de la oferta';
  static const precio = 'Precio';
  static String fotoDe(int n, int total) => 'Foto $n de $total de la oferta';
  static const fotoAnterior = 'Foto anterior';
  static const fotoSiguiente = 'Foto siguiente';
  static const comprar = 'Comprar con saldo';
  static const descripcion = 'Descripción';
  static const vendedor = 'Quién vende';
  static const verificado = 'Negocio verificado';
  static String verVendedor(String nombre) =>
      'Ver el comercio $nombre, negocio verificado';

  // Compra protegida (retención hasta confirmar la entrega)
  static const protegidaTitulo = 'Tu plata queda protegida';
  static const pasoAparta =
      'Al comprar, apartamos el importe de tu saldo. Todavía no se le paga al comercio.';
  static const pasoRetira =
      'Retirás tu compra y, con ella en la mano, mostrás un código de la app.';
  static const pasoCobra =
      'Con ese código el comercio confirma la entrega y cobra.';
  static String retencion(String importe, int dias) =>
      'Apartamos $importe de tu saldo. El comercio cobra recién cuando retirás y le mostrás tu '
      'código. Si en $dias días no hubo entrega, vuelve sola: puede tardar hasta un día más.';
  static String siNoEntrega(int dias) =>
      'Si en $dias días no hubo entrega, la plata vuelve sola a tu saldo: puede tardar hasta un '
      'día más. '
      'Hasta la entrega, también podés cancelar.';

  // Guardar
  static const guardados = 'Guardados';
  static String guardar(String titulo, {required bool guardada}) =>
      guardada ? 'Quitar de guardados: $titulo' : 'Guardar: $titulo';
  static const sinGuardados = 'Todavía no guardaste nada';
  static const sinGuardadosDetalle =
      'Tocá la cinta en la foto de una oferta y la vas a encontrar acá.';

  // Mensaje al comercio
  static String primerMensaje(String titulo) =>
      'Hola, ¿sigue disponible «$titulo»?';
  static String mensajePorCompra(String titulo) =>
      'Hola, te escribo por mi compra de «$titulo».';
  static const sinBilletera =
      'Para comprar con saldo, tu billetera tiene que estar activa.';

  // Hoja de confirmación de la compra (CU-139)
  static const confirmarTitulo = 'Confirmá tu compra';
  static String confirmar(String importe) => 'Comprar por $importe';
  static const comprando = 'Comprando…';
  static const compraSinConfirmar =
      'Hace poco intentaste comprar esto y no llegamos a saber si se hizo. Mirá «Mis compras» '
      'antes de seguir.';
  static const compraSinRespuesta =
      'Se cortó la conexión y todavía no sabemos si la compra se hizo. Miralo en «Mis compras» '
      'antes de seguir.';
  static const compraNoMandada =
      'No se hizo la compra ni se movió tu saldo. Probá de nuevo cuando tengas conexión.';
  static const terminando = 'Estamos terminando tu compra. No cierres la app.';
  static const hacerOtra = 'Hacer otra compra';
  static const compraYaMandada =
      'Esta compra ya se mandó y puede estar hecha. Mirala en «Mis compras» antes de comprar de '
      'nuevo.';
  static String avisoDe(SalidaCompraEstadoEnum estado, String aliado) =>
      switch (estado) {
        SalidaCompraEstadoEnum.RETENIDA => listo(aliado),
        SalidaCompraEstadoEnum.PENDIENTE_RETENCION =>
          'Estamos procesando tu compra. Acá vas a ver cuando esté lista.',
        _ => 'Ya habías hecho esta compra. Así está ahora.',
      };
  static String listo(String aliado) =>
      'Compra hecha. $aliado cobra recién cuando te la entregue.';
  static const yaNoEsta = 'Esta oferta ya no está disponible';
  static const yaNoEstaDetalle =
      'El comercio la retiró o venció. Volvé a la tienda para ver las que siguen.';
  static const volverALaTienda = 'Volver a la tienda';
}
