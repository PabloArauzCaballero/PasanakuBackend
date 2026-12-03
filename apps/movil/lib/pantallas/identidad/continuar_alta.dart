import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

/// Retomar un alta a medias desde el login.
///
/// El servidor guarda el borrador del alta y lo devuelve al confirmar un código del
/// mismo correo (`BorradorOnboardingRepositorio.resolverResultado`); no hay otra forma
/// de pedirlo. Por eso continuar es «el mismo correo + un código»: el alta ya lo
/// restaura al confirmar (`AltaNotifier.confirmarCodigoCorreo`). Lo que faltaba era la
/// puerta: desde el login no había cómo saber que se podía retomar.
abstract final class TextosContinuarAlta {
  static const pregunta = '¿Dejaste tu registro a medias?';
  static const enlace = 'Continuar mi registro';
  static const avisoTitulo = 'Seguís donde lo dejaste';
  static const avisoDetalle =
      'Escribí el correo con el que empezaste. Te mandamos un código y, al '
      'confirmarlo, volvés al paso donde quedaste con lo que ya habías cargado. '
      'La contraseña la elegís al final: por seguridad no la guardamos.';
  static const enviarCodigo = 'Enviarme el código';
  static const cuentaExistenteTitulo = 'Ese correo ya tiene una cuenta';
  static const cuentaExistenteDetalle =
      'Tu registro con ese correo ya está terminado. Entrá con tu correo y tu '
      'contraseña.';
  static const iniciarSesion = 'Iniciar sesión';
  static const claveAlFinalTitulo = 'Antes del contrato, tu contraseña';
  static const claveAlFinalDetalle =
      'Mientras el registro estaba a medias no guardamos tu contraseña. Elegí '
      'ahora la que vas a usar para entrar.';
  static const sinBorradorTitulo = 'No encontramos un registro a medias';
  static const sinBorradorDetalle =
      'Tu correo ya quedó confirmado. Completá tu celular y elegí una contraseña '
      'para seguir.';
}

/// La ruta del alta en modo continuar.
const rutaContinuarAlta = '/registro?continuar=1';

/// El enlace del login. Va debajo de «¿Todavía no tenés cuenta?»: es otra salida
/// hacia el alta, para quien ya la empezó.
class SesionContinuarAlta extends StatelessWidget {
  const SesionContinuarAlta({super.key});

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    // `Wrap`, como «¿Todavía no tenés cuenta?»: con letra grande pasa a dos líneas.
    return Wrap(
      alignment: WrapAlignment.center,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        Text(
          TextosContinuarAlta.pregunta,
          style: Tipo.cuerpoChico.copyWith(color: t.text2),
        ),
        TextButton(
          onPressed: () => context.push(rutaContinuarAlta),
          child: const Text(TextosContinuarAlta.enlace),
        ),
      ],
    );
  }
}

/// Lo que se ve arriba del paso de continuar: qué correo usar y cuándo se elige la
/// contraseña. Con [sinBorrador], que no había nada guardado para ese correo.
class AvisoDeContinuarAlta extends StatelessWidget {
  const AvisoDeContinuarAlta({super.key, this.sinBorrador = false});
  final bool sinBorrador;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(bottom: Espacio.s4),
    child: sinBorrador
        ? const Alerta(
            tono: Tono.info,
            titulo: TextosContinuarAlta.sinBorradorTitulo,
            detalle: TextosContinuarAlta.sinBorradorDetalle,
          )
        : const Alerta(
            tono: Tono.info,
            titulo: TextosContinuarAlta.avisoTitulo,
            detalle: TextosContinuarAlta.avisoDetalle,
          ),
  );
}
