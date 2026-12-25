import 'package:aportaya_diseno/dinero/formatear.dart' show centavosDe;
import 'package:dio/dio.dart' show Dio;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'cliente.dart';
import 'cu10_seguimiento_de_recarga.dart' show ahoraProvider;
import 'operacion_en_duda.dart';
import 'pago_igual_reciente.dart';

enum ResultadoDeLaDuda {
  /// El servidor la tiene: se hizo, una sola vez.
  salio,

  /// El servidor no la tiene y no la va a hacer.
  noSalio,

  /// Se cerró escribiendo el código: no salió nada y hay que confirmarla de nuevo.
  sinConfirmar,

  /// Sigue sin saberse: no se deja mover más plata hasta resolverlo.
  sinSaber,
}

typedef DudaResuelta = ({OperacionEnDuda operacion, ResultadoDeLaDuda como});

/// Un pedido puede seguir en camino: hasta este plazo, «no la tengo» no alcanza. Es mayor que
/// los 30 s del gateway.
const margenDeUnPedidoEnCamino = Duration(seconds: 60);

/// Pasado este plazo sin poder saberlo, la persona puede seguir después de mirar sus movimientos.
const plazoParaSeguirIgual = Duration(hours: 24);

/// Al entrar a pagar o a transferir: ¿quedó algo en duda? Se busca en los movimientos propios una
/// salida por ese importe desde que se anotó. **Solo lee.** Antes repetía el pedido sin evidencia
/// confiando en que el servidor lo rechazara: con el segundo factor apagado en el servidor, eso
/// EJECUTABA una transferencia que nadie había confirmado.
final dudaAnteriorProvider = FutureProvider.autoDispose<DudaResuelta?>((
  ref,
) async {
  final almacen = ref.watch(almacenDeOperacionEnDudaProvider);
  final ahora = ref.watch(ahoraProvider);
  final dio = ref.watch(dioProvider);
  final o = await almacen.leer();
  if (o == null) return null;
  final como = await _comoTermino(dio, o, ahora);
  if (como != ResultadoDeLaDuda.sinSaber) await almacen.borrar();
  return (
    operacion: o,
    como: como == ResultadoDeLaDuda.noSalio && !o.mandada
        ? ResultadoDeLaDuda.sinConfirmar
        : como,
  );
});

Future<ResultadoDeLaDuda> _comoTermino(
  Dio dio,
  OperacionEnDuda o,
  DateTime Function() reloj,
) async {
  final importe = o.importe;
  final cuentaId = o.cuerpo['cuentaOrigenId'];
  if (importe == null || cuentaId is! String) return ResultadoDeLaDuda.sinSaber;
  final hace = reloj().difference(o.desde);
  try {
    final libro = await leerSalidas(
      dio,
      cuentaId: cuentaId,
      acto: ActoQueMuevePlata.pago,
      reloj: reloj,
    );
    // En la hora del servidor: la del teléfono puede estar corrida.
    final desde = libro.ahora.subtract(hace + _redondeoDeLaHora);
    final despues = libro.salidas.where((s) => !s.cuando.isBefore(desde));
    if (despues.any(
      (s) =>
          s.moneda == importe.moneda &&
          centavosDe(s.monto) == centavosDe(importe.monto),
    )) {
      return ResultadoDeLaDuda.salio;
    }
    // Si la lista no llega hasta ese momento, que no figure no prueba nada.
    final alcanza =
        libro.completa || libro.salidas.any((s) => s.cuando.isBefore(desde));
    return alcanza && hace >= margenDeUnPedidoEnCamino
        ? ResultadoDeLaDuda.noSalio
        : ResultadoDeLaDuda.sinSaber;
  } catch (_) {
    return ResultadoDeLaDuda.sinSaber;
  }
}

/// La hora del servidor viene en segundos enteros.
const _redondeoDeLaHora = Duration(seconds: 2);
