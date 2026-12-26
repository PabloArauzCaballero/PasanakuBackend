import 'dart:io';

import 'package:aportaya_movil/navegacion/enlaces_profundos.dart';
import 'package:aportaya_movil/navegacion/ruta_del_aviso.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/pantallas/alianzas/rutas.dart';
import 'package:aportaya_movil/pantallas/billetera/rutas.dart';
import 'package:aportaya_movil/pantallas/identidad/rutas.dart';
import 'package:aportaya_movil/pantallas/notificaciones/rutas.dart';
import 'package:aportaya_movil/pantallas/pasanaku/rutas.dart';
import 'package:aportaya_movil/pantallas/soporte/rutas.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';

/// HUECO-001 (F3.L6.M19): el mapa de enlaces se escribía a mano y nadie lo cotejaba con
/// el árbol de rutas, así que `aportaya://aporte` llevaba a una ruta que no existía. Esta
/// prueba resuelve cada destino contra las mismas listas que monta `crearEnrutador`.
List<String> _patrones(List<RouteBase> rutas, [String padre = '']) => [
  for (final r in rutas)
    if (r is GoRoute) ...[
      _completa(padre, r.path),
      ..._patrones(r.routes, _completa(padre, r.path)),
    ] else
      ..._patrones(r.routes, padre),
];

/// Una ruta hija se escribe sin la barra y cuelga de su padre.
String _completa(String padre, String ruta) =>
    ruta.startsWith('/') ? ruta : '$padre/$ruta';

final _arbol = _patrones([
  ...rutasBilletera,
  ...rutasPasanaku,
  ...rutasIdentidad,
  ...rutasSoporte,
  ...rutasDeEntrada,
  ...rutasDeInvitacion,
  ...rutasAlianzas,
  ...rutasNotificaciones,
]);

bool _existe(String ruta) => _arbol.any(
  (p) =>
      RegExp('^${p.replaceAll(RegExp(r':[^/]+'), '[^/]+')}\$').hasMatch(ruta),
);

/// Las rutas que hay en un archivo de otro lado del repositorio, leídas de su fuente.
Set<String> _rutasEn(String archivo, RegExp patron) => {
  for (final m in patron.allMatches(File('../../$archivo').readAsStringSync()))
    m.group(1)!,
};

void main() {
  group('un aviso no puede apuntar a una pantalla que la app no conoce', () {
    final delServidor = _rutasEn(
      'servicios/notificaciones/src/main/java/bo/aportaya/notificaciones/dominio/AvisoEnPantallaBloqueada.java',
      RegExp(r'static final String \w+ = "(/[^"]+)"'),
    );
    final delBackoffice = _rutasEn(
      'apps/backoffice/src/app/rutas/publicidad/avisos/textos-de-avisos.ts',
      RegExp(r"\{ valor: '(/[^']+)'"),
    );

    late GoRouter enrutador;
    setUpAll(() async {
      TestWidgetsFlutterBinding.ensureInitialized();
      enrutador = crearEnrutador(sesion: await sesionAnonimaDePrueba());
    });
    tearDownAll(() => enrutador.dispose());

    test('hay destinos que mirar', () {
      expect(delServidor, contains('/alianzas/tienda/mis-compras'));
      expect(delBackoffice, isNotEmpty);
      expect(delServidor, containsAll(delBackoffice));
    });

    for (final ruta in {...delServidor, ...destinosDeAvisos}) {
      test('$ruta existe en la app y el aviso la abre', () {
        // El enrutador de verdad, con las pestañas que arma el shell.
        expect(
          _patrones(enrutador.configuration.routes).where((p) => p == ruta),
          hasLength(1),
          reason: 'no hay pantalla en $ruta',
        );
        expect(rutaDelAviso(ruta), ruta, reason: 'la app lo descarta');
      });
    }
  });

  test(
    'cada destino de enlace existe en el árbol de rutas, o es prefijo de una con parámetro',
    () {
      for (final base in rutasBaseDeEnlaces) {
        expect(
          _existe(base) || _existe('$base/x'),
          isTrue,
          reason: '$base no es una ruta de la app',
        );
      }
    },
  );

  test(
    'correcto: aportaya://aporte abre la pantalla donde se ve y se paga la cuota',
    () {
      final destino = rutaInternaDesde(Uri.parse('aportaya://aporte'))!;
      expect(_existe(destino), isTrue, reason: destino);
      expect(rutaDelAviso('aportaya://aporte'), destino);
    },
  );

  test(
    'límite: un segmento de más en aportaya://aporte no inventa una ruta',
    () {
      final destino = rutaInternaDesde(Uri.parse('aportaya://aporte/123'));
      expect(destino == null || _existe(destino), isTrue, reason: '$destino');
    },
  );

  test('inválido: un host desconocido no se traduce', () {
    expect(rutaInternaDesde(Uri.parse('aportaya://otra-cosa')), isNull);
  });
}
