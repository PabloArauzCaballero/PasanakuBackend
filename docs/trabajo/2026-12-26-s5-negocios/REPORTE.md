> **AVANCE: 18 / 18 — 100 %.**

# Reporte — Condiciones de negocios: 120 y 277, 218, 116 y 216

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/s5-negocios-20261226`, sobre `claude/f1-tanda-dos-servidor-20261226` en `2dd060be4`
- Peldaño de evidencia: `REGRESSION_VERIFIED` en las cuatro condiciones, con pantallas miradas contra servidor simulado. Sin revisión independiente todavía.
- Commits: 120 y 277 `bbc5a9872` · 218 `3e68b0d5b` · 116 `539088ebf` · 216 `ed6dd4f3d` · pruebas de pantalla `63deea9b2`

## Completado
| ID | Qué se logró | Comprobación | Resultado |
|---|---|---|---|
| H1.S1.M1 y M2 | Cada cambio de acceso de una persona a un negocio sale una sola vez, también los que ya existían | `*CU145DifundirMiembrosTest` | PASS |
| H1.S1.M3 y M4 | El chat aplica el cambio; quien atiende contesta y, sin acceso, recibe 404 al leer y al contestar | `*CU155MiembrosPorEventoTest` | PASS |
| H1.S1.M5 | Lo mismo con los servicios y Kafka reales | `recorrido/recorrido_miembros.py` | PASS, 15 de 15; la baja corta en 0,9 s |
| H2.S1.M1 | La analítica cuenta solo las sucursales asignadas; sin sucursales, ceros | `*CU150AnaliticaPorSucursalTest` | PASS |
| H2.S1.M2 | El portal lo dice a quien está limitado | spec y capturas | PASS |
| H3.S1.M1 | El poder y los sueltos los abre solo Cumplimiento, con motivo y registro | `*CU143DocumentosDelExpedienteTest`, `*QuienAbreLosReservadosWebTest`, recorrido | PASS · recorrido 21 de 21 |
| H3.S1.M2 | En el alta figuran presentados, sin botón para abrirlos | spec y capturas | PASS |
| H3.S1.M3 | Cumplimiento tiene la lista de negocios y su ficha en solo lectura | spec y capturas | PASS |
| H4.S1.M1 | Cada control guarda si fue simulado y la base no deja cambiarlo | `*CU143MarcaDeListasSimuladasTest` | PASS |
| H4.S1.M2 | En producción y staging el servicio no arranca con ellas | `*DobleDeListasSoloFueraDeProduccionTest` | PASS |
| H4.S1.M3 | Fuera de local y test, un control simulado no alcanza para aprobar | `*CU143ListasSimuladasTest` | PASS |
| H4.S1.M4 | El aviso se ve en el alta, en la decisión y en Cumplimiento | spec y capturas | PASS |
| H5.S1.M1 | Esquema sobre una base nueva (Testcontainers) y dos veces sobre una existente | `aplicar.sql` | PASS, sin errores |
| H5.S1.M2 | Generados y verificadores | `regenerar.sh` completo, `verificar_*.py` | PASS, rc 0 |
| H5.S1.M3 | Formato, barrido y contratos | `spotlessCheck testBarrido contractTest` | PASS |
| H5.S1.M4 | Regresión de los tres servicios y las dos webs | `test webTest integrationTest`; `ng test` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
| Suite | Pruebas | Fallas |
|---|---|---|
| publicidad: test · webTest · integrationTest | 173 · 233 · 578 | 0 |
| cumplimiento: test · webTest · integrationTest | 65 · 153 · 491 | 0 |
| conversaciones: test · webTest · integrationTest | 29 · 140 · 216 | 0 |
| backoffice · portal del negocio | 2558 · 186 | 0 |

- [`evidencia/regresion.txt`](./evidencia/regresion.txt) y [`evidencia/verificadores.txt`](./evidencia/verificadores.txt): salidas de lo de arriba.
- [`evidencia/fallan-sin-el-cambio.txt`](./evidencia/fallan-sin-el-cambio.txt): las pruebas de cada condición fallan al quitar su cambio.
- [`evidencia/recorrido-miembros.txt`](./evidencia/recorrido-miembros.txt) y [`evidencia/recorrido-documentos-y-listas.txt`](./evidencia/recorrido-documentos-y-listas.txt): servicios, base y Kafka reales.
- [`evidencia/produccion-no-arranca.txt`](./evidencia/produccion-no-arranca.txt): el contenedor de `cumplimiento` en producción con las listas simuladas.
- Capturas: miradas en 360, 768 y 1280 px, claro y oscuro (`cumplimiento-negocios-visual`, `visual-socios`, `capturas` del portal). La toma del poder reservado
  dentro del alta se miró en 360 y 1280. No se versionan y todavía no hay artifact: esta rama se subió con `[skip ci]`. Se reproducen con esos tres archivos e2e.

## Seguridad (regla 90.6)
| Qué podría salir mal | Control | Prueba |
|---|---|---|
| Leer o contestar chats de otro negocio, o después de perder el acceso | La copia se consulta por negocio y persona en cada pedido; un aviso viejo no pisa uno nuevo | `*CU155MiembrosPorEventoTest`, recorrido |
| Ver números de otra sucursal | El alcance se lee en el servidor en cada pedido | `*CU150AnaliticaPorSucursalTest` |
| Abrir la cédula de alguien sin ser de Cumplimiento | Permiso `DOCUMENTO_IDENTIDAD_VER`, motivo obligatorio y registro | `*QuienAbreLosReservadosWebTest`, recorrido |
| Aprobar en producción con un control inventado | Freno por perfil de arranque, en los dos servicios; sin marca se toma como simulado | `*DobleDeListas*`, `*CU143ListasSimuladasTest` |

Riesgo que queda: con Kafka caído, el chat sigue con el último acceso conocido hasta que vuelva.

## No cubierto
- Las pantallas se miraron contra un servidor simulado, no contra el real.
- Contestar un mensaje se probó con base real, no en el recorrido con Kafka.
- Lector de pantalla: no se probó.

## Desvíos del plan
- La marca de simulado pasó a una clase de prueba propia: la anterior llegaba al límite de 300 líneas y `testBarrido` lo frenó.
- El plan decía 422 al aprobar con un control simulado: es el 409 `AP-CU143-05` que ya existía, con `CRIBADO` entre los faltantes.
- Se agregaron un recorrido para la 116 y la 216 y las pruebas de pantalla de Cumplimiento, que no estaban en el plan.

## Riesgos residuales
- En TEST hay que cargar `CRIBADO_LISTAS_SIMULADAS=true` en Coolify (ver `despliegue/TEST.md`). Sin ella, el control responde 503 y ningún alta termina.
- En producción no se puede aprobar ningún negocio hasta que haya una fuente real de listas.
- Los controles hechos antes de este cambio no tienen marca y se muestran como simulados.
- En el portal, a 768 px, los títulos de los cuatro números de la analítica se cortan a mitad de palabra. Ya pasaba antes; no se tocó.

## Decisiones y ambigüedades
| Supuesto tomado | Confirma |
|---|---|
| Quien tiene algunas sucursales ve la analítica de esas, no un rechazo | Dueño |
| Una compra sin sucursal la cuenta solo quien tiene todas | Dueño |
| Reservados: el poder y los sueltos. NIT y matrícula los sigue bajando quien carga | Cumplimiento |
