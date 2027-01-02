import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/solicitudes_del_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_solicitudes_del_grupo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
// `Override` solo sale de `riverpod` (dependencia directa de flutter_riverpod).
// ignore: depend_on_referenced_packages
import 'package:riverpod/misc.dart' show Override;

SolicitudDeIngreso _s({
  String? nombre,
  String? puntaje,
  String? mensaje,
  int cupos = 1,
  bool? porEnlace,
  bool? equipo,
  String? propuesta,
  bool? tuya,
}) => SolicitudDeIngreso(
  solicitudId: 's-${nombre ?? 'x'}',
  usuarioId: 'u',
  cuposSolicitados: cupos,
  estado: SolicitudDeIngresoEstadoEnum.PENDIENTE,
  fechaSolicitud: DateTime(2026, 10, 3, 12),
  nombreVisible: nombre,
  puntaje: puntaje,
  mensaje: mensaje,
  porEnlace: porEnlace,
  loResuelveElEquipo: equipo,
  propuestaDelOrganizador: propuesta,
  propuestaEsTuya: tuya,
);

Future<void> _montar(
  WidgetTester tester,
  List<SolicitudDeIngreso> l, [
  List<String>? recomendadas,
]) async {
  tester.view.physicalSize = const Size(1080, 2280);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.resetPhysicalSize);
  addTearDown(tester.view.resetDevicePixelRatio);
  final List<Override> overrides = [
    solicitudesDelGrupoProvider('g1').overrideWith((ref) async => l),
    if (recomendadas != null)
      recomendarSolicitudProvider.overrideWithValue(
        (id, {required aceptar}) async => recomendadas.add('$id $aceptar'),
      ),
  ];
  await tester.pumpWidget(
    ProviderScope(
      retry: (_, _) => null,
      overrides: overrides,
      child: MaterialApp(
        theme: temaDesde(Tokens.claro, Brightness.light),
        home: const PantallaSolicitudesDelGrupo(grupoId: 'g1'),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('correcto: nombre, puntaje, cupos, mensaje y dos acciones', (
    tester,
  ) async {
    await _montar(tester, [
      _s(nombre: 'Ana', puntaje: '0.50', mensaje: 'Soy vecina', cupos: 2),
    ]);
    expect(find.text('Ana'), findsOneWidget);
    expect(find.text('Coincide con el grupo en un 50 %'), findsOneWidget);
    expect(find.text('2 cupos'), findsOneWidget);
    expect(find.text('«Soy vecina»'), findsOneWidget);
    expect(find.text('Aceptar'), findsOneWidget);
    expect(find.text('Rechazar'), findsOneWidget);
    expect(find.textContaining('3 oct 2026'), findsOneWidget);
  });

  testWidgets('correcto: el lector de pantalla dice a quién se decide', (
    tester,
  ) async {
    final manija = tester.ensureSemantics();
    await _montar(tester, [_s(nombre: 'Ana'), _s(nombre: 'Beto')]);
    for (final n in ['Ana', 'Beto']) {
      for (final accion in ['Aceptar a $n', 'Rechazar a $n']) {
        expect(
          tester.getSemantics(find.bySemanticsLabel(accion)),
          isSemantics(isButton: true, isEnabled: true, hasTapAction: true),
        );
      }
    }
    expect(find.bySemanticsLabel('Aceptar'), findsNothing);
    manija.dispose();
  });

  testWidgets('inválido: una compatibilidad fuera de 0 a 1 no se muestra', (
    tester,
  ) async {
    await _montar(tester, [
      _s(nombre: 'Ana', puntaje: '720'),
      _s(nombre: 'Beto', puntaje: 'x'),
    ]);
    expect(find.textContaining('Coincide'), findsNothing);
    expect(find.textContaining('720'), findsNothing);
  });

  testWidgets('límite: sin puntaje ni mensaje no se inventan', (tester) async {
    await _montar(tester, [_s(nombre: 'Beto', mensaje: '   ')]);
    expect(find.textContaining('Coincide'), findsNothing);
    expect(find.textContaining('«'), findsNothing);
    expect(find.text('1 cupo'), findsOneWidget);
  });

  testWidgets('si decide el equipo no se ofrece aceptar: se recomienda', (
    tester,
  ) async {
    final enviadas = <String>[];
    await _montar(tester, [_s(nombre: 'Ana', equipo: true)], enviadas);
    expect(find.text('Aceptar'), findsNothing);
    expect(find.text('Rechazar'), findsNothing);
    expect(find.textContaining('lo decide el equipo'), findsOneWidget);
    await tester.tap(find.text('Recomendar'));
    await tester.pumpAndSettle();
    expect(enviadas, ['s-Ana true']);
    expect(find.text('Listo. El equipo revisa y decide.'), findsOneWidget);
  });

  testWidgets('con la recomendación enviada no quedan botones', (tester) async {
    await _montar(tester, [
      _s(nombre: 'Ana', equipo: true, propuesta: 'RECHAZAR', tuya: true),
    ]);
    expect(
      find.text('Recomendaste no aceptar. Ahora lo decide el equipo.'),
      findsOneWidget,
    );
    expect(find.text('Recomendar'), findsNothing);
    expect(find.text('No recomendar'), findsNothing);
  });

  testWidgets('la recomendación de otra persona no se atribuye a quien mira', (
    tester,
  ) async {
    await _montar(tester, [
      _s(nombre: 'Ana', equipo: true, propuesta: 'ACEPTAR', tuya: false),
    ]);
    expect(
      find.text('Ya hay una recomendación enviada. Ahora lo decide el equipo.'),
      findsOneWidget,
    );
    expect(find.textContaining('Recomendaste'), findsNothing);
    expect(find.text('Recomendar'), findsNothing);
  });

  testWidgets(
    'si quien organiza decide, una propuesta no le quita los botones',
    (tester) async {
      await _montar(tester, [
        _s(nombre: 'Ana', equipo: false, propuesta: 'ACEPTAR', tuya: true),
      ]);
      expect(find.text('Aceptar'), findsOneWidget);
      expect(find.text('Rechazar'), findsOneWidget);
      expect(find.textContaining('lo decide el equipo'), findsNothing);
    },
  );

  testWidgets('vacío: dice por qué y qué pasa después', (tester) async {
    await _montar(tester, []);
    expect(find.text('Nadie pidió unirse todavía'), findsOneWidget);
    expect(
      find.textContaining('Cuando alguien abra el enlace'),
      findsOneWidget,
    );
  });
}
