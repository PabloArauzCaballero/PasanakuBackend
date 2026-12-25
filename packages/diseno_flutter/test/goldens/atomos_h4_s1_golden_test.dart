import 'package:aportaya_diseno/atomos/avatar.dart';
import 'package:aportaya_diseno/atomos/casilla.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/interruptor.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H4.S1.M4, M5 y M7: avatares (1, 3 y 9+, con anillo), chips de estado de los seis tonos y
/// casilla/interruptor, en claro y oscuro. Línea base hecha en Linux.
void main() {
  const nombres = [
    'Ana Paz',
    'Beto Ruiz',
    'Carla Soto',
    'Dani Vega',
    'Eva Luna',
    'Fito Mar',
    'Gabi Rey',
    'Hugo Sol',
    'Ines Rio',
  ];
  for (final (nombre, brillo) in [
    ('claro', Brightness.light),
    ('oscuro', Brightness.dark),
  ]) {
    testWidgets('atomos h4.s1 · $nombre', (t) async {
      pantallaChica(t);
      await t.pumpWidget(
        conTema(
          Column(
            key: const ValueKey('atomos'),
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Row(
                spacing: Espacio.s3,
                children: [
                  Avatar(nombre: 'Ana Paz'),
                  Avatar(
                    nombre: 'Beto Ruiz',
                    estado: Tono.ok,
                    descripcionDeEstado: 'al día',
                  ),
                  Avatar(
                    nombre: 'Carla Soto',
                    estado: Tono.error,
                    descripcionDeEstado: 'en mora',
                  ),
                ],
              ),
              const SizedBox(height: Espacio.s3),
              AvataresApilados(nombres: nombres.take(1).toList()),
              const SizedBox(height: Espacio.s2),
              AvataresApilados(nombres: nombres.take(3).toList()),
              const SizedBox(height: Espacio.s2),
              const AvataresApilados(nombres: nombres),
              const SizedBox(height: Espacio.s4),
              const Wrap(
                spacing: Espacio.s2,
                runSpacing: Espacio.s2,
                children: [
                  ChipEstado(texto: 'Al día', tono: Tono.ok),
                  ChipEstado(texto: 'Vence hoy', tono: Tono.aviso),
                  ChipEstado(texto: 'Vencido', tono: Tono.error),
                  ChipEstado(texto: 'En revisión', tono: Tono.info),
                  ChipEstado(texto: 'Borrador', tono: Tono.neutro),
                  ChipEstado(texto: 'Verificado', tono: Tono.marca),
                ],
              ),
              const SizedBox(height: Espacio.s4),
              Casilla(
                etiqueta: 'Acepto las reglas',
                detalle: 'Las del grupo',
                valor: true,
                onChanged: (_) {},
              ),
              Casilla(etiqueta: 'Recordarme', valor: false, onChanged: (_) {}),
              Interruptor(
                etiqueta: 'Avisos de pago',
                detalle: 'Un día antes',
                valor: true,
                onChanged: (_) {},
              ),
              Interruptor(
                etiqueta: 'Modo discreto',
                valor: false,
                onChanged: (_) {},
              ),
            ],
          ),
          brillo: brillo,
        ),
      );
      await t.pumpAndSettle();
      await expectLater(
        find.byKey(const ValueKey('atomos')),
        matchesGoldenFile('goldens/atomos_h4_s1/atomos_h4_s1_$nombre.png'),
      );
    });
  }
}
