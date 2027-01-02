import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/solicitudes_del_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_solicitudes_del_grupo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'cargar_fuentes_de_aplicacion.dart';

/// CU-68 · la tarjeta de un pedido: el modo en que decide quien organiza y los dos del equipo.
void main() {
  setUpAll(cargarFuentesDeAplicacion);

  for (final brillo in Brightness.values) {
    for (final (estado, equipo, propuesta) in [
      ('decide-organizador', false, null),
      ('recomendar', true, null),
      ('ya-recomendada', true, 'ACEPTAR'),
    ]) {
      testWidgets('admisión · $estado · ${brillo.name}', (tester) async {
        tester.view.physicalSize = const Size(412, 600);
        tester.view.devicePixelRatio = 1;
        addTearDown(tester.view.reset);
        final solicitud = SolicitudDeIngreso(
          solicitudId: 's-1',
          usuarioId: 'u',
          cuposSolicitados: 1,
          estado: SolicitudDeIngresoEstadoEnum.PENDIENTE,
          fechaSolicitud: DateTime(2026, 10, 3, 12),
          nombreVisible: 'Persona Sintética',
          mensaje: 'Soy del barrio',
          puntaje: '0.50',
          porEnlace: true,
          loResuelveElEquipo: equipo,
          propuestaDelOrganizador: propuesta,
          propuestaEsTuya: propuesta != null,
        );
        await tester.pumpWidget(
          conApp(
            const PantallaSolicitudesDelGrupo(grupoId: 'g1'),
            dio: dioSimulado().dio,
            brillo: brillo,
            movimientoReducido: true,
            sinCintaDeDepuracion: true,
            extra: [
              solicitudesDelGrupoProvider(
                'g1',
              ).overrideWith((ref) async => [solicitud]),
            ],
          ),
        );
        await asentar(tester);
        expect(tester.takeException(), isNull);
        await expectLater(
          find.byType(PantallaSolicitudesDelGrupo),
          matchesGoldenFile('goldens/admision-$estado-${brillo.name}.png'),
        );
      });
    }
  }
}
