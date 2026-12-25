import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../proveedores/sesion.dart';
import 'cliente.dart';
import 'cu11_mis_retiros.dart';
import 'cu13_consultar_saldo.dart';

/// Qué retiro se sigue: el servidor lo busca dentro de la billetera propia.
typedef RetiroSeguido = ({String cuentaId, String ordenId});

/// Las esperas entre consultas; de la última en más, siempre la misma. Inyectable para que la
/// prueba no espere de verdad.
final esperasDeRetiroProvider = Provider<List<Duration>>(
  (ref) => const [
    Duration(seconds: 3),
    Duration(seconds: 5),
    Duration(seconds: 10),
    Duration(seconds: 30),
  ],
);

/// Un banco puede tardar horas: pasada esta cantidad de consultas la app deja de preguntar sola
/// (unos veinte minutos) y queda «Actualizar». Volver a la app también pregunta.
const consultasSolas = 40;

/// CU-11 · sigue un retiro preguntándole al servidor (`verMiRetiro`). La app nunca decide que se
/// acreditó: lo lee. Al llegar al final relee el saldo, porque un rechazo lo devuelve.
class SeguimientoDeRetiro extends AsyncNotifier<RetiroPropio> {
  SeguimientoDeRetiro(this.seguido);
  final RetiroSeguido seguido;

  Timer? _timer;
  int _intento = 0;

  @override
  Future<RetiroPropio> build() async {
    ref.watch(generacionDeSesionProvider);
    ref.onDispose(() => _timer?.cancel());
    return _consultar();
  }

  Future<RetiroPropio> _consultar() async {
    final RetiroPropio retiro;
    try {
      final r = await ref
          .read(dioProvider)
          .get<Map<String, dynamic>>(
            '/billetera/${seguido.cuentaId}/retiros/${seguido.ordenId}',
          );
      retiro = RetiroPropio.desdeJson(r.data!);
    } catch (e) {
      throw errorDeDominio(e);
    }
    if (ref.mounted) _seguir(retiro);
    return retiro;
  }

  void _seguir(RetiroPropio retiro) {
    _timer?.cancel();
    if (retiro.etapa.esFinal) {
      ref
        ..invalidate(saldoProvider(seguido.cuentaId))
        ..invalidate(movimientosBilleteraProvider(seguido.cuentaId))
        ..invalidate(misRetirosProvider(seguido.cuentaId));
      return;
    }
    _programar();
  }

  void _programar() {
    if (_intento >= consultasSolas) return;
    final esperas = ref.read(esperasDeRetiroProvider);
    final espera = esperas[_intento.clamp(0, esperas.length - 1)];
    _intento++;
    _timer = Timer(espera, _sondear);
  }

  Future<void> _sondear() async {
    if (!ref.mounted) return;
    try {
      final retiro = await _consultar();
      if (ref.mounted) state = AsyncData(retiro);
    } catch (e) {
      if (!ref.mounted) return;
      // Un fallo de red no borra lo que se sabía: se conserva y se vuelve a intentar.
      if (state.value == null) {
        state = AsyncError(e, StackTrace.current);
      } else {
        _timer?.cancel();
        _programar();
      }
    }
  }

  /// «Actualizar», o volver a la app: pregunta ya y retoma el ritmo desde el principio.
  Future<void> actualizar() async {
    if (state.value?.etapa.esFinal ?? false) return;
    _timer?.cancel();
    _intento = 0;
    await _sondear();
  }

  /// Lo que contestó el desembolso simulado es el mismo retiro, ya cerrado.
  void recibir(RetiroPropio retiro) {
    state = AsyncData(retiro);
    _seguir(retiro);
  }
}

final seguimientoDeRetiroProvider = AsyncNotifierProvider.autoDispose
    .family<SeguimientoDeRetiro, RetiroPropio, RetiroSeguido>(
      SeguimientoDeRetiro.new,
    );
