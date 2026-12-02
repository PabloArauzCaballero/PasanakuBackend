import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/mi_cobro.dart';
import 'dominio/proveedores_del_cobro.dart';
import 'dominio/puerto_del_cobro.dart';
import 'seccion_de_cuenta.dart';
import 'tarjeta_de_entrega.dart';
import 'textos_del_cobro.dart';

/// «Cobrar mi turno» (M-01): dónde cobro y cuánto me llega, con cada descuento. La
/// autorización y el depósito los hace el portal; acá la persona solo ve el estado.
class PantallaCobrarMiTurno extends ConsumerWidget {
  const PantallaCobrarMiTurno({super.key, required this.grupoId, this.nombre});
  final String grupoId;
  final String? nombre;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final cobro = ref.watch(miCobroProvider(grupoId));
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDelCobro.titulo,
        cuerpo: SafeArea(
          top: false,
          child: RefreshIndicator(
            onRefresh: () async {
              ref.invalidate(miCobroProvider(grupoId));
              await ref
                  .read(miCobroProvider(grupoId).future)
                  .then((_) {}, onError: (Object _) {});
            },
            child: ListView(
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.all(Espacio.s4),
              children: [
                // Sin la lectura en el servidor, la cuenta igual se puede registrar:
                // esas escrituras SÍ existen (CU-18).
                if (cobro.error is LecturaDelCobroNoDisponible)
                  const SinLecturaDelCobro()
                else
                  EstadoDePantalla<MiCobro>(
                    valor: cobro,
                    etiquetaDeCarga: TextosDelCobro.cargando,
                    mensajeVacio: TextosDelCobro.sinTurno,
                    reintentar: () => ref.invalidate(miCobroProvider(grupoId)),
                    exito: (c) => VistaDelCobro(cobro: c, nombre: nombre),
                  ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// Lo que se pinta con el cobro ya leído. Separado de la pantalla para probarlo y
/// capturarlo sin red.
class VistaDelCobro extends StatelessWidget {
  const VistaDelCobro({super.key, required this.cobro, this.nombre});
  final MiCobro cobro;
  final String? nombre;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final turno = cobro.turnoNumero;
    final entrega = cobro.entrega;
    final grupo = nombre;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (grupo != null && grupo.isNotEmpty)
          Text(grupo, style: Tipo.cuerpoChico.copyWith(color: t.text2)),
        const SizedBox(height: Espacio.s2),
        Align(
          alignment: Alignment.centerLeft,
          child: ChipEstado(
            texto: turno == null
                ? TextosDelCobro.sinTurnoTitulo
                : TextosDelCobro.tuTurno(turno),
            tono: turno == null ? Tono.neutro : Tono.marca,
          ),
        ),
        const SizedBox(height: Espacio.s5),
        Text(
          TextosDelCobro.tuCuenta,
          style: Tipo.titulo3.copyWith(color: t.text),
        ),
        const SizedBox(height: Espacio.s3),
        SeccionDeCuenta(cuenta: cobro.cuenta),
        const SizedBox(height: Espacio.s6),
        Text(
          TextosDelCobro.tuEntrega,
          style: Tipo.titulo3.copyWith(color: t.text),
        ),
        const SizedBox(height: Espacio.s3),
        if (entrega != null)
          TarjetaDeEntrega(entrega: entrega)
        else
          Text(
            turno == null
                ? TextosDelCobro.sinTurno
                : TextosDelCobro.sinEntrega(turno),
            style: Tipo.cuerpo.copyWith(color: t.text2),
          ),
      ],
    );
  }
}

/// La lectura `GET /entregas/mi-cobro` todavía no existe: se dice eso (sin inventar un
/// turno ni una entrega) y se deja registrar la cuenta, que sí tiene contrato.
class SinLecturaDelCobro extends StatelessWidget {
  const SinLecturaDelCobro({super.key});

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Alerta(
          titulo: const LecturaDelCobroNoDisponible().mensaje,
          tono: Tono.info,
        ),
        const SizedBox(height: Espacio.s5),
        Text(
          TextosDelCobro.tuCuenta,
          style: Tipo.titulo3.copyWith(color: t.text),
        ),
        const SizedBox(height: Espacio.s3),
        const SeccionDeCuenta(),
      ],
    );
  }
}
