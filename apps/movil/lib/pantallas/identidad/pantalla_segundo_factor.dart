import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:url_launcher/url_launcher.dart';

import 'dominio/cu04_enrolar_totp.dart';
import 'textos_del_segundo_factor.dart';

/// CU-04 · inscribir el segundo factor (TOTP). Se llega desde «Activar mi segundo factor» en el retiro. La clave se
/// muestra una sola vez; el código se confirma contra el servidor y recién entonces el factor queda activo.
class PantallaSegundoFactor extends ConsumerStatefulWidget {
  const PantallaSegundoFactor({super.key});

  @override
  ConsumerState<PantallaSegundoFactor> createState() =>
      _PantallaSegundoFactorState();
}

class _PantallaSegundoFactorState extends ConsumerState<PantallaSegundoFactor> {
  String _codigo = '';
  bool _copiada = false;

  ({String titulo, String detalle})? _aviso(FallaDelEnrolamiento f) =>
      switch (f) {
        FallaDelEnrolamiento.yaInscripto => (
          titulo: TextosSegundoFactor.tituloYaInscripto,
          detalle: TextosSegundoFactor.detalleYaInscripto,
        ),
        FallaDelEnrolamiento.codigoIncorrecto => (
          titulo: TextosSegundoFactor.tituloCodigoIncorrecto,
          detalle: TextosSegundoFactor.detalleCodigoIncorrecto,
        ),
        FallaDelEnrolamiento.enrolamientoInexistente => (
          titulo: TextosSegundoFactor.tituloEnrolamientoVencido,
          detalle: TextosSegundoFactor.detalleEnrolamientoVencido,
        ),
        FallaDelEnrolamiento.sinConexion => (
          titulo: TextosSegundoFactor.tituloSinConexion,
          detalle: TextosSegundoFactor.detalleSinConexion,
        ),
        FallaDelEnrolamiento.otra => (
          titulo: TextosSegundoFactor.tituloOtra,
          detalle: TextosSegundoFactor.detalleOtra,
        ),
      };

  @override
  Widget build(BuildContext context) {
    final e = ref.watch(enrolarTotpProvider);
    final notifier = ref.read(enrolarTotpProvider.notifier);
    final t = Tokens.of(context);
    final aviso = e.falla == null ? null : _aviso(e.falla!);
    final pendiente =
        e.fase == FaseDelEnrolamiento.pendiente ||
        e.fase == FaseDelEnrolamiento.confirmando;
    final confirmando = e.fase == FaseDelEnrolamiento.confirmando;
    return Scaffold(
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
          child: ListView(
            children: [
              const CabeceraDeSeccion(titulo: TextosSegundoFactor.titulo),
              const SizedBox(height: Espacio.s3),
              if (e.fase == FaseDelEnrolamiento.activo) ...[
                const Alerta(
                  titulo: TextosSegundoFactor.listoTitulo,
                  detalle: TextosSegundoFactor.listoDetalle,
                  tono: Tono.ok,
                ),
                const SizedBox(height: Espacio.s4),
                Boton(
                  texto: TextosSegundoFactor.volver,
                  variante: BotonVariante.primario,
                  expandido: true,
                  onPressed: () => context.pop(),
                ),
              ] else ...[
                Text(
                  TextosSegundoFactor.explicacion,
                  style: Tipo.cuerpo.copyWith(color: t.text2),
                ),
                const SizedBox(height: Espacio.s4),
                if (aviso != null) ...[
                  Alerta(
                    titulo: aviso.titulo,
                    detalle: aviso.detalle,
                    tono: Tono.error,
                  ),
                  const SizedBox(height: Espacio.s4),
                ],
                if (!pendiente)
                  Boton(
                    texto: e.fase == FaseDelEnrolamiento.iniciando
                        ? TextosSegundoFactor.preparando
                        : TextosSegundoFactor.empezar,
                    variante: BotonVariante.primario,
                    expandido: true,
                    cargando: e.fase == FaseDelEnrolamiento.iniciando,
                    onPressed: e.falla == FallaDelEnrolamiento.yaInscripto
                        ? null
                        : notifier.iniciar,
                  ),
                if (pendiente) ...[
                  Semantics(
                    header: true,
                    child: Text(
                      TextosSegundoFactor.paso1,
                      style: Tipo.titulo3.copyWith(color: t.text),
                    ),
                  ),
                  const SizedBox(height: Espacio.s2),
                  Text(
                    TextosSegundoFactor.paso1Detalle,
                    style: Tipo.cuerpo.copyWith(color: t.text2),
                  ),
                  const SizedBox(height: Espacio.s3),
                  Semantics(
                    label: TextosSegundoFactor.etiquetaClave,
                    child: SelectableText(
                      e.semilla ?? '',
                      style: Tipo.cifra.copyWith(color: t.text),
                    ),
                  ),
                  const SizedBox(height: Espacio.s3),
                  Boton(
                    texto: _copiada
                        ? TextosSegundoFactor.claveCopiada
                        : TextosSegundoFactor.copiarClave,
                    variante: BotonVariante.secundario,
                    expandido: true,
                    onPressed: () async {
                      await Clipboard.setData(
                        ClipboardData(text: e.semilla ?? ''),
                      );
                      if (mounted) setState(() => _copiada = true);
                    },
                  ),
                  const SizedBox(height: Espacio.s2),
                  Boton(
                    texto: TextosSegundoFactor.abrirApp,
                    variante: BotonVariante.secundario,
                    expandido: true,
                    onPressed: e.uriOtpauth == null
                        ? null
                        : () => launchUrl(
                            Uri.parse(e.uriOtpauth!),
                            mode: LaunchMode.externalApplication,
                          ),
                  ),
                  const SizedBox(height: Espacio.s5),
                  Semantics(
                    header: true,
                    child: Text(
                      TextosSegundoFactor.paso2,
                      style: Tipo.titulo3.copyWith(color: t.text),
                    ),
                  ),
                  const SizedBox(height: Espacio.s3),
                  CampoOTP(
                    etiqueta: TextosSegundoFactor.etiquetaCodigo,
                    habilitado: !confirmando,
                    onCambio: (c) => setState(() => _codigo = c),
                    onCompleto: (c) {
                      _codigo = c;
                      notifier.confirmar(c);
                    },
                  ),
                  const SizedBox(height: Espacio.s4),
                  Boton(
                    texto: confirmando
                        ? TextosSegundoFactor.confirmando
                        : TextosSegundoFactor.confirmar,
                    variante: BotonVariante.primario,
                    expandido: true,
                    cargando: confirmando,
                    motivoDeBloqueo: _codigo.length == 6
                        ? null
                        : 'Escribí los 6 números del código.',
                    onPressed: _codigo.length == 6 && !confirmando
                        ? () => notifier.confirmar(_codigo)
                        : null,
                  ),
                ],
              ],
            ],
          ),
        ),
      ),
    );
  }
}
