import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/moleculas/cuerpo_con_pie.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/proteccion_de_pantalla_dinero.dart';
import '../../navegacion/acceso_a_rutas.dart' show rutaDeClaveOlvidada;
import 'campos_de_sesion.dart' show IdentificadorDeIngreso;
import 'dominio/camara_identidad.dart';
import 'dominio/estado_recuperacion_asistida.dart';
import 'dominio/recuperacion_asistida.dart';
import 'dominio/validaciones.dart' show errorCorreo;
import 'recuperacion_asistida_fotos.dart';
import 'recuperacion_asistida_pasos.dart';
import 'textos_de_recuperacion_asistida.dart';

/// CU-09 §4b — quien cambió de teléfono o perdió el correo pide su cuenta, sin haber ingresado.
///
/// El pedido dura días: al volver, la pantalla retoma por donde iba. Lo escrito no se pierde si
/// algo falla.
class PantallaDeRecuperacionAsistida extends ConsumerStatefulWidget {
  const PantallaDeRecuperacionAsistida({super.key});

  @override
  ConsumerState<PantallaDeRecuperacionAsistida> createState() =>
      _PantallaDeRecuperacionAsistidaState();
}

class _PantallaDeRecuperacionAsistidaState
    extends ConsumerState<PantallaDeRecuperacionAsistida>
    with ConProteccionDePantalla<PantallaDeRecuperacionAsistida> {
  final _identificador = IdentificadorDeIngreso();
  final _correoNuevo = TextEditingController();
  final _codigo = TextEditingController();
  var _perdioAutenticador = false;

  @override
  void dispose() {
    _identificador.dispose();
    _correoNuevo.dispose();
    _codigo.dispose();
    super.dispose();
  }

  AsistidaNotifier get _n => ref.read(asistidaProvider.notifier);

  Future<void> _tomar(FotoDeRecuperacion foto) async {
    final ruta = await ref
        .read(camaraProvider)
        .capturar(esDocumento: foto != FotoDeRecuperacion.selfie);
    if (ruta != null && mounted) await _n.subir(foto, ruta);
  }

  Future<void> _elegirClave() async {
    final codigo = await _n.pedirCodigo();
    if (codigo == null || !mounted) return;
    await context.push(rutaDeClaveOlvidada, extra: codigo);
    if (mounted) await _n.actualizar();
  }

  void _empezar() {
    _codigo.clear();
    _n.empezarDeNuevo();
  }

  @override
  Widget build(BuildContext context) {
    final estado = ref.watch(asistidaProvider);
    void redibujar() => setState(() {});
    final (cuerpo, pie) = switch (estado.paso) {
      PasoAsistido.abriendo => (
        const SizedBox.shrink(),
        _boton(TextosDeAsistida.abriendo, null, cargando: true),
      ),
      PasoAsistido.datos => (
        PasoDatosDeAsistida(
          identificador: _identificador,
          correoNuevo: _correoNuevo,
          estado: estado,
          onChanged: redibujar,
          perdioAutenticador: _perdioAutenticador,
          onPerdioAutenticador: (v) => setState(() => _perdioAutenticador = v),
        ),
        _boton(
          estado.enviando
              ? TextosDeAsistida.siguiendo
              : TextosDeAsistida.seguir,
          _identificador.valido && errorCorreo(_correoNuevo.text.trim()) == null
              ? () => _n.pedir(
                  _identificador.valor,
                  _correoNuevo.text.trim(),
                  perdioAutenticador: _perdioAutenticador,
                )
              : null,
          icono: IconosDeMarca.correo,
          bloqueo: TextosDeAsistida.datosBloqueo,
          cargando: estado.enviando,
        ),
      ),
      PasoAsistido.codigo => (
        PasoCodigoDeAsistida(
          codigo: _codigo,
          estado: estado,
          onChanged: redibujar,
          onOtroCorreo: _empezar,
        ),
        _boton(
          estado.enviando
              ? TextosDeAsistida.confirmando
              : TextosDeAsistida.confirmar,
          _codigo.text.length == 8
              ? () => _n.confirmarCorreo(_codigo.text)
              : null,
          icono: IconosDeMarca.listo,
          bloqueo: TextosDeAsistida.codigoBloqueo,
          cargando: estado.enviando,
        ),
      ),
      PasoAsistido.fotos => (
        PasoFotosDeAsistida(estado: estado, onTomar: _tomar),
        _boton(
          estado.enviando ? TextosDeAsistida.enviando : TextosDeAsistida.enviar,
          estado.fotosCompletas && !estado.ocupado ? _n.enviar : null,
          icono: IconosDeMarca.enviar,
          bloqueo: TextosDeAsistida.fotosBloqueo,
          cargando: estado.enviando,
        ),
      ),
      PasoAsistido.seguimiento => (
        PasoSeguimientoDeAsistida(estado: estado),
        _pieDeSeguimiento(estado),
      ),
    };
    return Scaffold(
      key: const Key('pantalla-recuperacion-asistida'),
      body: PantallaConCabecera(
        titulo: TextosDeAsistida.cabecera,
        alVolver: () =>
            context.canPop() ? context.pop() : context.go('/ingreso'),
        cuerpo: SafeArea(
          top: false,
          bottom: false,
          child: CuerpoConPie(
            relleno: const EdgeInsets.all(Espacio.s4),
            cuerpo: [cuerpo],
            pie: BarraDeAccion(hijo: pie),
          ),
        ),
      ),
    );
  }

  Widget _pieDeSeguimiento(EstadoAsistida estado) =>
      switch (estado.seguimiento?.estado) {
        'LISTA' => _boton(
          TextosDeAsistida.pedirCodigo,
          _elegirClave,
          icono: IconosDeMarca.contrasena,
          cargando: estado.enviando,
        ),
        'COMPLETADA' || 'RECHAZADA' || 'FRENADA' || 'VENCIDA' => _boton(
          TextosDeAsistida.empezar,
          _empezar,
          icono: IconosDeMarca.reintentar,
        ),
        _ => _boton(
          estado.enviando
              ? TextosDeAsistida.actualizando
              : TextosDeAsistida.actualizar,
          _n.retomar,
          icono: IconosDeMarca.reintentar,
          cargando: estado.enviando,
        ),
      };

  Widget _boton(
    String texto,
    VoidCallback? onPressed, {
    IconData? icono,
    String? bloqueo,
    bool cargando = false,
  }) => Boton(
    texto: texto,
    icono: icono,
    variante: BotonVariante.primario,
    expandido: true,
    cargando: cargando,
    motivoDeBloqueo: onPressed == null ? bloqueo : null,
    onPressed: onPressed,
  );
}
