import 'package:flutter/material.dart';

import '../atomos/entrada_de_estado.dart';
import '../atomos/iconos_de_marca.dart';
import '../atomos/movimiento.dart';
import '../errores.dart';
import '../tokens/tokens.dart';

/// Qué pasó en lenguaje humano, un botón de reintento y la traza para soporte.
/// Sin conexión es una variante: último estado conocido, operaciones bloqueadas.
///
/// Mismo tratamiento que `EstadoVacio` (ADR-053): ícono en un círculo del tono de error,
/// un [titulo] que nombra lo que pasó, la explicación y la acción. El mensaje del
/// backend nunca se muestra crudo: viene de un `ErrorPresentable` o es el genérico.
class EstadoError extends StatelessWidget {
  const EstadoError({
    super.key,
    required this.error,
    required this.reintentar,
    this.etiquetaDeTraza = 'Referencia',
    this.titulo,
  });

  final Object error;
  final VoidCallback reintentar;
  final String etiquetaDeTraza;

  /// Lo que pasó en pocas palabras; por omisión, según haya o no conexión.
  final String? titulo;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final presentable = error is ErrorPresentable
        ? error as ErrorPresentable
        : null;
    final sinConexion = presentable?.sinConexion ?? false;
    final mensaje =
        presentable?.mensaje ??
        'Algo salió mal de nuestro lado. Probá de nuevo en un momento.';
    final traza = presentable?.trazaId;
    return EntradaDeEstado(
      child: Padding(
        padding: const EdgeInsets.all(Espacio.s5),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            ExcludeSemantics(
              child: DecoratedBox(
                decoration: BoxDecoration(
                  color: t.errBg,
                  shape: BoxShape.circle,
                ),
                child: SizedBox.square(
                  dimension: Tactil.minimo + Espacio.s5,
                  child: Icon(
                    sinConexion
                        ? IconosDeMarca.sinConexion
                        : IconosDeMarca.falloDeCarga,
                    size: Espacio.s6,
                    color: t.errTexto,
                  ),
                ),
              ),
            ),
            const SizedBox(height: Espacio.s4),
            Semantics(
              header: true,
              child: Text(
                titulo ??
                    (sinConexion ? 'Sin conexión' : 'No pudimos cargarlo'),
                textAlign: TextAlign.center,
                style: Tipo.titulo3.copyWith(color: t.text),
              ),
            ),
            const SizedBox(height: Espacio.s1),
            Text(
              mensaje,
              textAlign: TextAlign.center,
              style: Tipo.cuerpo.copyWith(color: t.text2),
            ),
            if (traza != null && traza.isNotEmpty) ...[
              const SizedBox(height: Espacio.s2),
              Text(
                '$etiquetaDeTraza: $traza',
                style: Theme.of(
                  context,
                ).textTheme.bodySmall?.copyWith(color: t.text3),
              ),
            ],
            const SizedBox(height: Espacio.s4),
            _BotonDeReintento(onPressed: reintentar),
          ],
        ),
      ),
    );
  }
}

class _BotonDeReintento extends StatefulWidget {
  const _BotonDeReintento({required this.onPressed});

  final VoidCallback onPressed;

  @override
  State<_BotonDeReintento> createState() => _BotonDeReintentoState();
}

class _BotonDeReintentoState extends State<_BotonDeReintento>
    with SingleTickerProviderStateMixin {
  late final AnimationController _control = AnimationController(
    vsync: this,
    duration: Movimiento.reintento,
  );

  void _tocar() {
    if (!reducirMovimiento(context)) _control.forward(from: 0);
    widget.onPressed();
  }

  @override
  void dispose() {
    _control.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => FilledButton.icon(
    onPressed: _tocar,
    style: FilledButton.styleFrom(
      minimumSize: const Size(Tactil.minimo * 3, Tactil.minimo),
      // Reintentar es la acción principal de un error: verde (ADR-053, A2).
      backgroundColor: Tokens.of(context).verdeSolido,
      foregroundColor: Tokens.of(context).sobreVerdeSolido,
    ),
    icon: RotationTransition(
      turns: Tween<double>(begin: 0, end: 1).animate(_control),
      child: const Icon(IconosDeMarca.reintentar),
    ),
    label: const Text('Volver a intentar'),
  );
}
