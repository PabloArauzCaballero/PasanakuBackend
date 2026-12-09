@Tags(['capturas'])
library;

import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart';
import 'package:aportaya_movil/dominio/cu11_cuenta_de_retiro.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_recargar.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_retirar.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_transferir.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proxima_cuota.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte_registrado.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/mis_grupos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_mis_grupos.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';
import '../../goldens/cuotas_de_golden.dart';
import '../ayudas_de_captura.dart';

/// Evidencia visual de H6.S1.M2/M3/M4/M1 y H6.S2.M1/M9 (2026-12-09): teclado propio, cuenta de
/// retiro con enfriamiento, hoja de confirmación de la transferencia, «lo que te toca pagar» y la
/// espera honesta del aporte. Tres anchos, dos temas. Se generan con `--update-goldens`; no son
/// goldens de comparación. Datos sintéticos; la cuenta de retiro es un DOBLE declarado (regla 65).
const _salida =
    '../../../../../docs/trabajo/2026-12-09-dec3-rediseno-b2/evidencia/capturas';
const _cuenta = '11111111-1111-4111-8111-111111111111';
final _ahora = DateTime.utc(2026, 12, 9, 12);

const _anchos = {
  '360': Size(360, 780),
  '412': Size(412, 915),
  '768': Size(768, 1024),
};

class _Cuenta implements PuertoCuentaDeRetiro {
  @override
  Future<CuentaDeRetiro?> actual() async => CuentaDeRetiro(
    instrumentoId: '22222222-2222-4222-8222-222222222222',
    entidadFinanciera: 'Banco de prueba',
    enmascarado: '•••• 4321',
    estado: EstadoDeInstrumento.verificado,
    bloqueadoHasta: _ahora.add(const Duration(hours: 30)),
  );
}

void main() {
  setUpAll(cargarFuentesReales);
  for (final MapEntry(key: ancho, value: tam) in _anchos.entries) {
    for (final (brillo, tema) in [
      (Brightness.light, 'claro'),
      (Brightness.dark, 'oscuro'),
    ]) {
      Future<void> foto(WidgetTester t, String nombre) => fotoDeCaptura(
        t,
        '$_salida/$nombre-$ancho-$tema.png',
        '$nombre $ancho $tema',
      );

      testWidgets('recargar con teclado propio · $ancho · $tema', (t) async {
        final (:dio, :adaptador) = dioSimulado();
        await montarParaCaptura(
          t,
          const ComoRutaApilada(pantalla: PantallaRecargar(cuentaId: _cuenta)),
          dio,
          brillo,
          tam,
          escalaDeTexto: 1.0,
        );
        await asentar(t);
        await teclearMonto(t, '150,5');
        await t.pump();
        await foto(t, 'recargar-teclado');
      });

      testWidgets('retirar con cuenta en enfriamiento · $ancho · $tema', (
        t,
      ) async {
        final (:dio, :adaptador) = dioSimulado();
        await montarParaCaptura(
          t,
          const ComoRutaApilada(pantalla: PantallaRetirar(cuentaId: _cuenta)),
          dio,
          brillo,
          tam,
          escalaDeTexto: 1.0,
          extra: [
            puertoCuentaDeRetiroProvider.overrideWithValue(_Cuenta()),
            relojDeSesionProvider.overrideWithValue(() => _ahora),
          ],
        );
        await asentar(t);
        await teclearMonto(t, '80');
        await t.pump();
        await foto(t, 'retirar-enfriamiento');
      });

      testWidgets('transferir con hoja de confirmación · $ancho · $tema', (
        t,
      ) async {
        final (:dio, :adaptador) = dioSimulado();
        await montarParaCaptura(
          t,
          const ComoRutaApilada(
            pantalla: PantallaTransferir(cuentaOrigenId: _cuenta),
          ),
          dio,
          brillo,
          tam,
          escalaDeTexto: 1.0,
        );
        await asentar(t);
        await teclearMonto(t, '25,5');
        await t.enterText(find.byType(TextField).at(1), 'maria lopez');
        await t.enterText(find.byType(TextField).at(2), 'Almuerzo');
        await t.pump();
        await t.ensureVisible(find.widgetWithText(FilledButton, 'Transferir'));
        await t.tap(find.widgetWithText(FilledButton, 'Transferir'));
        await t.pumpAndSettle();
        await foto(t, 'transferir-hoja');
      });

      testWidgets('mis grupos con lo que te toca pagar · $ancho · $tema', (
        t,
      ) async {
        final (:dio, :adaptador) = dioSimulado();
        await montarParaCaptura(
          t,
          const PantallaMisGrupos(),
          dio,
          brillo,
          tam,
          escalaDeTexto: 1.0,
          extra: [
            misGruposProvider.overrideWith(
              (ref) async => const [
                GrupoMio(
                  grupoId: 'c6900000-0000-4000-8000-000000000001',
                  participanteId: 'c6900000-0000-4000-8000-000000000101',
                  estado: 'ACTIVO',
                  nombre: 'Pasanaku de prueba',
                  montoAporte: '250.00',
                  moneda: 'BOB',
                ),
              ],
            ),
            misCuotasAbiertasProvider.overrideWith(
              (ref) =>
                  cuotasDeGolden(CuotasDeGolden.porVencer, pendiente: '250.00'),
            ),
          ],
        );
        await asentar(t);
        await foto(t, 'mis-grupos-compromisos');
      });

      testWidgets('aporte en proceso (espera honesta) · $ancho · $tema', (
        t,
      ) async {
        final (:dio, :adaptador) = dioSimulado();
        await montarParaCaptura(
          t,
          Scaffold(
            body: Center(
              child: AporteRegistrado(
                resultado: SalidaCobro(
                  pagoId: 'p',
                  obligacionId: 'o',
                  estadoObligacion: SalidaCobroEstadoObligacionEnum.PENDIENTE,
                  pendiente: Dinero(
                    monto: '250.00',
                    moneda: DineroMonedaEnum.BOB,
                  ),
                  esNuevo: true,
                ),
              ),
            ),
          ),
          dio,
          brillo,
          tam,
          escalaDeTexto: 1.0,
        );
        await asentar(t);
        await foto(t, 'aporte-en-proceso');
      });
    }
  }
}
