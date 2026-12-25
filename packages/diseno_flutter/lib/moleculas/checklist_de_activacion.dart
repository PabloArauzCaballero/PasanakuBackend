import 'package:flutter/material.dart';

import '../atomos/iconos_de_marca.dart';
import '../atomos/progreso.dart';
import '../moleculas/tarjeta.dart';
import '../tokens/tokens.dart';

/// Un paso de la activación: qué hacer, si ya está hecho y a dónde lleva tocarlo.
typedef PasoDeActivacion = ({
  String texto,
  bool completo,
  VoidCallback? alTocar,
});

/// **Checklist de activación de Inicio** (H7.S2.M1, `onboarding`): para quien recién llega,
/// los pasos que lo llevan a su primera recarga y su primer grupo. Se **oculta sola** cuando
/// todos están hechos o no hay pasos: nadie queda mirando una lista de tildes para siempre.
///
/// Es presentacional: la pantalla decide qué pasos hay y cuáles están completos desde los
/// datos reales (identidad verificada, grupos, movimientos). Acá no se inventa ningún estado.
///
/// - El estado nunca va solo por color: el paso hecho lleva tilde y la palabra «hecho» para
///   el lector; el pendiente, círculo vacío y «pendiente».
/// - Cada fila mide al menos 48 dp.
class ChecklistDeActivacion extends StatelessWidget {
  const ChecklistDeActivacion({
    super.key,
    required this.pasos,
    this.titulo = 'Empezá en tres pasos',
  });

  final List<PasoDeActivacion> pasos;
  final String titulo;

  @override
  Widget build(BuildContext context) {
    if (pasos.isEmpty || pasos.every((p) => p.completo)) {
      return const SizedBox.shrink();
    }
    final t = Tokens.of(context);
    final hechos = pasos.where((p) => p.completo).length;
    return Tarjeta(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Semantics(
            header: true,
            child: Text(
              titulo,
              style: Theme.of(
                context,
              ).textTheme.titleMedium?.copyWith(color: t.text),
            ),
          ),
          const SizedBox(height: Espacio.s1),
          Text(
            '$hechos de ${pasos.length} listos',
            style: Theme.of(
              context,
            ).textTheme.bodySmall?.copyWith(color: t.text2),
          ),
          const SizedBox(height: Espacio.s3),
          Progreso(
            valor: hechos / pasos.length,
            etiqueta: 'Pasos de inicio completados',
          ),
          const SizedBox(height: Espacio.s2),
          for (final paso in pasos) _Fila(paso: paso),
        ],
      ),
    );
  }
}

class _Fila extends StatelessWidget {
  const _Fila({required this.paso});

  final PasoDeActivacion paso;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final fila = ConstrainedBox(
      constraints: const BoxConstraints(minHeight: Espacio.s7),
      child: Row(
        children: [
          paso.completo
              ? Icon(IconosDeMarca.listo, color: t.brand, size: Espacio.s5)
              : Container(
                  width: Espacio.s5,
                  height: Espacio.s5,
                  decoration: BoxDecoration(
                    shape: BoxShape.circle,
                    border: Border.all(color: t.border, width: Borde.fino * 2),
                  ),
                ),
          const SizedBox(width: Espacio.s3),
          Expanded(
            child: Text(
              paso.texto,
              style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                color: paso.completo ? t.text2 : t.text,
                decoration: paso.completo ? TextDecoration.lineThrough : null,
              ),
            ),
          ),
        ],
      ),
    );
    final etiqueta = '${paso.texto}, ${paso.completo ? 'hecho' : 'pendiente'}';
    if (paso.completo || paso.alTocar == null) {
      return Semantics(label: etiqueta, excludeSemantics: true, child: fila);
    }
    return Semantics(
      button: true,
      label: etiqueta,
      excludeSemantics: true,
      child: InkWell(
        onTap: paso.alTocar,
        borderRadius: BorderRadius.circular(Radios.md),
        child: fila,
      ),
    );
  }
}
