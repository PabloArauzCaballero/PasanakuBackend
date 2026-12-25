import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moviles/refresco_de_marca.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/mis_compras.dart';
import 'pie_del_catalogo.dart';
import 'rutas_de_la_tienda.dart';
import 'tarjeta_de_mi_compra.dart';
import 'textos_de_mis_compras.dart';

/// «Mis compras» (H1.S5.M5, `GET /publicidad/compras/mias`): las de la persona, de la más nueva
/// a la más vieja, en una lista perezosa y paginada: una tarjeta por compra, con su paso
/// siguiente adentro. Tocar una abre su seguimiento. Cuatro estados: cargando, con compras, vacío que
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
    final items = estado.items;
    return SliverList.separated(
      itemCount: items.length + (estado.proximoCursor == null ? 0 : 1),
      separatorBuilder: (_, _) => const SizedBox(height: Espacio.s3),
      itemBuilder: (context, i) => i == items.length
          ? PieDelCatalogo(
              // Cada página, un pie nuevo: aunque no haya sumado ninguna, sigue pidiendo.
              key: ValueKey(estado.proximoCursor),
              cargando: TextosDeMisCompras.cargandoMas,
              textoDeFallo: TextosDeMisCompras.verMasFallo,
              cargarMas: ref.read(misComprasProvider.notifier).cargarMas,
            )
          : TarjetaDeMiCompra(items[i]),
    );
  }
}
