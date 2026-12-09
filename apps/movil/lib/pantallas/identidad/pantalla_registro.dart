import 'dart:async';

import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/referencia_de_error.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/estado_alta.dart';
import 'dominio/estado_contrato.dart';
import 'dominio/comportamiento_de_pantalla_del_alta.dart';
import 'dominio/seguimiento_del_alta.dart';
import 'paso_contrato_de_alta.dart';
import 'pasos_alta/cabecera_de_fase.dart';
import 'pasos_alta/paso_clave_al_final.dart';
import 'pasos_alta/paso_cuenta.dart';
import 'pasos_alta/paso_correo.dart';
import 'pasos_alta/paso_documento.dart';
import 'pasos_alta/paso_datos.dart';
import 'pasos_alta/paso_perfil_transaccional.dart';
import 'pasos_alta/paso_retomar_alta.dart';
import 'pasos_alta/transicion_de_paso_alta.dart';
import 'mostrar_celebracion_de_alta.dart';
import 'textos.dart';
import 'textos_del_alta.dart';
import '../../navegacion/retorno_de_invitacion.dart';
import '../../proveedores/haptica.dart';

part 'pantalla_registro_cierre.dart';

/// CU-01, el alta en seis pasos y cuatro fases (D-1 de la maqueta). Un solo `Notifier`
/// (`AltaNotifier`) sabe en qué paso está; esta pantalla solo elige qué organismo
/// mostrar. **No es un `StatefulWidget` de 600 líneas** — cada paso es su propio
/// archivo en `pasos_alta/`.
class PantallaDeRegistro extends ConsumerStatefulWidget {
  const PantallaDeRegistro({super.key, this.continuar = false});

  /// Desde «Continuar mi registro» del login (§ continuar_alta.dart).
  final bool continuar;

  @override
  ConsumerState<PantallaDeRegistro> createState() => _PantallaDeRegistroState();
}

class _PantallaDeRegistroState extends ConsumerState<PantallaDeRegistro>
    with ComportamientoDePantallaDelAlta<PantallaDeRegistro> {
  var _capturasTransferidas = false;
  late final AltaNotifier _alta;

  @override
  void initState() {
    super.initState();
    _alta = ref.read(altaProvider.notifier);
  }

  @override
  void dispose() {
    // Diferido: al salir con `context.go` (p. ej. «Iniciar sesión» del retomar) el
    // `dispose` corre durante la reconstrucción, y ahí no se puede tocar un provider.
    if (!_capturasTransferidas) unawaited(Future.microtask(_alta.abandonar));
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final estado = ref.watch(altaProvider);
    final notifier = ref.read(altaProvider.notifier);
    ref.listen(altaProvider, alCambiarEstadoDelAlta);

    Widget cuerpo() => switch (estado.paso) {
      // Continuar: primero solo el correo y el código; si no había nada guardado,
      // el paso 1 de siempre, con el correo ya confirmado.
      PasoAlta.cuenta =>
        widget.continuar && !estado.codigoConfirmado
            ? const PasoRetomarAlta()
            : PasoCuenta(continuar: widget.continuar),
      PasoAlta.correo => const PasoCorreo(),
      PasoAlta.documento => const PasoDocumento(),
      PasoAlta.datos => const PasoDatos(),
      PasoAlta.actividad => const PasoActividad(),
      // Quien retomó no tiene clave (no se guarda en el borrador): la elige acá.
      PasoAlta.contrato
          when estado.contrasena.isEmpty &&
              estado.modo != ModoDelAlta.soloVerificacion =>
        const PasoClaveAlFinal(),
      PasoAlta.contrato => PasoContratoDeAlta(
        enviando: estado.enviando,
        onIrAlContrato: _irAlContratoYCrearLaCuenta,
      ),
    };

    final t = Tokens.of(context);
    final retomando = widget.continuar && !estado.codigoConfirmado;
    final errorArriba = estado.error ?? estado.errorCodigo;
    return Scaffold(
      appBar: AppBar(
        // Sin título, la pantalla arrancaba con una flecha suelta sobre una barra de
        // pasos: quien llega acá desde «Crear mi cuenta» no leía en ningún lado que
        // está creando una cuenta.
        title: const Text(TextosIdentidad.registroTitulo),
        leading: estado.numeroDePaso > 1
            ? BackButton(onPressed: notifier.atras)
            : null,
      ),
      // H6 (CORR-B): en tablet y escritorio el formulario no se estira a 1280 px.
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: anchoDelAlta),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      CabeceraDeFase(
                        numero: estado.numeroDeFase,
                        total: estado.totalDeFases,
                        titulo: estado.paso.fase.titulo,
                      ),
                    ],
                  ),
                ),
                Expanded(
                  child: SingleChildScrollView(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        // Una línea de contexto por paso (H6.S3.M4): qué se pide y qué se
                        // puede dejar para después. En el primero, la advertencia sobre
                        // estos campos; al retomar no: ahí la contraseña va al final.
                        // H6 (CORR-B): se desplaza con el formulario; fija arriba le
                        // quitaba a un teléfono chico un cuarto del alto útil.
                        if (introDelPaso(estado.paso, retomando: retomando)
                            case final intro?)
                          Padding(
                            key: const ValueKey('alta-intro-del-paso'),
                            padding: const EdgeInsets.fromLTRB(
                              Espacio.s4,
                              Espacio.s3,
                              Espacio.s4,
                              0,
                            ),
                            child: Text(
                              intro,
                              style: Tipo.cuerpoChico.copyWith(color: t.text2),
                            ),
                          ),
                        if (errorArriba != null)
                          Padding(
                            key: alertaErrorKey,
                            padding: const EdgeInsets.fromLTRB(
                              Espacio.s4,
                              Espacio.s4,
                              Espacio.s4,
                              0,
                            ),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.stretch,
                              children: [
                                Alerta(tono: Tono.error, titulo: errorArriba),
                                ReferenciaDeError(trazaId: estado.trazaId),
                              ],
                            ),
                          ),
                        TransicionDePasoAlta(
                          child: KeyedSubtree(
                            key: ValueKey(estado.paso),
                            child: cuerpo(),
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// Ancho máximo del alta en pantallas anchas: un formulario de una columna se lee
/// mejor a 560 dp que estirado al ancho de un monitor.
const double anchoDelAlta = 560;

/// La línea de contexto de cada paso, o `null` si el paso ya se explica solo: el primero
/// trae su advertencia (salvo al retomar), el del código dice adónde llegó, y el contrato
/// abre con «Último paso».
String? introDelPaso(PasoAlta paso, {bool retomando = false}) => switch (paso) {
  PasoAlta.cuenta => retomando ? null : TextosIdentidad.registroIntro,
  PasoAlta.correo => null,
  PasoAlta.documento => TextosDelAlta.introDocumento,
  PasoAlta.datos => TextosDelAlta.introDatos,
  PasoAlta.actividad => TextosDelAlta.introActividad,
  PasoAlta.contrato => null,
};
