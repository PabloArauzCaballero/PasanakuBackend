# Plan — La prueba de desmontaje de verificar identidad espera por condición

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend (apps/movil, solo test) · Predecesor: ninguno
- Resultado observable: `verificar_identidad_desmontaje_test.dart` deja de fallar de forma intermitente en CI (falló en el check Frontend del PR #806 con «Expected: false» sobre `foto.exists`).
- Kill-test: la prueba sigue fallando si la pantalla deja de borrar la foto (la aserción no se debilita).

## Alcance
- IN: `apps/movil/test/identidad/verificar_identidad_desmontaje_test.dart`.
- OUT: el código de la app (el borrado fire-and-forget es el comportamiento pedido: salir no espera a la E/S).
- Ambigüedades registradas: ninguna.

## H1 — Espera por condición
**CA:** Dado el desmontaje de la pantalla con una foto local, cuando el borrado tarda más de un turno, entonces la prueba espera a que el archivo no exista (con tope) y la aserción `isFalse` se mantiene.
**DoD:** la prueba pasa 10/10 y falla si se quita el borrado.
**Estado:** HECHO

### H1.S1 — Cambiar la espera
**CA:** igual que H1. **DoD:** igual que H1. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reemplazar el `Future.delayed(Duration.zero)` por una espera por condición con tope de 1 s | 10/10 en verde y la aserción intacta | `flutter test test/identidad/verificar_identidad_desmontaje_test.dart` ×10 → `evidencia/H1.S1.M1.txt` | HECHO |
| H1.S1.M2 | Kill-test: sin el borrado, la prueba falla | la prueba falla | quitar temporalmente la línea que borra y correr → `evidencia/H1.S1.M2-kill.txt` | HECHO |
