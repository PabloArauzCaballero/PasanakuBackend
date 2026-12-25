import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/moviles/lista_con_refresco_de_marca.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../dominio/errores.dart';
import 'detalle_del_expediente.dart';
import 'dominio/mi_expediente.dart';
import 'dominio/mis_expedientes.dart';
import 'rutas_del_expediente.dart';
import 'textos_del_expediente.dart';

/// Un caso: en qué está, hasta cuándo se puede responder, en qué se basa y qué se contestó.
class PantallaExpediente extends ConsumerWidget {
  const PantallaExpediente({super.key, required this.expedienteId});
  final String expedienteId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final proveedor = miExpedienteProvider(expedienteId);
    final leido = ref.watch(proveedor);
    // Ajeno o inexistente: el servidor no distingue, y reintentar no cambia nada.
    final noEsta = switch (leido.error) {
      ErrorDeApi(estado: 404) => true,
      _ => false,
    };
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDelExpediente.caso,
        cuerpo: SafeArea(
          top: false,
          child: ListaConRefrescoDeMarca(
            alRefrescar: () =>
                ref.refresh(proveedor.future).then((_) {}, onError: (_) {}),
            padding: const EdgeInsets.all(Espacio.s4),
            children: [
              EstadoDePantalla<MiExpediente?>(
                valor: noEsta ? const AsyncData(null) : leido,
                etiquetaDeCarga: TextosDelExpediente.cargando,
                vacio: (e) => e == null,
                mensajeVacio: TextosDelExpediente.noEsta,
                accionVacio: Boton(
                  texto: TextosDelExpediente.verCasos,
                  onPressed: () => context.go(rutaDeMisExpedientes),
                ),
                reintentar: () => ref.invalidate(proveedor),
                exito: (e) => DetalleDelExpediente(expediente: e!),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
