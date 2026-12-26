import 'package:aportaya_diseno/atomos/campo_contrasena.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/moleculas/cuerpo_con_pie.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';

import 'dominio/cu09_cambiar_clave.dart';
import 'dominio/estado_sesion.dart' show sesionIdentidadProvider;
import 'dominio/validaciones.dart';
import 'llevar_a_la_vista.dart';
import 'textos.dart';
import 'textos_de_tramites.dart';

/// CU-09 — cambiar credenciales.
class PantallaDeContrasena extends ConsumerStatefulWidget {
  const PantallaDeContrasena({super.key});

  @override
  ConsumerState<PantallaDeContrasena> createState() =>
      _PantallaDeContrasenaState();
}

class _PantallaDeContrasenaState extends ConsumerState<PantallaDeContrasena> {
  final _actual = TextEditingController();
  final _nueva = TextEditingController();
  final _aviso = GlobalKey();
  bool _enviando = false;
  ResultadoDelCambio? _resultado;

  Future<void> _guardar() async {
    if (_enviando) return;
    setState(() {
      _enviando = true;
      _resultado = null;
    });
    final r = await ref.read(cambiarClaveProvider)(
      actual: _actual.text,
      nueva: _nueva.text,
    );
    if (!mounted) return;
    if (r is ClaveCambiada) {
      _actual.clear();
      _nueva.clear();
    }
    setState(() {
      _enviando = false;
      _resultado = r;
    });
    llevarALaVista(_aviso);
  }

  /// Al corregir un campo se va lo que el servidor dijo del intento anterior.
  void _editar(String _) => setState(() => _resultado = null);

  @override
  void dispose() {
    _actual.dispose();
    _nueva.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final lista = _resultado is ClaveCambiada;
    final valido =
        _actual.text.isNotEmpty && errorClaveNueva(_nueva.text) == null;
    final r = _resultado;
    final rechazo = r is ClaveRechazada ? r : null;
    return Scaffold(
      // Cabecera grande que se compacta al desplazar (ADR-053, H4.S2.M6).
      // La acción, anclada abajo como en pedir cupo: dentro del cuerpo, para que
      // suba con el teclado mientras se escribe.
      body: PantallaConCabecera(
        // Otra clave al terminar: «Tu contraseña cambió» se ve entero, desde arriba.
        key: ValueKey(lista),
        titulo: TextosIdentidad.tituloContrasenaNueva,
        // El pie (`BarraDeAccion`) respeta el área segura de abajo por su cuenta.
        cuerpo: SafeArea(
          top: false,
          bottom: false,
          // UX-M-14: con texto > 1,3× el pie entra al desplazamiento.
          child: CuerpoConPie(
            relleno: const EdgeInsets.all(Espacio.s4),
            cuerpo: [
              if (r is ClaveCambiada)
                Semantics(
                  liveRegion: true,
                  child: IntroDePantalla(
                    icono: IconosDeMarca.listo,
                    titulo: TextosDeTramites.contrasenaLista,
                    explicacion: r.cierraEsta
                        ? TextosDeTramites.contrasenaListaCierraEsta
                        : TextosDeTramites.contrasenaListaDetalle,
                  ),
                )
              else ...[
                const IntroDePantalla(
                  icono: IconosDeMarca.contrasena,
                  titulo: TextosDeTramites.contrasenaTitulo,
                  explicacion: TextosDeTramites.contrasenaExplicacion,
                ),
                if (r is CambioEnDuda || rechazo?.general != null) ...[
                  Alerta(
                    key: _aviso,
                    titulo:
                        rechazo?.general ?? TextosDeTramites.contrasenaEnDuda,
                    detalle: rechazo == null
                        ? TextosDeTramites.contrasenaEnDudaDetalle
                        : rechazo.detalle,
                    tono: rechazo == null ? Tono.aviso : Tono.error,
                  ),
                  const SizedBox(height: Espacio.s3),
                ],
                // Mientras se guarda no se corrige: el resultado es de lo que ya se mandó.
                ExcludeFocus(
                  excluding: _enviando,
                  child: AbsorbPointer(
                    absorbing: _enviando,
                    child: _campos(rechazo),
                  ),
                ),
              ],
            ],
            pie: BarraDeAccion(
              hijo: r is ClaveCambiada && r.cierraEsta
                  // La sesión ya no sirve: el perfil no se podría abrir.
                  ? Boton(
                      texto: TextosDeTramites.contrasenaVolverAEntrar,
                      variante: BotonVariante.primario,
                      expandido: true,
                      onPressed: () => ref
                          .read(sesionIdentidadProvider.notifier)
                          .cerrarSesion(),
                    )
                  : lista
                  ? Boton(
                      texto: TextosDeTramites.contrasenaVolver,
                      variante: BotonVariante.secundario,
                      expandido: true,
                      onPressed: () => Navigator.of(context).maybePop(),
                    )
                  : Boton(
                      texto: TextosDeTramites.contrasenaGuardar,
                      motivoDeBloqueo: valido
                          ? null
                          : TextosDeTramites.contrasenaBloqueo,
                      variante: BotonVariante.primario,
                      expandido: true,
                      cargando: _enviando,
                      onPressed: valido && !_enviando ? _guardar : null,
                    ),
            ),
          ),
        ),
      ),
    );
  }

  Widget _campos(ClaveRechazada? rechazo) => Tarjeta(
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        CampoContrasena(
          etiqueta: TextosIdentidad.contrasenaActual,
          controlador: _actual,
          error: rechazo?.actual,
          onChanged: _editar,
        ),
        const SizedBox(height: Espacio.s3),
        CampoContrasena(
          etiqueta: TextosIdentidad.contrasenaNueva,
          controlador: _nueva,
          fortaleza: fortalezaContrasena(_nueva.text),
          error:
              rechazo?.nueva ??
              (_nueva.text.isEmpty ? null : errorClaveNueva(_nueva.text)),
          onChanged: _editar,
        ),
      ],
    ),
  );
}
