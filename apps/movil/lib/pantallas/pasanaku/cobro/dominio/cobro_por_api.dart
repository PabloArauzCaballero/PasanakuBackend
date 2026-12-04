import 'package:aportaya_cliente_entregas/aportaya_cliente_entregas.dart' as e;
import 'package:dio/dio.dart';

import '../../../../dominio/cliente.dart';
import 'cobro_desde_contrato.dart';
import 'errores_del_cobro.dart';
import 'mi_cobro.dart';
import 'puerto_del_cobro.dart';

/// El adaptador real de [PuertoDelCobro] sobre el servicio `entregas`, con el cliente generado.
class CobroPorApi implements PuertoDelCobro {
  CobroPorApi(this._dio);
  final Dio _dio;

  e.DefaultApi get _api => e.DefaultApi(_dio);

  @override
  Future<MiCobro> miCobro(String grupoId) async {
    final e.MiCobro? cuerpo;
    try {
      cuerpo = (await _api.consultarMiCobro(grupoId: grupoId)).data;
    } on DioException catch (falla) {
      // El cliente generado envuelve en `unknown` el 2xx que no pudo deserializar: es el
      // servidor el que no cumplió el contrato, no la red (R3-02).
      final estado = falla.response?.statusCode ?? 0;
      if (falla.type == DioExceptionType.unknown &&
          estado >= 200 &&
          estado < 300) {
        throw CobroIlegible(trazaId: _traza(falla.requestOptions));
      }
      throw errorDelCobro(falla);
    }
    if (cuerpo == null) throw const CobroIlegible();
    return miCobroDesdeContrato(cuerpo);
  }

  @override
  Future<CuentaDestino> registrarCuenta(DatosDeCuenta d) async {
    try {
      final r = await _api.registrarCuentaDestino(
        entradaRegistroCuenta: e.EntradaRegistroCuenta(
          tipoCuenta: switch (d.tipo) {
            TipoDeCuenta.ahorro => e.EntradaRegistroCuentaTipoCuentaEnum.AHORRO,
            TipoDeCuenta.corriente =>
              e.EntradaRegistroCuentaTipoCuentaEnum.CORRIENTE,
            TipoDeCuenta.billetera =>
              e.EntradaRegistroCuentaTipoCuentaEnum.BILLETERA,
          },
          entidadFinanciera: d.entidadFinanciera.trim(),
          numeroCuenta: d.numeroCuenta.replaceAll(RegExp(r'\s'), ''),
          titularNombre: d.titularNombre.trim(),
          titularDocumento: d.titularDocumento.trim(),
          moneda: d.moneda == 'USD'
              ? e.EntradaRegistroCuentaMonedaEnum.USD
              : e.EntradaRegistroCuentaMonedaEnum.BOB,
        ),
      );
      final s = r.data!;
      return CuentaDestino(
        cuentaId: s.cuentaId,
        numeroEnmascarado: s.numeroEnmascarado,
        estado: estadoDeCuentaDesde(s.estado.name),
        entidadFinanciera: d.entidadFinanciera.trim(),
      );
    } catch (falla) {
      throw errorDeDominio(falla);
    }
  }

  @override
  Future<CuentaDestino?> miCuenta() async {
    try {
      final c = (await _api.consultarMiCuentaDeCobro()).data?.cuenta;
      if (c == null) return null;
      return _cuentaDesde(
        cuentaId: c.cuentaId,
        numeroEnmascarado: c.numeroEnmascarado,
        estado: c.estado.value,
        entidadFinanciera: c.entidadFinanciera,
        disponibleDesde: c.disponibleDesde,
      );
    } catch (falla) {
      throw errorDeDominio(falla);
    }
  }

  @override
  Future<CuentaDestino?> validarDePrueba(String cuentaId) async {
    try {
      final s = (await _api.verificarCuentaDePrueba(cuentaId: cuentaId)).data!;
      return _cuentaDesde(
        cuentaId: s.cuentaId,
        numeroEnmascarado: s.numeroEnmascarado,
        estado: s.estado.value,
        disponibleDesde: s.disponibleDesde,
      );
    } on DioException catch (falla) {
      // Sin el doble (cualquier ambiente que no sea TEST) la ruta no existe: no hay nada
      // que simular y la cuenta queda como estaba.
      if (falla.response?.statusCode == 404) return null;
      throw errorDeDominio(falla);
    } catch (falla) {
      throw errorDeDominio(falla);
    }
  }

  @override
  Future<DisponibilidadDeCuenta> disponibilidad(String cuentaId) async {
    try {
      final r = await _api.consultarDisponibilidad(cuentaId: cuentaId);
      final s = r.data!;
      return DisponibilidadDeCuenta(
        disponible: s.disponible,
        restanteSegundos: s.restanteSegundos,
        motivo: s.motivo,
      );
    } catch (falla) {
      throw errorDeDominio(falla);
    }
  }
}

/// CORR-A H2 · lo que el contrato dice de una cuenta, en el tipo de la vista. Solo el
/// enmascarado: el número completo nunca vuelve del servidor.
CuentaDestino _cuentaDesde({
  required String cuentaId,
  required String numeroEnmascarado,
  required String estado,
  String? entidadFinanciera,
  DateTime? disponibleDesde,
}) => CuentaDestino(
  cuentaId: cuentaId,
  numeroEnmascarado: numeroEnmascarado,
  estado: estadoDeCuentaDesde(estado),
  entidadFinanciera: entidadFinanciera,
  disponibleDesde: disponibleDesde,
);

/// La referencia que soporte puede cruzar con el servidor (`x-request-id` de la petición).
String? _traza(RequestOptions o) => o.headers['x-request-id'] as String?;
