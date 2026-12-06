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

import 'dominio/mis_compras.dart';
import 'fila_de_mi_compra.dart';
import 'hoja_de_calificar.dart';
import 'pie_del_catalogo.dart';
import 'rutas_de_la_tienda.dart';
import 'textos_de_mis_compras.dart';

/// «Mis compras» (H1.S5.M5, `GET /publicidad/compras/mias`): las compras de la persona, de la
/// más nueva a la más vieja, con «Calificar» en las entregadas sin reseña. Cuatro estados:
/// cargando, con compras, vacío que lleva a la tienda y error con reintento.
class PantallaMisCompras extends ConsumerWidget {
  const PantallaMisCompras({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final compras = ref.watch(misComprasProvider);
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDeMisCompras.titulo,
        cuerpo: SafeArea(
          top: false,
          child: RefreshIndicator(
            onRefresh: () => ref.refresh(misComprasProvider.future),
            child: ListView(
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.all(Espacio.s4),
              children: [
                EstadoDePantalla<EstadoDeMisCompras>(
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
                    variante: BotonVariante.secundario,
                    onPressed: () => context.go(rutaDeLaTienda),
                  ),
                  exito: (d) => Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      for (final c in d.items)
                        FilaDeMiCompra(
                          compra: c,
                          alCalificar: () =>
                              HojaDeCalificar.mostrar(context, c),
                          alTocarSocio: () =>
                              context.push(rutaDelSocio(c.socio.socioId)),
                        ),
                      if (d.proximoCursor != null)
                        PieDelCatalogo(
                          texto: TextosDeMisCompras.verMas,
                          textoDeFallo: TextosDeMisCompras.verMasFallo,
                          cargarMas: () =>
                              ref.read(misComprasProvider.notifier).cargarMas(),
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
