# Plan — Condiciones de negocios: 120 y 277, 218, 116 y 216

- Fecha: 2026-12-26 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-e7-kyp-proveedores` (rama `claude/e7-kyp-proveedores-20261225`)
- Base: `claude/f1-tanda-dos-servidor-20261226` en `2dd060be4`. Rama: `claude/s5-negocios-20261226`.
- Resultado observable: el negocio lee y contesta los mensajes de sus clientes, y nadie más; la analítica muestra a cada
  usuario solo sus sucursales; los documentos con datos de una persona los abre solo Cumplimiento; y un control hecho contra
  listas inventadas se ve como simulado.
- Kill-test: dar de alta un usuario de negocio y pedir su bandeja de chats. Si responde 404, la 120 y la 277 no están hechas.

## Qué hay en la base (comprobado en el código)
| Condición | Ya está | Falta |
|---|---|---|
| 120 y 277 | Bandeja, envío y corte por miembro en `conversaciones`; portal con sus pantallas | Nadie llena la copia `miembro_socio_chat`: ni publicidad avisa ni el chat escucha |
| 218 | El alcance por sucursal ya se lee en cada pedido (`AccesoDelSocio`) y rige en ventas | `CU150AnaliticaDelSocio` no lo usa |
| 116 | La parte de `kyc` (permiso `DOCUMENTO_IDENTIDAD_VER`, con motivo y registro) | La parte de `publicidad`: el poder del representante y los documentos sueltos |
| 216 | El doble de listas y su freno por defecto | La marca en cada control, los carteles y el freno de arranque en producción |

El código de E7 para casi todo esto sigue publicado dentro de su rama grande: se copia tema por tema, no se fusiona.

## Alcance
- IN: lo que falta de la tabla, con sus pruebas, contratos, esquema aditivo, pantallas y criterios de aceptación.
- OUT: resolver coincidencias con pantalla propia, freno del dinero, homónimos, reemplazos (el resto de la rama de E7).
- Ambigüedades registradas:
  - D8 de E7 decía «quien trabaja en algunas sucursales no ve la analítica». El texto de la 218 dice que lo que ve
    **respeta** sus sucursales. Supuesto: ve los números de las suyas, no un rechazo. Confirma: dueño.
  - Una compra sin sucursal (de antes de que existieran) no es de ninguna: la ve solo quien tiene todas. Confirma: dueño.
  - Documentos reservados: el poder del representante y los sueltos («otro»). NIT y matrícula son del negocio y los sigue
    bajando quien carga. Confirma: Cumplimiento.

## H1 — El negocio lee y contesta sus chats, y nadie más (120 y 277)
**CA:** Dado alguien que atiende un negocio, cuando abre la bandeja, entonces ve y contesta solo los chats de ese negocio; y cuando
le quitan el acceso, deja de verlos en segundos.
**DoD:** integración de `publicidad` y `conversaciones` con base real, y Kafka real entre las dos. **Estado:** HECHO

### H1.S1 — El aviso
**CA:** cada cambio de acceso sale una vez y el chat lo aplica sin retroceder. **DoD:** los de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Versión del vínculo puesta por la base y marca de «avisado» (R-PUB-22) | Cambiar un rol por cualquier camino sube la versión | `*CU145DifundirMiembrosTest` | HECHO |
| H1.S1.M2 | Publicidad avisa por su outbox, también los vínculos que ya existían | Un aviso por cambio, aunque corra dos veces | `*CU145DifundirMiembrosTest` | HECHO |
| H1.S1.M3 | El chat aplica el aviso | Repetido o viejo no cambia nada | `*CU155MiembrosPorEventoTest` | HECHO |
| H1.S1.M4 | Contestar y perder el acceso | Contesta, el cliente lo lee; sin acceso, 404 al leer y al contestar | `*CU155MiembrosPorEventoTest` | HECHO |
| H1.S1.M5 | De punta a punta con Kafka real | La baja corta la bandeja en segundos | recorrido, salida en `evidencia/` | HECHO |

## H2 — La analítica respeta las sucursales (218)
**CA:** Dado un usuario con una sucursal asignada, cuando abre la analítica, entonces los números son de esa sucursal.
**DoD:** integración con base real y pantalla mirada. **Estado:** HECHO

### H2.S1 — Servidor y portal
**CA:** el de H2. **DoD:** los de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Reseñas, sugerencias y ventas filtradas por la sucursal de su compra | Otra sucursal no suma; sin sucursales, ceros | `*CU150AnaliticaPorSucursalTest` | HECHO |
| H2.S1.M2 | El portal dice que los números son de sus sucursales | Se ve solo a quien está limitado | spec del portal y capturas | HECHO |

## H3 — Los documentos con datos de una persona los abre solo Cumplimiento (116)
**CA:** Dado el poder de un representante, cuando lo pide quien carga el alta, entonces recibe 403; Cumplimiento lo abre con motivo y
queda registrado. **DoD:** integración y web, pantallas miradas. **Estado:** HECHO

### H3.S1 — Servidor y pantallas
**CA:** el de H3. **DoD:** los de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Ruta aparte con `DOCUMENTO_IDENTIDAD_VER`, motivo y registro | Quien carga: 403; sin sesión: 401; Cumplimiento: 200 y queda el motivo | `*CU143DocumentosDelExpedienteTest`, `*DocumentoDeSocioWebTest` | HECHO |
| H3.S1.M2 | En el alta, el documento figura presentado y no se abre | Sin botón de abrir | spec del backoffice | HECHO |
| H3.S1.M3 | En Cumplimiento, la lista de negocios y su ficha con los documentos | Pide motivo antes de abrir | spec y capturas | HECHO |

## H4 — Un control contra listas simuladas se ve simulado (216)
**CA:** Dado un control hecho contra listas inventadas, cuando se mira en el alta o en Cumplimiento, entonces dice que es simulado; y en
producción el servicio no arranca con ellas. **DoD:** integración, arranque y pantallas miradas. **Estado:** HECHO

### H4.S1 — Marca, freno y carteles
**CA:** el de H4. **DoD:** los de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Cada control guarda si fue simulado y el contrato lo dice | La marca no se puede cambiar | `*CU143MarcaDeListasSimuladasTest` | HECHO |
| H4.S1.M2 | Producción no arranca con las listas simuladas | Arranque rechazado | `*DobleDeListasSoloFueraDeProduccionTest` | HECHO |
| H4.S1.M3 | El alta guarda la marca, y en producción no alcanza para aprobar | Falta el `CRIBADO`: 409 al aprobar | `*CU143ListasSimuladasTest` | HECHO |
| H4.S1.M4 | Cartel en el alta y en Cumplimiento | Se ve antes y después de decidir | specs y capturas | HECHO |

## H5 — Cierre
**CA:** todo lo generado al día y los controles en verde. **DoD:** los de abajo. **Estado:** HECHO

### H5.S1 — Controles
**CA:** el de H5. **DoD:** los de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Esquema sobre base vacía y sobre la de la base, y segunda corrida | Sin errores y sin filas nuevas | `aplicar.sql` | HECHO |
| H5.S1.M2 | Generados y verificadores | Salida 0 | `regenerar.sh`, `verificar_boveda.py`, `verificar_criterios.py`, `verificar_matriz_negativa.py` | HECHO |
| H5.S1.M3 | Formato, barrido y contratos | Verde | `spotlessCheck`, `testBarrido`, `:plataforma:comun-pruebas:contractTest` | HECHO |
| H5.S1.M4 | Regresión de los servicios tocados | Verde | `test`, `webTest`, `integrationTest` de los tres | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Kafka caído durante una baja | El chat sigue con el último acceso conocido | El outbox lo entrega al volver; se declara |
| Columnas nuevas sobre una base con datos | Romper filas viejas | Todas admiten nulo y se aplican con `ADD COLUMN IF NOT EXISTS` |

## H6 — Lo que pidió la revisión

**CA:** Dado lo observado en la revisión de 120, 218 y 116, cuando se corrige, entonces cada punto tiene su prueba y ninguna suite empeora.
**DoD:** suites de publicidad y conversaciones, backoffice y portal en verde, y los controles del repositorio.
**Estado:** HECHO

### H6.S1 — Documentos, rastro y chats
**CA:** los puntos obligatorios quedan resueltos y probados. **DoD:** las pruebas de cada fila.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | Motivo de apertura con texto de verdad | Espacios o signos sueltos dan 400 y no dejan rastro | `:servicios:publicidad:test webTest integrationTest` → 0 fallas | HECHO |
| H6.S1.M2 | El rastro de la ficha dice el permiso usado | Cumplimiento queda con el suyo | misma suite → 0 fallas | HECHO |
| H6.S1.M3 | Colección de Postman con el permiso de la bandeja | Vuelven el permiso y el caso «sin sesión» | `regenerar.sh` y búsqueda en la colección | HECHO |
| H6.S1.M4 | Una baja no se pierde aunque la base esté caída | Base caída durante la baja; vuelve, y el acceso se corta solo | prueba con Kafka y PostgreSQL reales → PASS | HECHO |
| H6.S1.M5 | Alta y baja con Kafka real, con tiempo medido | Menos de 5 segundos | misma prueba → PASS | HECHO |
| H6.S1.M6 | Cambiar un paquete y habilitarlo a la vez no deja un acceso de más | Los dos se ordenan y el aviso sale con lo vigente | `CU145DifundirMiembrosTest` → 0 fallas | HECHO |
| H6.S1.M7 | Prueba de que editar el paquete vuelve a avisar | Falla si se quita la llamada | mutación → rojo | HECHO |
| H6.S1.M8 | Alarma de cambios de acceso sin avisar | La regla se dispara con uno detenido | contrato de alarmas y prueba de integración → 0 fallas | HECHO |
| H6.S1.M9 | ADR-070 y sentencia repetida en restricciones.sql | Nombre vigente y una sola sentencia | `regenerar.sh` → rc 0 | HECHO |

### H6.S2 — Pantallas
**CA:** los textos dicen lo que pasa. **DoD:** suites de los dos frentes y capturas miradas.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S2.M1 | Reseñas y Sugerencias dicen que son de todo el negocio | Lo lee quien tiene solo algunas sucursales | suite del portal → 0 fallas | HECHO |
| H6.S2.M2 | Documentos: botones distintos, título y aviso correctos | Dos del mismo tipo se distinguen y el aviso nombra cuál falló | suite del backoffice → 0 fallas | HECHO |

### H6.S3 — Segunda revisión
**CA:** Dado lo que pidió la segunda revisión, cuando se quita cada corrección, entonces una prueba falla.
**DoD:** suites de `publicidad` y `conversaciones`, `spotlessCheck` y `testBarrido` → 0 fallas sobre la versión final.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S3.M1 | Prueba del permiso que queda en el rastro, y motivo sin letras invisibles | Falla si el permiso es siempre el mismo | `*QuienAbreLosReservadosWebTest`, `*MotivoDeAperturaTest` → 0 fallas | HECHO |
| H6.S3.M2 | Paquetes y accesos toman los vínculos en el mismo orden | Falla sin el orden o sin tomar la asignación | `*CU175VinculosEnOrdenTest` → 0 fallas | HECHO |
| H6.S3.M3 | Reintento sin tope solo si la base no está disponible | Lo demás sigue con el tope común | `*ReintentoDeMiembrosTest`, `*ConexionCortadaRepositorioTest`, `*CU155AccesoQueSeQuitaKafkaTest` → 0 fallas | HECHO |
