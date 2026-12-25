import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'textos_del_cobro.dart';

/// La puerta a «Cobrar mi turno» desde el grupo (M-01). Aparece cuando soy integrante y
/// el grupo ya salió de la inscripción: desde ahí tiene sentido dejar lista la cuenta.
class AccesoAlCobro extends StatelessWidget {
  const AccesoAlCobro({super.key, required this.detalle});
  final DetalleDelGrupo detalle;

  static bool aplica(DetalleDelGrupo d) =>
      d.estado != 'ABIERTO_A_INSCRIPCION' && d.integrantes.any((i) => i.soyYo);

  @override
  Widget build(BuildContext context) {
    final d = detalle;
    return Padding(
      padding: const EdgeInsets.only(bottom: Espacio.s3),
      child: Boton(
        key: const ValueKey('cobrar-mi-turno'),
        texto: TextosDelCobro.accionDesdeElGrupo,
        icono: IconosDeMarca.billetera,
        expandido: true,
        variante: BotonVariante.secundario,
        onPressed: () => context.push(
          '/pasanaku/grupos/${d.grupoId}/cobrar?nombre=${Uri.encodeQueryComponent(d.nombre)}',
        ),
      ),
    );
  }
}
