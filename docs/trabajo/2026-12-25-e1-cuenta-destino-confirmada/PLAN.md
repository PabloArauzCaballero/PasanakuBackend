# Plan — Registrar o cambiar la cuenta donde cobro pide mi segundo factor

- Fecha: 2026-12-25 · Servicios: `identidad`, `entregas` · Predecesor: `…-h13` (por `identidad` 2.8.0) · Origen: condición 65
- Resultado observable: quien tenga solo la sesión de una persona no puede desviar su cobro a otra cuenta; la dueña confirma viendo qué cuenta es.
- Kill-test: con la sesión y sin el código, `POST /cuentas-bancarias` responde 201.

## Estándar usado y qué cambió
| Fuente | Qué se tomó |
|---|---|
| OWASP ASVS 5.0, 7.5.3 (otro factor antes de una operación muy sensible), y [Transaction Authorization Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Transaction_Authorization_Cheat_Sheet.html). El texto de 7.5.3 se leyó de una fuente secundaria: el sitio oficial no salió en la búsqueda | El factor lo exige el servidor, no la pantalla, y sirve para un solo acto |
| PSD2, [Reglamento Delegado (UE) 2018/389](https://eur-lex.europa.eu/eli/reg_del/2018/389/oj/eng), arts. 5 y 13 | El código se liga a ESTE beneficiario, y crear o cambiar un beneficiario de confianza pide autenticación reforzada |

## Diseño
1. `entregas` calcula qué se confirma y lo devuelve listo para el desafío (`prepararCuentaDestino`, `prepararCuentaPrincipal`). La app copia esos cinco campos en `identidad`, con el propósito nuevo `CUENTA_DESTINO`.
2. El destino es un identificador resumido con la pimienta del servicio: el número de cuenta nunca sale en claro ni se puede adivinar probando.
3. La evidencia va dirigida a `aportaya-entregas`: no sirve en otro servicio, ni la de otro acto sirve acá.
4. Volver a registrar una cuenta que ya está no cambia nada y no pide el factor. Pedir la revisión de una rechazada, sí.
5. Interruptor `CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR`, encendido por omisión. Apagado admite que falte, solo en perfiles de prueba; en producción impide arrancar.
6. No se guarda qué evidencia se usó: la de registrar solo sirve para esa cuenta, que ya queda registrada; la de elegir principal nombra también la principal que había.

## Alcance
- IN: los dos servicios, su pacto, sus contratos y la documentación.
- OUT: la pantalla (E2); la espera de 24 h tras recuperar el acceso (E17: bloquea abrir el desafío); la cuenta de un negocio, que ya lo pide (CU-149).
- Ambigüedades: ninguna nueva. Hay una sola cuenta para cobrar y retirar, por decisión del usuario.

## H1 — Nadie cambia dónde cobro sin mi segundo factor
**CA:** Dada una persona con sesión, cuando registra una cuenta o cambia la principal sin confirmar, entonces se rechaza, no se guarda nada y entiende qué hacer. **DoD:** pruebas con el rol real y regresión de los dos servicios. **Estado:** HECHO

### H1.S1 — Los dos servicios
**CA:** cada acto con su evidencia y nada más. **DoD:** las de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Propósito `CUENTA_DESTINO` en `identidad`, con pacto | La evidencia sale con la huella del pacto y dirigida a `entregas`; sin ligadura no se abre | `*CU04StepUpPorProposito*` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M2 | Registrar una cuenta exige confirmarla | Sin evidencia AP-CU18-17; vencida, ajena, de otra cuenta, acto o servicio AP-CU18-18; no se guarda nada | `*CU18CuentaConfirmada*` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M3 | Elegir la principal exige confirmarla | Ídem; repetir la que ya es principal no la pide | `*CU18CuentaConfirmada*` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M4 | Contrato, y app vieja con un error claro | 422 con mensaje; las operaciones nuevas con su matriz negativa | `:servicios:entregas:webTest` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M5 | Interruptor | Apagado en producción no arranca | `*GuardiaDeConfirmacionDeCuenta*` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M6 | Regresión de los dos servicios | 0 fallas | los cinco corredores | HECHO (`evidencia/pruebas.txt`) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Se despliega `entregas` antes que `identidad` | Nadie puede registrar una cuenta | Orden: `identidad`, `entregas`, app. Interruptor en TEST |
