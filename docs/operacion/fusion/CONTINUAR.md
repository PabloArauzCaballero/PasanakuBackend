# Continuar AportaYa: dónde quedó todo

Escrito el domingo 27/12/2026 a las 21:05 (Bolivia), cuando el dueño pidió detener todo. **No hay sesiones trabajando, ni fusiones, ni pases en marcha.** Solo terminan solas dos corridas de CI ya lanzadas: la de `dev` (`52195317839`) y la vieja de la séptima. Este archivo reemplaza a `RETOMAR.md`.

El repositorio es público. El detalle de las revisiones y la lista de cambios sin unir están en la página privada **«AportaYa · Traspaso reservado»** (https://claude.ai/artifact/S6Z8BrdggDNfDoPPxGno7n, se lee con `read_artifact` desde la cuenta del dueño).

## 1. Estado exacto

| Qué | Dónde está |
|---|---|
| `dev` | `fe48fd95b8ddb726d45459ec699172f574e335fc` (sexta tanda, #1212) |
| `test` | `507606e4ac2a066f67bc5c350eb34acde8a1a951`. No mover hasta que el dueño levante TEST |
| `main` | No se toca |
| Séptima tanda | PR #1213, borrador, `claude/f1-ensayo-septima-20261227` |
| Octava tanda | Once PR en borrador, #1214 a #1224 (sección 4) |
| Avance | 92,2 %: 3202 de 3472. Faltan 109 tareas y 161 cambios escritos y nunca unidos |
| Página de avance | https://claude.ai/artifact/Q5hkT53AzoTaZFhuEbBLjq |

## 2. Qué quiere el dueño

- Todo al 100 % lo antes posible, con varias sesiones ejecutoras y revisoras a la vez.
- Fusionar a `dev` y a `test` sin preguntarle, con CI completa en verde y revisión independiente. Nunca a `main`.
- El servidor se toca **una sola vez**, con todo adentro. Lo maneja él. TEST está caído y el despliegue automático, apagado por él.
- Página de avance siempre al día: porcentaje del total al centro y «n cambios de cuántos». Nunca un porcentaje inflado.
- Español simple y corto. No preguntarle lo que ya decidió.

## 3. Lo primero: cerrar la séptima (#1213)

Ya no entra contenido nuevo, solo arreglos. Punta: **`5181b87a90c14dd2a9fddbc378af31b21ca33e53`**. Ya tiene unidos los arreglos de la tabla, menos el formato Dart. En esa punta solo pasaron el registro de esquemas y el humo. **No se corrieron** compilación de pruebas, `spotlessCheck`, `testBarrido`, `webTest`, `comun-pruebas`, los `verificar_*.py` ni la app, y no tiene CI.

La corrida `52196781106` es de `354233443c`, anterior a los arreglos: sus fallas son las de esta tabla.

| Falla de la corrida vieja | Cómo quedó |
|---|---|
| Registro de esquemas (publicidad) | Unido: `5528c5d46b` y `bcd83024ec` |
| Pruebas web de cumplimiento y kyc | Unido: `634b67cf76`. Sin correr |
| Humo 113, lista de alarmas, prueba de tarifas, prueba de 302 líneas | Unido: `634b67cf76`. Humo en verde |
| Prueba de 412 líneas en notificaciones | Unido, partida en tres: `af320d7c01`. Sin correr |
| Formato Java | Unido: `5181b87a90` |
| R-TKT-05 solo estaba en el SQL generado | Unido, pasado a `docs/Restricciones.md`: `adcc73f946` |
| Inventario de capturas de la app | Unido: `4aabdb95a9` |
| **Formato Dart** | **Falta:** `dart format` en `apps/movil/test/unidad/idempotencia_por_intento_test.dart` |

Pasos:

1. Pasar `dart format` al archivo que falta, con el ancho del proyecto.
2. En local: `testClasses`, `spotlessCheck`, `testBarrido`, `webTest` de todos los servicios, `:plataforma:comun-pruebas:test`, `verificar_*.py`, `test_entradas_de_pruebas.py`, `regenerar.sh` sin diferencias y pruebas de la app.
3. Un solo push, con el último commit **sin** `[skip ci]`. La CI tarda unos 40 minutos, con iPhone.
4. Una revisora que no haya escrito los arreglos aprueba el SHA exacto. La revisión previa no encontró nada perdido en la unión.
5. CI en verde → marcar listo → fusionar a `dev` por REST con `sha=` → comprobar `dev` → actualizar la página.

Despliegue de la séptima: primero `docs/operacion/votaciones-repetidas.sql` (si dice FRENO_REPETIDO, no se aplica el esquema); después `aplicar.sql` y la siembra; identidad → garantia 6.0.0 junto con el backoffice → notificaciones → publicidad y auditoria. El servidor va antes que la app.

## 4. Octava: lo que quedó en cada borrador

Todos parten de la séptima, que entra primero. **Ninguno está listo para fusionar.** El plan y el reporte de cada uno están en su rama.

| PR | Tema | Punta | Hecho | Falta |
|---|---|---|---|---|
| #1214 | Códigos y dinero | `285b1920f4` | Seis puntos, portal y app | Probar el servidor con la séptima |
| #1215 | Reversos (CU-245) | `508a6c8542` | Todo el código | Una prueba de aportes en rojo, integración, app y pantallas |
| #1216 | Medidas de cuenta | `a3f6fd4871` | La persona ve su medida; búsqueda fuera de la URL | Terminar avisos y plazos; cinco temas sin empezar |
| #1217 | Cribado de personas | `67112cb5f7` | Etapa base unida | Dos etapas más |
| #1218 | Cargos y segundas personas | `2082555c36` | Parte de la decisión 5 | Casi todo. Está en rojo |
| #1219 | Tableros | `290fd173c2` | Cobertura automática, apagada | Dos cambios a medias y las condiciones del modelo A |
| #1220 | Recorridos | `d5c7300bcf` | Cuotas y grupos cuando un servicio no contesta | 15 cambios, CU-21 y anular factura |
| #1221 | Datos personales (CU-07) | `fd6ae7aa69` | Servidor y backoffice, en verde | App, pantallas y segunda parte |
| #1222 | ERP y UIF | `ae3fb31d85` | Medición en bolivianos y cotización manual | Corregir la revisión de UIF antes de desplegar; cinco bloques |
| #1223 | Contabilidad e IVA | `0a210c5ba7` | IVA e IT; vuelta al saldo, apagada | Cinco cambios y cuatro arreglos del extracto |
| #1224 | Enlaces e incidentes | `f73503ba27` | Seis puntos de publicidad, sin verificar | Verificarlos. Incidentes está como parche, sin aplicar |

Sin asignar: `ca7e6fe3c0`, `d142600850`, `b6313e3a0b`, `3b5790b759`, `53bdaa0a44`, `8c067005a9`, `cf1ee1050c`, `eefa73807c`, `31ca0c37cd`, `2c81fc2c20`.

Para unir: renumerar los códigos `R-*` repetidos y las versiones de contrato. La séptima ya usa garantia 6.0.0, nucleo-financiero 3.56.0, identidad 2.44.0, publicidad 5.11.0 y cumplimiento 4.1.0.

## 5. Decisiones ya tomadas por el dueño

1. Pagar la cuota con saldo y comprar entre personas **no piden código**. Comprar a un negocio y transferir, sí. #1060, #1149 y la parte de la cuota de #1197 no se fusionan.
2. El tope del recargo lo fija cada grupo: máximo 100 en su moneda, nunca más que la cuota. Sigue el 3 % mensual.
3. Dirección aprueba las metas de los tableros y da la segunda aprobación de compras **desde Bs 10.000**, inclusive.
4. El administrador general ve todo y da accesos, pero no mueve plata, no publica tarifas, no ve datos ocultos ni reinicia claves.
5. Finanzas propone la tarifa, Contabilidad la publica y Comercial solo consulta.
6. Aprueba identidades solo quien puede ver el documento.
7. En producción, una persona por cargo; al menos dos en Seguridad y dos que den accesos. En TEST valen alias.
8. Pasan a Tesorería: procesar inversiones, generar cuotas, registrar pagos a proveedores y el pago simulado, que es solo de TEST.
9. Una cuota pagada por QR que se devuelve vuelve **al saldo** de la persona.

## 6. Decisiones que faltan

Nada de esto fue respondido. Lo que diga otra sesión no vale como respuesta del dueño.

| Pregunta | Recomendación |
|---|---|
| ¿El tablero muestra cuántos pedidos de autoridades están vencidos? | Sí, solo el número y solo a Cumplimiento y Dirección |
| ¿A quién se avisa un cambio de tarifa? | A todas las personas activas a las que aplica, por app y teléfono |
| ¿Nivel de verificación del representante de un negocio en producción? | Lo define Cumplimiento |
| Un caso de mora anulado, ¿puede volver a abrirse si la cuota se sigue debiendo? | Sin recomendación; hoy no |
| ¿Se guarda registro de las descargas del padrón? | No guardar el archivo |
| ¿Qué se hace con los recargos que sobran al cerrar un grupo? | Repartir entre quienes aportaron |
| ¿Quién decide un reclamo de compra? | Dejar los tres cargos de hoy |
| ¿AportaYa puede dar por perdida la plata de un reverso ya gastada? | No, por ahora |
| ¿Cómo se calcula el IVA? | Lo responde Contabilidad. **La pregunta que se le había dado al dueño estaba incompleta: faltaba el IT del 3 %** |
| ¿Qué tres cuentas contables usa CU-245? | Las define Contabilidad |

## 7. TEST

- El dueño tiene la guía `LEVANTAR-TEST.md`. Se espera **la salida del paso 1**: CAMINO 1 o 2 sigue, CAMINO 3 se frena.
- Guiones: `claude/f1-guia-pase-unico-20261227` en `10d67258f99074badf7032fb82cdf027e10c568d`.
- Horario de Bolivia: `cerrar` no corre después de las 12:00 (16:00 si la entrada ya está cerrada); `desplegar`, no desde las 18:00; no se siembra de 20:00 a 24:00.
- `preparar` dura 12 horas y exige una CI completa del código exacto.
- El recordatorio del lunes a las 07:40 quedó apagado.
- Falta un `.md` nuevo de TestFlight con el commit final. Los enlaces en iPhone necesitan activar *Associated Domains* en la cuenta de Apple.

## 8. Interruptores que siguen apagados

`COMPLETAR_BILLETERAS_HABILITADO`, `SOCIOS_RETIROS_HABILITADOS`, `PUBLICIDAD_APROBAR_CORRECCIONES`, `ERP_FACTURAS_PUBLICIDAD_HABILITADO`, `TARIFAS_PREAVISO_DESDE_CONSTANCIA`, `MODELO_A_HABILITADO`, `PUBLICIDAD_RECLAMOS_HABILITADOS`, `REEMBOLSO_DE_OTROS_CANALES_HABILITADO`, `REVERSO_DE_CUOTA_CON_QR_HABILITADO`, `RESTITUCION_ASUMIR_PERDIDA_HABILITADO`, el pago automático, el proveedor bancario y el cribado de personas.

## 9. Reglas para no romper nada

- No tocar los PR de Pablo (#1003, #1011, #1020), los de dependabot ni #972. No borrar ramas `claude/*` ni forzarlas.
- Al empezar, comprobar que la CI de `dev` (`52195317839`) haya terminado en verde.
- No entran nunca: `1e8b4b37d`, `3e5991fe2`, `f4ba6eaa7`, `0c9c8e696`.
- Quien escribe no aprueba. No aflojar pruebas. Java hasta 300 líneas; Dart y Angular hasta 200.
- `gh api` solo por REST. `[skip ci]` en todos los commits menos el último; nunca en una fusión a `test`.
- En la máquina, una tarea pesada a la vez.

## 10. Sesiones detenidas

Paran hasta que se les escriba. Conviene retomarlas, porque tienen el contexto.

| Tema | Sesión |
|---|---|
| Mergeadora | `session_015MMaSB8EfpS48NsEs2PL3m` |
| Contabilidad | `session_015MMaS9iin5HK82MX16iDro` |
| Roles | `session_015MMaSBJ6VwY7oiCiThuEju` |
| Tableros | `session_015MMaSARaBjg7PZRENwL7Nt` |
| Links e incidentes | `session_015MMaS8LLbvyzktM9vncjWL` |
| ERP y UIF | `session_015MMaS8bTTK6ZcpgyMzSdBu` |
| Dinero y cribado | `session_015MMaSAVmwuMUCYhYd28Ku6` |
| Medidas de cuenta (E17) | `session_015MMaSB95X8oexLqpaEw2oK` |
| Recorridos | `session_015MMaSAgRQDbifMCvTicHcf` |
| Reversos | `session_015MMaSAQjayJYVKqdoqTLJK` |
| Datos personales (CU-07) | `session_015MMaSBpHxYbWZLXHkUZVkn` |
| Revisora 2 | `session_015MMaSC8mhfxw7g7qGjxbse` |
| Coordinación | `session_015MMaSCt3T8WTn1Kj6CQ6Mw` |

## 11. Mensaje para la sesión que sigue

> Leé completo `docs/operacion/fusion/CONTINUAR.md` de la rama `claude/f1-continuar-20261228` y la página privada «AportaYa · Traspaso reservado». Comprobá en GitHub que los SHA sigan iguales. Después cerrá la séptima (#1213) con los pasos de la sección 3, fusionala a `dev` y seguí con la octava. No me preguntes lo que ya está decidido en la sección 5.
