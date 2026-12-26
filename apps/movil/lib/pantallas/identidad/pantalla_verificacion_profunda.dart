import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/moleculas/cuerpo_con_pie.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/cu03_declarar_cargo_publico.dart';
import 'formulario_de_cargo_publico.dart';
import 'llevar_a_la_vista.dart';
import 'textos_de_tramites.dart';

/// CU-03 — la persona declara si ejerce o ejerció un cargo público. No sube el nivel de
/// verificación: eso es CU-02 y lo resuelve un analista de Cumplimiento.
class PantallaDeVerificacionProfunda extends ConsumerStatefulWidget {
  const PantallaDeVerificacionProfunda({super.key});

  @override
  ConsumerState<PantallaDeVerificacionProfunda> createState() =>
      _PantallaDeVerificacionProfundaState();
}

class _PantallaDeVerificacionProfundaState
    extends ConsumerState<PantallaDeVerificacionProfunda> {
  final _cargo = TextEditingController();
  final _institucion = TextEditingController();
  final _aviso = GlobalKey();
  bool? _esPep;
  bool _enviando = false;
  bool _otraVez = false;
  ResultadoDeLaDeclaracion? _resultado;

  @override
  void dispose() {
    _cargo.dispose();
    _institucion.dispose();
    super.dispose();
  }

  bool get _completa =>
      _esPep == false ||
      (_esPep == true &&
          _cargo.text.trim().isNotEmpty &&
          _institucion.text.trim().isNotEmpty);

  Future<void> _confirmar() async {
    if (_enviando) return;
    setState(() {
      _enviando = true;
      _resultado = null;
    });
    final r = await ref.read(declararCargoPublicoProvider)(
      esPep: _esPep!,
      cargo: _cargo.text,
      institucion: _institucion.text,
    );
    if (!mounted) return;
    setState(() {
      _enviando = false;
      _resultado = r;
      if (r is DeclaracionRegistrada) _empezarDeNuevo(otraVez: false);
    });
    llevarALaVista(_aviso);
  }

  void _empezarDeNuevo({required bool otraVez}) {
    _otraVez = otraVez;
    _esPep = null;
    _cargo.clear();
    _institucion.clear();
  }

  @override
  Widget build(BuildContext context) {
    final lista = ref.watch(declaracionRegistradaProvider) && !_otraVez;
    return Scaffold(
      // Cabecera grande que se compacta al desplazar (ADR-053, H4.S2.M6).
      body: PantallaConCabecera(
        // Otra clave al terminar: el resultado se ve entero, desde arriba y con la cabecera
        // desplegada, aunque se haya bajado para escribir.
        key: ValueKey(lista),
        titulo: TextosDeTramites.pepCabecera,
        // El pie (`BarraDeAccion`) respeta el área segura de abajo por su cuenta.
        cuerpo: SafeArea(
          top: false,
          bottom: false,
          // UX-M-14: con texto > 1,3× el pie entra al desplazamiento.
          child: CuerpoConPie(
            relleno: const EdgeInsets.all(Espacio.s4),
            cuerpo: lista ? _registrada() : _pregunta(),
            pie: BarraDeAccion(
              hijo: lista
                  ? Boton(
                      texto: TextosDeTramites.pepVolver,
                      variante: BotonVariante.primario,
                      expandido: true,
                      onPressed: () => context.canPop()
                          ? context.pop()
                          : context.go('/billetera/inicio'),
                    )
                  : Boton(
                      texto: TextosDeTramites.pepConfirmar,
                      variante: BotonVariante.primario,
                      expandido: true,
                      cargando: _enviando,
                      motivoDeBloqueo: _completa
                          ? null
                          : _esPep == null
                          ? TextosDeTramites.pepBloqueo
                          : TextosDeTramites.pepFaltaDetalle,
                      onPressed: _completa && !_enviando ? _confirmar : null,
                    ),
            ),
          ),
        ),
      ),
    );
  }

  List<Widget> _registrada() => [
    Semantics(
      liveRegion: true,
      child: const IntroDePantalla(
        icono: IconosDeMarca.listo,
        titulo: TextosDeTramites.pepLista,
        explicacion: TextosDeTramites.pepListaDetalle,
      ),
    ),
    Boton(
      texto: TextosDeTramites.pepOtraVez,
      variante: BotonVariante.secundario,
      expandido: true,
      onPressed: () => setState(() => _empezarDeNuevo(otraVez: true)),
    ),
  ];

  List<Widget> _pregunta() {
    final r = _resultado;
    final rechazo = r is DeclaracionRechazada ? r.mensaje : null;
    return [
      const IntroDePantalla(
        icono: IconosDeMarca.expediente,
        titulo: TextosDeTramites.pepTitulo,
        explicacion: TextosDeTramites.pepExplicacion,
      ),
      if (r is DeclaracionEnDuda || rechazo != null) ...[
        Semantics(
          key: _aviso,
          liveRegion: true,
          child: Alerta(
            titulo: rechazo ?? TextosDeTramites.pepEnDuda,
            detalle: rechazo == null ? TextosDeTramites.pepEnDudaDetalle : null,
            tono: rechazo == null ? Tono.aviso : Tono.error,
          ),
        ),
        const SizedBox(height: Espacio.s3),
      ],
      FormularioDeCargoPublico(
        esPep: _esPep,
        cargo: _cargo,
        institucion: _institucion,
        habilitado: !_enviando,
        onRespuesta: (v) => setState(() => _esPep = v),
        // Al corregir se va lo que el servidor dijo del intento anterior.
        onChanged: () => setState(() => _resultado = null),
      ),
    ];
  }
}
