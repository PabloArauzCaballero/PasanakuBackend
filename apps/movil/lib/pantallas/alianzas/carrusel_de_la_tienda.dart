import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/moleculas/carrusel_de_categorias.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/catalogo_de_aliados.dart';
import 'dominio/filtros_de_la_tienda.dart';
import 'textos_de_filtros.dart';

/// El carrusel de categorías conectado (contenedor): pide las categorías y cambia el filtro.
///
/// Sus estados no tapan la tienda: cargando = un esqueleto del alto del carrusel; vacío =
/// no se dibuja (sin categorías se busca igual); error = una línea con «Probar de nuevo».
class CarruselDeLaTienda extends ConsumerWidget {
  const CarruselDeLaTienda({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final categorias = ref.watch(categoriasDeLaTiendaProvider);
    final elegida = ref.watch(
      filtrosDeLaTiendaProvider.select((f) => f.categoria),
    );
    return categorias.when(
      skipLoadingOnRefresh: true,
      loading: () => Semantics(
        label: TextosDeFiltros.categorias,
        child: const Padding(
          padding: EdgeInsets.symmetric(horizontal: Espacio.s4),
          child: Esqueleto(filas: 1, alto: Espacio.s7 * 2),
        ),
      ),
      error: (_, _) => Padding(
        padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
        child: Row(
          children: [
            Expanded(
              child: Text(
                TextosDeFiltros.categoriasFallo,
                style: Tipo.cuerpoChico.copyWith(color: t.text2),
              ),
            ),
            Boton(
              key: const ValueKey('tienda-categorias-reintentar'),
              texto: TextosDeFiltros.reintentar,
              variante: BotonVariante.enlace,
              onPressed: () => ref.invalidate(categoriasDeLaTiendaProvider),
            ),
          ],
        ),
      ),
      data: (lista) => CarruselDeCategorias(
        etiqueta: TextosDeFiltros.categorias,
        categorias: [
          for (final c in lista)
            (codigo: c.codigo, nombre: c.nombre, iconoClave: c.iconoClave),
        ],
        seleccionada: elegida,
        onSeleccionar: (codigo) {
          final filtros = ref.read(filtrosDeLaTiendaProvider.notifier);
          filtros.poner(
            ref.read(filtrosDeLaTiendaProvider).con(categoria: () => codigo),
          );
        },
      ),
    );
  }
}
