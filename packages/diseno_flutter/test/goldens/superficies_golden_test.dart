import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/moviles/mostrar_hoja_de_marca.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H3.S1.M3 · hoja inferior, diálogo y aviso en el lenguaje nuevo, en claro y oscuro: las seis
/// capturas que el tema global le debía a su fila. Línea base hecha en Linux (el job
/// «App — goldens (Linux)» es el árbitro).
Widget _fondo(Object? Function(BuildContext) abrir, Brightness brillo) =>
    conTema(
      Builder(
        builder: (context) => Scaffold(
          appBar: AppBar(title: const Text('Mi grupo')),
          body: Center(
            child: Boton(texto: 'Abrir', onPressed: () => abrir(context)),
          ),
        ),
      ),
      brillo: brillo,
      pantallaEntera: true,
    );

void main() {
  for (final (nombre, brillo) in [
    ('claro', Brightness.light),
    ('oscuro', Brightness.dark),
  ]) {
    testWidgets('hoja inferior · $nombre', (t) async {
      pantallaChica(t);
      await t.pumpWidget(
        _fondo(
          (c) => mostrarHojaDeMarca<void>(
            c,
            builder: (_) => const Padding(
              padding: EdgeInsets.all(24),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('Compartir invitación'),
                  SizedBox(height: 12),
                  Text(
                    'Quien reciba el enlace podrá pedir un cupo en el grupo.',
                  ),
                  SizedBox(height: 24),
                ],
              ),
            ),
          ),
          brillo,
        ),
      );
      await t.tap(find.text('Abrir'));
      await t.pumpAndSettle();
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/superficies/hoja_$nombre.png'),
      );
    });

    testWidgets('diálogo · $nombre', (t) async {
      pantallaChica(t);
      await t.pumpWidget(
        _fondo(
          (c) => showDialog<void>(
            context: c,
            builder: (_) => AlertDialog(
              title: const Text('¿Salir del grupo?'),
              content: const Text(
                'Podés volver a pedir un cupo cuando quieras.',
              ),
              actions: [
                TextButton(onPressed: () {}, child: const Text('Cancelar')),
                TextButton(onPressed: () {}, child: const Text('Salir')),
              ],
            ),
          ),
          brillo,
        ),
      );
      await t.tap(find.text('Abrir'));
      await t.pumpAndSettle();
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/superficies/dialogo_$nombre.png'),
      );
    });

    testWidgets('aviso · $nombre', (t) async {
      pantallaChica(t);
      await t.pumpWidget(
        _fondo(
          (c) => ScaffoldMessenger.of(c).showSnackBar(
            SnackBar(
              content: const Text('Enlace copiado'),
              action: SnackBarAction(label: 'Deshacer', onPressed: () {}),
            ),
          ),
          brillo,
        ),
      );
      await t.tap(find.text('Abrir'));
      await t.pumpAndSettle();
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/superficies/aviso_$nombre.png'),
      );
    });
  }
}
