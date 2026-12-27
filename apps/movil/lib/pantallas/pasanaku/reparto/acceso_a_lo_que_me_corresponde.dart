import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../dominio/errores.dart';
import 'dominio/lo_que_me_corresponde.dart';
import 'dominio/proveedor_de_repartos.dart';
import 'textos_del_reparto.dart';

/// La puerta desde «Grupos». Aparece si hay algo que ver, y también si no se pudo leer: esconder
/// un pago pendiente porque falló la red haría creer que no existe. Mientras carga no ocupa lugar, y
/// a quien todavía no tiene billetera habilitada (403) no se le ofrece algo que no puede abrir.
class AccesoALoQueMeCorresponde extends ConsumerWidget {
  const AccesoALoQueMeCorresponde({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final valor = ref.watch(loQueMeCorrespondeProvider);
    final lista = valor.value;
    final error = valor.error;
    final sinPermiso = error is ErrorDeApi && error.estado == 403;
    if (lista == null ? error == null || sinPermiso : lista.isEmpty) {
      return const SizedBox.shrink();
    }
    final t = Tokens.of(context);
    final faltan = lista?.where((c) => c.enQueEsta.falta).length;
    final detalle = switch (faltan) {
      null => TextosDelReparto.noSeLeyo,
      0 => TextosDelReparto.alDia,
      final n => TextosDelReparto.faltan(n),
    };
    return Padding(
      padding: const EdgeInsets.only(top: Espacio.s4),
      child: Tarjeta(
        etiqueta: '${TextosDelReparto.acceso}. $detalle',
        onTap: () {
          if (faltan == null) ref.invalidate(loQueMeCorrespondeProvider);
          context.push(rutaDeRepartos);
        },
        child: Row(
          children: [
            Icon(IconosDeMarca.entregaDelFondo, color: t.brandTexto),
            const SizedBox(width: Espacio.s3),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    TextosDelReparto.acceso,
                    style: Tipo.cuerpoFuerte.copyWith(color: t.text),
                  ),
                  Text(
                    detalle,
                    style: Tipo.cuerpoChico.copyWith(color: t.text2),
                  ),
                ],
              ),
            ),
            Icon(IconosDeMarca.seguir, color: t.text3),
          ],
        ),
      ),
    );
  }
}
