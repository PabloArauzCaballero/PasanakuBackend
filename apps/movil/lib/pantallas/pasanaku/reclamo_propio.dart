import 'package:aportaya_cliente_cumplimiento/aportaya_cliente_cumplimiento.dart';
import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cliente.dart';
import '../../proveedores/idempotencia.dart';
import '../../proveedores/sesion.dart';

typedef CategoriaDeReclamo = EntradaReclamoPropioCategoriaEnum;

/// Las seis de la norma, en palabras de la persona. No hay «otros» a propósito
/// (`cumplimiento.yaml`): si nada calza, es una consulta y va por un ticket.
const categoriasDeReclamo = <CategoriaDeReclamo, String>{
  CategoriaDeReclamo.OPERACION_NO_RECONOCIDA: 'Una operación que no hice',
  CategoriaDeReclamo.SALDO: 'Mi saldo está mal',
  CategoriaDeReclamo.COMISION: 'Me cobraron de más',
  CategoriaDeReclamo.GRUPO: 'Un problema en mi pasanaku',
  CategoriaDeReclamo.SERVICIO: 'La atención o el servicio',
  CategoriaDeReclamo.DATOS_PERSONALES: 'Mis datos personales',
};

/// Sobre qué servicio es. El contrato pide `producto` como texto libre sin catálogo
/// publicado: estos valores son de la app (decisión pendiente en el REPORTE de E5).
enum ProductoReclamado {
  billetera('BILLETERA', 'Mi billetera'),
  pasanaku('PASANAKU', 'Mi pasanaku'),
  tienda('TIENDA', 'La tienda de aliados'),
  cuenta('CUENTA', 'Mi cuenta en AportaYa');

  const ProductoReclamado(this.codigo, this.texto);
  final String codigo;
  final String texto;
}

typedef BorradorDeReclamo = ({
  CategoriaDeReclamo categoria,
  ProductoReclamado producto,
  String descripcion,
  String? monto,
});

/// CU-52 · Ingresar un reclamo propio. El número y el plazo los pone el servidor.
class IngresarReclamo extends AsyncNotifier<SalidaReclamoPropio?> {
  static const _formulario = 'cu52-reclamo';

  @override
  Future<SalidaReclamoPropio?> build() async {
    ref.watch(generacionDeSesionProvider);
    return null;
  }

  Future<void> enviar(BorradorDeReclamo b) async {
    if (state.isLoading) return;
    state = const AsyncLoading<SalidaReclamoPropio?>();
    final claves = ref.read(idempotenciaProvider.notifier);
    final clave = claves.claveDe(
      _formulario,
      contenido:
          '${b.categoria.value}|${b.producto.codigo}|${b.monto}|${b.descripcion}',
    );
    try {
      final r = await DefaultApi(ref.read(dioProvider)).ingresarReclamoPropio(
        idempotencyKey: clave,
        entradaReclamoPropio: EntradaReclamoPropio(
          categoria: b.categoria,
          producto: b.producto.codigo,
          descripcion: b.descripcion,
          canalIngreso: kIsWeb
              ? EntradaReclamoPropioCanalIngresoEnum.WEB
              : EntradaReclamoPropioCanalIngresoEnum.APP,
          montoReclamado: b.monto,
          // Un importe nunca viaja sin su moneda (91.1.2): la app opera en bolivianos.
          moneda: b.monto == null ? null : EntradaReclamoPropioMonedaEnum.BOB,
        ),
      );
      claves.cerrar(_formulario);
      if (ref.mounted) state = AsyncData(r.data);
    } catch (e) {
      claves.trasElFallo(_formulario, e);
      if (ref.mounted) {
        state = AsyncError(errorDeDominio(e), StackTrace.current);
      }
    }
  }
}

final ingresarReclamoProvider =
    AsyncNotifierProvider.autoDispose<IngresarReclamo, SalidaReclamoPropio?>(
      IngresarReclamo.new,
    );
