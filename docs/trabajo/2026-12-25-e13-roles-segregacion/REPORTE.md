> **AVANCE: 22 / 38 — 57,9 %.**

# Reporte — Roles raíz y segregación de funciones (E13)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Sin PR: F1 da el turno
- Peldaño: `TESTED`. No se probó con todos los servicios levantados ni en TEST.

| Rama | Commit | Qué trae | Revisión de R6 |
|---|---|---|---|
| `-h2` | 5aac5b99c | La base rechaza funciones incompatibles; identidad comprueba al dueño del control al arrancar | Enviada, en espera |
| `-h6` (sobre #993) | f6a2fe65a | Contacto enmascarado, tope de búsquedas, avisos, permisos nuevos y control de rutas por rol | Enviada, en espera |
| `-h5` | 156c9f8cc | Segunda persona para roles de riesgo alto, también en el alta | Enviada, en espera |
| `-h9` | dd421336a | Quien aprueba ve quiénes reciben un permiso | Enviada, en espera |
| `-h7` | 7a6298572 | Cuatro rutas de `organizador` piden permiso | Enviada, en espera |
| `-h8` | 63108ab50 | Ocho rutas de `cumplimiento` piden permiso | Enviada, en espera |
| `-h10` | a63d36000 | Dos personas para responder a una autoridad, y aviso de plazo | Enviada, en espera |
| `-h11` | 4c7130dae | Qué tarea no puede terminar cada rol | Enviada, en espera |

Cada rama va sobre la anterior, salvo `-h2`, que va sobre `dev`. Todas tienen `dev` en 48186822b; desde `-h6`, también #993 en 95a4a1553.
Orden de entrada: #993, `-h2`, `-h6`, `-h5`, `-h9`, `-h7`, `-h8`, `-h10`, `-h11`. `-h3` y `-h4` entran dentro de `-h6`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H0.S1.M1, M2 | Inventario, roles raíz, matriz y dudas | — | `INVENTARIO-Y-MATRIZ.md` |
| H1.S1.M1 | ADR-095 | `verificar_boveda.py` | TODO OK |
| H1.S1.M4 | Permisos de tablero por área | semilla dos veces | PASS |
| H1.S2.M1, M2, M3 | La base rechaza conflictos por los dos caminos y con cambios simultáneos | `integrationTest --tests '*Segregacion*'` | PASS, 12 pruebas |
| H1.S2.M6 | Un rol ALTO o CRITICO espera a otra persona | `CU08DosPersonasTest`, `CU08SegundaPersonaTest`, `EscritoresDeAccesosBarridoTest` | PASS, 8 + 6 + 1 |
| H1.S2.M7 | Sin `BYPASSRLS` el guion (de D1) no escribe nada e identidad no levanta | `probar_duenio_del_esquema.sh`, `ArranqueControlDeAccesosTest` | PASS, 10 comprobaciones y 4 pruebas |
| H1.S2.M8 | Quien aprueba ve quiénes reciben un permiso; si cambian, se rechaza | `CU135QuienesRecibenTest`; sin el freno fallan 4 de 6 | PASS, 6 |
| H1.S2.M9 | Con la métrica rota el acto ocurre igual | suite completa forzada, tres veces | PASS, 0 fallas en las tres |
| H1.S3.M4, M5 | Doce rutas piden permiso, con la matriz comparada | `RutasConvertidasContratoTest`, `SegregacionDeFuncionesTest`, `webTest` | PASS |
| H1.S3.M6 | Recorrido de 96 pantallas con 35 roles del personal; 113 casos en `tareas-que-no-cierran.txt` | `ng test` de `nucleo/tareas` | PASS, 6 |
| H1.S4.M1, M3 | La respuesta a una autoridad la prepara una persona y la aprueba otra; alarma de plazo | `integrationTest`, `webTest` y `testBarrido` de cumplimiento | PASS, 431 + 143 + 2 |
| H1.S4.M2 | Pantalla de preparar y aprobar | `visual-requerimientos.e2e.ts` | PASS, 6; capturas miradas |
| H1.S3.M1 | Una ruta nueva que pida un rol hace fallar el build | `RutasPorRolContratoTest` | PASS |
| H2.S1.M1, M2, M6 | Contacto enmascarado, búsqueda con rastro y tope | `CU134ControlesDeLecturaTest` | PASS |
| H3.S1.M2 | Sistemas y Seguridad entre los destinatarios | `CU134ControlesDeLecturaTest` | PASS |

Salidas en [`evidencia/tercera-tanda.txt`](evidencia/tercera-tanda.txt), [`evidencia/parte-a.txt`](evidencia/parte-a.txt) y [`evidencia/h1s2-rechazo-en-la-base.txt`](evidencia/h1s2-rechazo-en-la-base.txt).

## A medias
### H1.S1.M2 — Permisos nuevos, pares y concesiones corregidas
- Qué anda: 12 permisos y 5 pares nuevos; ningún rol junta un par.
- Qué no anda: los pares de accesos, credenciales, técnicos y tarifas contra dinero no están sembrados. Los dos superadministradores los juntan.
- Qué falta exactamente: la respuesta a D-1 y D-2; después, quitar esas concesiones y sembrar los pares.
- Dónde quedó: `-h4`, compila y pasa.

### H1.S3.M3 — Las 75 rutas que piden un rol
- Qué anda: 12 convertidas, en `organizador` y `cumplimiento`. En esos dos servicios pasan todas las pruebas y entran los mismos roles que antes.
- Qué no anda: 27 de las que van antes de producción todavía piden un rol. Las otras 36 van después.
- Qué falta exactamente: `nucleo-financiero`, `tarifas`, `aportes`, `inversiones`, `grupos`, `transparencia` y `notificaciones`, cuando no tengan otro PR en la fila. En cada una, los roles equivalentes heredan salvo las excepciones escritas en el ADR-095.
- Dónde quedó: `-h7` y `-h8`, compilan. Lista en `RUTAS-POR-ROL.md`.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S3.M2 · Conciliar separado de acreditar en las rutas | TODO | Que entren #976 y #1006; E1 autorizó el cambio |
| H3.S1.M1 · El correo llega | TODO | La rama `-h3` de E12, que registra el canal |
| H3.S1.M3, M4 · Alarma si el correo no sale, y fallas críticas | TODO | Contrato acordado con E6; falta la operación y que entren sus alarmas |
| Parte B: H1.S1.M3, H1.S2.M4, M5, H2.S1.M3, M4, M5, H2.S2, H4 | TODO | Va después de la parte A, con D-1 a D-8 provisorias |

## Evidencia
```text
R-SEG-21: conflicto; el usuario … reuniría ENTREGA_EJECUTAR con ENTREGA_AUTORIZAR, funciones de personas distintas
```
- Artifact de capturas: todavía ninguno; se tomaron y se miraron en el contenedor. Las publica el CI del PR.

## No cubierto
- Un correo real, ni el recorrido identidad → Kafka → notificaciones.
- El paso de CI que prueba el guion del dueño del esquema: vuelve cuando el guion de D1 esté en `dev`.
- `-h2` sola se corrió antes de su último commit, que cambia un teléfono de prueba; ese archivo sí corrió dentro de las ramas de arriba.
- El recorrido por rol lee código: no ve un botón escondido por otro permiso, ni un segundo factor, ni un servidor en marcha.
- El umbral de la alarma de plazo (48 horas) es sintético: lo confirma Cumplimiento.
- TEST: falta correr ahí la consulta de personas con permisos incompatibles.
- Las rutas que piden un rol siguen fuera de la regla de pares: el control evita que aparezcan más, no arregla las que hay.
- La segunda persona se exige en el servicio, no en la base. La siembra de desarrollo y los guiones que escriben directo quedan fuera.
- El texto nuevo del alta de operador no tiene captura: solo pruebas de pantalla.
- COSO, ISO 27001 y el reglamento vigente de ASFI no se consultaron en su fuente. No se afirma cumplimiento.

## Desvíos del plan
- La orquestadora dividió el trabajo en dos partes y sumó el rastro de búsquedas y la segunda persona a la primera.
- R6 encontró seis P1 en el código de E13, ya corregidos: el control aprobaba si su dueño no veía las filas, el aviso se perdía sin
  destinatarios, Gradle no volvía a correr el control de rutas, y tres en la segunda persona (alta, titular y pedido repetido).
  Los tres últimos esperan su nueva revisión.
- Las 12 conversiones se dieron por hechas sin correr las pruebas de identidad, que leen la misma siembra. Chocaban con D6; la orquestadora decidió
  y ahora pasan: `COMPLIANCE_MANAGER` y `COMPLIANCE_ANALYST` ganan cinco permisos, y quedan dos excepciones escritas en el ADR-095.
- La primera clasificación de rutas decía 50 urgentes. Eran 39: 11 están retiradas y no hacen nada.

- Se sumaron la respuesta a autoridades con dos personas y el recorrido por rol: los pidió la orquestadora. El freno propio del guion de despliegue se
  retiró porque D1 hizo uno equivalente.

## Riesgos residuales
- Quien registra un requerimiento puede preparar su respuesta; aprobarla, no. De los oficios anteriores no se sabe quién los registró.
- Pagar una factura de proveedor, crear una campaña y listar las campañas no lo termina ningún rol desde el backoffice. Lo del ERP lo corrige E14.
- Al desplegar `-h7` y `-h8`, quien ya tenga la sesión abierta recibe 403 en esas 12 rutas hasta que renueve su token.
- Con la segunda persona obligatoria, un entorno con un solo administrador no puede dar roles de riesgo alto. Hacen falta dos.
- El dueño del esquema necesita `BYPASSRLS`. Sin eso nadie puede asignar roles, tampoco el alta de clientes.
- Los conflictos anteriores a la regla siguen vigentes hasta que alguien los corrige.

## Decisiones y ambigüedades
D-1 a D-8 en `INVENTARIO-Y-MATRIZ.md`, a confirmar con el usuario; los plazos, también con Cumplimiento.
