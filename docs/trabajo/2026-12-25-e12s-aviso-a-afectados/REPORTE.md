> **AVANCE: 12 / 13 — 92,3 %.** H2 agregado después de este reporte: falta H2.S1.M5 (recorrido real y regresión con los cambios nuevos). Las cifras de abajo son de H1.

# Reporte — Avisar de verdad a las personas afectadas por un incidente (condición 137, primera parte)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h20`, sobre `-h18`
- Peldaño: `VERIFIED` en el servidor; `VERIFIED` contra un doble en la pantalla. PRODUCCIÓN, sin PR hasta después de TEST

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Dos tablas y R-SEG-21: la base rechaza confirmar la propia lista, notificar sin entregas y mover una constancia | esquema dos veces sobre dev y en base nueva | PASS, diferencia 0 |
| H1.S1.M2 | Cargar, confirmar, descartar, leer y cerrar; solo Seguridad y el oficial de Cumplimiento | `:servicios:cumplimiento:test webTest integrationTest` | PASS, 634 |
| H1.S1.M3 | Un aviso por persona, sin decir qué pasó, y su constancia | `:servicios:notificaciones:test integrationTest` | PASS, 563 |
| H1.S1.M4 | La constancia vuelve; con la última, el incidente queda notificado solo | igual que M2, y el recorrido | PASS |
| H1.S2.M1 | Pantalla con carga, confirmación, conteo, fallidos y «sin constancia de aviso» | `test:front`, `test:a11y`, `playwright test aviso-a-afectados` | PASS: 1861, 111 y 5; 48 capturas |
| H1.S3.M1 | Recorrido con `cumplimiento` y `notificaciones` reales, PostgreSQL, Kafka y sesiones firmadas | `evidencia/recorrido.txt` | PASS |
| H1.S3.M2 | Regresión: barrido y formato de todos los módulos, auditoría 94, siete controles | ver evidencia | PASS |
| H1.S3.M3 | Las pruebas con Kafka limpian con el proceso detenido | `integrationTest --rerun`, tres veces | PASS |

## A medias
### H2.S1.M5 — Recorrido y regresión después de los cambios de H2
- Qué anda: `cumplimiento` 638, `notificaciones` 565, backoffice 1864, accesibilidad 112 y 5 recorridos, sin fallos.
- Qué no anda: nada en rojo; no se volvió a correr el resto.
- Qué falta exactamente: el recorrido con servicios reales, el esquema dos veces, el barrido y los siete controles.
- Dónde quedó: en esta rama, compila.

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
    {'situacion': 'SIN_LISTA', 'afectados': 0, 'avisados': 0, 'enCamino': 0, 'sinEntregar': 0, 'sePuedeCerrar': False} notificado: no
3. quien no corresponde: auditoria [403] · participante [403] · sin sesion [401]
4. lista con alguien que no existe: AP-CU55-05 [422] 
   lista de tres personas: [201]
5. la confirma quien la cargo: AP-CU55-07 [422]  · la confirma otra persona:  [204]
6. notificaciones apagado: 3 eventos publicados, avisos guardados: 0
    {'situacion': 'AVISANDO', 'afectados': 3, 'avisados': 0, 'enCamino': 3, 'sinEntregar': 0, 'sePuedeCerrar': False} notificado: no
7. se enciende notificaciones
    avisos guardados: 3 · personas distintas: 3
    {'situacion': 'AVISANDO', 'afectados': 3, 'avisados': 2, 'enCamino': 1, 'sinEntregar': 0, 'sePuedeCerrar': False} notificado: no
    la tercera tiene la cuenta bloqueada: su aviso no cuenta como entregado
8. pasado el tiempo de espera
    {'situacion': 'CON_FALLIDOS', 'afectados': 3, 'avisados': 2, 'enCamino': 0, 'sinEntregar': 1, 'sePuedeCerrar': True} notificado: no
    a quien no le llego: ea000000-0000-4000-8000-000000000703  · rastro de lectura: 1
9. Cumplimiento lo cierra con el fallido a la vista:  [204]
    {'situacion': 'CON_FALLIDOS', 'afectados': 3, 'avisados': 2, 'enCamino': 0, 'sinEntregar': 1, 'sePuedeCerrar': False} notificado: si
10. los mismos tres eventos otra vez
    avisos guardados: 3
    {'situacion': 'CON_FALLIDOS', 'afectados': 3, 'avisados': 2, 'enCamino': 0, 'sinEntregar': 1, 'sePuedeCerrar': False} notificado: si
11. lo que lee la persona:
    25/12/2026 10:14 · Un incidente de seguridad alcanzó datos tuyos. Por las dudas, cambiá tu contraseña y desconfiá de quien te pida códigos o claves: AportaYa nunca te los pide. Si tenés dudas, escribinos por la app, en Ayuda. Referencia INC-20261225-0BA04B.
12. colas de fallos: 0 mensajes
```
```text
esquema: base origin/dev 0 0 | esta rama dos veces 0 0 0 0 | nueva 0 0 | diferencia 0
controles: boveda 0 · carriles 0 · contratos_limites 0 · criterios 0 · matriz_negativa 0 · rol_real 0 · seguridad 0
```
- Artifact de capturas: ninguno todavía; miré 18 de las 48 en local. Al abrir el PR se adjuntan.

## Qué falló en el camino
En la regresión cayeron dos pruebas de `notificaciones` que antes pasaban. Clase: `TEST_BUG`. La limpieza borraba con el proceso todavía encendido, sus oyentes escribían en el medio y la fila que quedaba hacía caer a la prueba siguiente. Ahora se detiene antes de borrar; ninguna aserción cambió.

## No cubierto
- La pantalla contra el servicio real: se probó con respuestas simuladas del contrato 2.5.0.
- Correo y teléfonos reales, y el servidor de TEST.
- Una lista de 2000 personas: el tope se probó en la pantalla y en el borde HTTP, no el tiempo que tarda en confirmarse.
- La cuenta suspendida, que recibe la constancia cuando el correo se acepta: la cubren las pruebas de los expedientes, no una propia de incidentes.

## Desvíos del plan
Se agregó H1.S3.M3. El contrato pasó de 2.1.0 a 2.5.0 porque el número lo asigna F1.

## Riesgos residuales
- Quien tiene la cuenta bloqueada queda como «no le llegó»: hay que avisarle por otro medio, y eso no se registra en el sistema.
- No hay un botón para volver a avisar a un fallido.
- En un incidente marcado antes de esta regla, la fecha de notificado sigue siendo la vieja aunque después se avise; el conteo sí es el real.

## Decisiones y ambigüedades (a confirmar con Cumplimiento)
- «Cumplimiento» es `OFICIAL_CUMPLIMIENTO`; los analistas no entran.
- 24 h sin constancia es «no le llegó». Es operativo, no un plazo legal, y se cambia por configuración.
- El texto del aviso.
