import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_movil/pantallas/pasanaku/tarjeta_de_mi_grupo.dart';
import 'package:aportaya_movil/pantallas/pasanaku/textos_detalle_del_grupo.dart';
import 'package:flutter_test/flutter_test.dart';

/// UX-M-20: ningún código de catálogo se pinta crudo, ni en la lista de mis grupos
/// (estado de mi participación, `ck_participante_estado`) ni en el detalle (estado del
/// grupo, `ck_grupo_estado`). Un código fuera del catálogo dice «Estado no disponible».
void main() {
  const participacion = [
    'ACEPTADO_PENDIENTE_FIRMA',
    'ACTIVO',
    'EN_MORA',
    'EXPULSADO',
    'INVITADO',
    'POSTULANTE',
    'REEMPLAZADO',
    'RETIRADO',
    'SUSPENDIDO',
  ];
  const grupo = [
    'ABIERTO_A_INSCRIPCION',
    'ACTIVO',
    'BORRADOR',
    'CANCELADO',
    'CONFORMADO',
    'DISUELTO_ANTICIPADAMENTE',
    'EN_CURSO',
    'FINALIZADO',
    'SUSPENDIDO',
  ];
  final codigo = RegExp(r'^[A-Z_]+$');

  test('cada estado de participación tiene texto humano y propio', () {
    for (final e in participacion) {
      final (texto, _) = estadoDeGrupo(e);
      expect(codigo.hasMatch(texto), isFalse, reason: e);
      expect(texto, isNot(TextosDetalleDelGrupo.estadoNoDisponible), reason: e);
    }
  });

  test('cada estado del grupo tiene texto humano y propio', () {
    for (final e in grupo) {
      final texto = TextosDetalleDelGrupo.estado(e);
      expect(codigo.hasMatch(texto), isFalse, reason: e);
      expect(texto, isNot(TextosDetalleDelGrupo.estadoNoDisponible), reason: e);
    }
  });

  test('un código desconocido no se pinta crudo en ningún lado', () {
    final (lista, tono) = estadoDeGrupo('ESTADO_NUEVO');
    expect(lista, TextosDetalleDelGrupo.estadoNoDisponible);
    expect(tono, Tono.info);
    expect(
      TextosDetalleDelGrupo.estado('ESTADO_NUEVO'),
      TextosDetalleDelGrupo.estadoNoDisponible,
    );
  });
}
