import 'package:flutter/material.dart';

import '../dinero/formatear.dart';
import '../tokens/tokens.dart';
import 'movimiento.dart';
import 'texto_de_monto.dart';

/// El importe como un rodillo: cuando el saldo cambia, **solo las cifras que cambiaron**
/// giran hacia arriba y las demás se quedan quietas (H5.S2.M2, «rodillo de cifra del saldo
/// al refrescar»).
///
/// Es dinero, así que las reglas de [MontoQueSube] valen igual y están probadas en
/// `rodillo_de_cifras_test.dart`:
///
/// - **El reposo es el importe real.** Después de la animación —o si se destruye a mitad—
///   lo que se lee es el saldo, nunca una cifra intermedia: cada casilla termina en su
///   carácter final.
/// - **El lector de pantalla recibe el valor final desde el primer frame**, no el giro.
/// - **Mismo importe, nada se mueve.** Refrescar y que el saldo no haya cambiado no hace girar nada.
/// - **Respeta «reducir movimiento»**: la cifra nueva aparece de una vez.
/// - Las casillas se alinean desde la derecha: si el saldo pasa de `999,00` a `1.000,00`
///   los centavos siguen siendo los mismos y no giran sin motivo.
class RodilloDeCifras extends StatelessWidget {
  const RodilloDeCifras({
    super.key,
    required this.monto,
    required this.moneda,
    this.etiqueta,
    this.estilo,
    this.duracion = Movimiento.entrada,
    this.decimalesDiscretos = false,
    this.colorDeDecimales,
  });

  /// El importe como cadena del contrato (`^-?\d+\.\d{2}$`).
  final String monto;
  final String moneda;

  /// Lo que el lector de pantalla dice antes de la cifra («Saldo disponible»).
  final String? etiqueta;
  final TextStyle? estilo;
  final Duration duracion;

  /// Los decimales (de la coma en adelante) más chicos y en [colorDeDecimales]: solo aspecto,
  /// cada casilla sigue siendo el carácter del importe real. Igual que `TextoDeMonto`.
  final bool decimalesDiscretos;
  final Color? colorDeDecimales;

  @override
  Widget build(BuildContext context) {
    final base = estilo ?? Theme.of(context).textTheme.titleLarge!;
    final estiloDeCifra = base.copyWith(
      fontFamily: Fuente.display,
      fontFeatures: const [FontFeature.tabularFigures()],
    );
    final texto = formatearMonto(monto: monto, moneda: moneda);
    final caracteres = texto.characters.toList();
    final largo = caracteres.length;
    final tiempo = duracionPara(context);
    final coma = decimalesDiscretos ? caracteres.lastIndexOf(',') : -1;
    final tamano = estiloDeCifra.fontSize;
    final estiloDeDecimales = estiloDeCifra.copyWith(
      color: colorDeDecimales ?? Tokens.of(context).text2,
      fontSize: tamano == null ? null : tamano * TextoDeMonto.escalaDeDecimales,
    );
    return Semantics(
      label: montoParaLectura(monto: monto, moneda: moneda, etiqueta: etiqueta),
      excludeSemantics: true,
      child: RepaintBoundary(
        child: Row(
          mainAxisSize: MainAxisSize.min,
          textBaseline: TextBaseline.alphabetic,
          crossAxisAlignment: CrossAxisAlignment.baseline,
          children: [
            for (var i = 0; i < largo; i += 1)
              // La clave es la posición desde la derecha, no desde la izquierda.
              _Casilla(
                key: ValueKey('rodillo-${largo - 1 - i}'),
                caracter: caracteres[i],
                estilo: coma >= 0 && i >= coma
                    ? estiloDeDecimales
                    : estiloDeCifra,
                duracion: tiempo,
              ),
          ],
        ),
      ),
    );
  }

  Duration duracionPara(BuildContext context) => duracion == Duration.zero
      ? Duration.zero
      : reducirMovimiento(context)
      ? Duration.zero
      : duracion;
}

class _Casilla extends StatelessWidget {
  const _Casilla({
    super.key,
    required this.caracter,
    required this.estilo,
    required this.duracion,
  });

  final String caracter;
  final TextStyle estilo;
  final Duration duracion;

  @override
  Widget build(BuildContext context) => ClipRect(
    child: AnimatedSwitcher(
      duration: duracion,
      switchInCurve: Movimiento.llega,
      switchOutCurve: Movimiento.sale,
      transitionBuilder: (hijo, animacion) {
        final entra = hijo.key == ValueKey(caracter);
        // Lo que llega sube desde abajo; lo que se va sigue hacia arriba.
        final desplazamiento = Tween<Offset>(
          begin: entra ? const Offset(0, 1) : const Offset(0, -1),
          end: Offset.zero,
        ).animate(animacion);
        return SlideTransition(
          position: desplazamiento,
          child: FadeTransition(opacity: animacion, child: hijo),
        );
      },
      layoutBuilder: (actual, anteriores) => Stack(
        alignment: Alignment.center,
        children: [...anteriores, ?actual],
      ),
      child: Text(caracter, key: ValueKey(caracter), style: estilo),
    ),
  );
}
