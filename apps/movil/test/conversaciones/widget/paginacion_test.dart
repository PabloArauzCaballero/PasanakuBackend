import 'package:aportaya_diseno/organismos/chat/burbuja_de_mensaje.dart';
import 'package:aportaya_diseno/organismos/chat/fila_de_chat.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/api_de_conversaciones.dart';
import 'package:aportaya_movil/pantallas/conversaciones/pantalla_de_conversacion.dart';
import 'package:aportaya_movil/pantallas/conversaciones/pantalla_de_mensajes.dart';
import 'package:aportaya_movil/pantallas/conversaciones/textos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../apoyo/api_falsa.dart';
import '../apoyo/montar.dart';
import '../apoyo/sinteticos.dart';

PaginaDeMensajes _pagina(int desde, int hasta, {required bool hayAnteriores}) =>
    PaginaDeMensajes(
      [for (var i = desde; i <= hasta; i++) mensajeSintetico(i, texto: 'm$i')],
      hayAnteriores: hayAnteriores,
      hayPosteriores: false,
    );

/// Revisión R0 de #640, hallazgo 6: scroll infinito por cursor, de punta a punta
/// en la pantalla y contra el doble del REST (regla 65).
void main() {
  late ApiFalsa api;
  setUp(() => api = ApiFalsa()..conversacion = conversacionCon());

  Future<void> hasta(WidgetTester t, Finder f, Finder lista, double dy) async {
    for (var i = 0; i < 60 && f.evaluate().isEmpty; i++) {
      await t.drag(lista, Offset(0, dy));
      await t.pumpAndSettle();
    }
  }

  testWidgets('hilo: subir hasta el tope trae 3 páginas y el mensaje 1', (
    t,
  ) async {
    api.paginasDeMensajes
      ..[null] = _pagina(21, 30, hayAnteriores: true)
      ..[21] = _pagina(11, 20, hayAnteriores: true)
      ..[11] = _pagina(1, 10, hayAnteriores: false);
    telefono(t);
    await t.pumpWidget(
      montarChat(
        const PantallaDeConversacion(conversacionId: conversacionSintetica),
        api: api,
      ),
    );
    await t.pumpAndSettle();
    await hasta(t, find.text('m1'), find.byType(ListView), 400);
    expect(find.text('m1'), findsOneWidget);
    expect(api.llamadas.where((l) => l.startsWith('listarMensajes:antes=')), [
      'listarMensajes:antes=21',
      'listarMensajes:antes=11',
    ]);
    expect(
      find.bySemanticsLabel(TextosDelChat.cargandoAnteriores),
      findsNothing,
    );
    expect(find.byType(BurbujaDeMensaje), findsWidgets);
  });

  testWidgets(
    'hilo: si la página anterior falla, lo dice y reintentar la trae',
    (t) async {
      api.paginasDeMensajes
        ..[null] = _pagina(29, 30, hayAnteriores: true)
        ..[29] = _pagina(1, 28, hayAnteriores: false);
      telefono(t);
      await t.pumpWidget(
        montarChat(
          const PantallaDeConversacion(conversacionId: conversacionSintetica),
          api: api,
        ),
      );
      api.fallosPorLlamada['listarMensajes:antes=29'] = FalloDelChat.desde(
        estado: 503,
      );
      await t.pumpAndSettle();
      final motivo = mensajeDelFallo(MotivoDelFallo.servicioNoDisponible);
      expect(find.text(motivo), findsOneWidget);
      expect(find.text('m30'), findsOneWidget, reason: 'lo cargado queda');
      await t.tap(find.text(TextosDelChat.reintentar));
      await t.pumpAndSettle();
      expect(find.text(motivo), findsNothing);
      await hasta(t, find.text('m1'), find.byType(ListView), 400);
      expect(find.text('m1'), findsOneWidget);
    },
  );

  testWidgets('lista: bajar hasta el pie trae 3 páginas por cursor', (t) async {
    api.paginasDeLista
      ..[null] = PaginaDeConversaciones([
        for (var i = 0; i < 8; i++)
          conversacionCon(id: 'a$i', nombre: 'Socio A$i'),
      ], proximoCursor: 'k2')
      ..['k2'] = PaginaDeConversaciones([
        for (var i = 0; i < 8; i++)
          conversacionCon(id: 'b$i', nombre: 'Socio B$i'),
      ], proximoCursor: 'k3')
      ..['k3'] = PaginaDeConversaciones([
        conversacionCon(id: 'c0', nombre: 'Socio C0'),
      ]);
    telefono(t);
    await t.pumpWidget(
      montarChat(
        PantallaDeMensajes(ahora: DateTime.utc(2026, 12, 5, 12)),
        api: api,
      ),
    );
    await t.pumpAndSettle();
    await hasta(t, find.text('Socio C0'), find.byType(CustomScrollView), -400);
    expect(find.text('Socio C0'), findsOneWidget);
    expect(find.byType(FilaDeChat), findsWidgets);
    expect(
      api.llamadas.where((l) => l.startsWith('listarMisConversaciones:')),
      ['listarMisConversaciones:k2', 'listarMisConversaciones:k3'],
    );
  });
}
