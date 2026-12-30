> **AVANCE: 26 / 26 — 100 %.**

# Reporte — Mora, tope del recargo por grupo y grupo perfecto

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-g3-mora-20261227` · Base: `b192dbb85`
- Destino: la tanda siguiente a la del domingo. Peldaño de evidencia: `TESTED`. Falta CI y verlo con los servicios levantados.

## Qué hace cada pieza
1. **Expediente solo a quien debe (R-GAR-30, R-GAR-31).** El aviso de mora entra a una cola propia de `garantia`, una fila por cuota. El
   expediente se abre, se le vuelve a preguntar a `aportes` y recién entonces se avisa y se muestra. Guarda la moneda de lo que se debía.
2. **Tope del recargo por grupo (R-GRP-24).** Cada grupo fija su tope al crearse, en su moneda, hasta 100. Sin tope propio rige el de la
   política general, leído en la moneda del grupo. La tasa y el límite de la cuota (R-GRP-22) no cambian. Un grupo con tope propio
   conserva los días y la tasa que regían cuando arrancó: si después cambia la política general, a ese grupo no le llega.
3. **Grupo perfecto.** Un ciclo que cierra con un descargo abierto queda pendiente y se revisa cada hora hasta que el expediente se cierre.

## Completado
| ID | Qué se logró | Prueba |
|---|---|---|
| H1.S1.M1 | `aportes` informa saldo exigible, días, fin de gracia y pago en curso | `CU67ObligacionParaDeclaracionTest`, pacto en los dos lados |
| H1.S1.M2 | La cola de avisos y la confirmación antes de avisar | `CU25ColaDeAvisosDeMoraTest`, `CU25AbrirYConfirmarTest` |
| H1.S1.M3 | Se conservan `aFavor.aplicar` y la lectura de la apelación | suite CU-25 |
| H1.S1.M4 | El pago antes, en medio y después de abrir; y un pago confirmándose | `CU25PagoMientrasSeAbreTest`, con `aportes` real |
| H1.S1.M5 | Avisos repetidos y fuera de orden: un expediente, un aviso | `CU25AvisosDeMoraKafkaTest` |
| H1.S1.M6 | Lo que resolvió la versión anterior no se repite | `CU25AvisosDeMoraKafkaTest` |
| H1.S1.M7 | El esquema sobre una base existente, dos veces y por dos caminos | [evidencia](./evidencia/esquema-sobre-base-existente.txt) |
| H1.S1.M8 | El expediente guarda la moneda | `CU25AbrirYConfirmarTest` |
| H1.S2.M1 | `grupos` recibe, valida y guarda el tope; queda en el reglamento | `CU20TopeDelRecargoTest` |
| H1.S2.M2 | El tope viaja en `grupo_iniciado`; en marcha no cambia | `CU69TopeDelRecargoAlIniciarTest`, `PactoGrupoIniciadoTest` |
| H1.S2.M3 | `aportes` crea la política del grupo y calcula con ella | `CU21TopeDelGrupoTest` |
| H1.S2.M4 | La app pide el tope al crear el grupo (opcional), lo muestra al revisar y en el reglamento antes de unirse, y explica AP-CU20-11 en su campo | `crear_grupo_tope_test.dart`, `crear_grupo_tope_rechazo_test.dart`, `reglamento_con_tope_test.dart` |
| H1.S3.M1 | El logro queda pendiente y se retoma | `GrupoPerfectoPendienteResilienciaTest` |
| H1.S4.M1 | Un aviso repetido no reinicia uno pendiente, por confirmar ni avisado | `CU25AvisoRepetidoYSinConfirmarTest`; [falla sin el control](./evidencia/revision-mutaciones.txt) |
| H1.S4.M2 | Sin confirmar no se avisa, tampoco al recuperar la cuenta | la misma prueba |
| H1.S4.M3 | ALR-70: avisos de mora que esperan hace más de un día, con procedimiento | [ensayo con `rol_alarmas`](./evidencia/revision-alarmas.txt), `AlarmasContratoTest` |
| H1.S4.M4 | ALR-71: grupo perfecto pendiente hace más de 30 días, con procedimiento | el mismo ensayo, `GrupoPerfectoPendienteResilienciaTest` |
| H1.S4.M5 | Diagnóstico de grupos con tope propio sin su política | [revision-diagnostico.txt](./evidencia/revision-diagnostico.txt) |
| H1.S4.M6 | R-GRP-24 dice qué condiciones conserva un grupo con tope propio | lectura |
| H1.S5.M1 | AP-CU20-02 dice «Puede que el grupo ya se haya creado. Miralo en Grupos antes de crear otro.» | `crear_grupo_tras_corte_test.dart`; [falla sin cada cambio](./evidencia/revision-app-mutaciones.txt) |
| H1.S5.M2 | El error del tope se lee entero a 320 px con letra al 200 % | `crear_grupo_tope_rechazo_test.dart` |
| H1.S5.M3 | El campo queda marcado aunque el máximo recibido no sea menor que lo escrito, hasta que cambia | la misma prueba |
| H1.S5.M4 | «Revisá lo marcado» se va al corregir; si no se marcó ningún campo, el motivo se explica abajo | las dos pruebas anteriores y `crear_grupo_plan_test.dart` |
| H1.S5.M5 | Después de AP-CU20-02 se puede crear otro grupo al salir y volver a entrar; adentro no cambia la clave, y tras un corte tampoco al salir | `crear_grupo_tras_corte_test.dart`; [falla sin cada cambio](./evidencia/revision-app-clave.txt) |
| H1.S5.M6 | «Grupos» se vuelve a pedir si el grupo pudo crearse: AP-CU20-02, sin respuesta o un 5xx | la misma prueba |

## A medias
ninguna

## Pendiente
- **H1.S5.M7 — Cambio de cuenta en el mismo teléfono con una clave pendiente.** No se tocó: la clave es la misma que protege los pagos en
  duda, así que necesita su propio plan y sus propias pruebas.

## Evidencia
Las pruebas corren con PostgreSQL real y el rol de cada servicio; la cola de avisos, con Kafka real.

```text
modulo          unitarias  web  integracion  rojos
aportes               140  177          521      0
garantia              185  110          356      0   (158 de CU-25 y 198 del resto, en dos corridas)
grupos                160  265          506      0
transparencia          67   82          238      0
```
- Sin el cambio, las pruebas nuevas fallan: [sin-el-cambio.txt](./evidencia/sin-el-cambio.txt).
- La tabla es de las suites completas de `d53d79f7e`. En los ajustes de la revisión no cambió código de los servicios: se corrieron las pruebas
  de los avisos de CU-25, las de grupo perfecto y todos los contratos de `comun-pruebas`, sin rojos.
- `prueba_humo.sql` en una base nueva: 198 OK, 0 fallas. `regenerar.sh` completo, con clientes y ejemplos: nada por cambiar.
- `verificar_*.py`: 17 de 17 en verde.
- App: `test_front.sh` 2685, accesibilidad 36 e imágenes (`test:goldens`) 546, 0 rojos; `dart format` y `dart analyze --fatal-infos` sin observaciones. El backend de esas pruebas es
  simulado. El campo se miró a 320 y 360 px con letra al 200 %.

## Dinero (regla 91.6)
Ninguna pieza cambia un asiento. **Idempotencia:** una política por grupo y una fila por cuota, con índice único. **Cuadre:** topes
distintos, dólares y cuota menor que el tope. **Redondeo:** el de siempre. **Reversa:** no cambia.

## Cambios de base y de contrato
- Tablas: `garantia.aviso_de_mora`, `transparencia.logro_pendiente`.
- Columnas, todas opcionales: `registro_incumplimiento.reemplaza_a_id` y `.moneda`, `historial_estado_incumplimiento.motivo_anulacion`,
  `grupo.tope_recargo_mora`.
- Funciones de solo lectura para las alarmas: `fn_ops_avisos_de_mora_demorados`, `fn_ops_logros_pendientes`.
- Alarmas: ALR-70 (responde `SYSTEMS_ADMIN`) y ALR-71 (responde `OFICIAL_CUMPLIMIENTO`, reservada: la resuelve quien decide los descargos).
- Reglas: R-GAR-30, R-GAR-31, R-GRP-24. R-GRP-23 no se usa: la tienen otras ramas.
- Contratos: `aportes` 4.12.0, `garantia` 5.8.0, `grupos` 3.12.0 (campo opcional `topeRecargoMora`, error AP-CU20-11). El evento
  `grupo_iniciado` suma `topeRecargoMora`, opcional.

## Orden de despliegue
1. Correr `despliegue/diagnosticos/topes_de_recargo_fuera_del_maximo.sql`: tiene que volver vacío. Después, el esquema.
2. `aportes`, y comprobar que quedó arriba con la versión nueva.
3. `garantia`, `grupos` y `transparencia`, en cualquier orden.
4. La app, después de `grupos`: manda `topeRecargoMora`, que un `grupos` anterior no conoce.
5. Correr `despliegue/diagnosticos/grupos_con_tope_sin_politica_propia.sql` a los pocos minutos: tiene que volver vacío. Una fila es un grupo que
   arrancó antes de que `aportes` supiera leer su tope. No cargarle la política a mano: sus cuotas ya apuntan a la general, y cambiar las
   condiciones de un grupo en marcha lo decide la persona dueña.

## No cubierto
- Los servicios levantados juntos, y la app contra ellos o en un teléfono.
- `RecargoPorMora` de `garantia` (modelo A) calcula con su propio tope. Hoy nada lo llama; antes de encenderlo tiene que leer el del grupo.

## Desvíos del plan
La pieza 2 cambió por decisión de la persona dueña. Las tres piezas se subieron por avances, así que no hay un único commit por pieza.

## Riesgos residuales
Un grupo que arranca con `aportes` todavía en la versión anterior pierde su tope propio y queda con el general: por eso `aportes` va antes, y el
diagnóstico del paso 5 dice si pasó. `aportes` no lo repara solo: no lee la base de `grupos` y ningún aviso posterior al inicio trae el tope.
Probado con cinco grupos: [revision-diagnostico.txt](./evidencia/revision-diagnostico.txt).

## Decisiones y ambigüedades
- `grupos` usa AP-CU20-02 solo por la clave del envío (falta, o ya creó otro grupo), nunca por una cuenta no habilitada: eso se retiró en
  su versión 3.0.0. Por eso alcanza un texto.
- Umbrales provisorios de las alarmas: un día para ALR-70 y 30 días para ALR-71 (`logro_dias`).
- Supuestos a confirmar: el tope se fija al crear el grupo; en marcha no cambia; tiene que ser mayor que cero.
- El reglamento nombra el tope solo si el grupo lo fijó. El resumen al crear lo dice siempre.
- El portal no muestra el reglamento en ninguna pantalla, así que no cambia.
- La app crea los grupos en bolivianos; el tope va en esa misma moneda.
- Quien no fija tope usa 100 en la moneda de su grupo: en un grupo en dólares son 100 dólares.
