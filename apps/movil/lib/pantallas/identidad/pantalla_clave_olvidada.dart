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
import 'campos_de_sesion.dart' show IdentificadorDeIngreso;
import 'clave_olvidada_lista.dart';
import 'clave_olvidada_pasos.dart';
import 'dominio/clave_del_alta.dart' show errorDeClaveRepetida;
import 'dominio/estado_clave_olvidada.dart';
import 'dominio/recuperacion_asistida.dart' show CodigoDeAsistida;
import 'dominio/validaciones.dart';
import 'textos_de_clave_olvidada.dart';

/// CU-09 §4-§5 — la persona olvidó su clave y todavía no ingresó.
///
/// Un solo recorrido en tres pasos: con qué celular o correo abrió la cuenta, el código que llega
/// a su correo junto con la clave nueva, y el cierre que dice qué cambió. Lo escrito no se pierde
/// si el servidor rechaza o se corta la red.
class PantallaDeClaveOlvidada extends ConsumerStatefulWidget {
  const PantallaDeClaveOlvidada({super.key, this.codigo});

  /// El que ya salió por una recuperación con ayuda (CU-09 §4b): empieza en el paso del código.
  final CodigoDeAsistida? codigo;

  @override
  ConsumerState<PantallaDeClaveOlvidada> createState() =>
      _PantallaDeClaveOlvidadaState();
}

class _PantallaDeClaveOlvidadaState
    extends ConsumerState<PantallaDeClaveOlvidada>
    with ConProteccionDePantalla<PantallaDeClaveOlvidada> {
  final _identificador = IdentificadorDeIngreso();
  final _codigo = TextEditingController();
  final _clave = TextEditingController();
  final _repetida = TextEditingController();

  @override
  void initState() {
    super.initState();
    if (widget.codigo case final codigo?) {
      Future<void>.microtask(() {
        if (!mounted) return;
        ref.read(estadoClaveOlvidadaProvider.notifier).continuarCon(codigo);
      });
    }
  }

  /// Con ayuda, otro código o empezar de nuevo se piden en la pantalla de la que se vino.
  bool get _conAyuda => widget.codigo != null;

  @override
  void dispose() {
    _identificador.dispose();
    _codigo.dispose();
    _clave.dispose();
    _repetida.dispose();
    super.dispose();
  }

  bool get _codigoYClaveValidos =>
      RegExp(r'^\d{8}$').hasMatch(_codigo.text) &&
      errorContrasena(_clave.text) == null &&
      errorDeClaveRepetida(_clave.text, _repetida.text) == null;

  void _atras(EstadoClaveOlvidada estado) {
    if (!_conAyuda &&
        estado.paso == PasoDeClaveOlvidada.codigo &&
        !estado.enviando) {
      _codigo.clear();
      ref.read(estadoClaveOlvidadaProvider.notifier).volverAEmpezar();
      return;
    }
    context.canPop() ? context.pop() : context.go('/ingreso');
  }

  @override
  Widget build(BuildContext context) {
    final estado = ref.watch(estadoClaveOlvidadaProvider);
    final n = ref.read(estadoClaveOlvidadaProvider.notifier);
    void redibujar() => setState(() {});
    final (cuerpo, pie) = switch (estado.paso) {
      PasoDeClaveOlvidada.quien => (
        PasoQuien(
          identificador: _identificador,
          estado: estado,
          onChanged: redibujar,
        ),
        Boton(
          texto: estado.enviando
              ? TextosDeClaveOlvidada.pidiendo
              : TextosDeClaveOlvidada.pedirCodigo,
          icono: IconosDeMarca.correo,
          variante: BotonVariante.primario,
          expandido: true,
          cargando: estado.enviando,
          motivoDeBloqueo: _identificador.valido
              ? null
              : TextosDeClaveOlvidada.quienBloqueo,
          onPressed: _identificador.valido
              ? () => n.pedir(_identificador.valor)
              : null,
        ),
      ),
      PasoDeClaveOlvidada.codigo => (
        PasoCodigoYClave(
          estado: estado,
          codigo: _codigo,
          clave: _clave,
          repetida: _repetida,
          onChanged: redibujar,
          onReenviar: () {
            if (_conAyuda) return _atras(estado);
            _codigo.clear();
            n.reenviar();
          },
          onOtroDato: () => _atras(estado),
        ),
        Boton(
          texto: estado.enviando
              ? TextosDeClaveOlvidada.cambiando
              : TextosDeClaveOlvidada.cambiar,
          icono: IconosDeMarca.contrasena,
          variante: BotonVariante.primario,
          expandido: true,
          cargando: estado.enviando,
          motivoDeBloqueo: _codigoYClaveValidos
              ? null
              : TextosDeClaveOlvidada.codigoBloqueo,
          onPressed: _codigoYClaveValidos
              ? () => n.confirmar(codigo: _codigo.text, claveNueva: _clave.text)
              : null,
        ),
      ),
      PasoDeClaveOlvidada.lista => (
        PasoLista(retirosDesde: estado.retirosDesde),
        Boton(
          texto: TextosDeClaveOlvidada.irAIngresar,
          icono: IconosDeMarca.ingresar,
          variante: BotonVariante.primario,
          expandido: true,
          onPressed: () => context.go('/ingreso'),
        ),
      ),
    };
    return PopScope(
      canPop: _conAyuda || estado.paso != PasoDeClaveOlvidada.codigo,
      onPopInvokedWithResult: (salio, _) {
        if (!salio) _atras(estado);
      },
      child: Scaffold(
        key: const Key('pantalla-clave-olvidada'),
        body: PantallaConCabecera(
          titulo: TextosDeClaveOlvidada.cabecera,
          alVolver: () => _atras(estado),
          // El cierre no tiene «atrás»: el código ya se usó.
          conVolver: estado.paso != PasoDeClaveOlvidada.lista,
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
      ),
    );
  }
}
