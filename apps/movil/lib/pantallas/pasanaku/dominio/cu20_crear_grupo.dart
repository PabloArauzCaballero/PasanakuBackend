import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';
import '../../../proveedores/idempotencia.dart';
import '../../../proveedores/sesion.dart';
import 'etapa_minima.dart';
import 'mis_grupos.dart';

/// CU-20 · crear grupo y congelar tarifario. El grupo nace `BORRADOR`: esta pantalla
/// solo dispara la creación, nunca muestra un precio propio — el que se congela lo
/// calcula `tarifas` y llega en `fondoPorPeriodo` (invariante 10, cero constantes
/// de tarifa en el cliente).
class CrearGrupo extends AsyncNotifier<SalidaGrupo?> {
  static const formularioId = 'cu20-crear-grupo';

  /// El servidor dijo que esta clave ya creó otro grupo.
  bool _claveYaUsada = false;

  @override
  Future<SalidaGrupo?> build() async {
    ref.watch(generacionDeSesionProvider);
    // La etapa elegida vive lo que vive el formulario, no lo que vive su selector: el
    // selector está en un ListView perezoso y se desmonta al desplazarse. Sin esta
    // escucha la elección se liberaba y `enviar` mandaba la etapa propia, más alta.
    ref.listen(etapaMinimaElegidaProvider, (_, _) {});
    // La clave ya usada se suelta recién al salir: acá adentro, un segundo toque con otra clave crearía otro grupo.
    // Tras un corte sin respuesta no se suelta: no se sabe si el grupo se creó.
    _claveYaUsada = false;
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    ref.onDispose(() {
      if (_claveYaUsada) idempotencia.cerrarAlSalir(formularioId);
    });
    return null;
  }

  Future<void> enviar({
    required String nombre,
    required String montoAporte,
    required EntradaGrupoPeriodicidadEnum periodicidad,
    required int cupos,
    required int diaCobro,
    required DateTime fechaDeInicio,
    String? topeRecargoMora,
  }) async {
    if (state.isLoading) return;
    state = const AsyncLoading<SalidaGrupo?>();
    final dio = ref.read(dioProvider);
    // Se toman antes de esperar: si la persona sale, `ref` ya no sirve y la respuesta igual cierra su intento.
    final contenedor = ref.container;
    final idempotencia = ref.read(idempotenciaProvider.notifier);
    final clave = idempotencia.claveDe(formularioId);
    // La elige el selector del formulario; nula = la etapa actual de quien organiza.
    final etapaMinima = ref.read(etapaMinimaElegidaProvider);
    try {
      final r = await DefaultApi(dio).crearGrupo(
        idempotencyKey: clave,
        entradaGrupo: EntradaGrupo(
          nombre: nombre,
          montoAporte: Dinero(monto: montoAporte, moneda: DineroMonedaEnum.BOB),
          periodicidad: periodicidad,
          cupos: cupos,
          diaCobro: diaCobro,
          fechaDeInicio: fechaDeInicio,
          etapaMinima: etapaMinima,
          // Sin tope propio no viaja: rige el de la política general (R-GRP-24).
          topeRecargoMora: topeRecargoMora == null
              ? null
              : Dinero(monto: topeRecargoMora, moneda: DineroMonedaEnum.BOB),
        ),
      );
      idempotencia.cerrar(formularioId, clave: clave);
      if (!ref.mounted) {
        // Sin la pantalla nadie más pide la lista de nuevo, y el grupo ya existe.
        contenedor.invalidate(misGruposProvider);
        return;
      }
      state = AsyncData(r.data);
    } catch (e) {
      if (!ref.mounted) return;
      final rechazo = rechazoDeCrear(e, tope: topeRecargoMora);
      _claveYaUsada = _claveYaUsada || _esClaveYaUsada(rechazo);
      state = AsyncError(rechazo, StackTrace.current);
    }
  }
}

/// AP-CU20-07 (cupos o aporte por encima de lo que desbloquea la etapa) con los topes que
/// manda el servidor en `detalle.cuposMax` y `detalle.aporteMax` (`grupos.yaml`). Con
/// ellos la pantalla señala el campo que se pasó, en vez de un aviso genérico al pie.
class ExcesoDeEtapa extends ErrorDeApi {
  ExcesoDeEtapa(ErrorDeApi base, {this.cuposMax, this.aporteMax})
    : super(
        codigo: base.codigo,
        trazaId: base.trazaId,
        estado: base.estado,
        contexto: base.contexto,
        campoDelServidor: base.campoDelServidor,
      );

  final int? cuposMax;

  /// En la forma del contrato (`500.00`), nunca un `double`.
  final String? aporteMax;
}

/// AP-CU20-11 (tope del recargo fuera de lo admitido) con el `detalle.maximo` del servidor, si vino, y el tope que se mandó.
class TopeRechazado extends ErrorDeApi {
  TopeRechazado(ErrorDeApi base, {this.maximo, this.enviado})
    : super(
        codigo: base.codigo,
        trazaId: base.trazaId,
        estado: base.estado,
        contexto: base.contexto,
      );

  /// En la forma del contrato (`100.00`), nunca un `double`.
  final String? maximo;
  final String? enviado;
}

/// Desenvuelve el rechazo como [errorDeDominio], y al AP-CU20-07 y al AP-CU20-11 les suma sus topes.
Object rechazoDeCrear(Object e, {String? tope}) {
  final base = errorDeDominio(e);
  if (base is! ErrorDeApi) return base;
  final cuerpo = e is DioException ? e.response?.data : null;
  final detalle = cuerpo is Map ? cuerpo['detalle'] : null;
  if (base.codigo == 'AP-CU20-11') {
    final maximo = detalle is Map ? detalle['maximo'] : null;
    return TopeRechazado(
      base,
      maximo: maximo is String && _importe.hasMatch(maximo) ? maximo : null,
      enviado: tope,
    );
  }
  if (detalle is! Map) return base;
  if (base.codigo != 'AP-CU20-07') return base;
  final cupos = detalle['cuposMax'];
  final aporte = detalle['aporteMax'];
  return ExcesoDeEtapa(
    base,
    cuposMax: cupos is int ? cupos : null,
    aporteMax: aporte is String ? aporte : null,
  );
}

bool _esClaveYaUsada(Object e) => e is ErrorDeApi && e.codigo == 'AP-CU20-02';

/// El grupo puede estar creado aunque el alta haya fallado: la clave ya creó uno, o no hubo respuesta del servicio.
bool puedeHaberseCreado(Object error) {
  final estado = respuestaDelRechazo(error)?.estado;
  return estado == null || estado >= 500 || _esClaveYaUsada(error);
}

final _importe = RegExp(r'^\d+\.\d{2}$');

/// `autoDispose` (2026-10-20): al salir de la pantalla el resultado se olvida. Antes era
/// global y «Organizar un grupo nuevo» volvía a mostrar «Grupo creado» del anterior en
/// vez del formulario vacío.
final crearGrupoProvider =
    AsyncNotifierProvider.autoDispose<CrearGrupo, SalidaGrupo?>(CrearGrupo.new);
