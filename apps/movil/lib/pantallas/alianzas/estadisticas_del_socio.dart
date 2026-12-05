import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/moleculas/estrellas.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_del_socio.dart';

/// Las estadísticas del socio: calificación con su reparto por estrellas, ventas entregadas,
/// entrega promedio y ofertas a la venta. Las barras del reparto llevan su número escrito y su
/// frase para el lector: no dependen del largo ni del color.
class EstadisticasDelSocio extends StatelessWidget {
  const EstadisticasDelSocio({super.key, required this.perfil});
  final PerfilPublicoDeSocio perfil;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final c = perfil.calificacion;
    final d = c.distribucion;
    final reparto = {5: d.n5, 4: d.n4, 3: d.n3, 2: d.n2, 1: d.n1};
    final entrega = perfil.entregaPromedioDias;
    Widget dato(String etiqueta, String valor, Key key) => Expanded(
      child: Semantics(
        key: key,
        container: true,
        label: '$etiqueta: $valor',
        excludeSemantics: true,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(valor, style: Tipo.cifra.copyWith(color: t.text)),
            Text(etiqueta, style: Tipo.cuerpoChico.copyWith(color: t.text2)),
          ],
        ),
      ),
    );
    return Tarjeta(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            TextosDelSocio.calificacion,
            style: Tipo.campoEtiqueta.copyWith(color: t.text),
          ),
          const SizedBox(height: Espacio.s1),
          Estrellas(promedio: c.promedio, cantidad: c.cantidad),
          if (c.cantidad > 0) ...[
            const SizedBox(height: Espacio.s2),
            for (final MapEntry(key: estrellas, value: n) in reparto.entries)
              Semantics(
                container: true,
                label: TextosDelSocio.barra(estrellas, n),
                excludeSemantics: true,
                child: Padding(
                  padding: const EdgeInsets.only(bottom: Espacio.s1),
                  child: Row(
                    children: [
                      SizedBox(
                        width: Espacio.s5,
                        child: Text(
                          '$estrellas',
                          style: Tipo.cuerpoChico.copyWith(color: t.text2),
                        ),
                      ),
                      Expanded(
                        child: ClipRRect(
                          borderRadius: BorderRadius.circular(Radios.pill),
                          child: LinearProgressIndicator(
                            value: (n / c.cantidad).clamp(0, 1),
                            minHeight: Espacio.s2,
                            backgroundColor: t.surface2,
                            color: t.warn,
                          ),
                        ),
                      ),
                      SizedBox(
                        width: Espacio.s6,
                        child: Text(
                          '$n',
                          textAlign: TextAlign.end,
                          style: Tipo.cuerpoChico.copyWith(color: t.text2),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
          ],
          const SizedBox(height: Espacio.s3),
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              dato(
                TextosDelSocio.ventas,
                '${perfil.ventasConfirmadas}',
                const ValueKey('socio-ventas'),
              ),
              dato(
                TextosDelSocio.entrega,
                entrega == null
                    ? TextosDelSocio.sinEntregas
                    : TextosDelSocio.dias(entrega),
                const ValueKey('socio-entrega'),
              ),
              dato(
                TextosDelSocio.activas,
                '${perfil.publicacionesActivas}',
                const ValueKey('socio-activas'),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
