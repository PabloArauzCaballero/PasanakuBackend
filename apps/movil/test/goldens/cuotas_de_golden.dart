import 'dart:async';

import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligacion_abierta.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/mi_cobro.dart'
    show Importe;

/// Lo que `obligacionesAbiertasProvider` devuelve en los goldens de «mi estado».
///
/// DOBLE declarado (regla 65), con datos SINTÉTICOS: desde UX-M-01 (botón «Aportar») y
/// R3-14 («Invitar» pasa a secundario) la pantalla también lee las cuotas abiertas. Si el
/// golden no las fija, el adaptador real (`ObligacionesPorApi`) falla en el test y la
/// pantalla pinta «No pudimos leer tu cuota» hasta en el fixture «cargando».
enum CuotasDeGolden {
  /// La lectura no terminó: coherente con el fixture «cargando».
  cargando,

  /// `aportes` falló: coherente con el fixture de error.
  error,

  /// Sin cuotas por pagar: «Invitar» vuelve a ser la acción principal.
  ninguna,

  /// Una cuota en mora por [pendiente] Bs: «Aportar» es la acción principal.
  enMora,

  /// Una cuota por vencer (PENDIENTE) por [pendiente] Bs: el «próximo aporte» de Inicio.
  porVencer,
}

/// Fecha de calendario fija para que el golden no dependa del día en que corre.
final _vence = DateTime(2026, 11, 5);

Future<List<ObligacionAbierta>> cuotasDeGolden(
  CuotasDeGolden caso, {
  String pendiente = '4.44',
}) => switch (caso) {
  CuotasDeGolden.cargando => Completer<List<ObligacionAbierta>>().future,
  CuotasDeGolden.error => Future.error(
    StateError('Fallo sintético de aportes'),
  ),
  CuotasDeGolden.ninguna => Future.value(const []),
  CuotasDeGolden.enMora => Future.value([
    ObligacionAbierta(
      obligacionId: '00000000-0000-4000-8000-0000000000c1',
      grupoId: 'gggggggg-0000-4000-8000-000000000001',
      periodoId: '00000000-0000-4000-8000-0000000000d1',
      pendiente: Importe(monto: pendiente, moneda: 'BOB'),
      estado: ObligacionDelParticipanteEstadoEnum.EN_MORA,
      vence: _vence,
    ),
  ]),
  CuotasDeGolden.porVencer => Future.value([
    ObligacionAbierta(
      obligacionId: '00000000-0000-4000-8000-0000000000c2',
      grupoId: 'c6900000-0000-4000-8000-000000000001',
      periodoId: '00000000-0000-4000-8000-0000000000d2',
      pendiente: Importe(monto: pendiente, moneda: 'BOB'),
      estado: ObligacionDelParticipanteEstadoEnum.PENDIENTE,
      vence: DateTime(2026, 12, 20),
    ),
  ]),
};
