import 'package:aportaya_cliente_entregas/aportaya_cliente_entregas.dart' as e;
import 'package:dio/dio.dart';

import '../../../../dominio/cliente.dart';
import '../../../../dominio/errores.dart';
import 'mi_cobro.dart';
import 'puerto_del_cobro.dart';

/// Ruta de la lectura PROPUESTA (contrato de consumidor de EJEC-3). Cuando `entregas` la
/// publique con esta forma, la pantalla pasa a datos reales sin tocar la vista.
const rutaPropuestaDeMiCobro = '/entregas/mi-cobro';

/// El adaptador real de [PuertoDelCobro] sobre el servicio `entregas`.
class CobroPorApi implements PuertoDelCobro {
  CobroPorApi(this._dio);
  final Dio _dio;

  e.DefaultApi get _api => e.DefaultApi(_dio);

  @override
  Future<MiCobro> miCobro(String grupoId) async {
    try {
      final r = await _dio.get<Map<String, dynamic>>(
        rutaPropuestaDeMiCobro,
        queryParameters: {'grupoId': grupoId},
      );
      return miCobroDesdeJson(r.data ?? const {});
    } catch (falla) {
      final error = errorDeDominio(falla);
      // 404/405: la ruta todavía no existe en el servidor (no es «no tenés cobro»).
      if (error is ErrorDeApi && (error.estado == 404 || error.estado == 405)) {
        throw const LecturaDelCobroNoDisponible();
      }
      throw error;
    }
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
  Future<CuentaDestino> verificarCuenta(CuentaDestino cuenta) async {
    try {
      final r = await _api.verificarCuentaDestino(
        cuentaId: cuenta.cuentaId,
        verificarCuentaDestinoRequest: e.VerificarCuentaDestinoRequest(
          metodo: metodoDeVerificacion,
        ),
      );
      final s = r.data!;
      return cuenta.copiarCon(
        estado: estadoDeCuentaDesde(s.estado),
        disponibleDesde: s.disponibleDesde,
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

Importe _importe(Object? j) {
  final m = (j as Map?) ?? const {};
  return Importe(
    monto: '${m['monto'] ?? '0.00'}',
    moneda: '${m['moneda'] ?? 'BOB'}',
  );
}

/// Lee la forma del contrato propuesto. Tolera campos de más (el servidor puede crecer).
MiCobro miCobroDesdeJson(Map<String, dynamic> j) {
  final c = j['cuentaDestino'] as Map<String, dynamic>?;
  final en = j['entrega'] as Map<String, dynamic>?;
  return MiCobro(
    grupoId: '${j['grupoId'] ?? ''}',
    turnoNumero: (j['turnoNumero'] as num?)?.toInt(),
    cuenta: c == null
        ? null
        : CuentaDestino(
            cuentaId: '${c['cuentaId']}',
            numeroEnmascarado: '${c['numeroEnmascarado']}',
            estado: estadoDeCuentaDesde('${c['estado']}'),
            entidadFinanciera: c['entidadFinanciera'] as String?,
            disponibleDesde: DateTime.tryParse('${c['disponibleDesde']}'),
          ),
    entrega: en == null
        ? null
        : MiEntrega(
            entregaId: '${en['entregaId']}',
            estado: '${en['estado']}',
            bruto: _importe(en['bruto']),
            totalDeducciones: _importe(en['totalDeducciones']),
            neto: _importe(en['neto']),
            fechaProgramada: en['fechaProgramada'] as String?,
            fechaEntrega: DateTime.tryParse('${en['fechaEntrega']}'),
            deducciones: [
              for (final d in (en['deducciones'] as List? ?? const []))
                LineaDeDeduccion(
                  tipo: '${(d as Map)['tipo']}',
                  descripcion: '${d['descripcion']}',
                  monto: _importe(d['monto']),
                ),
            ],
          ),
  );
}
