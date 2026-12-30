import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/atomos/texto_grande.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/dato_con_icono.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'dominio/compra.dart';
import 'foto_de_la_oferta.dart';
import 'textos_de_la_tienda.dart';
import 'textos_de_mis_compras.dart';
import 'textos_del_reclamo.dart';

/// Una compra en un renglón: foto, en qué está (con texto, no solo color), qué, cuánto y a
/// quién. Tocarla abre [alTocar]. La usan la lista y la cabecera del seguimiento.
class FilaDeMiCompra extends StatelessWidget {
  const FilaDeMiCompra({
    super.key,
    required this.compra,
    required this.alTocar,
    this.etiqueta,
  });

  final Compra compra;
  final VoidCallback alTocar;

  /// Qué hace tocarla, para el lector, si no es ver la compra.
  final String? etiqueta;

  static Tono tonoDe(MiCompraEstadoEnum e) => switch (e) {
    MiCompraEstadoEnum.ENTREGA_CONFIRMADA ||
    MiCompraEstadoEnum.PAGADA => Tono.ok,
    MiCompraEstadoEnum.RETENIDA ||
    MiCompraEstadoEnum.PENDIENTE_RETENCION => Tono.info,
    MiCompraEstadoEnum.PAGO_FALLIDO => Tono.aviso,
    MiCompraEstadoEnum.RECHAZADA || MiCompraEstadoEnum.LIBERADA => Tono.neutro,
  };

  /// Lo que pasó, dibujado: «Para retirar» y «Sin terminar» comparten color y no se confunden.
  static IconData iconoDe(MiCompraEstadoEnum e) => switch (e) {
    MiCompraEstadoEnum.PENDIENTE_RETENCION ||
    MiCompraEstadoEnum.PAGO_FALLIDO => IconosDeMarca.enEspera,
    MiCompraEstadoEnum.RETENIDA => IconosDeMarca.inventario,
    MiCompraEstadoEnum.ENTREGA_CONFIRMADA ||
    MiCompraEstadoEnum.PAGADA => IconosDeMarca.listo,
    MiCompraEstadoEnum.RECHAZADA => IconosDeMarca.rechazado,
    MiCompraEstadoEnum.LIBERADA => IconosDeMarca.reverso,
  };

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final c = compra.base;
    final grande = esTextoGrande(context);
    final foto = SizedBox(
      // 80: con 96, «Entregada y pagada» no entraba en un renglón a 360 dp.
      width: Espacio.s7 + Espacio.s6,
      child: FotoDeLaOferta(url: c.imagenUrl, etiqueta: null),
    );
    final flecha = Icon(IconosDeMarca.seguir, size: Espacio.s5, color: t.text3);
    final textos = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        ChipEstado(
          texto: compra.conReclamo
              ? TextosDelReclamo.chip
              : TextosDeMisCompras.estado(c.estado),
          tono: compra.conReclamo ? Tono.aviso : tonoDe(c.estado),
          icono: compra.conReclamo ? IconosDeMarca.enEspera : iconoDe(c.estado),
        ),
        const SizedBox(height: Espacio.s1),
        Text(
          c.titulo,
          maxLines: 2,
          overflow: TextOverflow.ellipsis,
          style: Tipo.cuerpoFuerte.copyWith(color: t.text),
        ),
        Monto(
          monto: c.monto.monto,
          moneda: c.monto.moneda.value,
          etiqueta: TextosDeLaTienda.precio,
          estilo: Tipo.titulo3.copyWith(color: t.text),
        ),
        const SizedBox(height: Espacio.s1),
        DatoConIcono(
          icono: IconosDeMarca.tienda,
          texto: c.socio.nombre,
          lineas: 1,
        ),
      ],
    );
    return MergeSemantics(
      child: Semantics(
        button: true,
        hint: etiqueta,
        child: InkWell(
          key: ValueKey('compra-${c.compraId}'),
          onTap: alTocar,
          borderRadius: BorderRadius.circular(Radios.md),
          child: Padding(
            padding: const EdgeInsets.symmetric(vertical: Espacio.s3),
            // Con letra grande el estado se partía por el medio: la foto pasa arriba y el
            // texto toma todo el ancho.
            child: grande
                ? Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [foto, flecha],
                      ),
                      const SizedBox(height: Espacio.s2),
                      textos,
                    ],
                  )
                : Row(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      foto,
                      const SizedBox(width: Espacio.s3),
                      Expanded(child: textos),
                      const SizedBox(width: Espacio.s1),
                      flecha,
                    ],
                  ),
          ),
        ),
      ),
    );
  }
}
