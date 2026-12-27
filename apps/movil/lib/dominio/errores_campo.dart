import 'errores.dart';

/// En qué campo del formulario va el error, si es de alguno.
extension CampoDelError on ErrorDeApi {
  CampoDeErrorApi? get campo => switch ((contexto, codigo)) {
    (_, 'AP-CU01-06') => CampoDeErrorApi.contrasena,
    (ContextoErrorApi.general, 'AP-CU01-07') => CampoDeErrorApi.fechaExpiracion,
    (ContextoErrorApi.registro, 'AP-CU01-07') =>
      CampoDeErrorApi.fechaExpiracion,
    (_, 'AP-CU01-17' || 'AP-CU01-18') => CampoDeErrorApi.fechaNacimiento,
    (_, 'AP-CU01-19') when campoDelServidor == 'apellidos' =>
      CampoDeErrorApi.apellidos,
    (_, 'AP-CU01-19') => CampoDeErrorApi.nombres,
    _ => null,
  };
}
