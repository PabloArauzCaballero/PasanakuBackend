import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/lo_que_me_corresponde.dart';
import 'dominio/proveedor_de_repartos.dart';
import 'tarjeta_de_corresponde.dart';
import 'textos_del_reparto.dart';

/// CU-215 · qué recibe la persona de los grupos que terminaron o de los que se fue, y por qué.
/// Solo se mira: los pagos salen solos.
class PantallaLoQueMeCorresponde extends ConsumerWidget {
  const PantallaLoQueMeCorresponde({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) => Scaffold(
    body: PantallaConCabecera(
      titulo: TextosDelReparto.titulo,
      cuerpo: SafeArea(
        top: false,
        child: EstadoDePantalla<List<Corresponde>>(
          valor: ref.watch(loQueMeCorrespondeProvider),
          etiquetaDeCarga: TextosDelReparto.cargando,
          vacio: (l) => l.isEmpty,
          tituloVacio: TextosDelReparto.vacioTitulo,
          mensajeVacio: TextosDelReparto.vacio,
          iconoVacio: IconosDeMarca.entregaDelFondo,
          reintentar: () => ref.invalidate(loQueMeCorrespondeProvider),
          exito: (l) => RefreshIndicator(
            onRefresh: () => ref.refresh(loQueMeCorrespondeProvider.future),
            child: ListView.separated(
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.all(Espacio.s4),
              itemCount: l.length + 1,
              separatorBuilder: (_, _) => const SizedBox(height: Espacio.s3),
              itemBuilder: (context, i) => i == 0
                  ? Text(
                      TextosDelReparto.explicacion,
                      style: Tipo.cuerpo.copyWith(
                        color: Tokens.of(context).text2,
                      ),
                    )
                  : TarjetaDeCorresponde(corresponde: l[i - 1]),
            ),
          ),
        ),
      ),
    ),
  );
}
