part of 'pantalla_registro.dart';

/// El cierre del alta: contrato aceptado → `POST /usuarios` → celebración → subida de
/// las fotos o ingreso. Vive aparte para que ningún archivo pase de 200 líneas; es
/// parte de la misma clase.
extension _CierreDelAlta on _PantallaDeRegistroState {
  Future<void> _irAlContratoYCrearLaCuenta() async {
    final notifier = ref.read(altaProvider.notifier);
    final aceptado = await context.push<bool>('/identidad/contrato');
    if (aceptado != true || !mounted) return;

    // Crea la cuenta con el contrato aceptado y la contraseña del paso 2.
    final resultado = await notifier.enviarAlServidor();
    if (!mounted) return;
    // Si falló, reintentar conserva la misma clave de idempotencia.
    final usuarioId = resultado.usuarioId;
    if (resultado.error != null || usuarioId == null) return;
    unawaited(ref.read(hapticaProvider).exito().catchError((Object _) {}));
    await mostrarCelebracionDeAlta(context);
    if (!mounted) return;

    final retorno = retornoDeInvitacion(
      GoRouterState.of(context).uri.queryParameters['volver'],
    );
    // Quien saltó la verificación no tiene fotos que subir: entra directo, y la
    // verificación se le pide cuando quiera mover dinero o entrar a un grupo.
    // Si no la saltó, las cinco fotos se suben con este `usuarioId` antes del
    // login (el alta no abre sesión). Se copian ANTES de `reiniciar()`, que las vacía.
    final sinVerificacion = ref.read(altaProvider).sinVerificacion;
    if (!sinVerificacion) {
      ref
          .read(seguimientoDelAltaProvider.notifier)
          .fijar(
            usuarioId,
            ref.read(altaProvider).capturas,
            tokenDeAlta: resultado.tokenDeAlta,
          );
    }
    _capturasTransferidas = true;
    notifier.reiniciar();
    ref.read(contratoProvider.notifier).reiniciar();
    final destino = sinVerificacion
        ? '/ingreso'
        : '/registro/subida?usuario=$usuarioId';
    final unir = destino.contains('?') ? '&' : '?';
    context.go(
      retorno == null
          ? destino
          : '$destino${unir}volver=${Uri.encodeComponent(retorno)}',
    );
  }
}
