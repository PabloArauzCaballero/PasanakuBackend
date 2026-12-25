import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/pantallas/pasanaku/abrir_mi_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_del_grupo.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

const _nombre = 'Pasanaku de la oficina';

/// H5.S2.M3: el nombre de la tarjeta del grupo vuela hasta el título del detalle.
void main() {
  test('límite: la etiqueta del hero sale del id del grupo, no del nombre', () {
    expect(etiquetaDeHeroeDelGrupo('g1'), 'grupo-g1');
    expect(etiquetaDeHeroeDelGrupo('g1'), isNot(etiquetaDeHeroeDelGrupo('g2')));
    // Dos grupos con el mismo nombre no comparten etiqueta.
    expect(
      etiquetaDeHeroeDelGrupo('a'),
      isNot(equals(etiquetaDeHeroeDelGrupo('b'))),
    );
  });

  testWidgets('correcto: abrir el grupo desde la tarjeta hace volar el nombre', (
    t,
  ) async {
    t.view.physicalSize = const Size(412, 915);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    adaptador.onGet(
      '/grupos/participaciones',
      (s) => s.reply(200, [
        {
          'grupoId': 'c6900000-0000-4000-8000-000000000001',
          'participanteId': 'c6900000-0000-4000-8000-000000000101',
          'estado': 'ACTIVO',
          'nombreDelGrupo': _nombre,
          'montoAporte': '500.00',
          'moneda': 'BOB',
          'esOrganizador': false,
        },
      ]),
    );
    final router = crearEnrutador(
      inicial: '/pasanaku/mi-estado',
      sesion: await sesionActivaDePrueba(),
    );
    await t.pumpWidget(
      ProviderScope(
        retry: (n, e) => null,
        overrides: [
          almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
          dioProvider.overrideWithValue(dio),
        ],
        child: MaterialApp.router(
          theme: temaDesde(Tokens.claro, Brightness.light),
          routerConfig: router,
        ),
      ),
    );
    await asentar(t);
    expect(find.text(_nombre), findsOneWidget);

    await t.tap(find.text(_nombre));
    await t.pump();
    await t.pump(const Duration(milliseconds: 120));
    // A mitad de la transición hay un Text del nombre con la letra a medio camino entre el
    // tamaño de la tarjeta y el del título: es el que vuela. Sin hero no existiría.
    final chico = Tipo.titulo3.fontSize!;
    final grande = Tipo.tituloPantalla.fontSize!;
    final enVuelo = t
        .widgetList<Text>(find.text(_nombre))
        .where(
          (x) => x.style!.fontSize! > chico && x.style!.fontSize! < grande,
        );
    expect(enVuelo, hasLength(1));
    await asentar(t);
    expect(find.byType(PantallaDelGrupo), findsOneWidget);
    expect(find.text(_nombre), findsWidgets);
  });
}
