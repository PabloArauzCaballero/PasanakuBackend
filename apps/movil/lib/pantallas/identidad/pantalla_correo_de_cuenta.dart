import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/campo_contrasena.dart';
import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/correo_del_perfil.dart';
import 'dominio/validaciones.dart';
import 'reenvio_con_espera.dart';
import 'textos_del_alta.dart';
import 'textos_del_correo.dart';

/// CU-09 §6 — agregar o cambiar el correo de la cuenta.
class PantallaCorreoDeCuenta extends ConsumerStatefulWidget {
  const PantallaCorreoDeCuenta({super.key});

  @override
  ConsumerState<PantallaCorreoDeCuenta> createState() =>
      _PantallaCorreoDeCuentaState();
}

class _PantallaCorreoDeCuentaState
    extends ConsumerState<PantallaCorreoDeCuenta> {
  final _correo = TextEditingController();
  final _clave = TextEditingController();
  var _intentado = false;

  @override
  void dispose() {
    _correo.dispose();
    _clave.dispose();
    super.dispose();
  }

  void _enviar() {
    setState(() => _intentado = true);
    if (errorCorreo(_correo.text) != null || _clave.text.isEmpty) return;
    ref.read(correoDelPerfilProvider.notifier).pedir(_correo.text, _clave.text);
  }

  @override
  Widget build(BuildContext context) {
    final estado = ref.watch(correoDelPerfilProvider);
    return Scaffold(
      body: PantallaConCabecera(
        key: ValueKey(estado.paso),
        titulo: TextosDelCorreo.titulo,
        cuerpo: SafeArea(
          top: false,
          child: ListView(
            padding: const EdgeInsets.all(Espacio.s4),
            children: [
              if (estado.error != null) ...[
                Alerta(titulo: estado.error!, tono: Tono.error),
                const SizedBox(height: Espacio.s3),
              ],
              ...switch (estado.paso) {
                PasoDelCorreo.datos => _datos(estado),
                PasoDelCorreo.codigo => _codigo(estado),
                PasoDelCorreo.listo => _listo(context),
              },
            ],
          ),
        ),
      ),
    );
  }

  List<Widget> _datos(EstadoCorreoDelPerfil estado) => [
    const IntroDePantalla(
      icono: IconosDeMarca.correo,
      titulo: TextosDelCorreo.titulo,
      explicacion: TextosDelCorreo.explicacion,
    ),
    Campo(
      etiqueta: TextosDelCorreo.correo,
      controlador: _correo,
      tipoDeTeclado: TextInputType.emailAddress,
      capitalizacion: TextCapitalization.none,
      autocorreccion: false,
      error: _intentado ? errorCorreo(_correo.text) : null,
    ),
    const SizedBox(height: Espacio.s3),
    CampoContrasena(
      etiqueta: TextosDelCorreo.clave,
      controlador: _clave,
      error: estado.errorDeClave,
    ),
    const SizedBox(height: Espacio.s3),
    const Alerta(titulo: TextosDelCorreo.antesDeConfirmar, tono: Tono.aviso),
    const SizedBox(height: Espacio.s5),
    Boton(
      texto: estado.enCurso ? TextosDelCorreo.enviando : TextosDelCorreo.enviar,
      variante: BotonVariante.primario,
      expandido: true,
      cargando: estado.enCurso,
      onPressed: estado.enCurso ? null : _enviar,
    ),
  ];

  List<Widget> _codigo(EstadoCorreoDelPerfil estado) => [
    MergeSemantics(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          const Text(TextosDelCorreo.revisa),
          Text(estado.destino, style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: Espacio.s2),
          const Text(TextosDelCodigoDeAlta.revisaSpam),
        ],
      ),
    ),
    const SizedBox(height: Espacio.s3),
    // El campo confirma solo al completarse: la advertencia va antes.
    const Alerta(titulo: TextosDelCorreo.antesDeConfirmar, tono: Tono.aviso),
    const SizedBox(height: Espacio.s4),
    CampoOTP(
      // Un código nuevo empieza con los casilleros vacíos.
      key: ValueKey(estado.id),
      ejemplo: TextosDelAlta.ejemploCodigo,
      onCompleto: ref.read(correoDelPerfilProvider.notifier).confirmar,
    ),
    if (estado.enCurso)
      Semantics(
        liveRegion: true,
        child: Text(
          estado.comprobando
              ? TextosDelCorreo.comprobando
              : TextosDelCorreo.enviando,
        ),
      ),
    const SizedBox(height: Espacio.s3),
    // El reenvío vuelve a pedir la contraseña: si no coincide, se escribe de nuevo acá.
    if (estado.errorDeClave != null) ...[
      CampoContrasena(
        etiqueta: TextosDelCorreo.clave,
        controlador: _clave,
        error: estado.errorDeClave,
      ),
      const SizedBox(height: Espacio.s3),
    ],
    // El mismo pedido de antes: el servidor responde igual sea de quien sea el correo.
    ReenvioConEspera(
      texto: TextosDelCorreo.pedirOtroCodigo,
      desde: estado.reenviarDesde,
      habilitado: !estado.enCurso,
      onReenviar: () => ref
          .read(correoDelPerfilProvider.notifier)
          .pedir(estado.correo, _clave.text),
    ),
    const SizedBox(height: Espacio.s5),
    Boton(
      texto: TextosDelCorreo.otroCorreo,
      variante: BotonVariante.fantasma,
      expandido: true,
      onPressed: estado.enCurso
          ? null
          : ref.read(correoDelPerfilProvider.notifier).otroCorreo,
    ),
  ];

  List<Widget> _listo(BuildContext context) => [
    Semantics(
      liveRegion: true,
      child: const IntroDePantalla(
        icono: IconosDeMarca.listo,
        titulo: TextosDelCorreo.listo,
        explicacion: TextosDelCorreo.listoDetalle,
      ),
    ),
    const SizedBox(height: Espacio.s5),
    Boton(
      texto: TextosDelCorreo.volver,
      variante: BotonVariante.secundario,
      expandido: true,
      onPressed: () => Navigator.of(context).maybePop(),
    ),
  ];
}
