> **AVANCE: 29 / 30 — 96,7 %.**

# Reporte — E11: libro de asientos en el backoffice

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225` (con #976 de E1 en `da4e1bb2`)
- Peldaño de evidencia: servidor `TESTED` con PostgreSQL y el rol real; backoffice `TESTED` contra backend simulado y, para el libro, contra el servicio real en el contenedor. El trabajo completo queda en `TESTED`.
- **Unido el 2026-12-25 con la cuarta corrida (#1162, e49283b03).** Contrato 3.26.0. Al unir, el extracto y el cierre de billetera quedan
  como los dejó la base, que resolvió lo mismo, y ya no se prueba que la persona libere una retención: ahora solo lo hace `inversiones`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 a M3 | Contrato 3.1.0 pactado, CU-192, CU-193 y ADR-091 | `compileJava`, `verificar_boveda.py`, `verificar_criterios.py` | PASS |
| H1.S2.M1 a M5 | Operación a asiento, control, filtros y exportación | `integrationTest` dirigido | PASS, 27 pruebas con M8 · `evidencia/regresion.txt`; nombres en `evidencia/servidor-integracion.txt` (guardada antes de M8) |
| H1.S2.M6 | Sin sesión 401, sin permiso 403, sin leer nada | `webTest`, `verificar_matriz_negativa.py` | PASS, 0 huecos |
| H1.S2.M7 | Tiempos con 400 000 movimientos | `EXPLAIN ANALYZE` | `evidencia/plan-de-consultas.txt` |
| H1.S2.M8 | Hallazgos de R1: asiento que no coincide y rastro sin persona conocida | `integrationTest --tests '*CU192*'` | PASS, 15 pruebas |
| H2.S1.M1 a M7 | Libro, detalle, operación, control, exportar, enlaces y menú | `test:front`, `test:a11y` | PASS, 1848 y 111 · `evidencia/backoffice.txt` |
| H2.S1.M8 | Capturas en 3 anchos y 2 temas, miradas las 42 | Playwright | PASS, 42 · `evidencia/visual.txt` |
| H3.S1.M4 | Retiro real con su debe y haber, filtro, archivo igual al mayor y rechazo sin permiso, contra `nucleo-financiero` real | `playwright.real.config.ts` | PASS, 5 de 5 · `evidencia/contra-servidor-real.txt` |
| H3.S1.M6 | Permiso propio para leer el libro; la bitácora ya no lo abre | `ControlContableWebTest`, `CU24LibroDeAsientosTest`, `quien-lee-el-libro.spec`, recorrido real | PASS · `evidencia/permiso-del-libro.txt` |
| H3.S1.M7 | El archivo neutraliza fórmulas con espacios delante o signos de ancho completo | `CsvDelLibroTest` | PASS |
| H3.S1.M8 | Las ocho rutas del libro con el rol real de la base, con y sin permiso | `CU192RolRealTest`; `verificar_rol_real.py` unido a #989 | PASS; ninguna de este trabajo figura como hueco |
| H3.S1.M5 | Propuesta para los movimientos sin asiento | base real con `ROLLBACK` | Escrita abajo; falta la decisión |
| H3.S1.M1 | Clientes, Postman, catálogos y simulado al día con `dev` 6bbe43ddd y #1007 | scripts del repositorio | PASS |
| H3.S1.M2 | Regresión sobre 315dec609: `nucleo-financiero` 194 + 191 + 16 + 4 + 939, `inversiones` 8 + 23, backoffice 1866 y 111 | suites completas, corridas por E9 | PASS con un fallo, corregido en M10 · `evidencia/revision-e9.txt` |
| H3.S1.M9 | En tablet la situación del asiento se ve sin desplazar; en móvil ningún importe se corta | Playwright | PASS, 48, con el estado «cargando» |
| H3.S1.M10 | Las dos pruebas viejas mandan el segundo factor, sin apagarlo | `*CU13CU15CU16*`; `playwright.real.config.ts` | PASS; 5 de 5 contra el servicio real |
| H3.S1.M11 | El control compara lo que el asiento mueve entre cuentas, no la suma del debe: una cobertura sana ya no figura mal. La entrega se compara con su movimiento de billetera | `*CU192OperacionesReales*` | PASS |

## A medias
### H3.S1.M3 — Entrega
- Qué anda: el código, las pruebas y este reporte.
- Qué no anda: nada conocido.
- Qué falta exactamente: abrir el PR a `dev` con la base que dé F1.
- Dónde quedó: rama subida, compila.

## Pendiente
ninguna sin empezar.

## Evidencia
```text
nucleo-financiero completo: 158 + 188 + 16 + 823 pruebas, fallos 0
libro, tras el último cambio: testBarrido 4, webTest 188, integrationTest 27, fallos 0
backoffice: Tests 1848 passed (1848)
control, 30 días: 0,93 s · control, 9 meses: 2,85 s · primera página del libro: menos de 1 ms
```
- Regla 91.6: no aplica generar asientos ni reversar, porque es solo lectura. El cuadre sí: `CU193ExportarTest` compara los totales del archivo con la suma del mayor. No hay redondeo: los importes salen con sus dos decimales.
- Seguridad (90.6): la amenaza es leer o llevarse el libro sin permiso. Control: `CONTABILIDAD_LIBRO_LEER` para leer y `CONTABILIDAD_ERP_REPORTES` para exportar, con rastro en la misma transacción. Prueba negativa: `ControlContableWebTest`.
- Artifact de capturas: ninguno todavía; se publica con el PR.

## No cubierto
- Nada se probó en TEST. Contra el servicio real se probó un solo ancho y tema; identidad, entregas y tarifas fueron dobles, sin gateway ni Kafka.
- La reversa y un asiento que no cuadra se vieron en pantalla solo con el backend simulado.
- El cruce de entregas se probó con cada mitad por separado, no con `entregas` y `nucleo-financiero` juntos.
- El control no ve coberturas, comisiones ni castigos de otros servicios cuyo evento no llegó.
- De una entrega de antes de que el pozo saliera de la billetera solo se sabe si llegó su asiento; no hay movimiento con qué compararla.
- Lector de pantalla y teclado, a mano.

## Desvíos del plan
- El listado de «movimientos sin asiento» pasó a «por revisar», porque también trae los que no coinciden.
- Se detuvieron dos regresiones a mitad porque el código cambió; no se cuentan como evidencia.

## Riesgos residuales
- El control de nueve meses tarda casi 3 s con 400 000 movimientos. El rango tiene tope de 366 días.
- Una compra de hace segundos puede figurar como faltante hasta que llegue su asiento por evento; la pantalla lo avisa.
- Si una lectura mezcla operaciones con y sin persona conocida, el rastro nombra solo a las conocidas.

- En «Operación en el libro» el menú resalta «Períodos contables»; es un detalle de `menu.ts`, de E5.
- El tope de 5000 está en `application.yml`, en el contrato y en el texto del backoffice: cambiarlo es cambiar los tres.

- «Transferencia entre personas» también nombra la transferencia a un grupo: el sistema usa el mismo tipo para las dos. Conviene corregir el texto junto con la decisión A3.

## Propuesta para Contabilidad: los movimientos sin asiento (A3)
Es una propuesta, no está implementada. Todos los códigos salen del plan sembrado (`sql/60_semillas/01-plan-de-cuentas.sql`).

| Operación | Debe | Haber | Qué falta decidir |
|---|---|---|---|
| Transferencia de persona a persona | 2.1.01 Dinero electrónico por pagar — usuarios | 2.1.01, la misma cuenta | Si se quiere un asiento que no cambia el saldo de la cuenta |
| Transferencia de persona a grupo | 2.1.01 | 2.1.02 Dinero electrónico por pagar — grupos | Confirmar las cuentas |
| Inversión | 2.1.01 | **No existe en el plan** | Qué cuenta representa la custodia de inversión |
| Rescate | La misma cuenta que falta | 2.1.01 | Lo anterior, y cómo se separan interés, impuesto y comisión |

- **¿Las dos billeteras están en la misma cuenta de control?** Entre personas, sí: las dos son 2.1.01. El asiento suma lo mismo en el debe y en el haber de esa cuenta, y su saldo no cambia; sirve para dejar rastro. Hacia un grupo, no.
- **La transferencia a un grupo es la más urgente.** Hoy mueve la plata de billetera sin tocar el mayor, así que 2.1.01 queda de más y 2.1.02 de menos por ese importe. El total del pasivo no cambia. En la prueba real fueron Bs 28,35 en cinco transferencias.
- **Inversión y rescate no se pueden proponer completos.** Las billeteras de sistema `SYS-CUSTINV-BOB` y `SYS-CUSTINV-USD` no tienen cuenta contable. La 2.1.04 es para saldos no identificados y la 2.3.02 para socios comerciales: ninguna corresponde.
- **El rescate llega como un solo importe.** CU-125 lo define como principal más interés, menos impuesto y comisión, pero `nucleo-financiero` no recibe ese desglose.
- **Riesgo a revisar:** en el código solo hay dos movimientos sobre la custodia de inversión, la inversión que entra y el rescate que sale. No encontré ninguno que ingrese el rendimiento. Un rescate con ganancia se rechazaría por falta de saldo o tomaría principal de otras personas, porque la custodia es una sola por moneda.
- **Dólares:** el plan solo se usa con cuentas en bolivianos; una transferencia o inversión en USD necesita su propia definición.
- `COMPRA_EN_MERCADO` también figura sin regla, pero no encontré código en `nucleo-financiero` que genere ese movimiento.
- Para la transferencia no hace falta cambiar el esquema: el origen `BILLETERA` ya existe y la base aceptó los dos asientos en una prueba deshecha.

## Decisiones y ambigüedades
- **A3 · DECISION_REQUIRED (Contabilidad):** con qué cuentas se asientan la transferencia, la inversión y su rescate. Hoy no generan asiento; la propuesta está arriba.
- **A4 · decisión pendiente del usuario** (los cinco roles son una propuesta)**:** leen el libro `CONTABILIDAD`, `FINANCE_MANAGER`, `TESORERIA`, `AUDITOR_INTERNO` y `AUDITOR_READONLY`, con el permiso nuevo `CONTABILIDAD_LIBRO_LEER`. `SUPER_ADMIN` conserva la lectura que ya tenía (condición 280, 2026-12-26). Dejan de poder, respecto de #976: `ADMIN_PLATAFORMA`, `SYSTEMS_ADMIN`, `INTERNAL_IDENTITY_ADMIN`, `FRAUD_ANALYST`, `RESPONSABLE_SEGURIDAD`, `RESPONSABLE_RIESGOS`, `RISK_MANAGER`, `OFICIAL_CUMPLIMIENTO`, `SUPERVISOR_CUMPLIMIENTO` y `COMPLIANCE_MANAGER`.
- **Para desplegar:** el permiso nuevo llega con las semillas. En TEST las vuelve a aplicar el servicio `esquema` en cada despliegue (`despliegue/aplicar-esquema.sh`); no hay paso manual, pero su imagen tiene que construirse con este cambio. En otro entorno hay que correr `60_semillas/sembrar.sql`. Sin eso nadie abre el libro. Las sesiones abiertas necesitan un token nuevo.
- **Convivencia con #976:** hasta que entre este PR, #976 publica la lectura del libro con `AUDITORIA_LEER`, que tienen 16 roles. Los dos tienen que pasar juntos a TEST.
- **A1 (usuario):** exporta quien tiene `CONTABILIDAD_ERP_REPORTES`, sin permiso nuevo. La orquestadora lo mantiene y lo informa.
- **A2 (usuario):** tope de 5000 asientos por archivo. Ídem.
- No verificado: el texto oficial de ISA 240 y el esquema SAF-T; se usaron fuentes secundarias.
