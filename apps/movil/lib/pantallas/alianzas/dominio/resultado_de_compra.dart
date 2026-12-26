import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/errores.dart';

import '../../../proveedores/idempotencia.dart' show respuestaDelRechazo;
import 'compra_en_duda.dart';
import 'errores_de_la_tienda.dart';
import 'mandar_compra.dart';

/// Por qué un 201 no es una compra hecha, o `null` si la compra existe y sigue su camino.
String? mensajeSiNoSeCompro(SalidaCompraEstadoEnum estado) => switch (estado) {
  SalidaCompraEstadoEnum.RECHAZADA =>
    'No se pudo hacer la compra y no se movió plata. Revisá tu saldo disponible y probá de nuevo.',
  SalidaCompraEstadoEnum.LIBERADA =>
    'Esa compra ya se cerró y la plata volvió a tu saldo. Si todavía lo querés, comprá de nuevo.',
  SalidaCompraEstadoEnum.PENDIENTE_RETENCION ||
  SalidaCompraEstadoEnum.RETENIDA ||
  SalidaCompraEstadoEnum.ENTREGA_CONFIRMADA ||
  SalidaCompraEstadoEnum.PAGADA ||
  SalidaCompraEstadoEnum.PAGO_FALLIDO => null,
};

/// Qué se le dice a la persona cuando la compra salió y no volvió bien.
///
/// `AP-CU00-01`: esa clave ya compró otra cosa, o el servidor es uno anterior al que reconoce la
/// misma compra con otra confirmación. La clave no se suelta acá: con otra se pagaría dos veces.
Object falloAlComprar(Object e) {
  if (respuestaDelRechazo(e)?.codigo == 'AP-CU00-01') {
    return const CompraYaMandada();
  }
  if (sigueEnProceso(e)) {
    return const ErrorDeLaTienda(
      mensaje:
          'Tu compra todavía se está terminando. Tocá «Comprar» de nuevo en un minuto: es la misma '
          'y no se te va a cobrar dos veces.',
    );
  }
  // Ni un rechazo ni una falla del servidor: se cortó, o contestó algo que no se pudo leer.
  final respuesta = respuestaDelRechazo(e);
  if (respuesta == null || respuesta.estado < 400) {
    return const CompraSinRespuesta();
  }
  return errorDeLaTienda(e);
}

/// Qué se le dice cuando la compra no llegó a salir del teléfono en este intento.
/// [quedoOtraEnDuda]: hay una anterior de la misma oferta sin resolver, y entonces decir que no
/// se movió plata podría ser falso.
Object falloAntesDeComprar(Object e, {required bool quedoOtraEnDuda}) =>
    switch (errorDeLaTienda(e)) {
      ErrorPresentable(sinConexion: true) =>
        quedoOtraEnDuda ? const CompraSinRespuesta() : const CompraNoMandada(),
      final otro => otro,
    };
