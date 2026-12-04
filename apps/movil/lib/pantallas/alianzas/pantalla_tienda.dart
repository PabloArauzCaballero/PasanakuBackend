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

import 'dominio/catalogo_de_aliados.dart';
import 'pie_del_catalogo.dart';
import 'rutas_de_la_tienda.dart';
import 'tarjeta_de_publicacion.dart';
import 'textos_de_la_tienda.dart';

/// La tienda de aliados (D1-b), pestaña de la barra, contra `GET /publicidad/catalogo`.
///
/// Cuatro estados (regla 95.2): cargando (esqueleto), con ofertas, vacío que orienta y
/// error con reintento; sin permiso y sin sesión los resuelve el guardián de rutas y el
/// error del servidor. Deslizar hacia abajo vuelve a pedir. Sin compra todavía.
class PantallaTienda extends ConsumerWidget {
  const PantallaTienda({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final catalogo = ref.watch(catalogoDeAliadosProvider);
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDeLaTienda.titulo,
        cuerpo: SafeArea(
          top: false,
          child: RefreshIndicator(
            onRefresh: () => ref.refresh(catalogoDeAliadosProvider.future),
            child: ListView(
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.all(Espacio.s4),
              children: [
                Text(
                  TextosDeLaTienda.intro,
                  style: Tipo.cuerpo.copyWith(color: t.text2),
                ),
                const SizedBox(height: Espacio.s4),
                EstadoDePantalla<EstadoDelCatalogo>(
                  valor: catalogo,
                  etiquetaDeCarga: TextosDeLaTienda.cargando,
                  esqueleto: const Esqueleto(filas: 4, alto: Espacio.s7),
                  reintentar: () => ref.invalidate(catalogoDeAliadosProvider),
                  vacio: (d) => d.items.isEmpty,
                  tituloVacio: TextosDeLaTienda.vacioTitulo,
                  mensajeVacio: TextosDeLaTienda.vacioDetalle,
                  iconoVacio: IconosDeMarca.tienda,
                  accionVacio: Boton(
                    key: const ValueKey('tienda-ir-a-mis-grupos'),
                    texto: TextosDeLaTienda.irAMisGrupos,
                    variante: BotonVariante.secundario,
                    onPressed: () => context.go('/pasanaku/mi-estado'),
                  ),
                  exito: (d) => Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      for (final p in d.items)
                        TarjetaDePublicacion(
                          publicacion: p,
                          alTocar: () => context.push(
                            rutaDeLaPublicacion(p.publicacionId),
                          ),
                        ),
                      if (d.proximoId != null)
                        PieDelCatalogo(
                          cargarMas: () => ref
                              .read(catalogoDeAliadosProvider.notifier)
                              .cargarMas(),
                        ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
