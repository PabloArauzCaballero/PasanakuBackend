import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/acciones_rapidas.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../pasanaku/aporte/dominio/obligacion_abierta.dart';
import '../pasanaku/aporte/dominio/proxima_cuota.dart';
import 'textos.dart';

/// Las acciones del saldo como círculos (ADR-053), con **Aportar destacada**: es lo que
/// mantiene vivo el pasanaku. Transferir existe como pantalla pero ninguna vista la
/// enlaza todavía; no se expone acá sin confirmar la decisión (ambigüedad A8 del plan
/// del rediseño).
class AccionesDeSaldo extends ConsumerWidget {
  const AccionesDeSaldo({super.key, required this.cuentaId});

  final String cuentaId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return AccionesRapidas(
      destacada: 0,
      acciones: [
        (
          texto: TextosBilletera.aportar,
          icono: IconosDeMarca.aportar,
          // UX-M-01: directo a la cuota que vence primero; sin cuota legible, a mis grupos.
          onTap: () async {
            final cuota = await ref
                .read(proximaCuotaProvider.future)
                .then<Object?>((c) => c, onError: (Object _) => null);
            if (!context.mounted) return;
            if (cuota is ObligacionAbierta) {
              await context.push(
                '/pasanaku/obligaciones/${cuota.obligacionId}/aportar',
              );
            } else {
              await context.pushNamed('pasanaku.miEstado');
            }
          },
        ),
        (
          texto: TextosBilletera.recargar,
          icono: IconosDeMarca.recargar,
          onTap: () => context.pushNamed(
            'billetera.recargar',
            queryParameters: {'cuenta': cuentaId},
          ),
        ),
        (
          texto: TextosBilletera.retirar,
          icono: IconosDeMarca.retirar,
          onTap: () => context.pushNamed(
            'billetera.retirar',
            queryParameters: {'cuenta': cuentaId},
          ),
        ),
      ],
    );
  }
}
