import 'dart:async';

import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart'
    show EstadoDelParticipante;
import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_de_saldo.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/kyc_del_titular.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proxima_cuota.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/estado_de_mora.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/mis_grupos.dart';
import 'cuotas_de_golden.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'cargar_fuentes_de_aplicacion.dart';

const _cuenta = '11111111-1111-4111-8111-111111111111';

/// H7.S2.M1 · la lista de activación de Inicio en tres progresos (0, 1 y 2 de 3), en claro y
/// oscuro y en tres anchos. Línea base hecha en Linux. Los datos son sintéticos y declarados:
/// el kyc, los grupos y los movimientos están doblados (regla 65).
enum _Progreso { cero, uno, dos }

void main() {
  setUpAll(cargarFuentesDeAplicacion);

  for (final ancho in [360, 412, 600]) {
    for (final brillo in Brightness.values) {
      for (final progreso in _Progreso.values) {
        final tema = brillo == Brightness.light ? 'claro' : 'oscuro';
        testWidgets('activación · ${progreso.name} de 3 · $tema · $ancho dp', (
          t,
        ) async {
          t.view.physicalSize = Size(ancho.toDouble(), 1500);
          t.view.devicePixelRatio = 1;
          addTearDown(t.view.reset);
          final (:dio, :adaptador) = dioSimulado();
          adaptador
            ..onGet(
              '/billetera/$_cuenta/saldo',
              (s) => s.reply(
                200,
                ejemplo('nucleo-financiero', 'consultarSaldo', 'ok')['cuerpo'],
              ),
            )
            ..onGet(
              '/billetera/$_cuenta/movimientos',
              (s) => s.reply(200, {
                'cuentaId': _cuenta,
                'movimientos': <Object>[],
              }),
            );
          await t.pumpWidget(
            conApp(
              const PantallaDeSaldo(cuentaId: _cuenta),
              dio: dio,
              pagosDePrueba: false,
              brillo: brillo,
              movimientoReducido: true,
              extra: [
                kycDeLaSesionProvider.overrideWith(
                  (ref) async => EstadoDeVerificacion(
                    verificacionId: '22222222-2222-4222-8222-222222222222',
                    estado: progreso == _Progreso.cero
                        ? EstadoDeVerificacionEstadoEnum.PENDIENTE
                        : EstadoDeVerificacionEstadoEnum.APROBADA,
                    fotos: const [],
                  ),
                ),
                proximaCuotaProvider.overrideWith(
                  (ref) async => (await cuotasDeGolden(
                    CuotasDeGolden.porVencer,
                    pendiente: '250.00',
                  )).first,
                ),
                // Sin fijarlo, «Tus pasanakus» salía a pedirlo de verdad y el resultado dependía
                // de en qué cuadro caía el pedido.
                estadoDelParticipanteProvider(
                  'c6900000-0000-4000-8000-000000000101',
                ).overrideWith(
                  (ref) => Completer<EstadoDelParticipante>().future,
                ),
                misGruposProvider.overrideWith(
                  (ref) async => progreso == _Progreso.dos
                      ? const [
                          GrupoMio(
                            grupoId: 'c6900000-0000-4000-8000-000000000001',
                            participanteId:
                                'c6900000-0000-4000-8000-000000000101',
                            estado: 'ACTIVO',
                          ),
                        ]
                      : const [],
                ),
              ],
            ),
          );
          await asentar(t);
          final esperado = switch (progreso) {
            _Progreso.cero => '0 de 3 listos',
            _Progreso.uno => '1 de 3 listos',
            _Progreso.dos => '2 de 3 listos',
          };
          expect(find.text(esperado), findsOneWidget);
          await expectLater(
            find.byType(PantallaDeSaldo),
            matchesGoldenFile(
              'imagenes/h7_activacion_${progreso.name}_${tema}_$ancho.png',
            ),
          );
        });
      }
    }
  }
}
