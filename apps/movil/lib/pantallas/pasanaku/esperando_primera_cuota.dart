import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_detalle_del_grupo.dart';
import 'textos_primera_cuota.dart';

/// M-04: el sorteo espera la primera cuota de cada cupo (R-GRP-20). Dice cuántos faltan
/// y quiénes, deja el botón de sortear apagado CON su motivo y ofrece volver a revisar
/// (el compromiso se reintenta con la misma clave de idempotencia).
class EsperandoPrimeraCuota extends StatelessWidget {
  const EsperandoPrimeraCuota({
    super.key,
    required this.detalle,
    required this.cuposPendientes,
    required this.revisando,
    required this.alRevisar,
  });
  final DetalleDelGrupo detalle;
  final List<int> cuposPendientes;
  final bool revisando;
  final VoidCallback alRevisar;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final nombres = {
      for (final i in detalle.integrantes)
        i.numero: i.nombre ?? TextosDetalleDelGrupo.sinNombre,
    };
    final total = detalle.integrantes.where((i) => i.cupoId != null).length;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Alerta(
          titulo: TextosPrimeraCuota.titulo(
            cuposPendientes.length,
            total == 0 ? detalle.cuposOcupados : total,
          ),
          detalle: TextosPrimeraCuota.detalle,
          tono: Tono.aviso,
        ),
        if (cuposPendientes.isNotEmpty) ...[
          const SizedBox(height: Espacio.s3),
          Text(
            TextosPrimeraCuota.quienFalta,
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          const SizedBox(height: Espacio.s1),
          for (final n in cuposPendientes)
            Padding(
              padding: const EdgeInsets.only(bottom: Espacio.s1),
              child: Text(
                TextosPrimeraCuota.cupo(
                  n,
                  nombres[n] ?? TextosDetalleDelGrupo.sinNombre,
                ),
                style: Tipo.cuerpo.copyWith(color: t.text),
              ),
            ),
        ],
        const SizedBox(height: Espacio.s4),
        const Boton(
          key: ValueKey('girar-ruleta'),
          texto: TextosDetalleDelGrupo.girar,
          variante: BotonVariante.primario,
          expandido: true,
          motivoDeBloqueo: TextosPrimeraCuota.motivoBloqueo,
          onPressed: null,
        ),
        const SizedBox(height: Espacio.s2),
        Boton(
          key: const ValueKey('revisar-primera-cuota'),
          texto: TextosPrimeraCuota.revisarDeNuevo,
          variante: BotonVariante.secundario,
          expandido: true,
          cargando: revisando,
          onPressed: revisando ? null : alRevisar,
        ),
      ],
    );
  }
}
