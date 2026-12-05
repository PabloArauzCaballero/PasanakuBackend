import 'dart:async';

import 'package:aportaya_movil/pantallas/conversaciones/dominio/api_de_conversaciones.dart';
import 'package:aportaya_movil/pantallas/conversaciones/pantalla_de_conversacion.dart';
import 'package:aportaya_movil/pantallas/conversaciones/textos.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';

import '../apoyo/api_falsa.dart';
import '../apoyo/montar.dart';
import '../apoyo/sinteticos.dart';

/// El hilo contra el doble del REST (regla 65): cuatro estados y acciones.
void main() {
  late ApiFalsa api;
  final ahora = DateTime.utc(2026, 12, 5, 10, 30);

  setUp(() {
    api = ApiFalsa()
      ..conversacion = conversacionCon()
      ..mensajes = PaginaDeMensajes(
        [
          mensajeSintetico(1, texto: 'hola, ¿tienen taladro?'),
          mensajeSintetico(2, esMio: true, texto: 'sí, ¿cuál buscás?'),
        ],
        hayAnteriores: false,
        hayPosteriores: false,
      );
  });

  Future<void> montar(WidgetTester t) async {
    telefono(t);
    await t.pumpWidget(
      montarChat(
        PantallaDeConversacion(
          conversacionId: conversacionSintetica,
          ahora: ahora,
        ),
        api: api,
      ),
    );
  }

  testWidgets('con datos: burbujas y estado de envío en palabras', (t) async {
    await montar(t);
    await t.pumpAndSettle();
    expect(find.text('Ferretería Sintética'), findsWidgets);
    expect(find.text('hola, ¿tienen taladro?'), findsOneWidget);
    expect(find.text('Enviado'), findsOneWidget);
  });

  testWidgets('cargando, vacío y error', (t) async {
    final espera = Completer<void>();
    api.antesDeResponder = espera.future;
    await montar(t);
    await t.pump();
    expect(find.bySemanticsLabel(TextosDelChat.cargandoHilo), findsOneWidget);
    api.antesDeResponder = null;
    espera.complete();
    await t.pumpAndSettle();

    api.mensajes = const PaginaDeMensajes(
      [],
      hayAnteriores: false,
      hayPosteriores: false,
    );
    await t.pumpWidget(const SizedBox());
    await montar(t);
    await t.pumpAndSettle();
    expect(find.text(TextosDelChat.hiloVacio), findsOneWidget);

    api.falloGeneral = FalloDelChat.desde();
    await t.pumpWidget(const SizedBox());
    await montar(t);
    await t.pumpAndSettle();
    expect(find.text(mensajeDelFallo(MotivoDelFallo.sinRed)), findsOneWidget);
  });

  testWidgets(
    'borrar para todos dice el tiempo restante y deja «Mensaje eliminado»',
    (t) async {
      await montar(t);
      await t.pumpAndSettle();
      await t.longPress(find.text('sí, ¿cuál buscás?'));
      await t.pumpAndSettle();
      expect(find.text(TextosDelChat.quedan(32)), findsOneWidget);
      await t.tap(find.text(TextosDelChat.borrarParaTodos));
      await t.pumpAndSettle();
      expect(api.llamadas, contains('borrarMensaje:PARA_TODOS'));
      expect(find.text('Mensaje eliminado'), findsOneWidget);
    },
  );

  testWidgets('mensaje ajeno: reaccionar y denunciar, sin borrar para todos', (
    t,
  ) async {
    await montar(t);
    await t.pumpAndSettle();
    await t.longPress(find.text('hola, ¿tienen taladro?'));
    await t.pumpAndSettle();
    expect(find.text(TextosDelChat.borrarParaTodos), findsNothing);
    expect(find.text(TextosDelChat.denunciar), findsOneWidget);
    await t.tap(find.bySemanticsLabel('Me gusta'));
    await t.pumpAndSettle();
    expect(api.llamadas, contains('reaccionar'));
  });

  testWidgets('fuera de la ventana el servidor manda: se explica', (t) async {
    await montar(t);
    await t.pumpAndSettle();
    await t.longPress(find.text('sí, ¿cuál buscás?'));
    await t.pumpAndSettle();
    api.falloGeneral = FalloDelChat.desde(estado: 409, codigo: 'AP-CU157-01');
    await t.tap(find.text(TextosDelChat.borrarParaTodos));
    await t.pumpAndSettle();
    expect(
      find.text(mensajeDelFallo(MotivoDelFallo.fueraDeLaVentana)),
      findsOneWidget,
    );
    expect(find.text('sí, ¿cuál buscás?'), findsOneWidget);
  });
}
