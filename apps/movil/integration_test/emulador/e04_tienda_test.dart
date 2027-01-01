// Filas: t2-integracion H3.S5.M10 (Tienda: lista con una y sin ofertas, ficha del negocio, calificar sin comprar).
// Contra `publicidad` de la pila local y el socio SINTÉTICO de la semilla de dev.

import 'package:aportaya_movil/pantallas/alianzas/rutas_de_la_tienda.dart';
import 'package:aportaya_movil/pantallas/alianzas/tarjeta_de_publicacion.dart';
import 'package:aportaya_movil/pantallas/alianzas/textos_de_filtros.dart';
import 'package:aportaya_movil/pantallas/alianzas/textos_de_mis_compras.dart';
import 'package:aportaya_movil/pantallas/alianzas/textos_del_socio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../telefono/_telefono.dart';
import '_emulador.dart';

const _socio = '5a5d0000-0000-4000-8000-0000000000a1';

void main() {
  recorrido(
    'tienda y ficha del negocio',
    ['emulador/tienda-lista', 'emulador/negocio', 'emulador/calificar'],
    (t, filas) async {
      final [lista, negocio, calificar] = filas;
      final oferta = find.byType(TarjetaDePublicacion);
      await entrar(t);

      irA(t, rutaDeLaTienda);
      await esperar(t, oferta, segundos: 60);
      await dejarPintar(t);
      lista.paso(
        'con-ofertas',
        detalle: 'tarjetas=${oferta.evaluate().length}',
      );
      await lista.captura(t, 'con-ofertas');

      await t.enterText(find.byType(EditableText).first, 'zzzzzz');
      await esperar(t, find.text(TextosDeFiltros.sinResultadosTitulo));
      await dejarPintar(t);
      expect(oferta, findsNothing);
      lista.paso('sin-resultados', detalle: textosVisibles().join(' / '));
      await lista.captura(t, 'sin-resultados');

      irA(t, '$rutaDeLaTienda/socios/$_socio');
      await esperar(t, find.textContaining('Socio de demostración'));
      await dejarPintar(t);
      negocio.paso('ficha', detalle: textosVisibles().join(' / '));
      await negocio.captura(t, 'ficha');
      expect(find.text(TextosDeMisCompras.calificar), findsNothing);

      irA(t, '$rutaDeLaTienda/socios/00000000-0000-4000-8000-000000000000');
      await esperar(t, find.text(TextosDelSocio.noEstaTitulo));
      await dejarPintar(t);
      negocio.paso('no-existe', detalle: textosVisibles().join(' / '));
      await negocio.captura(t, 'no-existe');

      irA(t, '$rutaDeLaTienda/mis-compras');
      await dejarPintar(t, segundos: 6);
      expect(find.text(TextosDeMisCompras.calificar), findsNothing);
      calificar.paso('sin-compras', detalle: textosVisibles().join(' / '));
      await calificar.captura(t, 'sin-compras');
    },
  );
}
