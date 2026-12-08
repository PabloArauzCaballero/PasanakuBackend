import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/item_pasanaku.dart';
import 'package:aportaya_diseno/moviles/teclado_numerico.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

class _Falla implements ErrorPresentable {
  const _Falla({this.sinRed = false});
  final bool sinRed;
  @override
  String get mensaje => sinRed
      ? 'Revisá tu conexión y volvé a intentar.'
      : 'No pudimos traer tus grupos.';
  @override
  String? get trazaId => sinRed ? null : 'ref-sintetica-01';
  @override
  bool get sinConexion => sinRed;
}

/// H4.S2.M5 (tarjeta de grupo, datos y peor caso), H4.S3.M3 (vacío y error, ×2 temas) y
/// H4.S3.M7 (teclado circular). Datos SINTÉTICOS; línea base hecha en Linux, Flutter 3.44.8.
void main() {
  for (final (nombre, brillo) in [
    ('claro', Brightness.light),
    ('oscuro', Brightness.dark),
  ]) {
    testWidgets('tarjeta de grupo · $nombre', (t) async {
      pantallaChica(t);
      await t.pumpWidget(
        conTema(
          Column(
            key: const ValueKey('grupo'),
            spacing: Espacio.s3,
            children: [
              ItemPasanaku(
                nombre: 'Los de la oficina',
                rol: 'Organiza Rosa A.',
                avance: 0.5,
                estado: 'Al día',
                turnos: 10,
                cobrados: 5,
                miTurno: 7,
                miembros: const ['Rosa A', 'Luis B', 'Ana C', 'Beto D'],
                onTap: () {},
              ),
              ItemPasanaku(
                nombre:
                    'Pasanaku de las vecinas y vecinos del barrio de la loma alta',
                rol: 'Organiza Maria de los Angeles Fernandez de la Vega',
                avance: 1,
                estado: 'En revisión de documentos',
                turnos: 12,
                cobrados: 12,
                miTurno: 12,
                miembros: [for (var i = 0; i < 14; i++) 'Persona $i Apellido'],
                onTap: () {},
              ),
            ],
          ),
          brillo: brillo,
        ),
      );
      await t.pumpAndSettle();
      await expectLater(
        find.byKey(const ValueKey('grupo')),
        matchesGoldenFile('goldens/organismos_h4/grupo_$nombre.png'),
      );
    });

    testWidgets('estados · $nombre', (t) async {
      t.view.physicalSize = const Size(360, 1100);
      t.view.devicePixelRatio = 1;
      addTearDown(t.view.reset);
      await t.pumpWidget(
        conTema(
          Column(
            key: const ValueKey('estados'),
            children: [
              SizedBox(
                height: 340,
                child: EstadoVacio(
                  mensaje: 'Cuando armes o te unas a un grupo, aparece acá.',
                  titulo: 'Todavía no tenés grupos',
                  accion: FilledButton(
                    onPressed: () {},
                    child: const Text('Crear un grupo'),
                  ),
                ),
              ),
              SizedBox(
                height: 340,
                child: EstadoError(error: const _Falla(), reintentar: () {}),
              ),
              SizedBox(
                height: 340,
                child: EstadoError(
                  error: const _Falla(sinRed: true),
                  reintentar: () {},
                ),
              ),
            ],
          ),
          brillo: brillo,
        ),
      );
      await t.pumpAndSettle();
      await expectLater(
        find.byKey(const ValueKey('estados')),
        matchesGoldenFile('goldens/organismos_h4/estados_$nombre.png'),
      );
    });

    testWidgets('teclado numérico · $nombre', (t) async {
      pantallaChica(t);
      await t.pumpWidget(
        conTema(
          SizedBox(
            key: const ValueKey('teclado'),
            height: 340,
            child: TecladoNumerico(onTecla: (_) {}, onBorrar: () {}),
          ),
          brillo: brillo,
        ),
      );
      await t.pumpAndSettle();
      await expectLater(
        find.byKey(const ValueKey('teclado')),
        matchesGoldenFile('goldens/organismos_h4/teclado_$nombre.png'),
      );
    });
  }
}
