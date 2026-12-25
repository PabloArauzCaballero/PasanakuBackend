# Plan — Todas las pruebas de notificaciones con el rol real del servicio (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-t1-identidad-rol-real`
- Resultado observable: las pruebas de integración de notificaciones corren con `svc_notificaciones` y cada operación del contrato
  tiene una que la ejercita así.
- Kill-test: quitarle la sesión de sistema a un aviso y que la suite siga en verde.

## Alcance
- IN: pruebas de notificaciones, el tope del control y, agregado después, la respuesta de `ConsultarSupresion`.
- OUT: el resto del código de producción, contrato y esquema.
- Ambigüedades registradas: ninguna.

## H1 — Notificaciones se prueba como corre en producción
**CA:** Dado un aviso que se guarda sin la sesión correcta, cuando corre su prueba, entonces da rojo.
**DoD:** `integrationTest` completa en verde y el control sin huecos en notificaciones.
**Estado:** HECHO

### H1.S1 — El rol real en las bases de prueba
**CA:** El código bajo prueba entra con el rol real; las fixturas, con el dueño.
**DoD:** la suite completa.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Convertir las cinco bases | Ninguna abre su propia conexión | `verificar_rol_real.py` → conexiones 0 | HECHO |
| H1.S1.M2 | Clasificar y resolver las rojas | Cada una es del producto o de la prueba | `:servicios:notificaciones:integrationTest` → 0 rojas | HECHO |
| H1.S1.M3 | Las dos operaciones sin prueba la tienen | 20 de 20 operaciones | `verificar_rol_real.py` → huecos 0 | HECHO |
| H1.S1.M4 | La suite detecta el defecto que busca | Sin la sesión de sistema da rojo | sabotaje de `AvisoDeAccesoDeOperador` → rojas | HECHO |
| H1.S1.M5 | La consulta de baja respeta la de TODAS | Responde «sí» para cualquier categoría | `CU80PedidosConRolRealTest` → verde; sin el arreglo, rojo | HECHO |
