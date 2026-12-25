import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../dominio/verificacion_contrato.dart';

const String _descargaCruda = String.fromEnvironment('DESCARGA_APP');

/// De dónde se baja la app nueva (`--dart-define=DESCARGA_APP=https://...`), o `null` si el build no lo dice.
final direccionDeDescargaProvider = Provider<Uri?>((_) {
  final uri = Uri.tryParse(_descargaCruda);
  return uri != null && uri.scheme == 'https' && uri.host.isNotEmpty
      ? uri
      : null;
});

final abrirDescargaProvider = Provider<Future<bool> Function(Uri)>(
  (_) =>
      (uri) => launchUrl(uri, mode: LaunchMode.externalApplication),
);

/// Aviso angosto y no bloqueante cuando el servidor exige actualizar la app: lo que hay debajo se sigue usando.
class CapaDeAvisoDeContrato extends ConsumerStatefulWidget {
  const CapaDeAvisoDeContrato({super.key, required this.child});

  final Widget? child;

  @override
  ConsumerState<CapaDeAvisoDeContrato> createState() =>
      _CapaDeAvisoDeContratoState();
}

class _CapaDeAvisoDeContratoState extends ConsumerState<CapaDeAvisoDeContrato> {
  bool _noAbrio = false;

  Future<void> _abrir(Uri descarga) async {
    var abrio = false;
    try {
      abrio = await ref.read(abrirDescargaProvider)(descarga);
    } on Object {
      abrio = false;
    }
    if (mounted) setState(() => _noAbrio = !abrio);
  }

  String _comoActualizar(Uri? descarga) {
    if (descarga != null) return 'Tocá «Actualizar», bajala e instalala.';
    return kIsWeb
        ? 'Volvé a cargar la página para usarla.'
        : 'Actualizala para seguir operando sin problemas.';
  }

  @override
  Widget build(BuildContext context) {
    final child = widget.child;
    final estado = ref.watch(verificacionContratoProvider).asData?.value;
    if (estado != EstadoContrato.desactualizado || child == null) {
      return child ?? const SizedBox.shrink();
    }
    final descarga = ref.watch(direccionDeDescargaProvider);
    final colores = Theme.of(context).colorScheme;
    // En oscuro `errorContainer` es translúcido: se mezcla acá para que el contraste no dependa de lo que haya detrás.
    final fondo = Color.alphaBlend(
      colores.errorContainer,
      Theme.of(context).scaffoldBackgroundColor,
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Material(
          color: fondo,
          child: SafeArea(
            bottom: false,
            // Con letra muy grande, el aviso se desplaza: nunca ocupa más de un tercio y siempre se ve el resto.
            child: ConstrainedBox(
              constraints: BoxConstraints(
                maxHeight: MediaQuery.sizeOf(context).height / 3,
              ),
              child: SingleChildScrollView(
                padding: const EdgeInsets.symmetric(
                  horizontal: 16,
                  vertical: 8,
                ),
                child: Wrap(
                  alignment: WrapAlignment.spaceBetween,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    Text(
                      _noAbrio
                          ? 'No pudimos abrir la descarga. Entrá desde el '
                                'navegador a $descarga'
                          : 'Hay una versión nueva de AportaYa. '
                                '${_comoActualizar(descarga)}',
                      style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: colores.onErrorContainer,
                      ),
                    ),
                    if (descarga != null)
                      TextButton(
                        style: TextButton.styleFrom(
                          foregroundColor: colores.onErrorContainer,
                        ),
                        onPressed: () => _abrir(descarga),
                        child: const Text('Actualizar'),
                      ),
                  ],
                ),
              ),
            ),
          ),
        ),
        // La franja ya dejó libre la muesca: que la pantalla de abajo no la cuente otra vez.
        Expanded(
          child: MediaQuery.removePadding(
            context: context,
            removeTop: true,
            child: child,
          ),
        ),
      ],
    );
  }
}
