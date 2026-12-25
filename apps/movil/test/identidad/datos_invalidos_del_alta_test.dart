import 'package:aportaya_movil/dominio/errores.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/validaciones.dart';
import 'package:flutter_test/flutter_test.dart';

/// CU-01 · la fecha y el nombre: la ayuda de la app dice lo mismo que la regla del servidor, y lo que el servidor
/// rechaza vuelve a su campo.
void main() {
  final hoy = DateTime(2026, 12, 25);

  test('límite: cumplir 18 hoy alcanza; que falte un día, no', () {
    expect(errorFechaNacimiento(DateTime(2008, 12, 25), hoy: hoy), isNull);
    expect(errorFechaNacimiento(DateTime(2008, 12, 26), hoy: hoy), isNotNull);
  });

  test('límite: quien nació un 29 de febrero los cumple el 1 de marzo', () {
    final nacio = DateTime(2004, 2, 29);
    expect(errorFechaNacimiento(nacio, hoy: DateTime(2022, 2, 28)), isNotNull);
    expect(errorFechaNacimiento(nacio, hoy: DateTime(2022, 3)), isNull);
  });

  test('inválido: el rechazo del servidor señala su campo', () {
    CampoDeErrorApi? campo(String codigo, [String? delServidor]) => ErrorDeApi(
      codigo: codigo,
      trazaId: 't',
      estado: 422,
      campoDelServidor: delServidor,
    ).campo;
    expect(campo('AP-CU01-15'), CampoDeErrorApi.fechaNacimiento);
    expect(campo('AP-CU01-16'), CampoDeErrorApi.fechaNacimiento);
    expect(campo('AP-CU01-17', 'nombres'), CampoDeErrorApi.nombres);
    expect(campo('AP-CU01-17', 'apellidos'), CampoDeErrorApi.apellidos);
  });
}
