import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'cabecera_del_socio.dart';
import 'dominio/catalogo_de_aliados.dart';
import 'dominio/mis_compras.dart';
import 'dominio/socio_de_la_tienda.dart';
import 'estadisticas_del_socio.dart';
import 'grilla_de_publicaciones.dart';
import 'hoja_de_sugerir.dart';
import 'rutas_de_la_tienda.dart';
import 'textos_del_socio.dart';

/// La página de un comercio (H1.S5.M4, CU-140 paso 5): cabecera, estadísticas y sus ofertas.
///
/// Dos lecturas con sus cuatro estados cada una: el perfil (404 → «no está en la tienda»,
/// igual para todo motivo) y el catálogo del socio (vacío que orienta, error con reintento).
/// «Sugerirle algo» aparece solo si «Mis compras» tiene una entregada de este socio.
class PantallaSocio extends ConsumerWidget {
  const PantallaSocio({super.key, required this.socioId});
  final String socioId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final perfil = ref.watch(perfilDeSocioProvider(socioId));
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDelSocio.titulo,
        cuerpo: SafeArea(
          top: false,
          child: RefreshIndicator(
            onRefresh: () {
              ref.invalidate(catalogoDelSocioProvider(socioId));
              return ref.refresh(perfilDeSocioProvider(socioId).future);
            },
            child: ListView(
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.all(Espacio.s4),
              children: [
                EstadoDePantalla<PerfilPublicoDeSocio?>(
                  valor: perfil,
                  etiquetaDeCarga: TextosDelSocio.cargando,
                  esqueleto: const Esqueleto(filas: 4),
                  reintentar: () =>
                      ref.invalidate(perfilDeSocioProvider(socioId)),
                  vacio: (p) => p == null,
                  tituloVacio: TextosDelSocio.noEstaTitulo,
                  mensajeVacio: TextosDelSocio.noEstaDetalle,
                  iconoVacio: IconosDeMarca.tienda,
                  accionVacio: Boton(
                    key: const ValueKey('socio-volver'),
                    texto: TextosDelSocio.volver,
                    variante: BotonVariante.secundario,
                    onPressed: () => context.go(rutaDeLaTienda),
                  ),
                  exito: (p) => _Perfil(perfil: p!),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _Perfil extends ConsumerWidget {
  const _Perfil({required this.perfil});
  final PerfilPublicoDeSocio perfil;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final id = perfil.socioId;
    final catalogo = ref.watch(catalogoDelSocioProvider(id));
    final puedeSugerir = ref.watch(puedeSugerirAProvider(id));
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        CabeceraDelSocio(perfil: perfil),
        const SizedBox(height: Espacio.s4),
        EstadisticasDelSocio(perfil: perfil),
        if (puedeSugerir) ...[
          const SizedBox(height: Espacio.s3),
          Boton(
            key: const ValueKey('socio-sugerir'),
            texto: TextosDelSocio.sugerir,
            icono: Icons.lightbulb_outline,
            variante: BotonVariante.secundario,
            expandido: true,
            onPressed: () => HojaDeSugerir.mostrar(context, perfil),
          ),
        ],
        const SizedBox(height: Espacio.s5),
        Semantics(
          header: true,
          child: Text(
            TextosDelSocio.productos,
            style: Tipo.titulo3.copyWith(color: t.text),
          ),
        ),
        const SizedBox(height: Espacio.s3),
        EstadoDePantalla<EstadoDelCatalogo>(
          valor: catalogo,
          esqueleto: const Esqueleto(filas: 3, alto: Espacio.s7),
          reintentar: () => ref.invalidate(catalogoDelSocioProvider(id)),
          vacio: (d) => d.items.isEmpty,
          tituloVacio: TextosDelSocio.sinProductosTitulo,
          mensajeVacio: TextosDelSocio.sinProductosDetalle,
          iconoVacio: IconosDeMarca.tienda,
          accionVacio: Boton(
            texto: TextosDelSocio.volver,
            variante: BotonVariante.secundario,
            onPressed: () => context.go(rutaDeLaTienda),
          ),
          exito: (d) => GrillaDePublicaciones(
            items: d.items,
            conSocio: false,
            cargarMas: hayMas(d)
                ? () => ref
                      .read(catalogoDelSocioProvider(id).notifier)
                      .cargarMas()
                : null,
          ),
        ),
      ],
    );
  }
}
