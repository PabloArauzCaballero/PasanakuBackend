# Reporte — Preparar los pases a `test` y a `main` (D1)

> **AVANCE: 45 / 54 — 83,3 %.** Hoy no se puede fusionar: 80 de las 91 condiciones siguen abiertas.

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Ramas: `claude/d1-pases-20261225` (esto), `-h2` (#1010), `-h3` (#1014), `-h4` (#1018), `-h5` (#1021), `-h7` (#1024), `-h8` (#1027), `-h9` (#1028), `-h10` (#1030), `-h11` (#1038), `-h12` (#1039), `-h16` (#1054), `-h13` (#1049), `-h14` (#1050), `-h15` (#1051)
- Peldaño: `VERIFIED` en Docker para `test` 5b391ffd8 → `dev` d3d7f9ca5. **Nada se comprobó en un servidor.** Se repite con el `dev` final.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1 | Matriz de condiciones, riesgos de `main` e informe a la orquestadora | ver los documentos | PASS |
| H2.S1 | Datos: 0 filas perdidas, 0 columnas borradas, 0 deriva en 11.813 objetos, segunda pasada sin cambios, 17.000 = 17.000 | `ensayo/datos.sh` | PASS, `evidencia/ensayo-datos-d3d7f9ca5.txt` |
| H2.S2 | 17 servicios y Kong sanos después del pase; vuelta atrás completa; tiempos | `ensayo/stack.sh` | PASS en la segunda corrida, `evidencia/ensayo-pase-d3d7f9ca5.txt` |
| H3.S1 | Variables y guía única | consultas de la guía corridas sobre la base vieja | PASS |
| H3.S2.M12 | La cabecera del sitio público no se mueve cuando llega la ayuda (#1027) | `cabecera-estable` | PASS; aprobado por R4 |
| H3.S2.M13 | El guion del esquema frena sin tocar nada si falta `BYPASSRLS` (#1028) | `ensayo/permiso-esquema.sh` | PASS; aprobado por R6 |
| H3.S2.M14 | Alta de cliente completa y un rol a personal, con el código nuevo | `ensayo/alta.py` | PASS, `evidencia/alta-de-cliente.txt` |
| H3.S2.M15 | Grafana con https e ingreso, listo y **sin publicar** (#1030) | `despliegue/ensayos/grafana/probar_grafana.sh` | PASS, 38 comprobaciones; aprobado por R3 |
| H3.S2.M16 | Los once servicios no arrancan sin su cuenta, y arrancan con ella (#1038) | `ensayo/cuentas-de-servicio.sh` | PASS, `evidencia/cuentas-de-servicio.txt`; aprobado por R6 |
| H3.S2.M18 | Transferir y comprar sin código se rechaza y no mueve plata; el código no sirve para otro importe | `ensayo/sin-codigo.py`, con la rama de #1037 | PASS, `evidencia/sin-codigo.txt` |
| H3.S2.M19 | La app vieja pide actualizarse (#1049) | pruebas de la app y de Kong | PASS; aprobado por R3 |
| H3.S2.M22 | El autodespliegue frena si falta una cuenta de servicio (#1051) | `probar_reconstruir.sh` | PASS: 44 bien, 0 fallas; sin revisar |
| H3.S2.M23 | Límite de tiempo en los trabajos del CI (#1050) | comparación del YAML | PASS; sin correr en Actions |
| H3.S2.M24 | Un interruptor mal escrito no deja arrancar (#1054) | `ensayo/interruptores.py` | PASS: 136 corridas de los 17 servicios, 0 mal; sin revisar |
| H3.S2.M25 | #1034 sobre 5.000 cotizaciones viejas | `ensayo/cotizaciones-viejas.sh` | PASS: ninguna fila cambia, índice válido |
| H3.S2.M26 | Consulta de expedientes de mora para la guía | siete casos sintéticos en una transacción deshecha | PASS: 2 firmes, 3 abiertos, 2 cerrados |
| H3.S2.M27 | Orden de #1034, #1035 y #1036, y retiros a medias | 18 pruebas de retiro sobre `dev` e49132030; consulta en el banco | PASS: con `entregas` o el proveedor caídos se rechaza sin retener |
| H3.S2.M28 | Repetidos que harían fallar #1043 | `ensayo/movimientos-repetidos.sql` | PASS: los detecta, y sin mirarlos el esquema falla |
| H3.S2.M29 | Lectura de Coolify antes del corte | `ensayo/mirar-cuentas.sh` | PASS con Coolify simulado |
| H3.S2.M31 | El pase desde las dos versiones posibles de TEST | `ensayo/dos-bases.sh` | PASS: mismo esquema y mismas filas en 524 tablas |
| H3.S2.M32 | Las consultas previas de la guía, en las dos versiones | `ensayo/consultas-de-la-guia.sh` | PASS |
| H3.S2.M21 | Cada afirmación pública con su respaldo (#1039) | `AFIRMACIONES-PUBLICAS.md` | PASS; aprobado por R3 |
| H3.S2.M10 | Kafka 8.2.5 con los 17 servicios, ida, vuelta e ida; PR preparado sin abrir (`pr-kafka.md`) | `ensayo/kafka.sh`, `ensayo/kafka-trafico.sh` | PASS, `evidencia/kafka-17-servicios.txt` |
| H3.S2.M11 | Prueba intermitente `accesibilidad-teclado` (#1024): el botón de ayuda llega tarde y la prueba no lo esperaba | navegador retrasado 1,5 s | PASS: antes 3 de 3 mal, después 5 de 5 bien; aprobado por R4 |
| H3.S2.M1 | Landing sin datos falsos y publicación a mano (#1010) | capturas en 360, 768 y 1440, dos temas | PASS; sin revisar por R4 |
| H3.S2.M2 | Los 13 avisos contra las excepciones | `api.osv.dev` y búsqueda en el código | PASS |
| H3.S2.M3 | TEST ofrece «Simular carga» (#1014) | `probar_reconstruir.sh` | 37 bien, 0 fallos; sin revisar |
| H3.S2.M6 | El gateway de producción cierra pagos y cobros del ERP (#1018) | pruebas del generador y guardia con Kong real | 39 y 132 bien, 0 fallas; sin revisar |
| H3.S2.M7 | Plan de Kafka y Spring Boot, con ensayo chico de Kafka 7.7.1 → 4.2.2 y vuelta | `PLAN-ACTUALIZACIONES.md` | PASS |
| H3.S2.M5 | El ensayo entero con un comando, desde cero | `ensayo/todo.sh` | 18 sanos, corte de 214 s |
| H3.S2.M8 | Por qué se reinició PostgreSQL, y su arreglo en un PR | `evidencia/reinicio-postgresql.txt` | 5 de 5 sin el arreglo, 0 de 5 con él |
| H3.S2.M9 | El dueño del esquema no necesita superusuario, sí `BYPASSRLS` | los dos casos en servidores limpios | PASS |
| H3.S2.M4 | Condiciones nuevas y pasos del portal | — | PASS |

**Qué cambia en los datos con este `dev`:** los textos de `auditoria.definicion_reporte` se actualizan, y se agregan filas de catálogo
en 4 tablas (permisos, roles y un proveedor de mensajes). Los PR que faltan van a cambiar más: por eso se repite.

## A medias
### H3.S2.M34 — Una base de `main` se actualiza a `dev` (condición 89)
- Qué anda: el arreglo está escrito: las restricciones nuevas se agregan después de las correcciones de datos.
- Qué no anda: con el guion actual, una cuenta verificada sin referencia corta la actualización (lo reprodujo T1).
- Qué falta exactamente: correr `ensayo/base-de-main.sh` con el guion actual, que tiene que fallar, y con el arreglo; abrir el PR; revisión de R4.
- Dónde quedó: rama local `-h17`, sin subir.

### H3.S2.M33 — #1038 deja rojas tres pruebas de arranque de `nucleo-financiero`
- Qué anda: las tres pasan con una cuenta sintética, y una nueva comprueba que sin cuenta no arranca.
- Qué no anda: #1038, #1051 y #1054 todavía no tienen el arreglo subido.
- Qué falta exactamente: la suite entera de los 17 servicios en las tres ramas, subir las puntas y que R6 y R4 las aprueben.
- Dónde quedó: arreglo guardado en local, rama `-h11`. Lo encontró R4: yo había probado el arranque real, pero no la suite entera.

### H3.S2.M20 — Las pruebas de navegador de la app en CI (#1050)
- Qué anda: el comando corre las cinco y pasan, con la misma versión de Flutter que el CI.
- Qué no anda: nada que haya visto fallar.
- Qué falta exactamente: que corra una vez en GitHub Actions, cuando F1 dé turno.
- Dónde quedó: rama `claude/d1-pases-20261225-h14`.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H4.S1.M1 a M3 | BLOQUEADO (`DECISION_REQUIRED`) | La orquestadora declara `dev` completo |
| H3.S2.M30 | TODO | Que #1038 entre a `dev`: la punta de #1051 está aprobada y se mueve una sola vez |
| H4.S1.M4 | TODO | Este reporte se cierra con los pases |

## Evidencia
```text
[05:19:25] B. PASE. Se cierra la entrada: empieza el corte
[05:23:09]    sanos: 18 de 18 en 187s
[05:23:09]    CORTE TOTAL sin contar construccion de imagenes: 224s
[05:30:50]    CORTE TOTAL de la vuelta atras: 181s
```
- Capturas: miradas en la sesión, no publicadas como artifact.

## No cubierto
- El orden de #1034, #1035 y #1036 se verificó por partes. El pase entero con ese `dev` se ensaya junto con el `dev` final.
- Interruptores: los servicios arrancaron hasta el final solo en dos casos (`tarifas` y `nucleo-financiero`); en el resto se miró el control de arranque. Las suites completas las corre el CI.
- #1034: volver atrás **solo el código** funciona, pero correr el esquema viejo sobre la base nueva falla si dos cuentas ya usaron la misma clave. La guía vuelve las dos cosas, así que no aplica.
- La comprobación de cuentas de #1051 no se corrió contra un Coolify de verdad.
- El límite de tiempo de `e2e` en el CI (#1050) no sale de una medición: ese trabajo nunca corrió.
- El botón «Actualizar» de #1049 no se probó en un teléfono, y el paso cambiado de `apk-de-prueba.yml` corre recién al fusionar en `test`.
- En oscuro, los nombres de los movimientos dentro del teléfono del sitio casi no se leen. Ya estaba así; no lo toqué.
- Servidor, Coolify, Traefik, certificados, portal y datos reales de TEST; los guiones del servidor que no están en el repositorio.
- El tiempo de construcción de imágenes en el servidor, que también es corte.
- Movimientos de plata sobre el stack: se probó ingreso, perfil, desafío de retiro y billetera. Los recorridos son de T2 y A1.
- Subida de archivos. La imagen de los sitios y de la app.
- El salto desde 63f1ed691: lo ensayó #1003.
- El reproceso de la cola muerta.

## Desvíos del plan
- Se sumaron 5 microtareas y dos PR a pedido de la orquestadora.
- Las imágenes se arman con los jar compilados fuera de Docker, sin las actualizaciones de paquetes de Ubuntu del Dockerfile.

## Riesgos residuales
- **PostgreSQL puede reiniciarse por el control de salud** hasta que entre el arreglo. No sé qué configuración corre en el servidor: la guía
  la revisa en el paso 2-B.
- `test` y `main` no tienen protección de rama: #1001 se fusionó en `test` el 25/12 a las 08:09 UTC sin pasar por esta sesión.
- La actualización de Kafka está preparada, sin fecha. La de Spring Boot 4 no tiene dueño ni fecha.

## Decisiones y ambigüedades
| Qué | Supuesto | A quién confirmar |
|---|---|---|
| `IDENTIDAD_FACTOR_CORREO_OPERADOR` | `false` cuando cada operador tenga su autenticador. Las guías ajenas se contradicen | El usuario |
| Dominio del portal del proveedor | `socios.aportaya.…` | El usuario |
| Cuánto se guardan las fotos de la recuperación asistida | Provisorio, 90 días | Cumplimiento |
| Una cuenta cuya revisión periódica venció | Sin decidir: ¿se limita, se bloquea o sigue igual? | Cumplimiento |
| ¿Sancionar a quien administra un grupo obliga a buscarle reemplazo? | Sin decidir (evento `grupos.sustitucion_requerida`) | El usuario |
| Plata de un negocio frenado: quién la libera | Una persona distinta de la que confirmó | Cumplimiento |
| Antes de contratar un proveedor de identidad: qué ve Cumplimiento si marca a una persona expuesta | Motivo, equipo dueño y plazo, una sola vez | Cumplimiento |
| Norma de umbrales de la UIF | Sin supuesto: desde cuándo rige y qué plazo de adecuación hay, si nos aplica tal cual, cómo se trata a los negocios, y si una carga bancaria cuenta como operación electrónica | Cumplimiento |
| Qué corre hoy en TEST | 5b391ffd8 o e74ddb1b6 (#1001): no se puede saber desde acá. La guía lo averigua al empezar y sirve para las dos | Quien opera |

La guía reusa las de #1001 y #1003 (`docs/trabajo/2026-12-24-pase-test/`), que no se tocaron.
