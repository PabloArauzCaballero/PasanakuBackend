import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/grupo_radio.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/cu07_mis_derechos.dart';
import '../../dominio/errores.dart' show ErrorDeApi;
import 'textos_de_derechos.dart';

/// CU-07 · pedir algo sobre mis datos. Si pido borrar, antes de enviar se dice qué obliga la ley a
/// conservar. Un fallo no borra lo escrito, y reintentar no abre dos pedidos.
class PantallaDePedirDerecho extends ConsumerStatefulWidget {
  const PantallaDePedirDerecho({super.key});

  @override
  ConsumerState<PantallaDePedirDerecho> createState() =>
      _PantallaDePedirDerechoState();
}

class _PantallaDePedirDerechoState
    extends ConsumerState<PantallaDePedirDerecho> {
  final _descripcion = TextEditingController();
  DerechoSobreDatos? _derecho;
  String? _errorDeDerecho;
  String? _errorDeDescripcion;
  String? _fallo;
  var _enviando = false;

  @override
  void dispose() {
    _descripcion.dispose();
    super.dispose();
  }

  bool _valido(MisDerechos m) {
    final largo = _descripcion.text.trim().length;
    final d = _derecho;
    setState(() {
      _fallo = null;
      _errorDeDerecho = d == null
          ? TextosDeDerechos.eligeUno
          : m.tieneAbierto(d)
          ? TextosDeDerechos.yaAbierto
          : null;
      _errorDeDescripcion = largo < 10 || largo > 400
          ? TextosDeDerechos.cortoOLargo
          : null;
    });
    return _errorDeDerecho == null && _errorDeDescripcion == null;
  }

  Future<void> _enviar(MisDerechos m) async {
    if (_enviando || !_valido(m)) return;
    setState(() => _enviando = true);
    try {
      await ref.read(pedirDerechoProvider)(_derecho!, _descripcion.text);
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text(
            '${TextosDeDerechos.enviadoTitulo}. ${TextosDeDerechos.enviado}',
          ),
        ),
      );
      context.pop();
    } on Object catch (e) {
      if (!mounted) return;
      setState(() {
        _enviando = false;
        if (e is ErrorDeApi && e.codigo == 'AP-CU07-04') {
          _errorDeDerecho = TextosDeDerechos.yaAbierto;
        } else {
          _fallo = e is ErrorPresentable
              ? e.mensaje
              : 'Probá de nuevo en un momento.';
        }
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDeDerechos.tituloPedir,
        cuerpo: SafeArea(
          top: false,
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(Espacio.s4),
            child: EstadoDePantalla<MisDerechos>(
              valor: ref.watch(misDerechosProvider),
              mensajeVacio: '',
              etiquetaDeCarga: TextosDeDerechos.cargando,
              esqueleto: const Esqueleto(filas: 5),
              reintentar: () => ref.invalidate(misDerechosProvider),
              exito: _formulario,
            ),
          ),
        ),
      ),
    );
  }

  Widget _formulario(MisDerechos m) {
    final t = Tokens.of(context);
    final chico = Tipo.cuerpoChico.copyWith(color: t.text2);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(
          TextosDeDerechos.quePedis,
          style: Tipo.cuerpoFuerte.copyWith(color: t.text),
        ),
        GrupoRadio<DerechoSobreDatos>(
          opciones: {
            for (final d in DerechoSobreDatos.values)
              d: TextosDeDerechos.nombre(d),
          },
          valor: _derecho,
          onChanged: (d) => setState(() {
            if (_enviando) return;
            _derecho = d;
            _errorDeDerecho = null;
          }),
        ),
        if (_errorDeDerecho case final e?)
          Semantics(
            liveRegion: true,
            child: Text(e, style: Tipo.cuerpoChico.copyWith(color: t.errTexto)),
          ),
        if (_derecho == DerechoSobreDatos.borrar) ...[
          const SizedBox(height: Espacio.s3),
          Alerta(
            titulo: TextosDeDerechos.conservaTitulo,
            detalle: [
              TextosDeDerechos.conservaExplicacion,
              for (final c in m.seConserva) '• ${TextosDeDerechos.conserva(c)}',
              TextosDeDerechos.borrarNoEsBaja,
            ].join('\n'),
            tono: Tono.aviso,
          ),
        ],
        const SizedBox(height: Espacio.s4),
        Campo(
          etiqueta: TextosDeDerechos.contanos,
          controlador: _descripcion,
          ayuda: TextosDeDerechos.contanosAyuda,
          error: _errorDeDescripcion,
          lineas: 4,
          habilitado: !_enviando,
          accionDeTeclado: TextInputAction.newline,
          onChanged: (_) {
            if (_errorDeDescripcion != null) {
              setState(() => _errorDeDescripcion = null);
            }
          },
        ),
        const SizedBox(height: Espacio.s3),
        Text(TextosDeDerechos.plazo(m.diasHabiles), style: chico),
        if (_fallo case final f?) ...[
          const SizedBox(height: Espacio.s3),
          Alerta(
            titulo: TextosDeDerechos.falloTitulo,
            detalle: f,
            tono: Tono.error,
          ),
        ],
        const SizedBox(height: Espacio.s5),
        Boton(
          texto: TextosDeDerechos.enviar,
          variante: BotonVariante.primario,
          expandido: true,
          cargando: _enviando,
          onPressed: () => _enviar(m),
        ),
      ],
    );
  }
}
