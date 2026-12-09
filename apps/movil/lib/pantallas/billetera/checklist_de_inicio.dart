import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_diseno/moleculas/checklist_de_activacion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../pasanaku/dominio/mis_grupos.dart';
import 'textos.dart';

/// Los pasos de activación de Inicio (H7.S2.M1, `onboarding`) a partir de hechos reales:
/// ¿ya entró plata a la billetera? ¿ya está en algún pasanaku? Función pura, probada aparte.
///
/// «Entró plata» = algún movimiento con sentido `CREDITO` en la página de movimientos que
/// ya tiene la pantalla. El contrato no trae el tipo (recarga, cobro de turno): no se
/// adivina por la glosa. Si el único crédito está en una página más vieja, el paso se ve
/// pendiente de más; es el lado seguro (invita a una acción que no hace daño).
List<PasoDeActivacion> pasosDeActivacion({
  required bool tieneGrupos,
  required bool entroPlata,
  required VoidCallback alSumarPlata,
  required VoidCallback alUnirse,
}) => [
  (
    texto: TextosBilletera.pasoSumarPlata,
    completo: entroPlata,
    alTocar: alSumarPlata,
  ),
  (
    texto: TextosBilletera.pasoPrimerPasanaku,
    completo: tieneGrupos,
    alTocar: alUnirse,
  ),
];

/// Se muestra solo con las dos lecturas resueltas: mientras carga o si falla, nada (la
/// pantalla ya cuenta esos estados en sus propias secciones; un tilde falso sería peor).
class ChecklistDeInicio extends ConsumerWidget {
  const ChecklistDeInicio({
    super.key,
    required this.cuentaId,
    required this.movimientos,
  });

  final String cuentaId;
  final AsyncValue<ListaMovimientosBilletera> movimientos;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final grupos = ref.watch(misGruposProvider).asData?.value;
    final lista = movimientos.asData?.value;
    if (grupos == null || lista == null) return const SizedBox.shrink();
    final pasos = pasosDeActivacion(
      tieneGrupos: grupos.isNotEmpty,
      entroPlata: lista.movimientos.any(
        (m) => m.sentido == MovimientoBilleteraSentidoEnum.CREDITO,
      ),
      alSumarPlata: () => context.pushNamed(
        'billetera.recargar',
        queryParameters: {'cuenta': cuentaId},
      ),
      alUnirse: () => context.push('/pasanaku/unirse-a-un-grupo'),
    );
    if (pasos.every((p) => p.completo)) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(top: Espacio.s4),
      child: ChecklistDeActivacion(
        pasos: pasos,
        titulo: TextosBilletera.empezaEnDosPasos,
      ),
    );
  }
}
