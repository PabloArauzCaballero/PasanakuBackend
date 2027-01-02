# Plan — T2 · Integración de todas las ramas, de punta a punta

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-brechas-experiencia`
- Resultado observable: cada ejecutora recibe, ya reproducido, lo que se rompe al juntar su trabajo con el de las demás, antes de fusionar.
- Kill-test: `git merge` de las siete ramas sobre `dev` y compilar.

## Alcance
- IN: rama descartable `claude/t2-integracion-20261225`, compilación, base desde cero, suites, recorridos con servicios reales, roturas a propósito y latencia.
- OUT: corregir código ajeno, abrir PR desde esta rama, `test`, `main` y el servidor de TEST. Las resoluciones de esta rama son provisorias.
- Ambigüedades: numeración de CU de E3 y E7 fuera de lo reservado (a confirmar por la orquestadora).

## H1 — Todo junto compila y la base se aplica
**CA:** Dado `dev` y las ramas de la tanda, cuando se juntan, entonces compilan y la base se crea desde cero sin deriva.
**DoD:** las filas de abajo con su salida en `evidencia/`.
**Estado:** EN CURSO

### H1.S1 — Unión
**CA:** cada conflicto tiene dueña avisada con archivo y propuesta. **DoD:** tabla de choques del REPORTE. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir E7, E1, E3, E5, E6, E2 y E4 | no quedan rutas sin resolver | `git diff --diff-filter=U --name-only` → vacío | HECHO |
| H1.S1.M2 | Regenerar los derivados | segunda corrida sin cambios | generadores dos veces, `git status` igual | HECHO |
| H1.S1.M3 | Unir E8 a E17, T1 y D1 | no quedan rutas sin resolver | igual que M1 | HECHO |

### H1.S2 — Compilación y base
**CA:** backend, webs y app compilan, y la base nace desde cero. **DoD:** salidas en verde. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Base desde cero | aplica sin errores | `sql/aplicar.sql` y semillas dos veces → 0 | HECHO |
| H1.S2.M2 | Deriva y humo | sin FALLA | `verificaciones.sql` y `prueba_humo.sql` | HECHO |
| H1.S2.M3 | Backend compila | código 0 | `./gradlew testClasses` | HECHO |
| H1.S2.M4 | Suites de módulos tocados | verde | `./gradlew test` por módulo | DESCARTADO: la unión de T2 quedó reemplazada por `dev`, que la contiene; la misma comprobación está en verde sobre `dev` ([salida](../2026-12-27-cierre-recorridos/evidencia/filas-viejas.txt)) |
| H1.S2.M5 | Webs compilan y prueban | verde | `yarn typecheck`, `yarn test:front` | DESCARTADO: la unión de T2 quedó reemplazada por `dev`, que la contiene; la misma comprobación está en verde sobre `dev` ([salida](../2026-12-27-cierre-recorridos/evidencia/filas-viejas.txt)) |
| H1.S2.M6 | App compila y prueba | verde | `flutter analyze`, `flutter test` | DESCARTADO: la unión de T2 quedó reemplazada por `dev`, que la contiene; la misma comprobación está en verde sobre `dev` ([salida](../2026-12-27-cierre-recorridos/evidencia/filas-viejas.txt)) |
| H1.S2.M7 | Guardias del repositorio | verde | guardias de `ci.yml` | DESCARTADO: la unión de T2 quedó reemplazada por `dev`, que la contiene; la misma comprobación está en verde sobre `dev` ([salida](../2026-12-27-cierre-recorridos/evidencia/filas-viejas.txt)) |

## H2 — Recorridos con servicios reales
**CA:** Dado el stack local, cuando una persona hace cada recorrido, entonces termina y deja su rastro contable.
**DoD:** un recorrido por fila, con su salida. **Estado:** TODO

### H2.S1 — Recorridos
**CA:** cada recorrido tiene resultado y dueña avisada si falla. **DoD:** tabla del REPORTE. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Stack local arriba | todos los servicios sanos | `/actuator/health` de cada uno → UP | HECHO |
| H2.S1.M2 | a · cargar saldo y su asiento | debe = haber | recorrido `a` | HECHO |
| H2.S1.M3 | b · pagar por QR a un negocio | el negocio lo ve | recorrido `b` | HECHO |
| H2.S1.M4 | c · retirar y su asiento | debe = haber | recorrido `c` | HECHO |
| H2.S1.M5 | d · alta de proveedor y subusuario | permiso ajeno → 403/404 | recorrido `d` | HECHO |
| H2.S1.M6 | e · publicar, comprar, chatear, entregar, cobrar | el negocio cobra una vez | recorrido `e` | HECHO |
| H2.S1.M7 | f · ticket con operador | queda cerrado | recorrido `f` | HECHO |
| H2.S1.M8 | g · operador con autenticador | entra con código | recorrido `g` | HECHO |

## H3 — Roto a propósito y latencia
**CA:** Dado un fallo provocado, cuando ocurre, entonces no se duplica ni se pierde dinero.
**DoD:** salida de cada caso. **Estado:** TODO

### H3.S1 — Roturas
**CA:** cada rotura deja el mayor cuadrado. **DoD:** consulta al mayor. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Dinero caído a mitad de compra | sin cobro perdido ni doble | recorrido `r1` | HECHO |
| H3.S1.M2 | Mensaje duplicado | un solo efecto | recorrido `r2` | HECHO |
| H3.S1.M3 | Doble toque en pagar | un solo cobro | recorrido `r3` | HECHO |
| H3.S1.M4 | Sesión vencida | 401 y sin efecto | recorrido `r4` | HECHO |
| H3.S1.M5 | Latencia | tres caminos más lentos anotados | medición p50/p95 | HECHO |

### H3.S2 — Vuelta 5: caídas en operaciones de dinero
**CA:** Dado un servicio que muere a mitad de una operación de dinero, cuando vuelve y se repite el pedido, entonces el efecto ocurre una sola vez.
**DoD:** cada caso ejecutado y su salida en `evidencia/muertes-por-operacion.txt`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S2.M1 | Matar el servicio en cada operación de dinero | se sabe qué ve la persona en cada una | recorridos `m`, `m2`, `mt`, `mte`, `r5`, `r6`, `r8` | HECHO |
| H3.S2.M2 | Kafka ausente al arrancar | los oyentes activos consumen al aparecer | `kafka-consumer-groups --describe` | HECHO |
| H3.S2.M3 | Alarma de compras trabadas | dispara y se resuelve sola | log de `alarmas` | HECHO |
| H3.S2.M4 | Rescate de inversiones | nadie cobra capital ajeno | recorrido `inv` | HECHO |
| H3.S2.M5 | Reversa, recargo y reverso | saldos y mayor cuadran | recorridos `r10`, `r11` | HECHO |

### H3.S3 — Vuelta 6: escenarios de dinero, lo no probado y el ensayo igual a TEST
**CA:** cada operación de dinero tiene su caso feliz, peor y límite, y el ensayo solo difiere de TEST en lo declarado. **DoD:** `evidencia/dinero-p1.txt`, `evidencia/recorridos-vuelta-6.txt` y `control.py` en OK.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S3.M1 | Cargar, transferir, QR, retirar y pagar a negocio | 15 de 15 celdas pasan y cuadran | `dinero_p1.py` y `r5` a `r8` | HECHO |
| H3.S3.M2 | Adjuntos del chat | las dos partes los ven y nadie más | recorrido `adj` | HECHO |
| H3.S3.M3 | Retiro del negocio con núcleo muerto a mitad | una sola orden | recorridos `rn`, `rn2` | HECHO |
| H3.S3.M4 | Ensayo igual a TEST | falla ante una diferencia sin motivo o una entrega sin asiento | `control.py cuadre` y `control.py variables` | HECHO |
| H3.S3.M5 | Ciclo completo con alguien que se retira (#1048) | el grupo termina y cuadra | `ciclo_central_recorrido.py --con-retiro` | HECHO |
| H3.S3.M6 | La persona cobra su turno y recibe el aviso | aviso guardado, con el importe, y uno solo aunque el evento se repita | ciclo hasta la entrega con #1114 | HECHO |
| H3.S3.M7 | Sello de un grupo de más de un año (E10) | se sella y la cola muerta queda vacía | recorrido por escribir | HECHO (2026-12-27, dev `84c61c883`): con asientos de 400 días atrás se sella un bloque con los 3 eventos y las colas muertas quedan en 0 ([salida](../2026-12-27-cierre-recorridos/evidencia/sello-mas-de-un-anio.txt)) |
| H3.S3.M8 | App contra el stack | ingresa y paga | `flutter build web --profile` y navegador | HECHO (2026-12-27): compilada en profile e ingresó y pagó su cuota contra el gateway; saldo 150 → 50 y asiento 148 cuadrado ([salida](../2026-12-27-cierre-recorridos/evidencia/app-contra-stack.txt)) |

### H3.S4 — Vuelta 7: lo que pidieron F1 y la orquestadora
**CA:** cada pedido tiene su recorrido con servicios reales, sobre un commit nombrado, y sus fallas avisadas. **DoD:** `evidencia/recorridos-vuelta-7.txt` y `evidencia/cadena-de-la-cuota.txt`.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S4.M1 | #977: beneficiario distinto, en lista y con pasaporte | los limpios se activan y los de la lista no | `recorridos_t2.py kyb` | HECHO |
| H3.S4.M2 | #977: compra deshecha y sesión de otro negocio | la plata vuelve una vez y lo ajeno da 403 o 404 | `recorridos_t2.py desh otro` | HECHO |
| H3.S4.M3 | Retirarse con cuota vencida y reparto al cierre (E11) | cobra una sola vez, también con un reembolso a la vez | `retiro_vencida.py` con `REEMBOLSOS` | HECHO |
| H3.S4.M4 | Cadena del pago de una cuota (#1080, #1052, -h7 de E17) | nunca pagada sin el débito | `cadena_cuota.py` | HECHO |
| H3.S4.M5 | Seis toques del QR (#1104) y tope de retiros (#1095) | un comprobante para todos; el cuarto retiro frena | `recorridos_t2.py r3` y `dinero_p1.py retirar-limite` | HECHO |

### H3.S5 — Vueltas 8 a 14: la matriz de lo mostrado, sobre la última unión
**CA:** cada cosa que se muestra tiene su estado (real, simulado o sin probar) con commit, y lo de dinero pasa sobre la última unión. **DoD:** `MATRIZ-DE-LO-MOSTRADO.md` y las salidas nombradas.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S5.M1 | La compra que nadie entrega | la plata vuelve una vez y nunca antes del margen | `evidencia/compra-que-nadie-entrega.txt` | HECHO |
| H3.S5.M2 | Pagar la cuota con saldo con muchos grupos (#1184) | un débito y respuesta en menos de 3 s | `evidencia/muchos-grupos.txt` | HECHO |
| H3.S5.M3 | Misma clave y otro código, en transferir, QR y retirar | nunca se cobra dos veces | guion de dinero, sobre #1162 | HECHO |
| H3.S5.M4 | Recarga vencida, pagada tarde o dudosa (#1186) | cada pago del banco queda acreditado o en revisión | doce casos sobre `32b835128` | HECHO |
| H3.S5.M5 | Fotos y audios del chat (condición 262) | los ven las dos partes y nadie más | guion de adjuntos | HECHO (2026-12-27, dev `84c61c883`): la ven quien la manda y el negocio; cajero sin permiso y otra persona 404, sin sesión 401; almacén colgado, 503 ([salida](../2026-12-27-cierre-recorridos/evidencia/recorridos-base.txt)) |
| H3.S5.M6 | Ciclo central, cuota y tienda sobre la última unión | todo pasa y cuadra | pasada final | HECHO |
| H3.S5.M7 | Recargas y retiros simulados desde la pantalla (234) | la operadora contesta y en producción no existe | recorrido por pantalla | HECHO |
| H3.S5.M8 | Recargo cuando se acepta un descargo (261) | impago se anula, pagado se devuelve entre dos | recorrido con `aportes` y `garantia` reales | HECHO |
| H3.S5.M9 | Las webs se construyen como en producción | código 0 | `yarn workspace @aportaya/backoffice build` | HECHO |
| H3.S5.M10 | Matriz de lo mostrado sin filas de dinero o identidad en «sin probar» | ninguna | la matriz | A MEDIAS — 2027-01-01. **Anda:** pagar por QR visto en pantalla en un EMULADOR Android en la nube ([salida](../2026-12-31-emulador-nube/evidencia/pago.txt)); matriz versión 12; 429 y servicio apagado al cargar y retirar, lectura del extracto que falla y cambio de autenticador quedan como SIMULADO con su prueba. **No anda:** la matriz sigue con casillas de dinero o identidad en «sin probar» (`grep -c -i "sin probar"` → 22 líneas; el criterio pide ninguna). **Falta:** ver contra servicios la recarga en revisión (la app no tiene ese estado), el aviso y la alarma por correo o teléfono, el traspaso con grupo en curso y las casillas de las versiones 8, 10 y de las tablas. **Dónde quedó:** `MATRIZ-DE-LO-MOSTRADO.md`, rama `claude/f1-emulador-nube-20261231`, compila. · **2027-01-01, segunda tanda:** más casillas vistas en EMULADOR (matriz versión 13: invitación por cámara, grupo completo, tienda y ficha con servicio apagado, recarga) y las que versiones 9 a 11 ya habían visto por pantalla remiten a ellas. `grep -c -i "sin probar"` → 11 líneas, con motivo cada casilla; **sigue A MEDIAS** (backoffice, traspaso con grupo en curso, aviso y alarma, recarga en revisión sin pantalla). · **2027-01-02:** guiones contra la pila de Actions (56 de 56, corrida 53288598982; matriz versión 14). Quedan cinco motivos «sin probar» (recarga en revisión en pantalla, correo o teléfono y alarma, acuerdo por Kafka, reverso de cuota por QR, Grafana); el criterio pide ninguno: sigue A MEDIAS ([reporte](../2027-01-02-matriz-pila/REPORTE.md)). · **2027-01-02 (v15):** la recarga en revisión ya se vio por pantalla en el emulador (corrida 53304381364). Quedan cuatro motivos; sigue A MEDIAS. |
| H3.S5.M11 | Quitar un acceso con la sesión abierta (276), sobre `61372503e` | el mismo token deja de servir enseguida | recorrido contra `aportes`, núcleo y `erp` | HECHO |
| H3.S5.M12 | Invitar con `notificaciones` apagado (#1200), sobre `61372503e` | 503 sin crear nada; al reintentar, una sola invitación | recorrido con el servicio apagado y colgado | HECHO |
| H3.S5.M13 | El dinero entero, cada pedido dos veces | un efecto por pedido y el libro cuadra | `recorrido/dinero_entero.sh <TMP>` sobre `61372503e` | HECHO |
| H3.S5.M14 | El dinero entero y #1200 sobre la punta final de TEST | lo mismo | `recorrido/dinero_entero.sh <TMP>` | HECHO |
| H3.S5.M15 | Invitar por número con el rol común (302) y sin envíos, sobre `7db59ce4c` | entra una vez, se revoca, y no se manda nada | recorrido contra los servicios y la base | HECHO |
| H3.S5.M16 | Invitar desde la app | lo mismo, tocando la pantalla | app contra los servicios | DESCARTADO para T2: sin Flutter ni disco en su contenedor; pedido a E4 por F1 |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Las ramas siguen avanzando | resolución vieja | `rerere` y una vuelta cada 30 minutos |
| 15 GB de memoria para todo el stack | no entra completo | levantar por recorrido |
