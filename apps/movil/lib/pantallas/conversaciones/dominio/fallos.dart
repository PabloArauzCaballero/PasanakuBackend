/// Lo que un fallo de red o del servidor sabe de su estado HTTP. El conductor del
/// canal lo usa para distinguir «sesión vencida» (401) de «sin red» (`null`).
abstract interface class ConEstadoHttp {
  int? get estadoHttp;
}
