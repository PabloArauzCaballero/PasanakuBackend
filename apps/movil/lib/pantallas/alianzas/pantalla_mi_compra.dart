import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/moviles/lista_con_refresco_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'accion_de_mi_compra.dart';
import 'dominio/compra.dart';
import 'dominio/mis_compras.dart';
import 'rutas_de_la_tienda.dart';
import 'seguimiento_de_la_compra.dart';
import 'textos_de_mis_compras.dart';

/// El seguimiento de una compra propia: en qué está, dónde y con qué código retirarla, escribirle
/// al comercio y cancelarla mientras la plata está apartada.
class PantallaMiCompra extends ConsumerWidget {
  const PantallaMiCompra({super.key, required this.compraId});
  final String compraId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final compra = ref.watch(miCompraProvider(compraId));
    final conAccion = !compra.hasError && AccionDeMiCompra.hay(compra.value);
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDeMisCompras.pedido,
        cuerpo: Column(
          children: [
            Expanded(
              child: SafeArea(
                top: false,
                bottom: !conAccion,
                child: ListaConRefrescoDeMarca(
                  alRefrescar: () => ref.refresh(misComprasProvider.future),
                  padding: const EdgeInsets.all(Espacio.s4),
                  children: [
                    EstadoDePantalla<Compra?>(
                      // Al volver a pedir se sigue viendo lo que había: sin parpadeo.
                      valor: compra.isLoading && compra.hasValue
                          ? AsyncData(compra.value)
                          : compra,
                      etiquetaDeCarga: TextosDeMisCompras.cargando,
                      esqueleto: const Esqueleto(filas: 5, alto: Espacio.s6),
                      reintentar: () => ref
                        ..invalidate(misComprasProvider)
                        ..invalidate(miCompraProvider(compraId)),
                      vacio: (c) => c == null,
                      tituloVacio: TextosDeMisCompras.noEstaTitulo,
                      mensajeVacio: TextosDeMisCompras.noEstaDetalle,
                      iconoVacio: IconosDeMarca.comprobante,
                      accionVacio: Boton(
                        texto: TextosDeMisCompras.volver,
                        onPressed: () => context.go(rutaDeMisCompras),
                      ),
                      exito: (c) => SeguimientoDeLaCompra(compra: c!),
                    ),
                  ],
                ),
              ),
            ),
            if (conAccion)
              BarraDeAccion(hijo: AccionDeMiCompra(compra: compra.value!)),
          ],
        ),
      ),
    );
  }
}
