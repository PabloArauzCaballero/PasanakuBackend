import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

/// Cómo se reparte el cobro en la pantalla: una columna en el celular, dos en una tableta.
///
/// - [principal]: la tarjeta protagonista (el QR, o el resultado).
/// - [secundario]: lo que va al lado o debajo (pasos, saldo, nota).
/// - [aviso]: un error; es lo primero que se lee.
/// - [accion]: la única acción del momento; en una columna va anclada abajo, fuera del scroll.
///
/// El contenido queda siempre en el mismo lugar del árbol, haya pie o no, para que el saldo no se
/// rearme al pasar de un estado a otro.
class DisposicionDelCobro extends StatelessWidget {
  const DisposicionDelCobro({
    super.key,
    required this.principal,
    required this.secundario,
    this.aviso,
    this.accion,
  });
  final Widget principal;
  final List<Widget> secundario;
  final Widget? aviso;
  final Widget? accion;

  /// Desde este ancho, la tarjeta y el resto van en dos columnas: en una tableta, una sola
  /// columna estirada deja el QR flotando en el medio y los textos en renglones larguísimos.
  static const anchoDeDosColumnas = Espacio.s7 * 14;

  /// El ancho máximo de todo el contenido, para que en pantallas grandes no se desparrame.
  static const anchoMaximo = Espacio.s7 * 20;

  @override
  Widget build(BuildContext context) {
    return LayoutBuilder(
      builder: (context, limites) {
        final dosColumnas = limites.maxWidth >= anchoDeDosColumnas;
        final lateral = Column(
          key: const ValueKey('columna-secundaria'),
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (dosColumnas && aviso != null) ...[
              aviso!,
              const SizedBox(height: Espacio.s5),
            ],
            ...secundario,
            if (dosColumnas && accion != null) ...[
              const SizedBox(height: Espacio.s5),
              accion!,
            ],
          ],
        );
        final contenido = SingleChildScrollView(
          padding: const EdgeInsets.symmetric(vertical: Espacio.s4),
          child: Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: anchoMaximo),
              child: dosColumnas
                  ? Row(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Expanded(child: principal),
                        const SizedBox(width: Espacio.s5),
                        Expanded(child: lateral),
                      ],
                    )
                  : Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        if (aviso != null) ...[
                          aviso!,
                          const SizedBox(height: Espacio.s5),
                        ],
                        principal,
                        const SizedBox(height: Espacio.s5),
                        lateral,
                      ],
                    ),
            ),
          ),
        );
        return Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Expanded(child: contenido),
            if (!dosColumnas && accion != null)
              Padding(
                padding: const EdgeInsets.only(
                  top: Espacio.s3,
                  bottom: Espacio.s4,
                ),
                child: accion,
              ),
          ],
        );
      },
    );
  }
}
