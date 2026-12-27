import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/esqueleto_brillante.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/previa_de_retiro.dart';
import 'textos_de_tramites_del_grupo.dart';

/// Lo que se le devolvería, por qué concepto y desde cuándo, ANTES de confirmar el retiro. La fecha
/// es una previsión del grupo y se dice así: nunca se promete un día.
class ComoQuedarias extends ConsumerWidget {
  const ComoQuedarias({super.key, required this.grupoId});
  final String grupoId;

  /// El importe, si hay algo que devolver.
  static String? importeDe(PreviaDeRetiro p) => switch (p.montoADevolver) {
    null => null,
    final d => formatearMonto(monto: d.monto, moneda: d.moneda.value),
  };

  static String detalleDe(PreviaDeRetiro p) {
    if (p.montoADevolver == null) {
      return TextosDeTramitesDelGrupo.nadaQueDevolver;
    }
    if (p.momento == PreviaDeRetiroMomentoEnum.AL_INSTANTE) {
      return TextosDeTramitesDelGrupo.devolucionSinArrancar;
    }
    return TextosDeTramitesDelGrupo.devolucionAlCierre(
      p.desde == null ? null : Fecha.formatearDia(p.desde!),
    );
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final previa = ref.watch(previaDeRetiroProvider(grupoId));
    return Tarjeta(
      child: previa.when(
        skipLoadingOnRefresh: false,
        loading: () => Semantics(
          label: TextosDeTramitesDelGrupo.calculando,
          child: const EsqueletoBrillante(child: Esqueleto(filas: 2)),
        ),
        error: (e, _) => EstadoError(
          titulo: TextosDeTramitesDelGrupo.noSePudoCalcular,
          error: e,
          reintentar: () => ref.invalidate(previaDeRetiroProvider(grupoId)),
        ),
        data: (p) {
          final importe = importeDe(p);
          return Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                TextosDeTramitesDelGrupo.siTeRetirasAhora,
                style: Tipo.etiqueta.copyWith(color: t.text2),
              ),
              if (importe != null) ...[
                const SizedBox(height: Espacio.s1),
                Text(
                  TextosDeTramitesDelGrupo.teDevolvemos(
                    importe,
                    exacto: p.momento == PreviaDeRetiroMomentoEnum.AL_INSTANTE,
                  ),
                  style: Tipo.cifra.copyWith(color: t.text),
                ),
              ],
              const SizedBox(height: Espacio.s1),
              Text(
                detalleDe(p),
                style: Tipo.cuerpoChico.copyWith(color: t.text2),
              ),
            ],
          );
        },
      ),
    );
  }
}
