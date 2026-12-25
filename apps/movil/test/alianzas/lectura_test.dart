import 'package:aportaya_movil/pantallas/alianzas/dominio/compra.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/cu167_codigo_de_entrega.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/filtros_de_la_tienda.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/lectura_de_la_tienda.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/oferta.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/sucursal.dart';
import 'package:aportaya_movil/pantallas/alianzas/textos_de_la_tienda.dart';
import 'package:aportaya_movil/pantallas/alianzas/textos_de_retiro.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/coordenada.dart';
import 'package:flutter_test/flutter_test.dart';

import 'doble_de_la_tienda.dart';

/// Lo que publicidad 3.0.0 suma al contrato, leído en tres niveles (regla 65): correcto, límite
/// (ausente, vacío) e inválido (fuera de forma: se descarta, no se completa).
void main() {
  group('fotos', () {
    test('correcto: la portada primera, sin repetir; ruta propia y https', () {
      expect(
        fotosDesde({
          'imagenUrl': '/api/v1/publicidad/imagenes/a?v=1',
          'fotos': [
            {'url': '/api/v1/publicidad/imagenes/a?v=1'},
            {'url': 'https://imagenes.ejemplo.invalid/b.png'},
          ],
        }),
        [
          '/api/v1/publicidad/imagenes/a?v=1',
          'https://imagenes.ejemplo.invalid/b.png',
        ],
      );
    });
    test('límite: en un listado viene solo imagenUrl; sin nada, vacía', () {
      expect(fotosDesde({'imagenUrl': '/a'}), ['/a']);
      expect(fotosDesde({}), isEmpty);
      expect(fotosDesde({'fotos': <Object?>[]}), isEmpty);
    });
    test(
      'inválido: http, otro sitio sin esquema, file y basura no se piden',
      () {
        for (final malo in [
          'http://a.invalid/x.png',
          '//otro.invalid/x.png',
          'file:///etc/x',
          'x.png',
          '',
          7,
          null,
        ]) {
          expect(direccionDeImagen(malo), isNull, reason: '$malo');
        }
      },
    );
  });

  group('sucursal', () {
    test('correcto: punto a 5 decimales sin pasar por double, y horario', () {
      final s = sucursalDesde(sucursal(1))!;
      expect(s.punto, Coordenada.desdeTexto('-16.49551', '-68.13362'));
      expect(s.horario, hasLength(6));
      expect(
        TextosDeRetiro.direccion(s),
        'Calle Sintética 1 · Frente a la plaza de ejemplo · La Paz',
      );
    });
    test('límite: horario vacío = a consultar, no «cerrado»', () {
      final s = sucursalDesde(sucursal(1, horario: []))!;
      expect(atiendeAhora(s, DateTime.now()), isNull);
      expect(TextosDeRetiro.horarios(s), ['Horario a consultar']);
    });
    test(
      'inválido: punto imposible queda sin mapa; sin dirección no es una sucursal',
      () {
        expect(
          sucursalDesde(sucursal(1, latitud: '-96.000000'))!.punto,
          isNull,
        );
        expect(sucursalDesde({...sucursal(1), 'direccion': ' '}), isNull);
        expect(sucursalesDesde('x'), isEmpty);
        final roto = sucursalDesde(
          sucursal(
            1,
            horario: [
              {'dia': 8, 'abre': '09:00', 'cierra': '18:00'},
              {'dia': 1, 'abre': '9', 'cierra': '18:00'},
              {'dia': 1, 'abre': '09:00', 'cierra': '25:00'},
            ],
          ),
        )!;
        expect(roto.horario, isEmpty);
      },
    );
  });

  group('atiende ahora (hora de Bolivia, UTC−4)', () {
    final s = sucursalDesde(sucursal(1))!;
    // 2026-12-25 es viernes; 09:00 en La Paz son las 13:00 UTC.
    DateTime utc(int d, int h, int m) => DateTime.utc(2026, 12, d, h, m);
    test('correcto: abierto dice hasta qué hora', () {
      expect(atiendeAhora(s, utc(25, 15, 0)), (abierta: true, hasta: '18:30'));
      expect(
        TextosDeRetiro.ahora(s, utc(25, 15, 0))!.texto,
        'Abierto · cierra a las 18:30',
      );
    });
    test('límite: abre a las 09:00 en punto y a las 18:30 ya cerró', () {
      expect(atiendeAhora(s, utc(25, 12, 59))!.abierta, isFalse);
      expect(atiendeAhora(s, utc(25, 13, 0))!.abierta, isTrue);
      expect(atiendeAhora(s, utc(25, 22, 29))!.abierta, isTrue);
      expect(atiendeAhora(s, utc(25, 22, 30))!.abierta, isFalse);
    });
    test(
      'límite: el día es el de Bolivia, no el UTC; «24:00» es el fin del día',
      () {
        final noche = sucursalDesde(
          sucursal(
            1,
            horario: [
              {'dia': 5, 'abre': '20:00', 'cierra': '24:00'},
            ],
          ),
        )!;
        // Sábado 03:59 UTC = viernes 23:59 en La Paz.
        expect(atiendeAhora(noche, utc(26, 3, 59))!.abierta, isTrue);
        expect(atiendeAhora(noche, utc(26, 4, 0))!.abierta, isFalse);
      },
    );
    test(
      'los días seguidos iguales se juntan; dos tramos van en un renglón',
      () {
        expect(TextosDeRetiro.horarios(s), [
          'Lun a Vie: 09:00 a 18:30',
          'Sáb: 09:00 a 13:00',
        ]);
        final partido = sucursalDesde(
          sucursal(
            1,
            horario: [
              for (final d in [1, 2, 7]) ...[
                {'dia': d, 'abre': '08:00', 'cierra': '12:00'},
                {'dia': d, 'abre': '15:00', 'cierra': '19:00'},
              ],
            ],
          ),
        )!;
        expect(TextosDeRetiro.horarios(partido), [
          'Lun a Mar: 08:00 a 12:00 y 15:00 a 19:00',
          'Dom: 08:00 a 12:00 y 15:00 a 19:00',
        ]);
      },
    );
  });

  group('zona de búsqueda: la posición exacta no viaja', () {
    ZonaDeBusqueda zona(String lat, String lon) =>
        ZonaDeBusqueda.cercaDe(Coordenada.desdeTexto(lat, lon)!, radioKm: 5);
    test('correcto: dos decimales, redondeados', () {
      final z = zona('-16.49551', '-68.13362');
      expect((z.latitud, z.longitud), ('-16.50', '-68.13'));
    });
    test('límite: acarreo, cero sin signo y los bordes del mundo', () {
      expect(zona('-16.99999', '0.00499').latitud, '-17.00');
      expect(zona('-0.00499', '0.00500').latitud, '0.00');
      expect(zona('0.00000', '0.00500').longitud, '0.01');
      final borde = zona('90.00000', '-180.00000');
      expect((borde.latitud, borde.longitud), ('90.00', '-180.00'));
      expect(borde.punto.latitud, '90.00000');
    });
    test('«más cerca» solo vale con zona: al quitarla vuelve a recientes', () {
      final f = FiltrosDeLaTienda(
        zona: zona('-16.5', '-68.1'),
        orden: OrdenDeLaTienda.cercania,
      );
      expect(f.orden, OrdenDeLaTienda.cercania);
      expect(f.hayAlguno, isTrue);
      final sin = f.con(zona: () => null);
      expect(sin.orden, OrdenDeLaTienda.recientes);
      expect(sin, const FiltrosDeLaTienda());
      expect(sin.hayAlguno, isFalse);
    });
  });

  test('cercanía: en km del contrato; sin forma, no se muestra', () {
    expect(TextosDeLaTienda.cerca(1, 'La Paz'), 'a 1 km o menos · La Paz');
    expect(TextosDeLaTienda.cerca(12, 'El Alto'), 'a 12 km · El Alto');
    expect(cercaniaDesde(cercania(3))!.km, 3);
    expect(cercaniaDesde(null), isNull);
    expect(cercaniaDesde({...cercania(3), 'distanciaKm': 0}), isNull);
    expect(cercaniaDesde({...cercania(3), 'distanciaKm': 2.5}), isNull);
  });

  test('un precio fuera del contrato no se dibuja: lanza', () {
    for (final malo in ['85', '85.0', '-85.00', '1,250.00']) {
      expect(
        () => Oferta.desde(publicacion(1, monto: malo)),
        throwsFormatException,
        reason: malo,
      );
    }
  });

  group('compra', () {
    test('correcto: vencimiento, sucursal y si se puede retirar', () {
      final c = Compra.desde(
        miCompra(
          1,
          estado: 'RETENIDA',
          puedeRetirar: true,
          venceEn: '2027-01-01T15:00:00Z',
          sucursal: sucursal(1),
        ),
      );
      expect(c.puedeRetirar, isTrue);
      expect(c.cancelable, isTrue);
      expect(c.sucursal!.nombre, 'Sucursal Centro');
      expect(c.venceEn, DateTime.utc(2027, 1, 1, 15));
    });
    test('límite: un servidor 2.0.0 no manda nada de esto', () {
      final c = Compra.desde(miCompra(1, estado: 'RETENIDA'));
      expect(c.puedeRetirar, isFalse);
      expect(c.sucursal, isNull);
      expect(c.venceEn, isNull);
    });
    test('solo una RETENIDA se cancela', () {
      for (final e in [
        'PENDIENTE_RETENCION',
        'RECHAZADA',
        'ENTREGA_CONFIRMADA',
        'PAGADA',
        'LIBERADA',
        'PAGO_FALLIDO',
      ]) {
        expect(
          Compra.desde(miCompra(1, estado: e)).cancelable,
          isFalse,
          reason: e,
        );
      }
    });
  });

  group('código de entrega', () {
    final vence = DateTime.utc(2026, 12, 25, 15);
    test('correcto: en dos grupos; nunca se escribe en un registro', () {
      final c = CodigoDeEntrega.desde(codigoDeEntrega(vence: vence));
      expect(c.enGrupos, '4820 1937');
      expect('$c', isNot(contains('4820')));
    });
    test('inválido: ni siete dígitos ni letras', () {
      for (final malo in ['1234567', 'abcdefgh', '123456789']) {
        expect(
          () => CodigoDeEntrega.desde(
            codigoDeEntrega(vence: vence, codigo: malo),
          ),
          throwsFormatException,
          reason: malo,
        );
      }
    });
  });
}
