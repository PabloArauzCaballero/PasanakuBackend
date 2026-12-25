import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/cu11_mis_retiros.dart';
import 'comprobante_de_pago.dart' show fechaYHora;
import 'comprobante_de_retiro.dart' show presentacionDe;
import 'textos.dart';
import 'textos_de_retiro.dart';

/// Los últimos retiros con su estado, para volver a uno que sigue en camino. Es secundario: sin
/// retiros o mientras carga no ocupa lugar; si no se pudo leer, lo dice y ofrece reintentar.
class RetirosRecientes extends ConsumerWidget {
  const RetirosRecientes({super.key, required this.cuentaId});
  final String cuentaId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final leidos = ref.watch(misRetirosProvider(cuentaId));
    final retiros = leidos.value ?? const <RetiroPropio>[];
    if (retiros.isEmpty && !leidos.hasError) return const SizedBox.shrink();
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const SizedBox(height: Espacio.s5),
        const TituloDeSeccion(titulo: TextosDeRetiro.recientes),
        if (retiros.isEmpty)
          Row(
            children: [
              Expanded(
                child: Text(
                  TextosDeRetiro.recientesNoLeidos,
                  style: Tipo.cuerpoChico.copyWith(
                    color: Tokens.of(context).text2,
                  ),
                ),
              ),
              Boton(
                texto: TextosBilletera.reintentar,
                variante: BotonVariante.enlace,
                onPressed: () => ref.invalidate(misRetirosProvider(cuentaId)),
              ),
            ],
          ),
        for (final r in retiros) ...[
          _Fila(retiro: r, cuentaId: cuentaId),
          const SizedBox(height: Espacio.s2),
        ],
      ],
    );
  }
}

class _Fila extends StatelessWidget {
  const _Fila({required this.retiro, required this.cuentaId});
  final RetiroPropio retiro;
  final String cuentaId;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final p = presentacionDe(retiro.etapa);
    return Tarjeta(
      onTap: () => context.pushNamed(
        'billetera.retiro',
        pathParameters: {'ordenId': retiro.ordenId},
        queryParameters: {'cuenta': cuentaId},
      ),
      child: Row(
        children: [
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Monto(
                  monto: retiro.cifraPrincipal,
                  moneda: retiro.moneda,
                  etiqueta: TextosDeRetiro.seguimiento,
                  estilo: Tipo.cuerpoFuerte.copyWith(color: t.text),
                ),
                if (retiro.solicitadoEn case final d?)
                  Text(
                    fechaYHora(d),
                    style: Tipo.cuerpoChico.copyWith(color: t.text2),
                  ),
                const SizedBox(height: Espacio.s2),
                ChipEstado(texto: p.titulo, tono: p.tono, icono: p.icono),
              ],
            ),
          ),
          Icon(IconosDeMarca.seguir, color: t.text3),
        ],
      ),
    );
  }
}
