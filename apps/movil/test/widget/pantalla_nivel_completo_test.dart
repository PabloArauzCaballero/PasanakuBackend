import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/cu02_nivel_completo.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_nivel_completo.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_de_nivel_completo.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// CU-02 · pedir el nivel completo: cargando, con datos, vacío y error. Datos sintéticos.
Future<void> _montar(
  WidgetTester tester,
  Future<NivelCompleto?> Function() pedido,
) async {
  final (:dio, adaptador: _) = dioSimulado();
  await tester.pumpWidget(
    conApp(
      const PantallaNivelCompleto(),
      dio: dio,
      movimientoReducido: true,
      extra: [nivelCompletoProvider.overrideWith((ref) => pedido())],
    ),
  );
}

NivelCompleto _en(
  SituacionDelNivel s, {
  List<String> fotos = const [],
  String? motivo,
}) => NivelCompleto(situacion: s, fotos: fotos, motivoRechazo: motivo);

void main() {
  testWidgets('con datos: disponible ofrece pedirlo', (t) async {
    await _montar(t, () async => _en(SituacionDelNivel.disponible));
    await asentar(t);
    expect(find.text(TextosDeNivelCompleto.pedir), findsOneWidget);
  });

  testWidgets('límite: en revisión pide solo las fotos que faltan', (t) async {
    await _montar(
      t,
      () async => _en(
        SituacionDelNivel.enRevision,
        fotos: ['ANVERSO', 'REVERSO', 'PERFIL_IZQUIERDO', 'PERFIL_DERECHO'],
      ),
    );
    await asentar(t);
    expect(find.text(TextosDeNivelCompleto.selfie), findsOneWidget);
    expect(find.text(TextosDeNivelCompleto.enRevision), findsNothing);
  });

  testWidgets('rechazado dice por qué y deja volver a pedir', (t) async {
    await _montar(
      t,
      () async => _en(SituacionDelNivel.rechazada, motivo: 'No se ve la cara'),
    );
    await asentar(t);
    expect(find.text('No se ve la cara'), findsOneWidget);
    expect(find.text(TextosDeNivelCompleto.volverAPedir), findsOneWidget);
  });

  testWidgets('apagado lo dice y no ofrece nada', (t) async {
    await _montar(t, () async => _en(SituacionDelNivel.noDisponible));
    await asentar(t);
    expect(find.text(TextosDeNivelCompleto.noDisponible), findsOneWidget);
    expect(find.text(TextosDeNivelCompleto.pedir), findsNothing);
  });

  testWidgets('vacío: sin sesión orienta', (t) async {
    await _montar(t, () async => null);
    await asentar(t);
    expect(find.text(TextosDeNivelCompleto.sinSesion), findsOneWidget);
  });

  testWidgets('error: si el servidor falla no ofrece pedir', (t) async {
    await _montar(t, () async => throw Exception('503'));
    await asentar(t);
    expect(find.text(TextosDeNivelCompleto.pedir), findsNothing);
    expect(find.byType(EstadoError), findsOneWidget);
    expect(find.text('No pudimos cargarlo'), findsOneWidget);
    expect(t.takeException(), isNull);
  });

  test('un valor desconocido del servidor no ofrece nada', () {
    expect(SituacionDelNivel.desde('OTRA'), SituacionDelNivel.noDisponible);
  });
}
