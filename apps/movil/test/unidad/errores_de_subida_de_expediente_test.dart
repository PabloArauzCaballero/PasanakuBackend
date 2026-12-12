import 'package:aportaya_movil/dominio/errores.dart';
import 'package:flutter_test/flutter_test.dart';

/// F1.L4.M13 y F1.L4.M20 · lo que dice la app cuando subir las fotos del expediente (`POST /usuarios/{id}/documentos`)
/// no entra. Tres niveles: correcto (un rechazo conocido tiene su texto), límite (el mismo código en otro contexto no lo
/// hereda) e inválido (un estado sin texto propio cae en el genérico por estado).
void main() {
  const generico =
      'Algo salió mal de nuestro lado. Probá de nuevo en un momento.';

  test('correcto: 409 AP-CU01-08 dice que la verificación ya se resolvió y '
      'cómo seguir', () {
    final texto = mensajeDe(
      'AP-CU01-08',
      estado: 409,
      contexto: ContextoErrorApi.subidaDeExpediente,
    );
    expect(texto, contains('ya se resolvió'));
    expect(texto, contains('verificación nueva'));
  });

  test('correcto: 422 sin expediente abierto no culpa al sistema ni revela si '
      'había una cuenta: ofrece ingresar o pedir ayuda', () {
    final texto = mensajeDe(
      'AP-DOM-01',
      estado: 422,
      contexto: ContextoErrorApi.subidaDeExpediente,
    );
    expect(texto, contains('Si ya tenías una cuenta'));
    expect(texto, contains('soporte'));
    expect(texto, isNot(generico));
  });

  test('límite: el mismo AP-CU01-08 fuera de la subida conserva su texto de '
      'siempre', () {
    final texto = mensajeDe('AP-CU01-08', estado: 422);
    expect(texto, isNot(contains('verificación nueva')));
  });

  test('inválido: un 500 en la subida cae en el genérico, no en el texto del '
      'expediente', () {
    final texto = mensajeDe(
      'AP-DESCONOCIDO',
      estado: 500,
      contexto: ContextoErrorApi.subidaDeExpediente,
    );
    expect(texto, generico);
  });
}
