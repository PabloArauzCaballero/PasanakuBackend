import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/movimiento.dart';
import 'package:aportaya_diseno/moviles/refresco_de_marca.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:aportaya_diseno/organismos/motivo_vacio.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'buscador_de_la_tienda.dart';
import 'carrusel_de_la_tienda.dart';
import 'chips_de_la_tienda.dart';
import 'dominio/catalogo_de_aliados.dart';
import 'dominio/errores_de_la_tienda.dart';
import 'dominio/filtros_de_la_tienda.dart';
import 'encabezado_de_la_tienda.dart';
import 'listado_de_ofertas.dart';
import 'textos_de_filtros.dart';
import 'textos_de_la_tienda.dart';

/// La tienda (D1-b, CU-138 + CU-140), pestaña de la barra: un marketplace. Arriba, un renglón
/// con los accesos; el buscador (espera 300 ms) y los filtros; las categorías; y la grilla de
/// fotos. Cuatro estados (regla 95.2): cargando (esqueleto con la forma de la grilla), con
/// ofertas, vacío que orienta (sin ofertas, o sin resultados con «Quitar filtros») y error con
/// reintento. Si el servidor todavía no tiene un filtro (501), lo dice y ofrece ver todo.
class PantallaTienda extends ConsumerStatefulWidget {
  const PantallaTienda({super.key});

  @override
  ConsumerState<PantallaTienda> createState() => _PantallaTiendaState();
}

class _PantallaTiendaState extends ConsumerState<PantallaTienda> {
  /// Sube al quitar todos los filtros: el buscador se arma de nuevo, vacío.
  int _limpiezas = 0;

  void _quitarFiltros() {
    ref
        .read(filtrosDeLaTiendaProvider.notifier)
        .poner(const FiltrosDeLaTienda());
    setState(() => _limpiezas += 1);
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final catalogo = ref.watch(catalogoDeAliadosProvider);
    final filtros = ref.watch(filtrosDeLaTiendaProvider);
    // Sin ofertas y sin filtros la tienda está vacía: no se ofrece buscar ni filtrar nada,
    // solo el vacío que orienta (y queda a la vista sin desplazar).
    final tiendaVacia =
        !filtros.hayAlguno && (catalogo.value?.items.isEmpty ?? false);
    return Scaffold(
      body: SafeArea(
        bottom: false,
        child: CustomScrollView(
          physics: const AlwaysScrollableScrollPhysics(
            parent: BouncingScrollPhysics(),
          ),
          slivers: [
            RefrescoDeMarca(
              alRefrescar: () {
                ref.invalidate(categoriasDeLaTiendaProvider);
                return ref.refresh(catalogoDeAliadosProvider.future);
              },
            ),
            const SliverToBoxAdapter(child: EncabezadoDeLaTienda()),
            if (!tiendaVacia) ...[
              // Se va al bajar y vuelve apenas se sube: buscar y filtrar siempre a mano sin
              // quitarle pantalla a las fotos.
              SliverFloatingHeader(
                animationStyle: reducirMovimiento(context)
                    ? AnimationStyle.noAnimation
                    : null,
                child: ColoredBox(
                  color: t.bg,
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Padding(
                        padding: const EdgeInsets.symmetric(
                          horizontal: Espacio.s4,
                        ),
                        child: BuscadorDeLaTienda(
                          key: ValueKey('tienda-buscador-$_limpiezas'),
                          inicial: filtros.q,
                          alBuscar: (q) => ref
                              .read(filtrosDeLaTiendaProvider.notifier)
                              .poner(
                                ref.read(filtrosDeLaTiendaProvider).con(q: q),
                              ),
                        ),
                      ),
                      const ChipsDeLaTienda(),
                    ],
                  ),
                ),
              ),
              const SliverToBoxAdapter(child: CarruselDeLaTienda()),
            ],
            SliverPadding(
              padding: const EdgeInsets.fromLTRB(
                Espacio.s4,
                Espacio.s3,
                Espacio.s4,
                Espacio.s5,
              ),
              sliver: ListadoDeOfertas(
                valor: catalogo,
                vacio: _Vacio(
                  filtrado: filtros.hayAlguno,
                  alQuitar: _quitarFiltros,
                ),
                error: _noDisponible(filtros, catalogo)
                    ? EstadoVacio(
                        titulo: TextosDeFiltros.filtros,
                        mensaje: mensajeNoDisponible,
                        motivo: MotivoVacio.porFiltro,
                        accion: Boton(
                          key: const ValueKey('tienda-ver-toda'),
                          texto: TextosDeFiltros.noDisponibleAccion,
                          onPressed: _quitarFiltros,
                        ),
                      )
                    : null,
                reintentar: () => ref.invalidate(catalogoDeAliadosProvider),
                cargarMas: ref
                    .read(catalogoDeAliadosProvider.notifier)
                    .cargarMas,
              ),
            ),
          ],
        ),
      ),
    );
  }

  static bool _noDisponible(
    FiltrosDeLaTienda filtros,
    AsyncValue<EstadoDelCatalogo> catalogo,
  ) => switch (catalogo.error) {
    ErrorDeLaTienda(:final noDisponible) => filtros.hayAlguno && noDisponible,
    _ => false,
  };
}

class _Vacio extends StatelessWidget {
  const _Vacio({required this.filtrado, required this.alQuitar});
  final bool filtrado;
  final VoidCallback alQuitar;

  @override
  Widget build(BuildContext context) => filtrado
      ? EstadoVacio(
          titulo: TextosDeFiltros.sinResultadosTitulo,
          mensaje: TextosDeFiltros.sinResultadosDetalle,
          motivo: MotivoVacio.porFiltro,
          accion: Boton(
            key: const ValueKey('tienda-quitar-filtros'),
            texto: TextosDeFiltros.quitarFiltros,
            onPressed: alQuitar,
          ),
        )
      : EstadoVacio(
          titulo: TextosDeLaTienda.vacioTitulo,
          mensaje: TextosDeLaTienda.vacioDetalle,
          icono: IconosDeMarca.tienda,
          accion: Boton(
            key: const ValueKey('tienda-ir-a-mis-grupos'),
            texto: TextosDeLaTienda.irAMisGrupos,
            onPressed: () => context.go('/pasanaku/mi-estado'),
          ),
        );
}
