import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/errores.dart';
import '../../../proveedores/sesion.dart';
import 'capturas_del_expediente.dart';
import 'envio_del_alta.dart';
import 'modelo_alta.dart';
import 'resguardo_de_verificacion.dart';
import 'verificacion_celular.dart';
import 'verificacion_correo.dart';
import 'vigencia_del_contacto.dart';

/// En qué paso está el alta; la petición la arma [Registro] y cada paso se pinta solo.
class AltaNotifier extends Notifier<EstadoAlta> {
  @override
  EstadoAlta build() {
    ref.watch(generacionDeSesionProvider);
    return inicioDelAlta(ref, (oyente) => listenSelf(oyente)); // R-B-01, R-B-10
  }

  void actualizarDatos(DatosPersonales datos) => state = state.copiarCon(
    datos: datos,
    limpiarVerificacion: cambioElContacto(ref, state.datos, datos),
  );

  void elegirContrasena(String clave) =>
      state = state.copiarCon(contrasena: clave);
  void confirmarCelular() => state = state.copiarCon(codigoConfirmado: true);
  void caducarConfirmacion() => state = sinContactoConfirmado(ref, state);

  Future<bool> solicitarCodigoCorreo({bool nuevo = false}) async {
    if (state.enviandoCodigo) return false;
    if (!nuevo && state.verificacionCorreoId != null) return true;
    state = state.copiarCon(enviandoCodigo: true);
    try {
      final solicitud = await ref
          .read(verificacionCorreoProvider)
          .solicitar(state.datos.correo, nueva: nuevo);
      ref.read(vigenciaDelCorreoProvider).hasta = solicitud.venceEn;
      state = state.copiarCon(
        verificacionCorreoId: solicitud.id,
        destinoVerificacion: solicitud.destino,
        codigoConfirmado: solicitud.confirmada,
      );
      return true;
    } on VerificacionCorreoException catch (e) {
      state = state.copiarCon(errorCodigo: e.mensaje, trazaId: e.trazaId);
      return false;
    } on Object {
      state = state.copiarCon(
        errorCodigo: 'No pudimos enviar el codigo. Intenta nuevamente.',
      );
      return false;
    }
  }

  Future<void> confirmarCodigoCorreo(String codigo) async {
    final id = state.verificacionCorreoId;
    if (id == null || state.verificandoCodigo) return;
    state = state.copiarCon(verificandoCodigo: true);
    try {
      final confirmacion = await ref
          .read(verificacionCorreoProvider)
          .confirmar(id: id, correo: state.datos.correo, codigo: codigo);
      if (confirmacion.onboardingIncompleto == true &&
          confirmacion.borrador != null) {
        state = state.restaurarDesdeBorrador(confirmacion.borrador!);
      } else {
        // Sin borrador ni clave es «continuar» sin nada guardado: al paso 1.
        final paso = state.contrasena.isEmpty ? PasoAlta.cuenta : null;
        state = state.copiarCon(codigoConfirmado: true, paso: paso);
      }
    } on VerificacionCorreoException catch (e) {
      state = state.copiarCon(errorCodigo: e.mensaje, trazaId: e.trazaId);
    } on Object {
      state = state.copiarCon(errorCodigo: 'No pudimos comprobar el codigo.');
    }
  }

  Future<void> registrarCaptura(CaraDelCarril cara, Captura captura) async {
    final capturas = await state.capturas.reemplazarCaptura(cara, captura);
    state = state.copiarCon(capturas: capturas);
  }

  Future<void> quitarCaptura(CaraDelCarril cara) async {
    final anterior = state.capturas.porCara[cara];
    await anterior?.eliminarArchivoLocal();
    state = state.copiarCon(capturas: state.capturas.sinCaptura(cara));
  }

  // Al abandonar la pantalla, no al transferir las fotos al seguimiento.
  Future<void> abandonar() async {
    if (!ref.mounted) return; // se cerró todo: no queda alta que vaciar
    final capturas = state.capturas; // se borran después de vaciar el alta
    reiniciar();
    await capturas.eliminarArchivosLocales();
  }

  void actualizarPerfilTransaccional({
    required String origen,
    required String detalleDelOrigen,
    required String actividad,
    required String detalleDeLaActividad,
    required double? monto,
  }) => state = state.copiarCon(
    origenDeFondos: origen,
    detalleDelOrigen: detalleDelOrigen,
    actividadEconomica: actividad,
    detalleDeLaActividad: detalleDeLaActividad,
    montoMensualEstimado: monto,
  );

  /// Vacía el asistente al cerrar el alta: que el siguiente no herede los datos.
  void reiniciar() {
    ref.read(resguardoDeVerificacionProvider).olvidar();
    ref.invalidate(celularProvider);
    state = const EstadoAlta();
  }

  void siguiente() {
    final orden = state.orden;
    final i = orden.indexOf(state.paso);
    if (i < orden.length - 1) {
      state = state.copiarCon(paso: orden[i + 1]);
      unawaited(guardarBorrador());
    }
  }

  Future<void> guardarBorrador() async {
    final id = state.verificacionCorreoId;
    // Antes de confirmar el correo el servidor siempre lo rechaza (AP-CU01-09).
    if (id == null || !state.codigoConfirmado) return;
    await ref
        .read(verificacionCorreoProvider)
        .guardarBorrador(id: id, borrador: aBorradorOnboarding(state));
  }

  void atras() {
    // Quien saltó la verificación y vuelve reencuentra el carnet: puede verificarse.
    if (state.sinVerificacion && state.paso == PasoAlta.datos) {
      state = state.copiarCon(
        paso: PasoAlta.documento,
        modo: ModoDelAlta.completo,
      );
      return;
    }
    final orden = state.orden;
    final i = orden.indexOf(state.paso);
    if (i > 0) state = state.copiarCon(paso: orden[i - 1]);
  }

  /// «Saltar por ahora»: cuenta sin verificar; las fotos sacadas se borran.
  Future<void> saltarVerificacion() async {
    final capturas = state.capturas;
    state = state.copiarCon(
      modo: ModoDelAlta.sinVerificacion,
      paso: PasoAlta.datos,
      capturas: const CapturasDelExpediente(),
    );
    await capturas.eliminarArchivosLocales();
  }

  /// Verificación desde adentro; si se retoma (R-B-01), sigue donde estaba.
  void empezarSoloVerificacion() {
    if (state.modo == ModoDelAlta.soloVerificacion) return;
    state = const EstadoAlta(
      paso: PasoAlta.documento,
      modo: ModoDelAlta.soloVerificacion,
    );
  }

  /// CU-01 · `POST /usuarios` ([enviarElAlta]); acá solo vive el estado de envío.
  Future<ResultadoDelAlta> enviarAlServidor() async {
    if (state.enviando) return const ResultadoDelAlta();
    state = state.copiarCon(enviando: true);
    final r = await enviarElAlta(ref, state);
    state = state.copiarCon(
      paso: switch (r.campoError) {
        CampoDeErrorApi.contrasena => PasoAlta.cuenta,
        CampoDeErrorApi.fechaExpiracion => PasoAlta.documento,
        CampoDeErrorApi.nombres ||
        CampoDeErrorApi.apellidos ||
        CampoDeErrorApi.fechaNacimiento => PasoAlta.datos,
        null => state.paso,
      },
      error: r.error,
      campoError: r.campoError,
      trazaId: r.trazaId,
    );
    if (faltaConfirmarElContacto(r.codigo)) caducarConfirmacion();
    return r;
  }
}

final altaProvider = NotifierProvider<AltaNotifier, EstadoAlta>(
  AltaNotifier.new,
);
