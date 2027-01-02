import 'dart:async';

import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/cliente.dart';
import '../proveedores/sesion.dart';

/// Estados de una orden de recarga que ya no cambian: dejar de preguntar.
bool recargaEnEstadoFinal(String estado) => estado != 'PENDIENTE';

/// Con un cobro en revisión la orden todavía puede contar algo nuevo, cualquiera sea su estado.
bool _enRevision(SalidaRecarga orden) =>
    orden.cobroRecibido?.estado == CobroRecibidoDeRecargaEstadoEnum.EN_REVISION;

/// Las esperas entre una consulta y la siguiente: 2, 5 y 10 s, y 10 s de ahí en más (H5.S1.M4).
/// Se inyecta para que la prueba no espere de verdad.
final esperasDeSeguimientoProvider = Provider<List<Duration>>(
  (ref) => const [
    Duration(seconds: 2),
    Duration(seconds: 5),
    Duration(seconds: 10),
  ],
);

/// Con un cobro en revisión decide una persona: se pregunta cada tanto y solo un rato; después,
/// al volver a la app o a la pantalla.
final ritmoEnRevisionProvider = Provider<({Duration pausa, int veces})>(
  (ref) => (pausa: const Duration(seconds: 30), veces: 20),
);

/// El reloj, inyectable.
final ahoraProvider = Provider<DateTime Function()>((ref) => DateTime.now);

/// Cuánto después de `expiraEn` se sigue preguntando, para leer el estado final que fija el
/// servidor (`EXPIRADA`) en vez de adivinarlo en el cliente.
const graciaTrasElVencimiento = Duration(seconds: 15);

/// CU-10 · sigue una orden de recarga preguntándole al servidor (`verRecarga`): la app nunca
/// decide que se acreditó, lo lee. Se corta al llegar a un estado final, al pasar el
/// vencimiento más la gracia, o al salir de la pantalla (autoDispose cancela el temporizador).
/// [reanudar] vuelve a preguntar de inmediato (la app volvió del segundo plano).
class SeguimientoDeRecarga extends AsyncNotifier<SalidaRecarga> {
  SeguimientoDeRecarga(this.ordenId);
  final String ordenId;

  Timer? _timer;
  int _intento = 0;
  int _preguntasEnRevision = 0;

  @override
  Future<SalidaRecarga> build() async {
    ref.watch(generacionDeSesionProvider);
    ref.onDispose(() => _timer?.cancel());
    return _consultar();
  }

  Future<SalidaRecarga> _consultar() async {
    final dio = ref.read(dioProvider);
    final SalidaRecarga orden;
    try {
      orden = (await DefaultApi(dio).verRecarga(ordenId: ordenId)).data!;
    } catch (e) {
      throw errorDeDominio(e);
    }
    _programarSiguiente(orden);
    return orden;
  }

  void _programarSiguiente(SalidaRecarga orden) {
    _timer?.cancel();
    if (_enRevision(orden)) {
      final ritmo = ref.read(ritmoEnRevisionProvider);
      if (_preguntasEnRevision++ < ritmo.veces) {
        _timer = Timer(ritmo.pausa, _sondear);
      }
      return;
    }
    if (recargaEnEstadoFinal(orden.estado)) return;
    final limite = orden.expiraEn.add(graciaTrasElVencimiento);
    if (!ref.read(ahoraProvider)().isBefore(limite)) return;
    _timer = Timer(_espera(), _sondear);
  }

  Duration _espera() {
    final esperas = ref.read(esperasDeSeguimientoProvider);
    final i = _intento < esperas.length ? _intento : esperas.length - 1;
    _intento++;
    return esperas[i];
  }

  Future<void> _sondear() async {
    if (!ref.mounted) return;
    final previo = state.value;
    try {
      final orden = await _consultar();
      if (!ref.mounted) return;
      state = AsyncData(orden);
    } catch (e) {
      if (!ref.mounted) return;
      // Un fallo de red no borra lo que se sabía: se conserva la orden y se reintenta.
      if (previo != null && _enRevision(previo)) {
        _programarSiguiente(previo);
      } else if (previo != null) {
        _timer?.cancel();
        _timer = Timer(_espera(), _sondear);
      } else {
        state = AsyncError(e, StackTrace.current);
      }
    }
  }

  /// Volver a la app: pregunta ya y retoma el ritmo desde el principio.
  Future<void> reanudar() async {
    final actual = state.value;
    if (actual != null &&
        recargaEnEstadoFinal(actual.estado) &&
        !_enRevision(actual)) {
      return;
    }
    _timer?.cancel();
    _intento = 0;
    _preguntasEnRevision = 0;
    await _sondear();
  }
}

final seguimientoDeRecargaProvider = AsyncNotifierProvider.autoDispose
    .family<SeguimientoDeRecarga, SalidaRecarga, String>(
      SeguimientoDeRecarga.new,
    );
