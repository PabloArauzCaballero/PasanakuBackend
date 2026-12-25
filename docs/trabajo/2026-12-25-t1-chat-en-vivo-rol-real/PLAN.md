# Plan — El chat en vivo funciona con el rol real de su servicio (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: condición 109 (TEST)
- Resultado observable: una persona abre el chat, recibe los mensajes en vivo y marca como leído, con el servicio desplegado.
- Kill-test: correr las pruebas de CU-153 con `svc_conversaciones`. Con el código de antes, 15 quedan en rojo.

## Alcance
- IN: `CU153EmitirBoleto`, `CU153MarcarLectura`, sus pruebas y el tope de operaciones sin prueba con rol real.
- OUT: permisos y políticas de la base; `CU153ListarEventos` (no lo necesita, ver REPORTE); el resto del chat.
- Ambigüedades registradas: ninguna de negocio.

## H1 — Chat en vivo con el rol real
**CA:** Dado el servicio con su rol de base, cuando quien es parte de una conversación pide su boleto o marca leído, entonces
funciona; y cuando lo intenta un ajeno, entonces recibe 404 y no cambia ninguna fila.
**DoD:** integración completa de conversaciones en verde y sabotaje en rojo. **Estado:** HECHO

### H1.S1 — Código y pruebas
**CA:** la autorización se comprueba antes de escribir como sistema. **DoD:** las cuatro microtareas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir con el rol real | Las pruebas fallan con el código de dev | `:servicios:conversaciones:integrationTest --tests '*CU153*'` → 15 rojas | HECHO |
| H1.S1.M2 | Boleto y lectura escriben como sistema después de autorizar | Las mismas pruebas pasan | el mismo comando → 0 rojas | HECHO |
| H1.S1.M3 | Seis clases de ajeno, con el acceso de verdad | Ninguno marca ni lee | `--tests '*CU153AccesoReal*'` → 15 verdes; sin la comprobación previa, 6 rojas | HECHO |
| H1.S1.M4 | El socket levantado usa el rol real | `ServidorDeSocket` ya no usa el dueño | integración completa → 0 rojas; `verificar_rol_real.py` → 0 | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Al escribir como sistema la política de fila ya no frena a un ajeno | Un ajeno podría marcar leído | Comprobación previa obligatoria, con prueba de seis ajenos y sabotaje |
