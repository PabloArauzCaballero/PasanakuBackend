import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'aporte/dominio/situacion_del_aporte.dart';
import 'textos.dart';

/// El estado del aporte como **objeto protagonista** (ADR-053, crítica `roast-pantallas-hoy`):
/// el chip dice cómo estás, la cifra grande dice cuánto y cada número lleva su nombre a la
/// vista. Antes la deuda iba dentro de una oración y «lo que falta aportar» era un número
/// suelto que solo el lector de pantalla sabía qué era.
///
/// Sin color de alarma: una deuda es información, no una sirena (fintech-ux). El tono lo da
/// el chip, con texto.
class TarjetaDeAporte extends StatelessWidget {
  const TarjetaDeAporte({super.key, required this.e});
  final EstadoDelParticipante e;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final moneda = e.moneda.value;
    final situacion = situacionDelAporte(e);
    final etiqueta = situacion == SituacionDelAporte.conDeuda
        ? TextosPasanaku.etiquetaDeudaVigente
        : TextosPasanaku.etiquetaPorAportar;
    return Tarjeta(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          // UX-M-10: un solo estado, con prioridad deuda > cuota por pagar > al día. Antes
          // decía «Al día» con «Por aportar Bs 4,44» al lado.
          ChipEstado(
            texto: TextosDeSituacion.de(situacion),
            tono: switch (situacion) {
              SituacionDelAporte.conDeuda => Tono.aviso,
              SituacionDelAporte.porPagar => Tono.info,
              SituacionDelAporte.alDia => Tono.ok,
            },
          ),
          const SizedBox(height: Espacio.s4),
          if (situacion == SituacionDelAporte.alDia)
            Text(
              TextosPasanaku.alDiaTitulo,
              style: Tipo.titulo1.copyWith(color: t.text),
            )
          else ...[
            Text(etiqueta, style: Tipo.cuerpoChico.copyWith(color: t.text2)),
            const SizedBox(height: Espacio.s1),
            FittedBox(
              fit: BoxFit.scaleDown,
              alignment: Alignment.centerLeft,
              child: Monto(
                monto: situacion == SituacionDelAporte.conDeuda
                    ? e.deudaVigente
                    : e.porAportar,
                moneda: moneda,
                etiqueta: etiqueta,
                estilo: Tipo.cifraGrande.copyWith(color: t.text),
              ),
            ),
          ],
          const SizedBox(height: Espacio.s4),
          Divider(height: 1, color: t.border),
          const SizedBox(height: Espacio.s4),
          Wrap(
            spacing: Espacio.s5,
            runSpacing: Espacio.s3,
            children: [
              // R3-14: con cuota por pagar la cifra grande YA es «Por aportar»; la fila solo
              // se agrega cuando la cifra grande es la deuda.
              if (situacion == SituacionDelAporte.conDeuda)
                _Dato(
                  etiqueta: TextosPasanaku.etiquetaPorAportar,
                  valor: Monto(
                    monto: e.porAportar,
                    moneda: moneda,
                    etiqueta: TextosPasanaku.etiquetaPorAportar,
                    estilo: Tipo.cifra.copyWith(color: t.text),
                  ),
                ),
              _Dato(
                etiqueta: TextosPasanaku.etiquetaObligacionesAbiertas,
                valor: Text(
                  '${e.obligacionesAbiertas}',
                  style: Tipo.cifra.copyWith(color: t.text),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _Dato extends StatelessWidget {
  const _Dato({required this.etiqueta, required this.valor});
  final String etiqueta;
  final Widget valor;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return MergeSemantics(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(etiqueta, style: Tipo.cuerpoChico.copyWith(color: t.text2)),
          const SizedBox(height: Espacio.s1),
          valor,
        ],
      ),
    );
  }
}

/// La restricción como aviso propio, con el monto que la levanta; sin restricción, una línea
/// tranquila con escudo (lo bueno también se dice, pero sin gritar).
class AvisoDeRestriccion extends StatelessWidget {
  const AvisoDeRestriccion({
    super.key,
    required this.vigente,
    this.montoQueLaLevanta,
    this.accion,
  });
  final bool vigente;

  /// H6.S2.M1: lo que la persona puede hacer ya para levantarla (pagar la cuota abierta).
  /// Null cuando no hay una cuota con id para pagar: no se inventa un camino.
  final Widget? accion;

  /// Ya formateado, con espacio sin corte entre moneda y cifra; una suma por moneda.
  /// Null cuando el backend no informa deudas vivas: no se muestra ningún monto.
  final String? montoQueLaLevanta;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    if (vigente) {
      final monto = montoQueLaLevanta;
      return Alerta(
        titulo: TextosPasanaku.tituloRestriccion,
        detalle: monto == null
            ? TextosPasanaku.restriccionSinMonto
            : TextosPasanaku.levantaRestriccion(monto),
        tono: Tono.aviso,
        accion: accion,
      );
    }
    return MergeSemantics(
      child: Row(
        children: [
          Icon(IconosDeMarca.custodia, size: Espacio.s5, color: t.okTexto),
          const SizedBox(width: Espacio.s2),
          Expanded(
            child: Text(
              TextosPasanaku.sinRestriccion,
              style: Tipo.cuerpo.copyWith(color: t.text2),
            ),
          ),
        ],
      ),
    );
  }
}
