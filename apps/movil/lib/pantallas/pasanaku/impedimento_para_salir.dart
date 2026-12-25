import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/errores.dart';
import '../../dominio/errores_del_retiro_del_grupo.dart';
import '../soporte/tickets/accesos_a_soporte.dart';
import 'aporte/acceso_al_aporte.dart';
import 'aporte/dominio/obligacion_abierta.dart';
import 'aporte/dominio/totales_por_moneda.dart';
import 'textos_de_tramites_del_grupo.dart';

/// Por qué la persona todavía no puede salir del grupo, con el importe ya escrito.
class Impedimento {
  const Impedimento({
    required this.titulo,
    required this.detalle,
    this.porCuotaVencida = false,
  });
  final String titulo;
  final String detalle;
  final bool porCuotaVencida;

  /// Lo que contestó el servidor al pedir el retiro. Su importe manda: incluye lo que venció y
  /// todavía está en su plazo de gracia, que la app no distingue por el estado de la cuota.
  static Impedimento? delRechazo(Object? error) {
    if (error is! ErrorDeApi) return null;
    final i = error.importe;
    final importe = i == null
        ? null
        : formatearMonto(monto: i.monto, moneda: i.moneda);
    return switch (error.codigo) {
      cuotaVencidaParaSalir => _porCuota(importe),
      yaCobroYLeFalta => Impedimento(
        titulo: TextosDeTramitesDelGrupo.yaCobroTitulo,
        detalle: TextosDeTramitesDelGrupo.yaCobroDetalle(importe),
      ),
      _ => null,
    };
  }

  /// Antes de pedirlo: si el servidor ya marca una cuota vencida, no se le hace llenar el
  /// formulario para después rechazarlo.
  static Impedimento? deLasCuotas(List<ObligacionAbierta>? abiertas) {
    final vencidas = [
      for (final o in abiertas ?? const <ObligacionAbierta>[])
        if (o.vencida) o,
    ];
    if (vencidas.isEmpty) return null;
    return _porCuota(
      totalesPorMoneda(vencidas)
          .map((x) => formatearMonto(monto: x.monto, moneda: x.moneda))
          .join(' + '),
    );
  }

  static Impedimento _porCuota(String? importe) => Impedimento(
    titulo: TextosDeTramitesDelGrupo.cuotaVencidaTitulo,
    detalle: TextosDeTramitesDelGrupo.cuotaVencidaDetalle(importe),
    porCuotaVencida: true,
  );
}

/// Cuánto debe, el botón para pagarlo y cómo hablar con soporte.
class ImpedimentoParaSalir extends StatelessWidget {
  const ImpedimentoParaSalir({
    super.key,
    required this.impedimento,
    required this.grupoId,
    required this.participanteId,
  });
  final Impedimento impedimento;
  final String grupoId;
  final String participanteId;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      Semantics(
        liveRegion: true,
        child: Alerta(
          titulo: impedimento.titulo,
          detalle:
              '${impedimento.detalle}\n${TextosDeTramitesDelGrupo.siguesEnElGrupo}',
          tono: Tono.aviso,
        ),
      ),
      const SizedBox(height: Espacio.s4),
      AccesoAlAporte(
        participanteId: participanteId,
        yaVencio: impedimento.porCuotaVencida,
      ),
      Boton(
        key: const ValueKey('retiro-soporte'),
        texto: TextosDeTramitesDelGrupo.hablarConSoporte,
        icono: IconosDeMarca.chat,
        expandido: true,
        // A la URL va solo el identificador del grupo; el importe no (regla 90.2.2).
        onPressed: () => context.push(
          Uri(
            path: rutaNuevoTicket,
            queryParameters: {
              'referenciaTipo': 'GRUPO',
              'referenciaId': grupoId,
            },
          ).toString(),
        ),
      ),
    ],
  );
}
