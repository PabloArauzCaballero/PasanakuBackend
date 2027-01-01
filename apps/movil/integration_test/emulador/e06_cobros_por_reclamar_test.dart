// Fila: novena-dinero H1.S1.M23 («captura en un equipo»). El estado vacío es el del servicio real de la pila; cargando,
// error y datos salen de un DOBLE declarado (regla 65): un cobro anulado real pide dos operadores y un interruptor apagado.

import 'dart:async';

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cu245_cobros_por_reclamar.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_de_cobros_por_reclamar.dart';
import 'package:aportaya_movil/pantallas/billetera/textos_de_cobros.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../telefono/_telefono.dart';
import '_emulador.dart';

CobroPorReclamar _cobro(String id, {String? estado, bool negocio = false}) =>
    CobroPorReclamar(
      reversoId: id,
      monto: '30.00',
      moneda: 'BOB',
      fechaLimite: DateTime.now().add(const Duration(days: 3)),
      estado: estado,
      delNegocio: negocio,
    );

void main() {
  recorrido('mis cobros por reclamar', ['emulador/cobros-por-reclamar'], (
    t,
    filas,
  ) async {
    final f = filas.first;
    await entrar(t);
    irA(t, '/billetera/cobros-por-reclamar');
    await esperar(t, find.text(TextosDeCobros.vacioTitulo));
    await dejarPintar(t);
    f.paso('vacio-servicio-real', detalle: textosVisibles().join(' / '));
    await f.captura(t, 'vacio-real');

    final enviados = <String>[];
    for (final (tema, tokens, brillo) in [
      ('claro', Tokens.claro, Brightness.light),
      ('oscuro', Tokens.oscuro, Brightness.dark),
    ]) {
      for (final (estado, leer)
          in <(String, Future<List<CobroPorReclamar>> Function())>[
            ('cargando', () => Completer<List<CobroPorReclamar>>().future),
            ('error', () async => throw Exception('doble sin red')),
            (
              'datos',
              () async => [
                _cobro('r1'),
                _cobro('r2', estado: 'ABIERTO', negocio: true),
              ],
            ),
          ]) {
        await t.pumpWidget(const SizedBox.shrink());
        await t.pumpWidget(
          ProviderScope(
            retry: (_, _) => null,
            overrides: [
              cobrosPorReclamarProvider.overrideWith((ref) => leer()),
              presentarReclamoProvider.overrideWithValue(
                (_, motivo) async => enviados.add(motivo),
              ),
            ],
            child: MaterialApp(
              debugShowCheckedModeBanner: false,
              theme: temaDesde(tokens, brillo),
              home: const PantallaDeCobrosPorReclamar(),
            ),
          ),
        );
        await dejarPintar(t, segundos: 2);
        f.paso('$estado-$tema-doble', detalle: textosVisibles().join(' / '));
        await f.captura(t, '$estado-$tema');
      }
    }

    const motivo = 'No reconozco ese cobro, esa plata era mía';
    await t.enterText(find.byType(TextField), motivo);
    await tocar(t, find.text(TextosDeCobros.reclamar));
    await dejarPintar(t);
    expect(enviados, [motivo]);
    f.paso('reclamo-doble', detalle: textosVisibles().join(' / '));
    await f.captura(t, 'reclamo-presentado');
  });
}
