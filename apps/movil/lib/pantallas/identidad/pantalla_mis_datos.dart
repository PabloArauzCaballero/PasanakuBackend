import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/cu07_mis_derechos.dart';
import 'tarjeta_de_pedido_de_datos.dart';
import 'textos_de_derechos.dart';

/// CU-07 · mis pedidos sobre mis datos personales: cómo van, hasta cuándo responden y qué
/// respondieron. El plazo lo dice el servidor.
class PantallaDeMisDatos extends ConsumerWidget {
  const PantallaDeMisDatos({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDeDerechos.titulo,
        cuerpo: SafeArea(
          top: false,
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(Espacio.s4),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                const IntroDePantalla(
                  icono: IconosDeMarca.custodia,
                  titulo: TextosDeDerechos.introTitulo,
                  explicacion: TextosDeDerechos.introExplicacion,
                ),
                Boton(
                  texto: TextosDeDerechos.pedir,
                  variante: BotonVariante.primario,
                  expandido: true,
                  onPressed: () => context.push('/identidad/mis-datos/pedir'),
                ),
                const SizedBox(height: Espacio.s5),
                EstadoDePantalla<MisDerechos>(
                  valor: ref.watch(misDerechosProvider),
                  vacio: (m) => m.pedidos.isEmpty,
                  tituloVacio: TextosDeDerechos.vacioTitulo,
                  mensajeVacio: TextosDeDerechos.vacio,
                  etiquetaDeCarga: TextosDeDerechos.cargando,
                  esqueleto: const Esqueleto(filas: 5),
                  reintentar: () => ref.invalidate(misDerechosProvider),
                  exito: (m) => Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Semantics(
                        header: true,
                        child: Text(
                          TextosDeDerechos.tusPedidos,
                          style: Tipo.cuerpoFuerte.copyWith(color: t.text),
                        ),
                      ),
                      for (final p in m.pedidos) ...[
                        const SizedBox(height: Espacio.s3),
                        TarjetaDePedidoDeDatos(key: ValueKey(p.id), pedido: p),
                      ],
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
