import 'package:aportaya_movil/pantallas/conversaciones/dominio/cola_de_envio.dart';
import 'package:flutter_test/flutter_test.dart';

import '../apoyo/api_falsa.dart';

/// Cola de envío contra el doble del REST (regla 65).
void main() {
  late ApiFalsa api;
  late List<Duration> esperas;
  late int generados;

  ColaDeEnvio cola() => ColaDeEnvio(
    conversacionId: 'c1',
    api: api,
    generarId: () => 'id-${++generados}',
    esperar: (d) async => esperas.add(d),
  );

  setUp(() {
    api = ApiFalsa();
    esperas = [];
    generados = 0;
  });

  group('correcto', () {
    test('envía con un idCliente generado antes y confirma', () async {
      final c = cola();
      final confirmado = c.confirmados.first;
      await c.enviar(tipo: TipoMensaje.texto, texto: 'hola');
      expect(api.enviados.single.idCliente, 'id-1');
      expect((await confirmado).idCliente, 'id-1');
      expect(c.pendientes, isEmpty);
    });

    test('el UUID generado es v4', () {
      expect(
        uuidV4(),
        matches(
          RegExp(
            r'^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$',
          ),
        ),
      );
    });
  });

  group('límite', () {
    test('dos reintentos automáticos usan el mismo idCliente', () async {
      api.respuestasDeEnvio
        ..add(FalloDelChat.desde())
        ..add(FalloDelChat.desde(estado: 503))
        ..add(null);
      final c = cola();
      await c.enviar(tipo: TipoMensaje.texto, texto: 'hola');
      expect(api.enviados.map((e) => e.idCliente), ['id-1', 'id-1', 'id-1']);
      expect(generados, 1);
      expect(c.pendientes, isEmpty);
    });

    test('429 espera lo que dice Retry-After', () async {
      api.respuestasDeEnvio
        ..add(
          FalloDelChat.desde(
            estado: 429,
            codigo: 'AP-CU152-05',
            reintentarEn: const Duration(seconds: 7),
          ),
        )
        ..add(null);
      await cola().enviar(tipo: TipoMensaje.texto, texto: 'hola');
      expect(esperas, [const Duration(seconds: 7)]);
    });

    test(
      'red caída tres veces → fallido; reintento manual, mismo id',
      () async {
        api.respuestasDeEnvio.addAll([
          FalloDelChat.desde(),
          FalloDelChat.desde(),
          FalloDelChat.desde(),
        ]);
        final c = cola();
        await c.enviar(tipo: TipoMensaje.texto, texto: 'hola');
        expect(c.pendientes.single.fallido, isTrue);
        expect(c.pendientes.single.entrada.texto, 'hola');
        await c.reintentar('id-1');
        expect(api.enviados.map((e) => e.idCliente).toSet(), {'id-1'});
        expect(c.pendientes, isEmpty);
      },
    );
  });

  group('inválido', () {
    test('422 no se reintenta solo y el texto queda', () async {
      api.respuestasDeEnvio.add(
        FalloDelChat.desde(estado: 422, codigo: 'AP-CU152-02'),
      );
      final c = cola();
      await c.enviar(tipo: TipoMensaje.texto, texto: 'lo que escribí');
      expect(api.enviados, hasLength(1));
      final p = c.pendientes.single;
      expect(p.fallo!.motivo, MotivoDelFallo.contenidoIncoherente);
      expect(c.recuperar('id-1')!.texto, 'lo que escribí');
      expect(c.pendientes, isEmpty);
    });

    test('409 bloqueada → fallido con motivo, sin esperar', () async {
      api.respuestasDeEnvio.add(
        FalloDelChat.desde(estado: 409, codigo: 'AP-CU152-01'),
      );
      final c = cola();
      await c.enviar(tipo: TipoMensaje.texto, texto: 'hola');
      expect(c.pendientes.single.fallo!.motivo, MotivoDelFallo.bloqueada);
      expect(esperas, isEmpty);
    });

    test('reintentar un id desconocido no hace nada', () async {
      await cola().reintentar('no-existe');
      expect(api.enviados, isEmpty);
    });
  });
}
