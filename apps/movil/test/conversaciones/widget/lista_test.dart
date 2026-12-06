import 'dart:async';

import 'package:aportaya_movil/pantallas/conversaciones/dominio/api_de_conversaciones.dart';
import 'package:aportaya_movil/pantallas/conversaciones/pantalla_de_mensajes.dart';
import 'package:aportaya_movil/pantallas/conversaciones/textos.dart';
import 'package:aportaya_diseno/organismos/chat/fila_de_chat.dart';
import 'package:flutter_test/flutter_test.dart';

import '../apoyo/api_falsa.dart';
import '../apoyo/montar.dart';

/// «Mensajes» contra el doble del REST: los cuatro estados (regla 95.2).
void main() {
  late ApiFalsa api;
  setUp(() => api = ApiFalsa());

  Future<void> montar(WidgetTester t) async {
    telefono(t);
    await t.pumpWidget(
      montarChat(
        PantallaDeMensajes(ahora: DateTime.utc(2026, 12, 5, 12)),
        api: api,
      ),
    );
  }

  testWidgets('con datos: filas del contrato y tocar navega al hilo', (
    t,
  ) async {
    await montar(t);
    await t.pumpAndSettle();
    expect(find.byType(FilaDeChat), findsWidgets);
    await t.tap(find.byType(FilaDeChat).first);
    await t.pumpAndSettle();
    expect(find.textContaining('destino:/conversaciones/'), findsOneWidget);
  });

  testWidgets('cargando: se anuncia mientras no llega la lista', (t) async {
    final espera = Completer<void>();
    api.antesDeResponder = espera.future;
    await montar(t);
    await t.pump();
    expect(find.bySemanticsLabel(TextosDelChat.cargando), findsOneWidget);
    espera.complete();
    await t.pumpAndSettle();
  });

  testWidgets('vacío: orienta y ofrece ir a la tienda', (t) async {
    api.lista = const PaginaDeConversaciones([]);
    await montar(t);
    await t.pumpAndSettle();
    expect(find.text(TextosDelChat.tituloVacio), findsOneWidget);
    expect(find.text(TextosDelChat.irATienda), findsOneWidget);
  });

  testWidgets('error: mensaje accionable, nunca el texto del servidor', (
    t,
  ) async {
    api.falloGeneral = FalloDelChat.desde(estado: 503, trazaId: 'traza-1');
    await montar(t);
    await t.pumpAndSettle();
    expect(
      find.text(mensajeDelFallo(MotivoDelFallo.servicioNoDisponible)),
      findsOneWidget,
    );
    expect(find.textContaining('traza-1'), findsOneWidget);
    api.falloGeneral = null;
    await t.tap(find.text('Volver a intentar'));
    await t.pumpAndSettle();
    expect(find.byType(FilaDeChat), findsWidgets);
  });
}
