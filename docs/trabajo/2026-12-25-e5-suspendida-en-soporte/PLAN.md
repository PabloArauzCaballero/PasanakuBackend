# Plan — Una persona con la cuenta suspendida puede pedir ayuda a soporte

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`conversaciones`, `comun-web`, backoffice) · Predecesor: motor de soporte (#983) y los interruptores de E1 (`-h21`, 09f905530)
- Resultado observable: con la cuenta suspendida, la persona abre, lee y contesta sus propios casos y nada más. Quien la atiende ve un aviso para no hablar del motivo, con un texto listo para mandar.
- Kill-test: con una sesión restringida, leer el caso de otra persona o subir una foto y que el servidor lo permita.

## Hallazgos (con ruta)
- Al suspender, `identidad` cierra todas las sesiones (`EfectosDeMedida`) y las nuevas llevan `alcance=RESTRINGIDO`. La guardia niega toda ruta sin `@PermitidoEnRestriccion` (`GuardiaDePermiso`).
- E1 agrega a esa anotación un interruptor y el 403 `AP-SEG-02` (`SesionRestringida`). Se toman sus archivos tal cual, para que la unión no choque.
- `conversaciones` no sabe por qué se suspendió una cuenta, y no hace falta que lo sepa.

## Alcance
- IN: consultar el horario, abrir, listar, ver, leer el hilo, contestar, marcar leído, ver una foto del propio caso y el boleto del chat de soporte; interruptor; tope de casos por día; aviso al operador.
- OUT: subir fotos y cerrar el caso con la cuenta suspendida; el chat del marketplace; la pantalla de la app (E4); decirle al operador de qué tipo es la suspensión.
- Decisiones: el aviso sale con **toda** suspensión, sin distinguir la de seguridad o cumplimiento. Decirle al operador «esta es de cumplimiento» ya sería contar el motivo.
- Restricción: CU-134, decisión A-4 (Pablo, 2026-11-26), deja bloqueado reclamar con la cuenta suspendida. Por eso el interruptor nace **apagado en todos los entornos**, TEST incluido, y los dos estados se prueban. Encenderlo cambia A-4: lo decide el usuario.
- Ambigüedades: tope de 3 casos en 24 horas, valor de prueba. Lo confirma el usuario.

## H1 — Pedir ayuda con la cuenta suspendida
**CA:** Dada una cuenta suspendida, cuando la persona abre, lee o contesta sus casos, entonces puede; y todo lo demás responde 403.
**DoD:** suite de `conversaciones` y del backoffice en verde; controles; capturas miradas.
**Estado:** HECHO

### H1.S1 — Servidor
**CA:** lista cerrada de rutas, con interruptor, tope diario y marca para el operador.
**DoD:** suite de `conversaciones`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Las rutas abiertas son exactamente las de la lista | la prueba enumera todas | `CuentaSuspendidaListaCerradaTest` → PASS | HECHO |
| H1.S1.M2 | Interruptor apagado | 403 AP-SEG-02 en todas | `CuentaSuspendidaEnSoporteWebTest` → PASS | HECHO |
| H1.S1.M3 | Tope de casos por día | el cuarto da 429 AP-CU160-09 con Retry-After; contestar no cuenta; sin suspensión no hay tope | `CU160CuentaSuspendidaTest` → PASS | HECHO |
| H1.S1.M4 | La marca viaja al operador y nunca a la persona | true tras escribir suspendida, false tras escribir normal | `CU160CuentaSuspendidaTest` → PASS | HECHO |

### H1.S2 — Pantalla del operador
**CA:** el aviso y el texto neutro se ven solo cuando corresponde.
**DoD:** pruebas del backoffice y capturas.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Aviso en la ficha del caso | se ve con la marca y no se ve sin ella | `pantalla-de-ticket.spec.ts` → PASS | HECHO |
| H1.S2.M2 | «Usar este texto» lo pone en la respuesta sin borrar lo escrito | el texto queda en el cuadro y no se envía solo | la misma → PASS | HECHO |
| H1.S2.M3 | Se ve bien en 3 anchos y 2 temas | capturas miradas | capturas | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Suspenden a alguien que no volvió a escribir | el aviso no sale hasta que la persona entre a su caso | se marca también al leer; queda declarado |
