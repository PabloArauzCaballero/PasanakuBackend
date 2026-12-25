import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart'
    show EstadoDeVerificacionEstadoEnum;
import 'package:aportaya_diseno/moleculas/checklist_de_activacion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/cu13_consultar_saldo.dart';
import '../identidad/dominio/kyc_del_titular.dart';
import '../pasanaku/dominio/mis_grupos.dart';
import 'textos.dart';

/// Los tres pasos de activación de Inicio (H7.S2.M1) a partir de lo que se sabe de la
/// persona, o `null` si **algo todavía no se sabe** (cargando o con error): mostrar «te falta
/// verificar tu identidad» sin haberlo leído sería decirle algo que puede ser falso, y un
/// parpadeo de lista que desaparece al cargar. Sin saber, no se muestra nada.
///
/// - Identidad: completa solo con la verificación **aprobada**.
/// - Grupo: completo si participa en al menos uno.
/// - Primera recarga: completo si la billetera ya tiene algún movimiento. DECISIÓN SIN
///   CONFIRMAR: el contrato de movimientos no distingue «recarga» de otra entrada, y un
///   primer movimiento en una cuenta nueva es, en la práctica, la plata que entró.
List<PasoDeActivacion>? pasosDeActivacion({
  required bool? identidadAprobada,
  required bool? tieneGrupo,
  required bool? tuvoMovimientos,
  required VoidCallback alIdentidad,
  required VoidCallback alGrupo,
  required VoidCallback alRecargar,
}) {
  if (identidadAprobada == null ||
      tieneGrupo == null ||
      tuvoMovimientos == null) {
    return null;
  }
  return [
    (
      texto: TextosBilletera.activacionIdentidad,
      completo: identidadAprobada,
      alTocar: identidadAprobada ? null : alIdentidad,
    ),
    (
      texto: TextosBilletera.activacionGrupo,
      completo: tieneGrupo,
      alTocar: tieneGrupo ? null : alGrupo,
    ),
    (
      texto: TextosBilletera.activacionRecarga,
      completo: tuvoMovimientos,
      alTocar: tuvoMovimientos ? null : alRecargar,
    ),
  ];
}

/// La lista de activación en Inicio. Lee identidad, grupos y movimientos reales; se oculta
/// sola cuando los tres pasos están hechos y mientras no se sepa alguno.
class ActivacionDeInicio extends ConsumerWidget {
  const ActivacionDeInicio({super.key, required this.cuentaId});

  final String cuentaId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final kyc = ref.watch(kycDeLaSesionProvider).value;
    final grupos = ref.watch(misGruposProvider).value;
    final movimientos = ref.watch(movimientosBilleteraProvider(cuentaId)).value;
    final pasos = pasosDeActivacion(
      identidadAprobada: switch (kyc) {
        null => null,
        final k => k.estado == EstadoDeVerificacionEstadoEnum.APROBADA,
      },
      tieneGrupo: switch (grupos) {
        null => null,
        final g => g.isNotEmpty,
      },
      tuvoMovimientos: switch (movimientos) {
        null => null,
        final m => m.movimientos.isNotEmpty,
      },
      alIdentidad: () => context.push('/identidad/perfil/verificacion'),
      alGrupo: () => context.push('/pasanaku/unirse-a-un-grupo'),
      alRecargar: () => context.pushNamed(
        'billetera.recargar',
        queryParameters: {'cuenta': cuentaId},
      ),
    );
    if (pasos == null) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(top: Espacio.s5),
      child: ChecklistDeActivacion(pasos: pasos),
    );
  }
}
