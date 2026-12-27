import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'acciones_de_la_oferta.dart';
import 'boton_de_guardar.dart';
import 'detalle_de_la_oferta.dart';
import 'dominio/catalogo_de_aliados.dart';
import 'dominio/oferta.dart';
import 'galeria_de_fotos.dart';
import 'rutas_de_la_tienda.dart';
import 'textos_de_la_tienda.dart';

/// La ficha de una oferta (`GET /publicidad/catalogo/{id}`): fotos, precio, quién vende, dónde
/// se retira y qué pasa con la plata. «Enviar mensaje» y «Comprar con saldo» quedan siempre a
/// la vista. Si la oferta ya no está a la venta (404), lo dice y ofrece volver a la tienda.
class PantallaPublicacion extends ConsumerWidget {
  const PantallaPublicacion({super.key, required this.publicacionId});
  final String publicacionId;

  /// Desde acá las fotos y el texto van lado a lado (ventana mediana de Android): en una
  /// tableta, una foto cuadrada de borde a borde escondía el precio.
  static const anchoDeDosColumnas = 600.0;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final detalle = ref.watch(publicacionDeAliadoProvider(publicacionId));
    final oferta = detalle.value;
    return Scaffold(
      body: SafeArea(
        bottom: false,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
              child: CabeceraDeSeccion(
                titulo: TextosDeLaTienda.tituloDetalle,
                accion: oferta == null ? null : BotonDeGuardar(oferta: oferta),
              ),
            ),
            Expanded(
              child: oferta != null && !detalle.isLoading && !detalle.hasError
                  ? _Ficha(oferta: oferta)
                  : SingleChildScrollView(
                      padding: const EdgeInsets.all(Espacio.s4),
                      child: EstadoDePantalla<Oferta?>(
                        valor: detalle,
                        etiquetaDeCarga: TextosDeLaTienda.cargandoFicha,
                        esqueleto: const _EsqueletoDeFicha(),
                        reintentar: () => ref.invalidate(
                          publicacionDeAliadoProvider(publicacionId),
                        ),
                        vacio: (d) => d == null,
                        tituloVacio: TextosDeLaTienda.yaNoEsta,
                        mensajeVacio: TextosDeLaTienda.yaNoEstaDetalle,
                        iconoVacio: IconosDeMarca.tienda,
                        accionVacio: Boton(
                          texto: TextosDeLaTienda.volverALaTienda,
                          onPressed: () => context.go(rutaDeLaTienda),
                        ),
                        exito: (_) => const SizedBox.shrink(),
                      ),
                    ),
            ),
          ],
        ),
      ),
    );
  }
}

class _Ficha extends StatelessWidget {
  const _Ficha({required this.oferta});
  final Oferta oferta;

  @override
  Widget build(BuildContext context) {
    final galeria = GaleriaDeFotos(
      fotos: oferta.fotos,
      categoria: oferta.categoria,
    );
    final detalle = DetalleDeLaOferta(oferta: oferta);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Expanded(
          child: LayoutBuilder(
            builder: (context, limites) => SingleChildScrollView(
              padding: const EdgeInsets.all(Espacio.s4),
              child: limites.maxWidth >= PantallaPublicacion.anchoDeDosColumnas
                  ? Row(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Expanded(child: galeria),
                        const SizedBox(width: Espacio.s5),
                        Expanded(child: detalle),
                      ],
                    )
                  : Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        galeria,
                        const SizedBox(height: Espacio.s4),
                        detalle,
                      ],
                    ),
            ),
          ),
        ),
        BarraDeAccion(hijo: AccionesDeLaOferta(oferta: oferta)),
      ],
    );
  }
}

class _EsqueletoDeFicha extends StatelessWidget {
  const _EsqueletoDeFicha();

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      AspectRatio(
        aspectRatio: 1,
        child: DecoratedBox(
          decoration: BoxDecoration(
            color: colorDeEsqueleto(context),
            borderRadius: BorderRadius.circular(Radios.md),
          ),
        ),
      ),
      const SizedBox(height: Espacio.s4),
      const Esqueleto(),
    ],
  );
}
