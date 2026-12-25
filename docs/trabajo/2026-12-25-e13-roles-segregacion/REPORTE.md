> **AVANCE: 18 / 34 — 52,9 %.**

# Reporte — Roles raíz y segregación de funciones (E13)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Sin PR: F1 da el turno
- Peldaño: `TESTED`. No se probó con todos los servicios levantados ni en TEST.

| Rama | Commit | Qué trae | Revisión de R6 |
|---|---|---|---|
| `-h2` | 4cdd55acf | La base rechaza funciones incompatibles; el despliegue y el arranque comprueban al dueño del control | Aprobada en f073f3cb3; lo nuevo, en espera |
| `-h3` | d32d9e38f | Contacto enmascarado, tope de búsquedas, avisos | Aprobada; entra dentro de `-h6` |
| `-h4` | 9f6095c51 | Permisos nuevos y control de rutas por rol | Aprobada; entra dentro de `-h6` |
| `-h6` | 9e6462d82 | Unión de `-h4`, `-h3` y `-h2`; medir un aviso no frena el hecho | R6 retiró la aprobación por la métrica; corregida, en espera |
| `-h5` (sobre `-h6`) | 86f5a577f | Segunda persona para roles de riesgo alto, también en el alta | Corregida, espera |
| `-h9` (sobre `-h5`) | f5978bd1a | Quien aprueba ve quiénes reciben un permiso | Enviada, en espera |
| `-h7` (sobre `-h9`) | d9c0e0bac | Cuatro rutas de `organizador` piden permiso | En espera |
| `-h8` (sobre `-h7`) | 76f36c433 | Ocho rutas de `cumplimiento` piden permiso | En espera |

Orden de entrada: `-h2`, `-h6`, `-h5`, `-h9`, `-h7`, `-h8`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H0.S1.M1, M2 | Inventario, roles raíz, matriz y dudas | — | `INVENTARIO-Y-MATRIZ.md` |
| H1.S1.M1 | ADR-095 | `verificar_boveda.py` | TODO OK |
| H1.S1.M4 | Permisos de tablero por área | semilla dos veces | PASS |
| H1.S2.M1, M2, M3 | La base rechaza conflictos por los dos caminos y con cambios simultáneos | `integrationTest --tests '*Segregacion*'` | PASS, 12 pruebas |
| H1.S2.M6 | Un rol ALTO o CRITICO espera a otra persona | `CU08DosPersonasTest`, `CU08SegundaPersonaTest`, `EscritoresDeAccesosBarridoTest` | PASS, 8 + 6 + 1 |
| H1.S2.M7 | Sin `BYPASSRLS` el guion no escribe nada e identidad no levanta | `probar_duenio_del_esquema.sh`, `ArranqueControlDeAccesosTest` | PASS, 9 comprobaciones y 4 pruebas |
| H1.S2.M8 | Quien aprueba ve quiénes reciben un permiso; si cambian, se rechaza | `CU135QuienesRecibenTest`; sin el freno fallan 4 de 6 | PASS, 6 |
| H1.S2.M9 | Con la métrica rota el acto ocurre igual | suite completa forzada, tres veces | PASS, 0 fallas en las tres |
| H1.S3.M4, M5 | Doce rutas piden permiso, con la matriz comparada | `RutasConvertidasContratoTest`, `SegregacionDeFuncionesTest`, `webTest` | PASS |
| H1.S3.M1 | Una ruta nueva que pida un rol hace fallar el build | `RutasPorRolContratoTest` | PASS |
| H2.S1.M1, M2, M6 | Contacto enmascarado, búsqueda con rastro y tope | `CU134ControlesDeLecturaTest` | PASS |
| H3.S1.M2 | Sistemas y Seguridad entre los destinatarios | `CU134ControlesDeLecturaTest` | PASS |

Salidas en [`evidencia/parte-a.txt`](evidencia/parte-a.txt) y [`evidencia/h1s2-rechazo-en-la-base.txt`](evidencia/h1s2-rechazo-en-la-base.txt).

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

## Riesgos residuales
- Quien registra un requerimiento de autoridad también puede responderlo, y la base no guarda quién lo registró. Ya era así.
- Al desplegar `-h7` y `-h8`, quien ya tenga la sesión abierta recibe 403 en esas 12 rutas hasta que renueve su token.
- Con la segunda persona obligatoria, un entorno con un solo administrador no puede dar roles de riesgo alto. Hacen falta dos.
- El dueño del esquema necesita `BYPASSRLS`. Sin eso nadie puede asignar roles, tampoco el alta de clientes.
- Los conflictos anteriores a la regla siguen vigentes hasta que alguien los corrige.

## Decisiones y ambigüedades
D-1 a D-8 en `INVENTARIO-Y-MATRIZ.md`, a confirmar con el usuario; los plazos, también con Cumplimiento.
