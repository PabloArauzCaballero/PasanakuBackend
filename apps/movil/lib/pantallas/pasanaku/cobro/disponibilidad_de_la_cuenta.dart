import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/reloj_de_plazo.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../proveedores/sesion.dart';
import 'dominio/mi_cobro.dart';
import 'dominio/proveedores_del_cobro.dart';
import 'textos_del_cobro.dart';

/// Solo `disponible == true` del servidor pinta «Lista para recibir». Mientras se consulta,
/// o si la consulta falla, no se deduce nada de la fecha local (regla 91.3.3).
class DisponibilidadDeLaCuenta extends ConsumerWidget {
  const DisponibilidadDeLaCuenta({super.key, required this.cuenta});
  final CuentaDestino cuenta;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final proveedor = disponibilidadDeCuentaProvider(cuenta.cuentaId);
    final d = ref.watch(proveedor);
    if (d.hasError) {
      return Alerta(
        titulo: TextosDelCobro.disponibilidadNoLeida,
        detalle: TextosDelCobro.disponibilidadNoLeidaDetalle,
        tono: Tono.aviso,
        accion: Boton(
          texto: TextosDelCobro.reintentar,
          icono: IconosDeMarca.reintentar,
          variante: BotonVariante.secundario,
          cargando: d.isLoading,
          onPressed: d.isLoading ? null : () => ref.invalidate(proveedor),
        ),
      );
    }
    final valor = d.value;
    if (valor == null) {
      return Semantics(
        liveRegion: true,
        child: const Align(
          alignment: Alignment.centerLeft,
          child: ChipEstado(
            texto: TextosDelCobro.comprobandoDisponibilidad,
            tono: Tono.neutro,
          ),
        ),
      );
    }
    if (valor.disponible) {
      return const Align(
        alignment: Alignment.centerLeft,
        child: ChipEstado(texto: TextosDelCobro.disponible, tono: Tono.ok),
      );
    }
    final t = Tokens.of(context);
    final desde = cuenta.disponibleDesde;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const Align(
          alignment: Alignment.centerLeft,
          child: ChipEstado(texto: TextosDelCobro.enEspera, tono: Tono.aviso),
        ),
        if (desde != null) ...[
          const SizedBox(height: Espacio.s3),
          RelojDePlazo(
            etiqueta: TextosDelCobro.disponibleDesde,
            venceIso: desde.toIso8601String(),
            ahora: ref.watch(relojDeSesionProvider)(),
          ),
        ],
        const SizedBox(height: Espacio.s2),
        Text(
          TextosDelCobro.esperaPorque,
          style: Tipo.cuerpoChico.copyWith(color: t.text2),
        ),
      ],
    );
  }
}
