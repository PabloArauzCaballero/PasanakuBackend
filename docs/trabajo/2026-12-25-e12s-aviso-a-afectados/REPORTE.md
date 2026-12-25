> **AVANCE: 24 / 24 — 100 %.**

# Reporte — Avisar de verdad a las personas afectadas por un incidente (condición 137, primera parte)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h20`, sobre `-h18`
- Peldaño: `VERIFIED` en el servidor; `VERIFIED` contra un doble en la pantalla. PRODUCCIÓN, sin PR hasta después de TEST

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Dos tablas y R-SEG-21: la base rechaza confirmar la propia lista, notificar sin entregas y mover una constancia | esquema dos veces sobre dev y en base nueva | PASS, diferencia 0 |
| H1.S1.M2 | Cargar, confirmar, descartar, leer y cerrar; solo Seguridad y el oficial de Cumplimiento | `:servicios:cumplimiento:test webTest integrationTest` | PASS, 651 |
| H1.S1.M3 | Un aviso por persona, sin decir qué pasó, y su constancia | `:servicios:notificaciones:test integrationTest` | PASS, 563 |
| H1.S1.M4 | La constancia vuelve; con la última, el incidente queda notificado solo | igual que M2, y el recorrido | PASS |
| H1.S2.M1 | Pantalla con carga, confirmación, conteo, fallidos y «sin constancia de aviso» | `test:front`, `test:a11y`, `playwright test aviso-a-afectados` | PASS: 1875, 114 y 6; 78 capturas |
| H1.S3.M1 | Recorrido con `cumplimiento` y `notificaciones` reales, PostgreSQL, Kafka y sesiones firmadas | `evidencia/recorrido.txt` | PASS |
| H1.S3.M2 | Regresión: barrido y formato de todos los módulos, auditoría 314, siete controles | ver evidencia | PASS |
| H1.S3.M3 | Las pruebas con Kafka limpian con el proceso detenido | `integrationTest --rerun`, tres veces | PASS |
| H2.S1.M1–M4 | El aviso dice qué tipos de datos se alcanzaron, desde cuándo, qué hacer y dónde consultar; correo con la cuenta bloqueada; constancia por otro medio, contada aparte | pruebas de los dos servicios y de la pantalla | PASS |
| H2.S1.M5 | Recorrido real y regresión con todo lo nuevo | `evidencia/recorrido.txt` | PASS |
| H3.S1.M1 | Con una lista sin confirmar no queda notificado ni solo ni a mano; si después se confirma más gente, se reabre hasta que les llegue | `CierreDelAvisoRepositorioTest` | PASS |
| H3.S1.M2 | Si a alguien no se le avisó o los declarados no son los de las listas, lo piden y confirman dos personas con motivo; queda en la bitácora | igual, y el recorrido, pasos 9 y 9b | PASS |
| H3.S1.M3 | La base rechaza el alta ya avisada, sacar a alguien de la cuenta, mover la fila y reescribir la lista | igual | PASS |
| H3.S1.M4 | La pantalla muestra los dos números, el motivo y quién falta | `cierre-del-aviso.spec.ts`, accesibilidad y recorrido de pantalla | PASS |
| H4.S1.M1 | La cantidad declarada se actualiza sin pisar la anterior; subirla vale ya, bajarla la confirma otra persona | `criterio10`, `subirLaCantidad`, `estimacionesInvalidas` | PASS |
| H4.S1.M2–M3 | El aviso por otro medio se registra solo para quien «no le llegó», deja rastro y no cierra; el cierre no lo confirma quien avisó | `otroMedioSoloAlQueNoLeLlego` y el recorrido, paso 9c | PASS |
| H4.S1.M4 | Al reabrir, la bitácora guarda la fecha de notificado que tenía | `subirLaCantidad` | PASS |
| H4.S1.M5 | Pantalla para cambiar la cantidad, confirmar la baja y ver cómo cambió | specs, accesibilidad y recorrido de pantalla | PASS |
| H4.S1.M6 | Un corte, «Actualizar» o guardar en otra tarjeta no borran lo escrito; el foco va al resultado; ya cerrado, no manda a avisar | `test:front`, `test:a11y`, `playwright test aviso-a-afectados` | PASS: 1880, 114 y 7; 84 capturas, 5 de las nuevas miradas |
| H4.S1.M7 | La base rechaza una estimación que nace resuelta y pisar la cantidad del incidente | `:servicios:cumplimiento:check integrationTest` | PASS, 653 |

## A medias
ninguna

## Pendiente
ninguna de este plan. La segunda parte de la condición 137 (cambio de tarifas) sigue en `2026-12-25-e12q-avisos-de-resoluciones`, H3.S2, y va con E15.

## Seguridad (regla 90.6)
1. **Amenaza:** marcar notificado sin avisar; asustar a gente por una lista equivocada; usar la lista para saber quién fue afectado; que el aviso ayude a quien atacó.
2. **Control:** segunda persona en el servicio y en la base (`ck_lista_afectados_segunda_persona`); `tg_notificado_con_entregas`; permisos en `ColasDeCumplimientoWeb`; un rastro de lectura por persona mostrada; el evento y el aviso no llevan tipo, causa ni cantidad.
3. **Prueba negativa:** `AfectadosPorIncidenteWebTest.acceso` (401 y 403 con cinco roles) y el recorrido (auditoría 403, participante 403, sin sesión 401).
4. **Riesgo residual:** abajo.

## Saltos entre servicios (regla 98.8)
`cumplimiento` → `seguridad.titular_afectado` → `notificaciones` → `notificaciones.aviso_guardado` → `cumplimiento`. Pactos en `contratos/pactos`, probados de los dos lados. Con `notificaciones` apagado el conteo queda en «en camino» y al volver avisa a todos una vez.

## Evidencia
```text
1. Seguridad abre el incidente
    [201]
2. sin lista, marcarlo notificado: AP-CU55-08 [422] 
    {'situacion': 'SIN_LISTA', 'declarados': 3, 'afectados': 0, 'avisados': 0, 'avisadosPorOtroMedio': 0, 'enCamino': 0, 'sinEntregar': 0, 'sePuedeCerrar': False} notificado: no
3. quien no corresponde: auditoria [403] · participante [403] · sin sesion [401]
4. lista con alguien que no existe: AP-CU55-05 [422] 
   lista de tres personas: [201]
5. la confirma quien la cargo: AP-CU55-07 [422]  · la confirma otra persona:  [204]
6. notificaciones apagado: 3 eventos publicados, avisos guardados: 0
    {'situacion': 'AVISANDO', 'declarados': 3, 'afectados': 3, 'avisados': 0, 'avisadosPorOtroMedio': 0, 'enCamino': 3, 'sinEntregar': 0, 'sePuedeCerrar': False} notificado: no
7. se enciende notificaciones
    avisos guardados: 3 · personas distintas: 3
    {'situacion': 'AVISANDO', 'declarados': 3, 'afectados': 3, 'avisados': 2, 'avisadosPorOtroMedio': 0, 'enCamino': 1, 'sinEntregar': 0, 'sePuedeCerrar': False} notificado: no
    la tercera tiene la cuenta bloqueada: su aviso no cuenta como entregado
8. pasado el tiempo de espera
    {'situacion': 'CON_FALLIDOS', 'declarados': 3, 'afectados': 3, 'avisados': 2, 'avisadosPorOtroMedio': 0, 'enCamino': 0, 'sinEntregar': 1, 'sePuedeCerrar': True} notificado: no
    a quien no le llego: ea000000-0000-4000-8000-000000000703  · rastro de lectura: 1
9. una sola persona no lo cierra: AP-CU55-08 [422] 
   Seguridad pide el cierre con motivo:  [204]
   lo confirma quien lo pidio: AP-CU55-07 [422]  · otra persona:  [204]
    {'situacion': 'CON_FALLIDOS', 'declarados': 3, 'afectados': 3, 'avisados': 2, 'avisadosPorOtroMedio': 0, 'enCamino': 0, 'sinEntregar': 1, 'sePuedeCerrar': False} notificado: si
   en la bitacora: CIERRE_PEDIDO, CIERRE_CONFIRMADO
9b. aparece otra persona afectada: se carga y se confirma, y el incidente deja de estar notificado
    notificado: no
    por otro medio a quien ya le llego: AP-CU55-09 [422]  · a la de la cuenta bloqueada:  [204]
    les llego a los cuatro, se declararon tres: no se cierra solo
    {'situacion': 'NUMEROS_DISTINTOS', 'declarados': 3, 'afectados': 4, 'avisados': 3, 'avisadosPorOtroMedio': 1, 'enCamino': 0, 'sinEntregar': 0, 'sePuedeCerrar': True} notificado: no
9c. Seguridad sube la cantidad a cinco y despues pide bajarla a cuatro
    subir:  [204] · bajar:  [204]
    confirma quien lo pidio: AP-CU55-07 [422]  · otra persona:  [204]
    {'situacion': 'AVISADO', 'declarados': 4, 'afectados': 4, 'avisados': 3, 'avisadosPorOtroMedio': 1, 'enCamino': 0, 'sinEntregar': 0, 'sePuedeCerrar': True} notificado: no
    coinciden, pero uno fue avisado por telefono: lo pide el oficial y lo confirma quien llamo:  [204]
    AP-CU55-07 [422]  · otra persona de Seguridad:  [204]
    {'situacion': 'AVISADO', 'declarados': 4, 'afectados': 4, 'avisados': 3, 'avisadosPorOtroMedio': 1, 'enCamino': 0, 'sinEntregar': 0, 'sePuedeCerrar': False} notificado: si
10. los mismos cuatro eventos otra vez
    avisos guardados: 4
    {'situacion': 'AVISADO', 'declarados': 4, 'afectados': 4, 'avisados': 3, 'avisadosPorOtroMedio': 1, 'enCamino': 0, 'sinEntregar': 0, 'sePuedeCerrar': False} notificado: si
11. lo que lee la persona:
    Un incidente de seguridad alcanzó estos datos tuyos: contacto y contraseña; desde el 20/12/2026. Cambiá tu contraseña y desconfiá de quien te pida códigos. Consultá en la app, en Ayuda. Referencia INC-20261225-17E53B.
12. colas de fallos: 0 mensajes
```
```text
esquema: base común con dev (fe36bf9ca) 0 0 | esta rama dos veces 0 0 0 0 | nueva 0 0 | diferencia 0
controles: boveda 0 · carriles 0 · contratos_limites 0 · criterios 0 · matriz_negativa 0 · rol_real 0 · seguridad 0
```
- Artifact de capturas: ninguno todavía; miré 28 en local. Al abrir el PR se adjuntan.

## Qué falló en el camino
En la regresión cayeron dos pruebas de `notificaciones` que antes pasaban. Clase: `TEST_BUG`. La limpieza borraba con el proceso todavía encendido, sus oyentes escribían en el medio y la fila que quedaba hacía caer a la prueba siguiente. Ahora se detiene antes de borrar; ninguna aserción cambió.

## No cubierto
- La pantalla contra el servicio real: se probó con respuestas simuladas del contrato 2.5.0.
- Correo y teléfonos reales, y el servidor de TEST.
- Una lista de 2000 personas por HTTP y Kafka. R3 la midió en la base: cargar 81 ms, confirmar 1,5 s, las 2000 constancias 74 s en total.
- La cuenta suspendida, que recibe la constancia cuando el correo se acepta: la cubren las pruebas de los expedientes, no una propia de incidentes.

## Desvíos del plan
Se agregó H1.S3.M3. El contrato pasó de 2.1.0 a 2.5.0 porque el número lo asigna F1.

## Riesgos residuales
- Quien tenía la cuenta bloqueada y recupera el acceso ya puede leer el aviso, pero sigue como «no le llegó» hasta que alguien registre que le avisó: el error es a favor de la persona.
- No hay un botón para volver a avisar a un fallido.
- El motivo del cierre es texto libre: la pantalla pide no poner nombres, el sistema no lo puede comprobar.
- El sistema no sabe si una persona tiene algún canal: a quien no tiene ninguno se le puede avisar por otro medio recién pasada la espera de 24 h.

## Decisiones y ambigüedades (a confirmar con Cumplimiento)
- «Cumplimiento» es `OFICIAL_CUMPLIMIENTO`; los analistas no entran.
- Si hay un aviso por otro medio, el cierre siempre lo confirman dos personas, aunque los números coincidan. Si las dos únicas personas con acceso registraron avisos, hace falta una tercera.
- Con números que no coinciden, el cierre lo hacen dos personas. Uso el mismo camino cuando coinciden pero a alguien no se le avisó: antes alcanzaba con una.
- Si aparecen más afectados después de notificado, la fecha se borra y vuelve a ponerse al terminar; el evento sale otra vez con los números nuevos.
- 24 h sin constancia es «no le llegó». Es operativo, no un plazo legal, y se cambia por configuración.
- El texto del aviso.
