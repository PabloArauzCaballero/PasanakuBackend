import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/catalogo_de_aliados.dart';
import 'hoja_de_compra.dart';
import 'imagen_de_la_oferta.dart';
import 'rutas_de_la_tienda.dart';
import 'textos_de_la_tienda.dart';

/// El detalle de una oferta de un aliado (`GET /publicidad/catalogo/{id}`).
///
/// «Comprar con mi saldo» abre la hoja de confirmación de la compra (CU-139, CORR-C H5): el
/// saldo queda apartado hasta que el comercio entrega. Si la oferta ya no está a la venta
/// (404), lo dice y ofrece volver a la tienda.
class PantallaPublicacion extends ConsumerWidget {
  const PantallaPublicacion({super.key, required this.publicacionId});
  final String publicacionId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final detalle = ref.watch(publicacionDeAliadoProvider(publicacionId));
    return Scaffold(
      body: PantallaConCabecera(
        // El nombre del producto va en el cuerpo: en la cabecera grande, con letra al 200 %,
        // una palabra larga se partía a la mitad.
        titulo: TextosDeLaTienda.tituloDetalle,
        cuerpo: SafeArea(
          top: false,
          child: ListView(
            padding: const EdgeInsets.all(Espacio.s4),
            children: [
              EstadoDePantalla<PublicacionDelCatalogo?>(
                valor: detalle,
                esqueleto: const Esqueleto(filas: 5),
                reintentar: () =>
                    ref.invalidate(publicacionDeAliadoProvider(publicacionId)),
                vacio: (d) => d == null,
                tituloVacio: TextosDeLaTienda.yaNoEsta,
                mensajeVacio: TextosDeLaTienda.yaNoEstaDetalle,
                iconoVacio: IconosDeMarca.tienda,
                accionVacio: Boton(
                  texto: TextosDeLaTienda.volverALaTienda,
                  variante: BotonVariante.secundario,
                  onPressed: () => context.go(rutaDeLaTienda),
                ),
                exito: (d) => _Detalle(publicacion: d!),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _Detalle extends StatelessWidget {
  const _Detalle({required this.publicacion});
  final PublicacionDelCatalogo publicacion;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final p = publicacion;
    final hasta = p.vigenteHasta;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        ImagenDeLaOferta(url: p.imagenUrl),
        const SizedBox(height: Espacio.s4),
        Text(p.titulo, style: Tipo.titulo2.copyWith(color: t.text)),
        const SizedBox(height: Espacio.s1),
        Text(
          TextosDeLaTienda.de(p.aliado.nombre),
          style: Tipo.cuerpoChico.copyWith(color: t.text2),
        ),
        const SizedBox(height: Espacio.s2),
        Monto(
          monto: p.precio.monto,
          moneda: p.precio.moneda.value,
          etiqueta: TextosDeLaTienda.precio,
          estilo: Tipo.cifra.copyWith(color: t.text),
        ),
        const SizedBox(height: Espacio.s2),
        Text(
          TextosDeLaTienda.entrega(p.entregaEstimadaDias),
          style: Tipo.cuerpo.copyWith(color: t.text2),
        ),
        if (hasta != null)
          Text(
            TextosDeLaTienda.hasta(
              Fecha.formatear(hasta.toUtc().toIso8601String(), conHora: false),
            ),
            style: Tipo.cuerpoChico.copyWith(color: t.text3),
          ),
        if (p.descripcion case final texto? when texto.trim().isNotEmpty) ...[
          const SizedBox(height: Espacio.s4),
          Text(texto, style: Tipo.cuerpo.copyWith(color: t.text)),
        ],
        const SizedBox(height: Espacio.s5),
        Boton(
          key: const ValueKey('tienda-comprar'),
          texto: TextosDeLaTienda.comprar,
          variante: BotonVariante.primario,
          expandido: true,
          onPressed: () => HojaDeCompra.mostrar(context, p),
        ),
      ],
    );
  }
}
