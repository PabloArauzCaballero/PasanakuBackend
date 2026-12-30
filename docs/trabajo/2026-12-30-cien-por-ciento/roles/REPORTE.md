# Reporte — Lote `roles` del cien por ciento

> **AVANCE: 159 / 164 — 97,0 %.** (microtareas de los seis planes del lote, según `plan_status.py`)

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/cien-roles-20261230`
- Peldaño: `TESTED` en los servicios tocados. No se corrió la suite completa del repositorio ni la CI, y nada se probó en TEST.

| Plan | HECHO / total |
|---|---|
| `e12-autenticador` | 31 / 31 |
| `e13-aviso-superusuarios` | 9 / 10 |
| `e13-roles-segregacion` | 64 / 65 |
| `e17-acceso-personas` | 30 / 30 |
| `cierre-e17` | 8 / 9 |
| `cierre-roles` | 17 / 19 |

## Completado
| Qué se logró | Dónde está la prueba |
|---|---|
| Se aprueba la respuesta a una autoridad por la huella SHA-256 de su contenido | e13 `evidencia/h1s4m5-huella-de-la-respuesta.txt` |
| Ningún cargo junta las filas 1 a 5 de la matriz con D-1 y D-2 aplicadas; los duplicados no se ofrecen | e13 `evidencia/h1s1-catalogo-con-d1-d2.txt` |
| Demora creciente al ingresar (ya estaba) y tope de fallos por origen contra cualquier cuenta; destrabe con código | e17 `evidencia/h3-tope-por-origen-y-pruebas.txt` |
| Correo como canal verificado, siembra por correo, reintentos y alarma; corregida ALR-16, que contaba lo ya enviado | e13 `evidencia/h3-h4-correo-recorrido.txt` |
| Capturas del choque de segregación y barrido de rutas por rol | e13 `evidencia/h1s2m5-h1s3m3.txt` |
| Accesos sin uso y constancia de revisión | e13 `evidencia/h4s1m1-sin-uso-y-constancia.txt` |
| Ficha de una cuenta interna entre dos personas | e13 `evidencia/h4s1m11-ficha-entre-dos.txt` |
| `LECTURA_GENERAL`: 38 consultas, ninguna escritura | e13 `evidencia/h2s1m4-lectura-general.txt` |
| El oficial de cumplimiento no puede tener funciones operativas, se llame como se llame su cargo | `cierre-e17/evidencia/h1s4m1-funciones-operativas.txt` |
| Arreglo de una prueba de `dev` que vencía a los 5 s contando el arranque de la base | `CU08RetiroDeConfirmarReclamoTest` |

## A medias
### cierre-e17 H1.S4.M1 — Permisos, segunda persona y bandeja
- Qué anda: segunda persona en CU34 y CU95; oficial sin funciones operativas.
- Qué no anda: el proveedor de pago se activa en un solo acto; devengar y reintentar inversiones a mano y cambiar el administrador de un grupo no piden segunda persona; no hay bandeja única de esos tres actos; siete operaciones repetidas no tienen permiso propio sin cargo.
- Qué falta exactamente: rehacer sobre `dev` `8971ec12dd`, `f4d6366e83`, `9aa67b91a3`, `d840bcd1b1` (juntos, y `75d0bf8729` que es de `aportes`), y `593a0fb7ae` reconciliado con los permisos decididos después.
- Dónde quedó: sin código de esos commits en la rama; el intento de `593a0fb7ae` se deshizo entero. La rama compila.

### cierre-roles H1.S1.M11 — Identidad (e13)
- Qué anda: todas las filas enumeradas menos una.
- Qué no anda: falta e13 H4.S1.M5.
- Qué falta exactamente: ver Pendiente.
- Dónde quedó: `TODO` en el plan de e13.

### cierre-roles H1.S1.M12 — Reclamo de entrega con publicidad
- Qué anda: construido y apagado; `publicidad` y la integración de `conversaciones` en verde el 2026-12-30.
- Qué no anda: sin recorrido real con núcleo.
- Qué falta exactamente: recorrido del reclamo con `publicidad`, `conversaciones` y `nucleo-financiero` en marcha.
- Dónde quedó: en `dev`; el plan es de `e5-soporte` (lote `compras`).

## Pendiente
| Fila | Estado | Qué lo destraba |
|---|---|---|
| e13 H4.S1.M5: cada cargo termina sus tareas desde la pantalla | TODO | No se empezó. Sistema completo en marcha (TEST o local con los 17 servicios), entrar con cada cargo, hacer su tarea y anotar la fila en la base. Lo hace quien tenga ese entorno |
| e13-aviso H1.S1.M4: un correo real llega a una casilla | BLOQUEADO | Quien despliegue TEST: provocar ALR-41 y mirar la casilla |
| e17 condiciones 112 y 122 (fuera del porcentaje) | TODO (PRODUCCIÓN) | No se empezaron: cambio de segundo factor desde una sesión abierta y cierre de billetera con dos personas |

## Evidencia
```text
identidad        test 385, webTest 305, integrationTest 885, contractTest 26, testBarrido 4   0 fallos
cumplimiento     test 112, webTest 211, integrationTest 673                                   0 fallos
notificaciones   test 247, integrationTest 472, webTest 111, contractTest 1                   0 fallos
publicidad       test 268, webTest 263, integrationTest 693, testBarrido 2                    0 fallos
comun-pruebas    test 84, contractTest 121, testBarrido 11                                    0 fallos
webTest de todos los servicios                                                                salida 0
scripts/verificar_*.py                                                                        en verde
```
- Capturas: miradas en la sesión (segregación, requerimientos, fichas); no se versionan y no hay corrida de CI que las publique.

## No cubierto
- CI completa, `integrationTest` de los servicios no tocados, TEST.
- Correo real, campana de alarmas en el navegador, ingreso de la cuenta de servicio.
- El tope por origen detrás de una red que comparte dirección (CGNAT).
- El backoffice no se volvió a correr entero después de la última corrida completa (388 archivos, 2893 pruebas); las pantallas tocadas después sí.

## Desvíos del plan
- `LECTURA_GENERAL` se hizo ruta por ruta, no como regla general de la guardia: así cada respuesta que abre es una decisión escrita.
- Se agregó una línea de anotación en consultas de `auditoria` y `notificaciones`.

## Riesgos residuales
- Una consulta que hoy sale sin datos completos puede empezar a traerlos: la lista se revisa a mano, no hay barrido del contenido de las respuestas.
- `ADMIN_PLATAFORMA` sigue ofreciéndose junto a `SUPER_ADMIN`.

## Decisiones y ambigüedades (preguntas al dueño, con recomendación)
1. ¿Las filas 1 a 5 de la matriz se cargan como pares incompatibles en la base? Recomiendo no todavía: impedirían que una persona tenga dos cargos, que en TEST está permitido.
2. ¿Se retira `ADMIN_PLATAFORMA`? Recomiendo pasar sus 15 permisos propios a otros cargos y recién después dejar de ofrecerlo.
3. Tope de fallos por origen: quedó en 100 por hora. Recomiendo dejarlo y mirarlo con tráfico real.
4. Acceso «sin uso»: 30 días (D-6, provisorio) y sin suspensión automática. Recomiendo confirmarlo con Cumplimiento.
5. `LECTURA_GENERAL` quedó de riesgo alto (darlo pide dos personas) y solo en los administradores generales. ¿Algún cargo más? Recomiendo ninguno.
6. ¿Se rehace ahora la segunda persona de proveedor de pago, inversiones y cambio de administrador de grupo? Recomiendo sí, antes de producción y como lote propio, porque cruza `aportes`, `grupos` e `inversiones`.
