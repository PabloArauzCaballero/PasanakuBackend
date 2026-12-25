import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moviles/refresco_de_marca.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/compra.dart';
import 'dominio/mis_compras.dart';
import 'fila_de_mi_compra.dart';
import 'hoja_de_calificar.dart';
import 'pie_del_catalogo.dart';
import 'rutas_de_la_tienda.dart';
import 'textos_de_mis_compras.dart';

/// «Mis compras» (H1.S5.M5, `GET /publicidad/compras/mias`): las de la persona, de la más nueva
/// a la más vieja, en una lista perezosa y paginada. Tocar una abre su seguimiento; «Calificar»
/// está a mano en las entregadas sin reseña. Cuatro estados: cargando, con compras, vacío que
/// lleva a la tienda y error con reintento.
class PantallaMisCompras extends ConsumerWidget {
  const PantallaMisCompras({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final compras = ref.watch(misComprasProvider);
    Widget bloque() => SliverToBoxAdapter(
      child: EstadoDePantalla<EstadoDeMisCompras>(
        valor: compras,
        etiquetaDeCarga: TextosDeMisCompras.cargando,
        esqueleto: const Esqueleto(filas: 4, alto: Espacio.s7),
        reintentar: () => ref.invalidate(misComprasProvider),
        vacio: (d) => d.items.isEmpty,
        tituloVacio: TextosDeMisCompras.vacioTitulo,
        mensajeVacio: TextosDeMisCompras.vacioDetalle,
        iconoVacio: IconosDeMarca.tienda,
        accionVacio: Boton(
          key: const ValueKey('mis-compras-ir-a-la-tienda'),
          texto: TextosDeMisCompras.irALaTienda,
          onPressed: () => context.go(rutaDeLaTienda),
        ),
        exito: (_) => const SizedBox.shrink(),
      ),
    );
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDeMisCompras.titulo,
        cuerpo: CustomScrollView(
          physics: const AlwaysScrollableScrollPhysics(
            parent: BouncingScrollPhysics(),
          ),
          slivers: [
            RefrescoDeMarca(
              alRefrescar: () => ref.refresh(misComprasProvider.future),
            ),
            SliverPadding(
              padding: const EdgeInsets.all(Espacio.s4),
              sliver: compras.when(
                skipLoadingOnRefresh: true,
                loading: bloque,
                error: (_, _) => bloque(),
                data: (d) => d.items.isEmpty ? bloque() : _Lista(estado: d),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _Lista extends ConsumerWidget {
  const _Lista({required this.estado});
  final EstadoDeMisCompras estado;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final items = estado.items;
    return SliverList.separated(
      itemCount: items.length + (estado.proximoCursor == null ? 0 : 1),
      separatorBuilder: (_, _) => Divider(height: Borde.fino, color: t.border),
      itemBuilder: (context, i) => i == items.length
          ? PieDelCatalogo(
              // Cada página, un pie nuevo: aunque no haya sumado ninguna, sigue pidiendo.
              key: ValueKey(estado.proximoCursor),
              cargando: TextosDeMisCompras.cargandoMas,
              textoDeFallo: TextosDeMisCompras.verMasFallo,
              cargarMas: ref.read(misComprasProvider.notifier).cargarMas,
            )
          : _Compra(items[i]),
    );
  }
}

class _Compra extends StatelessWidget {
  const _Compra(this.compra);
  final Compra compra;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final c = compra;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        FilaDeMiCompra(
          compra: c,
          alTocar: () => context.push(rutaDeMiCompra(c.id)),
        ),
        if (c.calificable)
          Padding(
            padding: const EdgeInsets.only(bottom: Espacio.s3),
            child: Align(
              alignment: Alignment.centerLeft,
              child: Boton(
                key: ValueKey('compra-calificar-${c.id}'),
                texto: TextosDeMisCompras.calificar,
                icono: IconosDeMarca.estrella,
                variante: BotonVariante.secundario,
                onPressed: () => HojaDeCalificar.mostrar(context, c.base),
              ),
            ),
          )
        else if (c.base.resenaId != null)
          Padding(
            padding: const EdgeInsets.only(bottom: Espacio.s3),
            child: Text(
              TextosDeMisCompras.yaCalificaste,
              style: Tipo.cuerpoChico.copyWith(color: t.text2),
            ),
          ),
      ],
    );
  }
}
