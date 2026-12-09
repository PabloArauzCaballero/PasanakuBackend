import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_icono.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:aportaya_diseno/organismos/motivo_vacio.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/moviles/fondo_de_marca.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'buscador_de_la_tienda.dart';
import 'carrusel_de_la_tienda.dart';
import 'chips_de_la_tienda.dart';
import 'dominio/catalogo_de_aliados.dart';
import 'dominio/errores_de_la_tienda.dart';
import 'dominio/filtros_de_la_tienda.dart';
import 'grilla_de_publicaciones.dart';
import 'rutas_de_la_tienda.dart';
import 'textos_de_filtros.dart';
import 'textos_de_la_tienda.dart';
import 'textos_de_mis_compras.dart';

/// La tienda de aliados (D1-b, CU-138 + CU-140), pestaña de la barra.
///
/// Arriba el buscador (espera 300 ms), el carrusel de categorías y los chips de filtros; abajo
/// la grilla. Cuatro estados (regla 95.2): cargando (esqueleto), con ofertas, vacío que orienta
/// (sin ofertas, o sin resultados con «Quitar filtros») y error con reintento. Si el servidor
/// todavía no tiene la búsqueda o los filtros (501), lo dice y ofrece ver toda la tienda.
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
    final quitar = Boton(
      key: const ValueKey('tienda-quitar-filtros'),
      texto: TextosDeFiltros.quitarFiltros,
      variante: BotonVariante.secundario,
      onPressed: _quitarFiltros,
    );
    final noDisponible =
        filtros.hayAlguno &&
        catalogo.error is ErrorDeLaTienda &&
        (catalogo.error! as ErrorDeLaTienda).noDisponible;
    // Sin ofertas y sin filtros la tienda está vacía: no se ofrece buscar ni filtrar nada,
    // solo el vacío que orienta (y queda a la vista sin desplazar).
    final tiendaVacia =
        !filtros.hayAlguno && (catalogo.value?.items.isEmpty ?? false);
    return FondoDeMarca.raiz(
      hijo: Scaffold(
        backgroundColor: Colors.transparent,
        body: PantallaConCabecera(
          titulo: TextosDeLaTienda.titulo,
          accion: BotonIcono(
            key: const ValueKey('tienda-mis-compras'),
            icono: Icons.receipt_long_outlined,
            etiqueta: TextosDeMisCompras.abrir,
            onPressed: () => context.push(rutaDeMisCompras),
          ),
          cuerpo: SafeArea(
            top: false,
            child: RefreshIndicator(
              onRefresh: () => ref.refresh(catalogoDeAliadosProvider.future),
              child: ListView(
                physics: const AlwaysScrollableScrollPhysics(),
                padding: const EdgeInsets.symmetric(vertical: Espacio.s4),
                children: [
                  _Margen(
                    Text(
                      TextosDeLaTienda.intro,
                      style: Tipo.cuerpo.copyWith(color: t.text2),
                    ),
                  ),
                  if (!tiendaVacia) ...[
                    const SizedBox(height: Espacio.s3),
                    _Margen(
                      BuscadorDeLaTienda(
                        key: ValueKey('tienda-buscador-$_limpiezas'),
                        inicial: filtros.q,
                        alBuscar: (q) => ref
                            .read(filtrosDeLaTiendaProvider.notifier)
                            .poner(
                              ref.read(filtrosDeLaTiendaProvider).con(q: q),
                            ),
                      ),
                    ),
                    const SizedBox(height: Espacio.s3),
                    const CarruselDeLaTienda(),
                    const SizedBox(height: Espacio.s3),
                    const ChipsDeLaTienda(),
                  ],
                  const SizedBox(height: Espacio.s4),
                  _Margen(
                    noDisponible
                        ? EstadoVacio(
                            titulo: TextosDeFiltros.filtros,
                            mensaje: mensajeNoDisponible,
                            motivo: MotivoVacio.porFiltro,
                            accion: Boton(
                              key: const ValueKey('tienda-ver-toda'),
                              texto: TextosDeFiltros.noDisponibleAccion,
                              variante: BotonVariante.secundario,
                              onPressed: _quitarFiltros,
                            ),
                          )
                        : EstadoDePantalla<EstadoDelCatalogo>(
                            valor: catalogo,
                            etiquetaDeCarga: TextosDeLaTienda.cargando,
                            esqueleto: const Esqueleto(
                              filas: 4,
                              alto: Espacio.s7,
                            ),
                            reintentar: () =>
                                ref.invalidate(catalogoDeAliadosProvider),
                            vacio: (d) => d.items.isEmpty,
                            motivoVacio: filtros.hayAlguno
                                ? MotivoVacio.porFiltro
                                : MotivoVacio.sinDatos,
                            tituloVacio: filtros.hayAlguno
                                ? TextosDeFiltros.sinResultadosTitulo
                                : TextosDeLaTienda.vacioTitulo,
                            mensajeVacio: filtros.hayAlguno
                                ? TextosDeFiltros.sinResultadosDetalle
                                : TextosDeLaTienda.vacioDetalle,
                            iconoVacio: IconosDeMarca.tienda,
                            accionVacio: filtros.hayAlguno
                                ? quitar
                                : Boton(
                                    key: const ValueKey(
                                      'tienda-ir-a-mis-grupos',
                                    ),
                                    texto: TextosDeLaTienda.irAMisGrupos,
                                    variante: BotonVariante.secundario,
                                    onPressed: () =>
                                        context.go('/pasanaku/mi-estado'),
                                  ),
                            exito: (d) => GrillaDePublicaciones(
                              items: d.items,
                              cargarMas: hayMas(d)
                                  ? () => ref
                                        .read(
                                          catalogoDeAliadosProvider.notifier,
                                        )
                                        .cargarMas()
                                  : null,
                            ),
                          ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _Margen extends StatelessWidget {
  const _Margen(this.hijo);
  final Widget hijo;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
    child: hijo,
  );
}
