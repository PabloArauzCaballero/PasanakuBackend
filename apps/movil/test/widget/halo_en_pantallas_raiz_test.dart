import 'package:aportaya_diseno/moviles/fondo_de_marca.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_de_saldo.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_perfil.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_mis_grupos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H3.S1.M5: las pantallas raíz (Inicio, Grupos, Perfil) ponen el halo de marca a media
/// fuerza (`FondoDeMarca.raiz`), no el de entrada. Mi estado lo comparte en su propio
/// archivo de goldens. Contrato probado: la pantalla trae un `FondoDeMarca` cuya
/// intensidad es [FondoDeMarca.intensidadRaiz], en claro y en oscuro.
void main() {
  final pantallas = <String, Widget>{
    'Inicio': const PantallaDeSaldo(cuentaId: 'cuenta-de-prueba'),
    'Grupos': const PantallaMisGrupos(),
    'Perfil': const PantallaDePerfil(),
  };

  for (final MapEntry(key: nombre, value: pantalla) in pantallas.entries) {
    for (final brillo in Brightness.values) {
      testWidgets('correcto: $nombre trae el halo raíz · ${brillo.name}', (
        tester,
      ) async {
        final (:dio, adaptador: _) = dioSimulado();
        await tester.pumpWidget(conApp(pantalla, dio: dio, brillo: brillo));
        await asentar(tester);

        final fondo = tester.widget<FondoDeMarca>(find.byType(FondoDeMarca));
        expect(fondo.intensidad, FondoDeMarca.intensidadRaiz);
        // Límite: el halo raíz es más tenue que el de portada (1) y no está apagado (0).
        expect(fondo.intensidad, inExclusiveRange(0, 1));
      });
    }

    testWidgets('inválido: $nombre tiene un solo halo, nunca uno apilado', (
      tester,
    ) async {
      final (:dio, adaptador: _) = dioSimulado();
      await tester.pumpWidget(conApp(pantalla, dio: dio));
      await asentar(tester);
      expect(find.byType(FondoDeMarca), findsOneWidget);
    });
  }
}
