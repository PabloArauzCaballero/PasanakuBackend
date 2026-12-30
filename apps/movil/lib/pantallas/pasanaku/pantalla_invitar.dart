import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/selector_segmentado.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/moleculas/cuerpo_con_pie.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:aportaya_diseno/moleculas/pregunta.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/errores.dart';
import 'anular_invitacion.dart';
import 'dominio/cu69_invitar_al_grupo.dart';
import 'invitacion_creada.dart';
import 'invitaciones_pendientes.dart';
import 'limite_de_invitaciones.dart';
import 'textos_de_conversion.dart';
import 'textos_invitacion.dart';

const _canales = {'ENLACE': 'Enlace', 'SMS': 'SMS', 'WHATSAPP': 'WhatsApp'};

/// CU-69 · invitar a un contacto. El teléfono se valida con el mismo formato que
/// exige el contrato (`+591` y 8 dígitos); el servidor decide el resto (si está
/// suprimido, si ya es participante, etc.) — esta pantalla no adivina esas
/// respuestas, solo muestra el mensaje que vuelve.
///
/// La cabecera es la misma de «Organizar un grupo» (`CabeceraDeSeccion`, con la flecha
/// de volver en botón): antes llevaba un `AppBar` aparte y se leía como otra app.
class PantallaInvitar extends ConsumerStatefulWidget {
  const PantallaInvitar({super.key, required this.grupoId});
  final String grupoId;

  @override
  ConsumerState<PantallaInvitar> createState() => _PantallaInvitarState();
}

class _PantallaInvitarState extends ConsumerState<PantallaInvitar> {
  /// Los ocho dígitos que escribe quien invita; el `+591` ya está puesto en el campo.
  String _digitos = '';
  String _nombre = '';
  String _canal = 'ENLACE';

  /// A quién se mandó el último pedido de esta pantalla: el número del campo puede cambiar
  /// mientras se espera la respuesta.
  String? _pedidoA;

  static const _prefijo = '+591';
  String get _telefono => _digitos.isEmpty ? '' : '$_prefijo$_digitos';

  bool get _telefonoValido => RegExp(r'^\+591\d{8}$').hasMatch(_telefono);

  /// `AP-CU69-20`: el servidor no creó la invitación ni envió nada, así que reintentar es mandarla
  /// de nuevo con lo que ya está escrito.
  static bool _noSeCreo(Object? error) => _es(error, 'AP-CU69-20');
  static bool _es(Object? error, String codigo) =>
      error is ErrorDeApi && error.codigo == codigo;

  Future<void> _enviar() {
    if (ref.read(invitarAlGrupoProvider).isLoading) return Future.value();
    setState(() => _pedidoA = _telefono);
    return ref
        .read(invitarAlGrupoProvider.notifier)
        .enviar(
          grupoId: widget.grupoId,
          telefonoInvitado: _telefono,
          canal: EntradaInvitacionCanalEnum.values.byName(_canal),
          nombreSugerido: _nombre.isEmpty ? null : _nombre,
        );
  }

  void _empezarOtra() {
    setState(() {
      _digitos = '';
      _nombre = '';
      _pedidoA = null;
    });
    ref.invalidate(invitarAlGrupoProvider);
  }

  @override
  Widget build(BuildContext context) {
    final estado = ref.watch(invitarAlGrupoProvider);
    // Un pedido nuevo o fallido conserva el valor anterior, que es de otra invitación.
    final resultado = estado.isLoading || estado.hasError ? null : estado.value;
    final pedidoA = _pedidoA;

    return Scaffold(
      body: SafeArea(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const Padding(
              padding: EdgeInsets.symmetric(horizontal: Espacio.s4),
              child: CabeceraDeSeccion(titulo: TextosInvitacion.tituloInvitar),
            ),
            Expanded(
              child: resultado != null && pedidoA != null
                  ? InvitacionCreada(
                      resultado: resultado,
                      telefono: pedidoA,
                      canal: _canal,
                      alInvitarOtra: _empezarOtra,
                      anular: AnularInvitacion(
                        grupoId: widget.grupoId,
                        telefono: pedidoA,
                        alAnular: _empezarOtra,
                      ),
                    )
                  : _formulario(estado),
            ),
          ],
        ),
      ),
    );
  }

  // UX-M-14: con texto > 1,3× el pie entra al desplazamiento.
  Widget _formulario(AsyncValue<SalidaInvitacion?> estado) => CuerpoConPie(
    relleno: const EdgeInsets.all(Espacio.s4),
    cuerpo: [
      const IntroDePantalla(
        icono: IconosDeMarca.enviar,
        titulo: TextosDeConversion.invitarNumeroTitulo,
        explicacion: TextosDeConversion.invitarNumeroExplicacion,
      ),
      Pregunta(
        etiqueta: TextosInvitacion.telefonoInvitado,
        control: Campo(
          etiqueta: '',
          prefijo: _prefijo,
          tipoDeTeclado: TextInputType.phone,
          onChanged: (v) => setState(() => _digitos = v.trim()),
        ),
      ),
      const SizedBox(height: Espacio.s5),
      Pregunta(
        etiqueta: TextosInvitacion.nombreSugerido,
        control: Campo(
          etiqueta: '',
          onChanged: (v) => setState(() => _nombre = v),
        ),
      ),
      const SizedBox(height: Espacio.s5),
      Pregunta(
        etiqueta: TextosInvitacion.canalInvitacion,
        control: SelectorSegmentado<String>(
          opciones: _canales,
          valor: _canal,
          onChanged: (v) => setState(() => _canal = v),
        ),
      ),
      if (estado.hasError) ...[
        const SizedBox(height: Espacio.s4),
        if (_es(estado.error, 'AP-CU69-08'))
          LimiteDeInvitaciones(grupoId: widget.grupoId)
        else
          EstadoError(
            error: estado.error!,
            titulo: _noSeCreo(estado.error) ? TextosInvitacion.noSeCreo : null,
            reintentar: _noSeCreo(estado.error) && _telefonoValido
                ? _enviar
                : () => ref.invalidate(invitarAlGrupoProvider),
          ),
        // Ya hay una vigente para ese número: hay que anularla antes de mandar otra.
        if (_es(estado.error, 'AP-CU69-09') && _pedidoA != null)
          AnularInvitacion(
            grupoId: widget.grupoId,
            telefono: _pedidoA!,
            explicacion: TextosInvitacion.anularParaMandarOtra,
            alAnular: () => ref.invalidate(invitarAlGrupoProvider),
          ),
      ],
      InvitacionesPendientes(grupoId: widget.grupoId),
    ],
    pie: BarraDeAccion(
      hijo: Boton(
        texto: TextosInvitacion.enviarInvitacion,
        variante: BotonVariante.primario,
        expandido: true,
        cargando: estado.isLoading,
        motivoDeBloqueo: _telefonoValido
            ? null
            : TextosDeConversion.telefonoBloqueado,
        onPressed: _telefonoValido ? _enviar : null,
      ),
    ),
  );
}
