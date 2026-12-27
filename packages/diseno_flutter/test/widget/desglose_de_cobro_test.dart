import 'package:aportaya_diseno/atomos/cuenta_enmascarada.dart';
import 'package:aportaya_diseno/atomos/icono_en_disco.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/desglose_de_cobro.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// Hallazgo de E2: el «Neto» se desbordaba 143 px a 360 de ancho con la letra al doble.
void main() {
  testWidgets('el desglose entra a 360 con la letra al doble, sin achicarse', (
    t,
  ) async {
    pantallaChica(t);
    for (final escala in [1.0, 2.0]) {
      await t.pumpWidget(
        conTema(
          const DesgloseDeCobro(
            lineas: [
              (concepto: 'Retirás', monto: '12500.00'),
              (concepto: 'Comisión', monto: '-0.87'),
            ],
            neto: '12499.13',
            moneda: 'BOB',
          ),
          escala: escala,
        ),
      );
      expect(t.takeException(), isNull, reason: 'escala $escala');
      expect(find.text('Neto'), findsOneWidget);
      expect(find.byType(FittedBox), findsNothing);
    }
  });

  testWidgets('la cuenta con ícono no parte el número en dos renglones', (
    t,
  ) async {
    await t.pumpWidget(
      conTema(
        const SizedBox(
          width: 160,
          child: CuentaEnmascarada(
            numero: '1234567890',
            banco: 'Banco de prueba',
            icono: IconosDeMarca.canalBanco,
          ),
        ),
      ),
    );
    expect(find.byType(IconoEnDisco), findsOneWidget);
    expect(find.textContaining('••••\u00A07890'), findsOneWidget);
    expect(t.takeException(), isNull);
  });
}
