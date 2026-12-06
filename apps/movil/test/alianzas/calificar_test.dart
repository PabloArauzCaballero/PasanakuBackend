import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';
import 'doble_de_la_tienda.dart';

/// H1.S5.M5 (efectos) · calificar (CU-141) y sugerir (CU-142) contra el DOBLE del contrato
/// 1.3.0: errores al campo, lo escrito se conserva, doble envío bloqueado y la misma clave de
/// idempotencia al reintentar tras un 5xx.
final _compra = idDe(0x901);

Future<void> _abrirCalificar(
  WidgetTester t,
  DioAdapter adaptador,
  dynamic dio,
) async {
  adaptador.onGet(
    '/publicidad/compras/mias',
    (s) => s.reply(200, {
      'items': [miCompra(1)],
      'proximoCursor': null,
    }),
  );
  await montarTienda(t, dio, inicial: '/alianzas/tienda/mis-compras');
  await asentar(t);
  await t.tap(find.byKey(ValueKey('compra-calificar-$_compra')));
  await asentar(t);
}

Finder _textoDe(String clave) => find.descendant(
  of: find.byKey(ValueKey(clave)),
  matching: find.byType(TextField),
);

void main() {
  testWidgets(
    'inválido: sin estrellas no se manda y cada fila dice qué falta',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      await _abrirCalificar(t, adaptador, dio);
      await t.tap(find.text('Publicar'));
      await asentar(t);
      expect(find.text('Elegí de 1 a 5 estrellas.'), findsNWidgets(2));
      expect(pedidos.where((p) => p.method == 'POST'), isEmpty);
    },
  );

  testWidgets(
    'correcto: manda las dos estrellas y el texto; doble toque = un solo POST',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      await _abrirCalificar(t, adaptador, dio);
      adaptador.onPost(
        '/publicidad/compras/$_compra/resena',
        (s) => s.reply(
          201,
          resenaPublica(),
          delay: const Duration(milliseconds: 500),
        ),
        data: Matchers.any,
      );
      await t.tap(
        find.descendant(
          of: find.byKey(const ValueKey('calificar-producto')),
          matching: find.byTooltip('4 de 5'),
        ),
      );
      await t.tap(
        find.descendant(
          of: find.byKey(const ValueKey('calificar-socio')),
          matching: find.byTooltip('5 de 5'),
        ),
      );
      await t.enterText(_textoDe('calificar-texto'), 'Llegó bien');
      await t.pump();
      expect(find.text('10 de 1000'), findsOneWidget);
      await t.tap(find.text('Publicar'));
      await t.pump();
      await t.tap(find.text('Publicar'), warnIfMissed: false);
      await t.pump(const Duration(seconds: 1));
      await asentar(t);
      final posts = pedidos.where((p) => p.method == 'POST').toList();
      expect(posts, hasLength(1));
      expect(jsonDecode(posts.single.data as String), {
        'estrellasProducto': 4,
        'estrellasSocio': 5,
        'texto': 'Llegó bien',
      });
      expect(posts.single.headers['Idempotency-Key'], isNotEmpty);
      expect(find.text('Tu reseña ya está publicada'), findsOneWidget);
    },
  );

  testWidgets(
    'límite: texto enmascarado por el filtro → se avisa que se taparon datos',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      await _abrirCalificar(t, adaptador, dio);
      adaptador.onPost(
        '/publicidad/compras/$_compra/resena',
        (s) => s.reply(201, resenaPublica(filtrado: true)),
        data: Matchers.any,
      );
      await t.tap(
        find.descendant(
          of: find.byKey(const ValueKey('calificar-producto')),
          matching: find.byTooltip('3 de 5'),
        ),
      );
      await t.tap(
        find.descendant(
          of: find.byKey(const ValueKey('calificar-socio')),
          matching: find.byTooltip('3 de 5'),
        ),
      );
      await t.tap(find.text('Publicar'));
      await asentar(t);
      expect(
        find.text(
          'Tapamos algunos datos o palabras de tu texto antes de publicarlo.',
        ),
        findsOneWidget,
      );
      expect(
        jsonDecode(pedidos.lastWhere((p) => p.method == 'POST').data as String),
        {'estrellasProducto': 3, 'estrellasSocio': 3},
      );
    },
  );

  testWidgets(
    'inválido: 422 AP-CU141-03 va al campo; estrellas y texto quedan',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      await _abrirCalificar(t, adaptador, dio);
      adaptador.onPost(
        '/publicidad/compras/$_compra/resena',
        (s) => s.reply(422, rechazo('AP-CU141-03')),
        data: Matchers.any,
      );
      await t.tap(
        find.descendant(
          of: find.byKey(const ValueKey('calificar-producto')),
          matching: find.byTooltip('2 de 5'),
        ),
      );
      await t.tap(
        find.descendant(
          of: find.byKey(const ValueKey('calificar-socio')),
          matching: find.byTooltip('2 de 5'),
        ),
      );
      await t.enterText(_textoDe('calificar-texto'), 'llamame al 70000000');
      await t.tap(find.text('Publicar'));
      await asentar(t);
      expect(
        find.descendant(
          of: find.byKey(const ValueKey('calificar-texto')),
          matching: find.textContaining('no quedó texto'),
        ),
        findsOneWidget,
      );
      expect(find.text('llamame al 70000000'), findsOneWidget);
      expect(find.byKey(const ValueKey('calificar-error')), findsNothing);
      expect(find.textContaining('texto crudo'), findsNothing);
    },
  );

  testWidgets(
    'inválido: 409 AP-CU141-01 se explica arriba del botón; no se pierde nada',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      await _abrirCalificar(t, adaptador, dio);
      adaptador.onPost(
        '/publicidad/compras/$_compra/resena',
        (s) => s.reply(409, rechazo('AP-CU141-01')),
        data: Matchers.any,
      );
      await t.tap(
        find.descendant(
          of: find.byKey(const ValueKey('calificar-producto')),
          matching: find.byTooltip('5 de 5'),
        ),
      );
      await t.tap(
        find.descendant(
          of: find.byKey(const ValueKey('calificar-socio')),
          matching: find.byTooltip('5 de 5'),
        ),
      );
      await t.enterText(_textoDe('calificar-texto'), 'Excelente');
      await t.tap(find.text('Publicar'));
      await asentar(t);
      expect(
        find.textContaining(
          'se califica cuando el comercio confirma la entrega',
        ),
        findsOneWidget,
      );
      expect(find.text('Excelente'), findsOneWidget);
    },
  );

  testWidgets('inválido: 409 AP-CU141-02 (ya calificada) y 404 se explican', (
    t,
  ) async {
    final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
    await _abrirCalificar(t, adaptador, dio);
    adaptador.onPost(
      '/publicidad/compras/$_compra/resena',
      (s) => s.reply(409, rechazo('AP-CU141-02')),
      data: Matchers.any,
    );
    await t.tap(
      find.descendant(
        of: find.byKey(const ValueKey('calificar-producto')),
        matching: find.byTooltip('5 de 5'),
      ),
    );
    await t.tap(
      find.descendant(
        of: find.byKey(const ValueKey('calificar-socio')),
        matching: find.byTooltip('5 de 5'),
      ),
    );
    await t.tap(find.text('Publicar'));
    await asentar(t);
    expect(
      find.text('Ya calificaste esta compra. Cada compra se califica una vez.'),
      findsOneWidget,
    );
    adaptador.onPost(
      '/publicidad/compras/$_compra/resena',
      (s) => s.reply(404, rechazo('AP-NADA-01')),
      data: Matchers.any,
    );
    await t.tap(find.text('Publicar'));
    await asentar(t);
    expect(find.text('No encontramos lo que buscabas.'), findsOneWidget);
  });

  testWidgets(
    'límite: tras un 503 el reintento usa la MISMA clave de idempotencia',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      await _abrirCalificar(t, adaptador, dio);
      adaptador.onPost(
        '/publicidad/compras/$_compra/resena',
        (s) => s.reply(503, rechazo('AP-INT-503')),
        data: Matchers.any,
      );
      await t.tap(
        find.descendant(
          of: find.byKey(const ValueKey('calificar-producto')),
          matching: find.byTooltip('4 de 5'),
        ),
      );
      await t.tap(
        find.descendant(
          of: find.byKey(const ValueKey('calificar-socio')),
          matching: find.byTooltip('4 de 5'),
        ),
      );
      await t.tap(find.text('Publicar'));
      await asentar(t);
      expect(find.byKey(const ValueKey('calificar-error')), findsOneWidget);
      adaptador.onPost(
        '/publicidad/compras/$_compra/resena',
        (s) => s.reply(201, resenaPublica()),
        data: Matchers.any,
      );
      await t.tap(find.text('Publicar'));
      await asentar(t);
      final claves = [
        for (final p in pedidos.where((p) => p.method == 'POST'))
          p.headers['Idempotency-Key'],
      ];
      expect(claves, hasLength(2));
      expect(claves.first, claves.last);
      expect(find.text('Tu reseña ya está publicada'), findsOneWidget);
    },
  );

  group('sugerir (CU-142)', () {
    Future<void> abrir(
      WidgetTester t,
      DioAdapter adaptador,
      dynamic dio,
    ) async {
      adaptador.onGet(
        '/publicidad/socios/$socioA',
        (s) => s.reply(200, perfil()),
      );
      adaptador.onGet(
        '/publicidad/socios/$socioA/catalogo',
        (s) => s.reply(200, pagina([])),
      );
      adaptador.onGet(
        '/publicidad/compras/mias',
        (s) => s.reply(200, {
          'items': [miCompra(1)],
          'proximoCursor': null,
        }),
      );
      await montarTienda(t, dio, inicial: '/alianzas/tienda/socios/$socioA');
      await asentar(t);
      await t.tap(find.byKey(const ValueKey('socio-sugerir')));
      await asentar(t);
    }

    testWidgets(
      'correcto: tipo, estrellas y texto viajan; confirma a quién le llegó',
      (t) async {
        final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
        await abrir(t, adaptador, dio);
        adaptador.onPost(
          '/publicidad/socios/$socioA/sugerencias',
          (s) => s.reply(201, {
            'sugerenciaId': idDe(0x800),
            'socioId': socioA,
            'autor': 'Persona S.',
            'tipo': 'MEJORA',
            'estrellas': 4,
            'texto': 'Más horarios',
            'textoFiltrado': false,
            'estado': 'RECIBIDA',
            'creadaEn': '2026-12-05T12:00:00Z',
          }),
          data: Matchers.any,
        );
        await t.tap(find.text('Una mejora'));
        await t.tap(
          find.descendant(
            of: find.byKey(const ValueKey('sugerir-estrellas')),
            matching: find.byTooltip('4 de 5'),
          ),
        );
        await t.enterText(_textoDe('sugerir-texto'), 'Más horarios');
        await t.tap(find.text('Enviar sugerencia'));
        await asentar(t);
        expect(
          jsonDecode(
            pedidos.lastWhere((p) => p.method == 'POST').data as String,
          ),
          {'tipo': 'MEJORA', 'estrellas': 4, 'texto': 'Más horarios'},
        );
        expect(
          find.text('Tu sugerencia le llegó a Comercio sintético Uno'),
          findsOneWidget,
        );
      },
    );

    testWidgets('inválido: texto vacío se marca en el campo y no se manda', (
      t,
    ) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      await abrir(t, adaptador, dio);
      await t.tap(
        find.descendant(
          of: find.byKey(const ValueKey('sugerir-estrellas')),
          matching: find.byTooltip('3 de 5'),
        ),
      );
      await t.tap(find.text('Enviar sugerencia'));
      await asentar(t);
      expect(find.text('Contale qué le sugerís.'), findsOneWidget);
      expect(pedidos.where((p) => p.method == 'POST'), isEmpty);
    });

    testWidgets(
      'inválido: 409 AP-CU142-01 se explica; 422 AP-CU142-03 va al campo',
      (t) async {
        final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
        await abrir(t, adaptador, dio);
        adaptador.onPost(
          '/publicidad/socios/$socioA/sugerencias',
          (s) => s.reply(409, rechazo('AP-CU142-01')),
          data: Matchers.any,
        );
        await t.tap(
          find.descendant(
            of: find.byKey(const ValueKey('sugerir-estrellas')),
            matching: find.byTooltip('3 de 5'),
          ),
        );
        await t.enterText(_textoDe('sugerir-texto'), 'Traigan yerba');
        await t.tap(find.text('Enviar sugerencia'));
        await asentar(t);
        expect(
          find.text(
            'Podés sugerirle algo a un comercio después de que te entregue una compra.',
          ),
          findsOneWidget,
        );
        adaptador.onPost(
          '/publicidad/socios/$socioA/sugerencias',
          (s) => s.reply(422, rechazo('AP-CU142-03')),
          data: Matchers.any,
        );
        await t.tap(find.text('Enviar sugerencia'));
        await asentar(t);
        expect(
          find.descendant(
            of: find.byKey(const ValueKey('sugerir-texto')),
            matching: find.textContaining('no quedó texto'),
          ),
          findsOneWidget,
        );
        expect(find.text('Traigan yerba'), findsOneWidget);
      },
    );
  });
}
