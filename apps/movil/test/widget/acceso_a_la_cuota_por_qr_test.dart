import 'package:aportaya_movil/pantallas/pasanaku/aporte/acceso_a_la_cuota_por_qr.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligacion_abierta.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligaciones_por_api.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proveedores_de_obligaciones.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/textos_de_la_cuota_por_qr.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

const _obligacion = '68a98585-2854-4b71-80fd-5ef490fe60f6';

/// CU-21 · el acceso a la cuota por QR: lo decide el servidor (DOBLE declarado, regla 65).
void main() {
  for (final (ofrece, cuantos) in [(true, 1), (false, 0)]) {
    testWidgets('la opción se ofrece solo si el servidor la ofrece ($ofrece)', (
      tester,
    ) async {
      final (:dio, adaptador: _) = dioSimulado();
      await tester.pumpWidget(
        conApp(
          const Scaffold(body: AccesoALaCuotaPorQr(obligacionId: _obligacion)),
          dio: dio,
          extra: [
            puertoDeObligacionesProvider.overrideWithValue(_Cuota(ofrece)),
          ],
        ),
      );
      await asentar(tester);
      expect(find.text(TextosDeLaCuotaPorQr.acceso), findsNWidgets(cuantos));
    });
  }

  test('sin el dato del contrato no se ofrece', () {
    final cuerpo = Map<String, dynamic>.from(
      ejemplo('aportes', 'consultarMiObligacion', 'ok')['cuerpo'] as Map,
    )..remove('cuotaPorQrDisponible');
    expect(obligacionDesdeJson(cuerpo).cuotaPorQr, isFalse);
    expect(
      obligacionDesdeJson({...cuerpo, 'cuotaPorQrDisponible': true}).cuotaPorQr,
      isTrue,
    );
  });
}

class _Cuota implements PuertoDeObligaciones {
  _Cuota(this.ofrece);
  final bool ofrece;

  @override
  Future<ObligacionAbierta> obligacion(String obligacionId) async =>
      obligacionDesdeJson({
        ...Map<String, dynamic>.from(
          ejemplo('aportes', 'consultarMiObligacion', 'ok')['cuerpo'] as Map,
        ),
        'estado': 'PENDIENTE',
        'pagoEnProceso': false,
        'cuotaPorQrDisponible': ofrece,
      });

  @override
  Future<List<ObligacionAbierta>> abiertas(String participanteId) async => [];
}
