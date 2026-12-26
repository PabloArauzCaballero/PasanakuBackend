import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_diseno/dinero/formatear.dart' show centavosDe;
import 'package:dio/dio.dart' show Dio;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'cliente.dart';
import 'cu10_seguimiento_de_recarga.dart' show ahoraProvider;
import 'cu11_mis_retiros.dart';

/// Cuánto hacia atrás se mira (supuesto del plan E2, H7.S2: «los últimos minutos»).
const ventanaDePagoIgual = Duration(minutes: 10);

/// Lo que se encontró en los movimientos propios antes de mover plata.
sealed class BusquedaDePagoIgual {
  const BusquedaDePagoIgual();
}

class SinPagoIgual extends BusquedaDePagoIgual {
  const SinPagoIgual();
}

/// No se pudo mirar: se dice, no se da por hecho que no hay.
class NoSePudoMirar extends BusquedaDePagoIgual {
  const NoSePudoMirar();
}

class HayPagoIgual extends BusquedaDePagoIgual {
  const HayPagoIgual({
    required this.glosa,
    required this.hace,
    required this.miradoEn,
  });
  final String? glosa;
  final Duration hace;

  /// La hora del servidor cuando se miró: lo que salga después, la persona no lo vio.
  final DateTime miradoEn;
}

/// Plata que ya salió de la billetera. [glosa] es `null` en un retiro: se cuenta su estado.
typedef Salida = ({
  String monto,
  String moneda,
  DateTime cuando,
  String? glosa,
});

/// Dónde mira el servidor cada cosa. Un retiro figura en los movimientos recién cuando el banco lo
/// paga: mientras tanto está solo en la lista de retiros.
enum ActoQueMuevePlata {
  pago('movimientos', 100),
  retiro('retiros', retirosAMostrar);

  const ActoQueMuevePlata(this.recurso, this.limite);
  final String recurso;
  final int limite;

  Iterable<Salida> salidas(Map<String, dynamic> j) => switch (this) {
    pago => [
      for (final m in ListaMovimientosBilletera.fromJson(j).movimientos)
        if (m.sentido == MovimientoBilleteraSentidoEnum.DEBITO)
          (
            monto: m.monto.monto,
            moneda: m.monto.moneda.value,
            cuando: m.registradoEn,
            glosa: m.glosa,
          ),
    ],
    retiro => _retiros(j, deshechos: false),
  };

  /// Un retiro rechazado o devuelto ya devolvió la plata: repetirlo es lo esperable, y es OTRO.
  Iterable<Salida> deshechas(Map<String, dynamic> j) =>
      this == retiro ? _retiros(j, deshechos: true) : const [];

  static Iterable<Salida> _retiros(
    Map<String, dynamic> j, {
    required bool deshechos,
  }) => [
    for (final r in (j['items'] as List<dynamic>).map(
      (i) => RetiroPropio.desdeJson(i as Map<String, dynamic>),
    ))
      if (deshechos ==
          (r.etapa == EtapaDeRetiro.rechazado ||
              r.etapa == EtapaDeRetiro.devuelto))
        (
          monto: r.monto!,
          moneda: r.moneda,
          cuando: r.solicitadoEn!,
          glosa: null,
        ),
  ];
}

/// Lo que dice el servidor AHORA, no lo que muestra Inicio. `ahora` es su hora; `completa` es
/// `false` si la página vino llena y puede faltar algo más viejo que lo último que trae. Solo lee.
typedef LibroDeSalidas = ({
  List<Salida> salidas,
  List<Salida> deshechas,
  DateTime ahora,
  bool completa,
});

Future<LibroDeSalidas> leerSalidas(
  Dio dio, {
  required String cuentaId,
  required ActoQueMuevePlata acto,
  required DateTime Function() reloj,
}) async {
  final r = await dio.get<Map<String, dynamic>>(
    '/billetera/$cuentaId/${acto.recurso}',
    queryParameters: {'limite': acto.limite},
  );
  final lista = r.data!['movimientos'] ?? r.data!['items'];
  return (
    salidas: [...acto.salidas(r.data!)],
    deshechas: [...acto.deshechas(r.data!)],
    ahora: horaDelServidor(r.headers.value('date')) ?? reloj(),
    completa: (lista as List<dynamic>).length < acto.limite,
  );
}

/// Antes de un pago, una transferencia o un retiro, ¿ya salió uno por el mismo importe hace un momento? Es la
/// red que no depende del teléfono: si la app se cerró de golpe y se perdió la marca de la
/// operación en duda, el libro del servidor igual la tiene. El movimiento no dice a quién fue, así
/// que puede preguntar de más; nunca de menos.
///
/// El estado es `true` mientras busca.
class BuscadorDePagoIgual extends Notifier<bool> {
  @override
  bool build() => false;

  /// `null` si ya había una búsqueda en curso (doble toque).
  Future<BusquedaDePagoIgual?> buscar({
    required String cuentaId,
    required String monto,
    required String moneda,
    ActoQueMuevePlata acto = ActoQueMuevePlata.pago,
  }) async {
    if (state) return null;
    state = true;
    final reloj = ref.read(ahoraProvider);
    try {
      final libro = await leerSalidas(
        ref.read(dioProvider),
        cuentaId: cuentaId,
        acto: acto,
        reloj: reloj,
      );
      final ahora = libro.ahora;
      final iguales = [
        for (final s in libro.salidas)
          if (s.moneda == moneda &&
              centavosDe(s.monto) == centavosDe(monto) &&
              ahora.difference(s.cuando) <= ventanaDePagoIgual)
            s,
      ]..sort((a, b) => b.cuando.compareTo(a.cuando));
      if (iguales.isEmpty) return const SinPagoIgual();
      final hace = ahora.difference(iguales.first.cuando);
      return HayPagoIgual(
        glosa: iguales.first.glosa,
        hace: hace.isNegative ? Duration.zero : hace,
        miradoEn: ahora,
      );
    } catch (_) {
      return const NoSePudoMirar();
    } finally {
      if (ref.mounted) state = false;
    }
  }
}

final buscadorDePagoIgualProvider =
    NotifierProvider.autoDispose<BuscadorDePagoIgual, bool>(
      BuscadorDePagoIgual.new,
    );

const _meses = 'JanFebMarAprMayJunJulAugSepOctNovDec';

/// La cabecera `Date` («Fri, 25 Dec 2026 03:33:48 GMT»). El reloj del teléfono puede estar mal, y
/// con él la ventana se saltearía el pago que se busca. `null` si falta o no se entiende.
DateTime? horaDelServidor(String? cabecera) {
  final p = RegExp(
    r'^\w{3}, (\d{2}) (\w{3}) (\d{4}) (\d{2}):(\d{2}):(\d{2}) GMT$',
  ).firstMatch(cabecera ?? '');
  final mes = p == null ? -1 : _meses.indexOf(p[2]!);
  if (mes < 0 || mes % 3 != 0) return null;
  int n(int i) => int.parse(p![i]!);
  return DateTime.utc(n(3), mes ~/ 3 + 1, n(1), n(4), n(5), n(6));
}
