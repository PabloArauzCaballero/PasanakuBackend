> **AVANCE: 32 / 32 — 100 %.**

# Reporte — Condiciones de negocios: 120 y 277, 218, 116 y 216

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/s5-negocios-20261226`, sobre `claude/f1-tanda-dos-servidor-20261226` en `2dd060be4`
- Peldaño de evidencia: `REGRESSION_VERIFIED`; lo de la segunda revisión (H6.S3), `publicidad` sobre `e91b1877a` y `conversaciones` sobre `ae46868cb`. Pantallas miradas contra servidor simulado. La revisión pidió correcciones: están en H6 y falta que las vuelvan a mirar.
- Commits: 120 y 277 `bbc5a9872` · 218 `3e68b0d5b` · 116 `539088ebf` · 216 `ed6dd4f3d` · pruebas de pantalla `63deea9b2` · correcciones de la revisión: el último de la rama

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
| H6.S1.M1 | Un motivo con espacios, signos sueltos o menos de 10 letras da 400 y no abre ni registra nada | `*MotivoDeAperturaTest`, `*QuienAbreLosReservadosWebTest` | PASS |
| H6.S1.M2 | El registro de la ficha dice el permiso con el que se entró | `*ExpedientesDeSocioRepositorioTest`, `*QuienAbreLosReservadosWebTest` | PASS |
| H6.S1.M3 | La colección de Postman recupera el permiso y el caso «sin sesión» de la bandeja | `regenerar.sh` | PASS |
| H6.S1.M4 | Con la base caída, una baja se reintenta sin tope y en orden; al volver la base, el acceso se corta solo en 0,5 s | `*CU155AccesoQueSeQuitaKafkaTest` | PASS |
| H6.S1.M5 | Alta y baja con Kafka y PostgreSQL reales: la baja cierra los chats en 0,1 s | la misma | PASS |
| H6.S1.M6 y M7 | Editar un paquete vuelve a avisar a sus negocios, y no se cruza con una habilitación a la vez | `*CU175QuienAtiendeAlCambiarElPaqueteTest` | PASS |
| H6.S1.M8 | Alarma ALR-60 si un cambio de acceso no sale en cinco minutos, con su procedimiento | `*AlarmasContratoTest`, `*CU175QuienAtiende*` | PASS |
| H6.S1.M9 | ADR-070 con el nombre vigente del aviso y una sola sentencia en `restricciones.sql` | `regenerar.sh` | PASS |
| H6.S2.M1 | Reseñas y Sugerencias dicen que son de todo el negocio | spec y capturas | PASS |
| H6.S2.M2 | Dos documentos del mismo tipo se distinguen, el título no llama reservado al NIT y el aviso nombra cuál falló | spec y capturas | PASS |
| H6.S3.M1 | La ficha deja en el registro el permiso con el que se entró, y el motivo no acepta letras que no se ven | `*QuienAbreLosReservadosWebTest`, `*MotivoDeAperturaTest` | PASS |
| H6.S3.M2 | Editar o habilitar un paquete y cambiar o quitar un acceso toman los vínculos por id | `*CU175VinculosEnOrdenTest` | PASS |
| H6.S3.M3 | El reintento sin tope rige solo si la base no está disponible, también con la conexión cortada en medio, sin bloqueo a tiempo o en solo lectura | `*ReintentoDeMiembrosTest`, `*ConexionCortadaRepositorioTest`, `*CU155AccesoQueSeQuitaKafkaTest` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
| Suite | Pruebas | Fallas |
|---|---|---|
| publicidad: test · webTest · integrationTest | 187 · 234 · 586 | 0 |
| cumplimiento: test · webTest · integrationTest | 65 · 153 · 491 | 0 |
| conversaciones: test · webTest · integrationTest | 56 · 140 · 222 | 0 |
| backoffice · portal del negocio | 2559 · 188 | 0 |

- [`evidencia/regresion.txt`](./evidencia/regresion.txt) y [`evidencia/verificadores.txt`](./evidencia/verificadores.txt): salidas de lo de arriba.
- [`evidencia/fallan-sin-el-cambio.txt`](./evidencia/fallan-sin-el-cambio.txt): las pruebas de cada condición fallan al quitar su cambio.
- [`evidencia/correcciones-de-la-revision.txt`](./evidencia/correcciones-de-la-revision.txt): lo corrido para H6, con los tiempos y qué falla sin cada corrección.
- [`evidencia/segunda-revision.txt`](./evidencia/segunda-revision.txt): lo corrido para H6.S3. Las suites de `publicidad` y `conversaciones` de la tabla son de esa corrida;
  las de `cumplimiento` y las webs son anteriores, y ese código no cambió.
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

Orden de despliegue de la 120: `publicidad` y `conversaciones`, en cualquier orden, con el esquema ya aplicado. Los accesos anteriores se avisan una vez, solos,
al arrancar `publicidad`; hasta que llegan, esa persona no ve los chats, nunca de más. Repetir el aviso no cambia nada.

Riesgo que queda: con Kafka caído, el chat sigue con el último acceso conocido hasta que vuelva.

## No cubierto
- Las pantallas se miraron contra un servidor simulado, no contra el real.
- Contestar un mensaje se probó con base real, no en el recorrido con Kafka.
- Lector de pantalla: no se probó.
- Los recorridos con los cinco servicios se repitieron en `9dc592817` (15 de 15 y 21 de 21), no después de H6.S3.

## Desvíos del plan
- La marca de simulado pasó a una clase de prueba propia: la anterior llegaba al límite de 300 líneas y `testBarrido` lo frenó.
- El plan decía 422 al aprobar con un control simulado: es el 409 `AP-CU143-05` que ya existía, con `CRIBADO` entre los faltantes.
- Se agregaron un recorrido para la 116 y la 216 y las pruebas de pantalla de Cumplimiento, que no estaban en el plan.

## Riesgos residuales
- Reseñas y Sugerencias son del negocio entero: su promedio puede no coincidir con el de la analítica de quien tiene algunas sucursales. La pantalla lo dice.
- El tipo de documento lo elige quien lo sube, y el motivo es texto libre: el servidor exige que diga algo, no que sea cierto.
- Un socket quieto y el enlace de un adjunto (5 minutos) son anteriores a este trabajo y no se tocaron.
- El umbral de ALR-60 es provisorio, como los demás.
- En TEST hay que cargar `CRIBADO_LISTAS_SIMULADAS=true` en Coolify (ver `despliegue/TEST.md`). Sin ella, el control responde 503 y ningún alta termina.
- En producción no se puede aprobar ningún negocio hasta que haya una fuente real de listas.
- Antes de producción, sobre las listas: (1) permitir repetir contra la fuente real un control hecho con listas simuladas; hoy el alta lo da por hecho y no
  ofrece repetirlo. (2) Definir la lista cerrada de perfiles de arranque que se usarán y ajustar el freno a esa lista.
- Los controles hechos antes de este cambio no tienen marca y se muestran como simulados.
- En el portal, a 768 px, los títulos de los cuatro números de la analítica se cortan a mitad de palabra. Ya pasaba antes; no se tocó.

## Decisiones y ambigüedades
| Supuesto tomado | Confirma |
|---|---|
| Quien tiene algunas sucursales ve la analítica de esas, no un rechazo | Dueño |
| Reseñas y Sugerencias las ve completas quien tiene algunas sucursales | Dueño |
| Una compra sin sucursal la cuenta solo quien tiene todas | Dueño |
| Reservados: el poder y los sueltos. NIT y matrícula los sigue bajando quien carga | Cumplimiento |
