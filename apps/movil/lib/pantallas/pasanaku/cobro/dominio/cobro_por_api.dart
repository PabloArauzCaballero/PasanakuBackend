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

/// La referencia que soporte puede cruzar con el servidor (`x-request-id` de la petición).
String? _traza(RequestOptions o) => o.headers['x-request-id'] as String?;
