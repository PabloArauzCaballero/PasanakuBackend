import 'package:aportaya_diseno/dinero/formatear.dart' show centavosDe;
import 'package:dio/dio.dart' show Dio;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../proveedores/idempotencia.dart';
import 'cliente.dart';
import 'cu10_seguimiento_de_recarga.dart' show ahoraProvider;
import 'cu11_retirar_saldo.dart' show RetirarSaldo;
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

/// Al entrar a pagar, a transferir o a retirar: ¿quedó algo en duda? Se busca en lo que salió de la
/// billetera una salida por ese importe desde que se anotó. **Solo lee.** Antes repetía el pedido
/// sin evidencia confiando en que el servidor lo rechazara: con el segundo factor apagado en el
/// servidor, eso EJECUTABA una transferencia que nadie había confirmado.
///
/// Si no se hizo, su clave vuelve a estar en uso (condición 284): hacer lo mismo otra vez es ESA
/// operación, y si después de todo el servidor la tenía, contesta la primera y no mueve plata.
final dudaAnteriorProvider = FutureProvider.autoDispose<DudaResuelta?>((
  ref,
) async {
  final almacen = ref.watch(almacenDeOperacionEnDudaProvider);
  final ahora = ref.watch(ahoraProvider);
  final dio = ref.watch(dioProvider);
  final repeticion = ref.watch(repeticionProvider);
  final o = await almacen.leer();
  if (o == null) {
    await repeticion.retomar();
    return null;
  }
  final (:como, :repetible) = await _comoTermino(dio, o, ahora);
  if (como == ResultadoDeLaDuda.noSalio && repetible) {
    await repeticion.apartar(o);
  } else if (como != ResultadoDeLaDuda.sinSaber) {
    await repeticion.terminar(o);
  }
  return (
    operacion: o,
    como: como == ResultadoDeLaDuda.noSalio && !o.mandada
        ? ResultadoDeLaDuda.sinConfirmar
        : como,
  );
});

/// Qué pasa con la clave de una operación que quedó en duda, en el teléfono y en memoria a la vez.
class Repeticion {
  const Repeticion(this._almacen, this._claves, this._enUso, this._ahora);
  final AlmacenDeOperacionEnDuda _almacen;
  final Idempotencia _claves;
  final String? Function(String formularioId) _enUso;
  final DateTime Function() _ahora;

  /// La que quedó para repetir, de una vez anterior.
  Future<void> retomar() async {
    final o = await _almacen.porRepetir(_ahora());
    if (o != null) _usar(o);
  }

  /// No se hizo, o la persona ya miró que no figura: repetirla lleva la misma clave.
  Future<void> apartar(OperacionEnDuda o) async {
    await _almacen.apartar(o, _ahora());
    _usar(o);
  }

  /// Se hizo, o el servidor la cerró sin hacerla: una igual, desde ahora, es otra.
  Future<void> terminar(OperacionEnDuda o) async {
    await _almacen.terminar(o.clave);
    final formulario = o.formularioId;
    if (formulario != null && _enUso(formulario) == o.clave) {
      _claves.cerrar(formulario);
    }
  }

  void _usar(OperacionEnDuda o) {
    final formulario = o.formularioId;
    if (formulario == null) return;
    _claves.restaurar(formulario, o.clave, contenido: o.contenido);
  }
}

final repeticionProvider = Provider<Repeticion>(
  (ref) => Repeticion(
    ref.watch(almacenDeOperacionEnDudaProvider),
    ref.watch(idempotenciaProvider.notifier),
    (formulario) => ref.read(idempotenciaProvider)[formulario]?.clave,
    ref.watch(ahoraProvider),
  ),
);

/// `repetible` es `false` si el servidor la tiene y la cerró sin que la plata saliera.
Future<({ResultadoDeLaDuda como, bool repetible})> _comoTermino(
  Dio dio,
  OperacionEnDuda o,
  DateTime Function() reloj,
) async {
  const sinSaber = (como: ResultadoDeLaDuda.sinSaber, repetible: true);
  final importe = o.importe;
  final esRetiro = o.ruta == RetirarSaldo.ruta;
  final cuentaId = o.cuerpo[esRetiro ? 'cuentaBilleteraId' : 'cuentaOrigenId'];
  if (importe == null || cuentaId is! String) return sinSaber;
  final hace = reloj().difference(o.desde);
  try {
    final libro = await leerSalidas(
      dio,
      cuentaId: cuentaId,
      acto: esRetiro ? ActoQueMuevePlata.retiro : ActoQueMuevePlata.pago,
      reloj: reloj,
    );
    // En la hora del servidor: la del teléfono puede estar corrida.
    final desde = libro.ahora.subtract(hace + _redondeoDeLaHora);
    bool esEsta(Salida s) =>
        !s.cuando.isBefore(desde) &&
        s.moneda == importe.moneda &&
        centavosDe(s.monto) == centavosDe(importe.monto);
    if (libro.salidas.any(esEsta)) {
      return (como: ResultadoDeLaDuda.salio, repetible: false);
    }
    if (libro.deshechas.any(esEsta)) {
      return (como: ResultadoDeLaDuda.noSalio, repetible: false);
    }
    // Si la lista no llega hasta ese momento, que no figure no prueba nada.
    final alcanza =
        libro.completa ||
        [
          ...libro.salidas,
          ...libro.deshechas,
        ].any((s) => s.cuando.isBefore(desde));
    return alcanza && hace >= margenDeUnPedidoEnCamino
        ? (como: ResultadoDeLaDuda.noSalio, repetible: true)
        : sinSaber;
  } catch (_) {
    return sinSaber;
  }
}

/// La hora del servidor viene en segundos enteros.
const _redondeoDeLaHora = Duration(seconds: 2);
