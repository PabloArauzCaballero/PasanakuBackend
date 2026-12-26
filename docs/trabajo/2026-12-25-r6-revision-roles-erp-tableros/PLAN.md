# Plan — Revisión R6: roles, ERP comercial y tableros

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (solo revisión) · Predecesor: `2026-12-25-brechas-experiencia`
- Resultado observable: la orquestadora recibe, por cada PR de E13, E14 y E16, un veredicto sobre un commit exacto con ataques ejecutados.
- Kill-test: un ataque obligatorio sin salida pegada.

## Alcance
- IN: propuestas, ejecución de ataques, hallazgos y veredictos. Los ataques viven en una copia de trabajo descartable.
- OUT: corregir código, fusionar, abrir PR, TEST, servidores.
- Ambigüedades registradas: «todos los permisos, pero con datos ofuscados» frente a «profunda segregación de funciones»; la decide el usuario por medio de la orquestadora.

## H1 — Línea de base de `dev` atacada
**CA:** Dado `dev` d3d7f9ca5, cuando se ejecutan los ataques, entonces cada sospecha queda confirmada o descartada con salida.
**DoD:** salidas reservadas, fuera del repositorio público.
**Estado:** HECHO

### H1.S1 — Ataques sobre lo que ya existe
**CA:** cada sospecha tiene veredicto. **DoD:** pruebas ejecutadas con `svc_*`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Ataque 1 sobre `dev` (detalle reservado) | Tiene veredicto con salida | Prueba dirigida de integración → salida reservada | HECHO |
| H1.S1.M2 | Ataque 2 sobre `dev` (detalle reservado) | Tiene veredicto con salida | Prueba dirigida de integración → salida reservada | HECHO |
| H1.S1.M3 | Ataque 3 sobre `dev` (detalle reservado) | Tiene veredicto con salida | Prueba dirigida de integración → salida reservada | HECHO |
| H1.S1.M4 | Ataque 4 sobre `dev` (detalle reservado) | Tiene veredicto con salida | Prueba dirigida de integración → salida reservada | HECHO |

HECHO significa ataque ejecutado, no defensa correcta. El detalle se comparte solo entre sesiones hasta la corrección.

## H2 — Propuestas revisadas
**CA:** E13, E14 y E16 tienen respuesta escrita antes de programar. **DoD:** mensaje enviado. **Estado:** HECHO

### H2.S1 — Una respuesta por propuesta
**CA:** dice qué se acepta y qué bloquea. **DoD:** mensaje enviado. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Propuesta de E13 | Respondida | `send_message` entregado | HECHO |
| H2.S1.M2 | Propuesta de E14 | Respondida | `send_message` entregado | HECHO |
| H2.S1.M3 | Propuesta de E16 | Respondida | `send_message` entregado | HECHO |

## H3 — Veredicto por commit exacto
**CA:** cada PR tiene aprobación o rechazo ligado a su commit. **DoD:** ataques ejecutados y mensaje a la orquestadora. **Estado:** BLOQUEADO

### H3.S1 — Ejecución de los tres trabajos
**CA:** feliz, peor caso y límite por flujo. **DoD:** salidas reservadas, fuera del repositorio público. **Estado:** BLOQUEADO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M4 | E14, #1013 en fd02bcef6 | Veredicto enviado | Ataques con `svc_erp` y suite de `erp` → aprobado, 135 pruebas y 0 fallas | HECHO |
| H3.S1.M5 | E13, primera parte en 474868c3b | Veredicto enviado | Ataques con `svc_identidad` → no aprobado, detalle reservado | HECHO |
| H3.S1.M6 | E13, primera parte corregida en f073f3cb3 | Veredicto enviado | Ataques con `svc_identidad` y 28 pruebas dirigidas → aprobado | HECHO |
| H3.S1.M7 | E16, cambio chico en a3e3e6940 | Veredicto enviado | Ataques con `svc_auditoria`, 47 pruebas dirigidas y 8 recorridos de pantalla → aprobado | HECHO |
| H3.S1.M8 | E16, escritor de CSV en 492de188c | Veredicto enviado | Archivo hostil abierto en una planilla → no aprobado, detalle reservado | HECHO |
| H3.S1.M9 | E13, padrón y avisos en e728b5237 | Veredicto enviado | Ataques con `svc_identidad` y pruebas dirigidas → no aprobado, detalle reservado | HECHO |
| H3.S1.M10 | E13, permisos y control de rutas en 3febc0677 | Veredicto enviado | Siembra en base poblada y rutas de prueba → no aprobado, detalle reservado | HECHO |
| H3.S1.M11 | E16, CSV en 00ed94ab0 y PDF en f8eea730f | Veredicto enviado | Suite de `comun-documentos`, apertura en una planilla y PDF mirado → aprobados | HECHO |
| H3.S1.M12 | E16, ADR-098 en 0c14d5e4c | Veredicto enviado | Lectura del diseño contra la lista de ataques → aprobado | HECHO |
| H3.S1.M13 | E13, padrón y avisos corregidos en d32d9e38f y permisos en 9f6095c51 | Veredicto enviado | Ataques repetidos y pruebas dirigidas → aprobados | HECHO |
| H3.S1.M14 | E13, segunda persona para dar un rol en 6d7af26e2 | Veredicto enviado | Diez ataques al caso de uso → no aprobado, detalle reservado | HECHO |
| H3.S1.M15 | E16, documentos en 3da62db0e | Veredicto enviado | Archivos abiertos y salidas lentas → no aprobado, detalle reservado | HECHO |
| H3.S1.M16 | E16, días recuperados en 39c8d65c7 | Veredicto enviado | Pruebas dirigidas y arranque de kyc → aprobado | HECHO |
| H3.S1.M17 | E14, tres personas y cierre del mes en de9df1ef2 | Veredicto enviado | Ataques con `svc_erp` y dos sesiones → no aprobado, detalle reservado | HECHO |
| H3.S1.M18 | E13, unión de dos partes en 727121b83 | Veredicto enviado | Ataques repetidos y 57 pruebas → aprobado | HECHO |
| H3.S1.M19 | E13, alta y cambios con segunda persona en 576f65b6f | Veredicto enviado | Ataques con base real, dos sesiones y pantallas → aprobado, mejoras reservadas | HECHO |
| H3.S1.M20 | E13, suite completa forzada de 576f65b6f | Aprobación retirada | `--rerun` y sonda → un hallazgo, detalle reservado | HECHO |
| H3.S1.M21 | #1028, 48bc3410a | Veredicto enviado | Cuatro dueños de base → aprobado | HECHO |
| H3.S1.M22 | #1031, bc770d705 | Veredicto enviado | Guion propio y contraejemplo → aprobado | HECHO |
| H3.S1.M23 | #1029, 629b55b72 | Veredicto enviado | Dos sesiones de base, suites y pantallas → aprobado | HECHO |
| H3.S1.M24 | E16, PDF y CSV en e453efed9 | Veredicto enviado | Descargas trabadas y LibreOffice → aprobado | HECHO |
| H3.S1.M25 | E16, correcciones en 89e6b3720 | Veredicto enviado | Ataques al registro → no aprobado, detalle reservado | HECHO |
| H3.S1.M26 | #1038, 8179b88fa | Veredicto enviado | Once servicios arrancados → aprobado | HECHO |
| H3.S1.M27 | #1018, 5362aacbc | Veredicto enviado | Kong real → aprobado | HECHO |
| H3.S1.M28 | E13, 4cdd55acf | Veredicto enviado | Prueba del guion y dirigidas → aprobado | HECHO |
| H3.S1.M29 | E13, 9e6462d82 y 86f5a577f | Veredicto enviado | Suite forzada y ataques → en espera de una base nueva | HECHO |
| H3.S1.M30 | E14, d28ad8ad3 | Veredicto enviado | Servidor, base y Kafka reales → no aprobado, detalle reservado | HECHO |
| H3.S1.M31 | #1038, repaso de 8179b88fa | Aprobación retirada | Pruebas de arranque de doce servicios → tres fallas en nucleo-financiero | HECHO |
| H3.S1.M32 | #1051, 8400a3777 | Veredicto enviado | Pruebas dirigidas → aprobado | HECHO |
| H3.S1.M33 | #1055, 36202e55c | Veredicto enviado | Guion ejecutado → aprobado | HECHO |
| H3.S1.M34 | E13, f5978bd1a, d9c0e0bac y 76f36c433 | Veredicto enviado | Dirigidas y barridos → en espera de una base nueva | HECHO |
| H3.S1.M35 | E16, 734fc2559 | Veredicto enviado | Suite de documentos y descargas trabadas → aprobado | HECHO |
| H3.S1.M36 | E7, reemplazo y disolución en 3b5790b75 | Veredicto enviado | Ataques con `svc_garantia`, esquema sobre base con datos y pantalla → no aprobado, detalle reservado | HECHO |
| H3.S1.M37 | E13, 5aac5b99c, f6a2fe65a y 156c9f8cc | Veredicto enviado | Suites forzadas y lectura de las integraciones → aprobado | HECHO |
| H3.S1.M38 | E14, dd83d2f8d | Veredicto enviado | Ataques repetidos, suites, esquema y pantallas → aprobado | HECHO |
| H3.S1.M39 | #1018, ec219af2a | Veredicto enviado | Comparación con la fusión automática → aprobado | HECHO |
| H3.S1.M40 | #1038, 9bb3ecab3 | Veredicto enviado | Pruebas de arranque y barrido → aprobado | HECHO |
| H3.S1.M41 | Cargos con E13 y E14 juntas | Informe enviado | Siembra real y ataque a un circuito → dos hallazgos previos, detalle reservado | HECHO |
| H3.S1.M42 | #1038, 41d863abb | Veredicto enviado | Comparación con la fusión automática | HECHO |
| H3.S1.M43 | E13, dd421336a, 7a6298572, 63108ab50, a63d36000 y 4c7130dae | Veredicto enviado | Suites forzadas, ataques, esquema y pantallas → aprobado | HECHO |
| H3.S1.M44 | Cruce de cargos repetido y tres circuitos de dinero | Veredicto enviado | Siembra real y ataques → dos hallazgos previos, detalle reservado | HECHO |
| H3.S1.M45 | E18, 84bd9edf4 y 0a00ab02e | Veredicto enviado | Ataques en serie y a la vez → no aprobado, detalle reservado | HECHO |
| H3.S1.M46 | #1069, 6a6d4891e y 9613f4a2a | Veredicto enviado | Guion con la base apagada y cuatro sabotajes → aprobado | HECHO |
| H3.S1.M47 | E14, 63ccc4657 | Veredicto enviado | Ataques al presupuesto, esquema sobre base con datos y suites → aprobado | HECHO |
| H3.S1.M48 | E13, f434c474c | Veredicto enviado | Siembra real y pruebas por cargo → aprobado | HECHO |
| H3.S1.M49 | #1075, f2f951107 | Veredicto enviado | Unión leída y humo en base limpia → aprobada mi parte | HECHO |
| H3.S1.M50 | Condición 104 de E14, permisos y separación de funciones, hasta 21595388b | Veredicto enviado: Aprobada en permisos | CU-114 y rol real en fe79418c4: 56 de integración y 185 web, 0 fallas; 21595388b solo leída, no cambia permisos | HECHO |
| H3.S1.M51 | #1081 de E1, condición 106, 4da3df460 | Veredicto enviado: Aprobada | CU-02: 9 y 5 de núcleo, 20 y 5 de cumplimiento, 0 fallas; 12 vueltas de recargas a la vez que el cambio de nivel, 0 diferencias | HECHO |
| H3.S1.M52 | #1075 de E15, unión 57fdc6aa0 | Veredicto enviado: Aprobada con condición: suites de la unión sin fallas | lectura de la unión, sin ejecutar | HECHO |
| H3.S1.M53 | E18, puntas 047635e99 y b5aeffd91 | Veredicto enviado: Correcta en exactitud; reemplazada por rendimiento, no entra | 110 vueltas de operaciones a la vez, 0 registros de menos; núcleo 942 y 172 en 047635e99, 387 dirigidas en b5aeffd91, 0 fallas; 368 funciones iguales tras subir desde dev | HECHO |
| H3.S1.M54 | #1088 de E5, condición 105, 9c48d2701 | Veredicto enviado: No aprobada | 137, 33, 120, 14 y 8 pruebas sin fallas; el ataque propio encontró un P1, enviado por mensaje | HECHO |
| H3.S1.M55 | E13 -h15, 954bd59af | Veredicto enviado: Aprobada | tarifas 32, organizador 34, grupos 74, identidad 13, cumplimiento 18, comun-pruebas 70 y 11, 0 fallas; ataque con el rol real de base | HECHO |
| H3.S1.M56 | E13 -h16, condición 116, 41c120afc | Veredicto enviado: Aprobada por R6; falta R4 | kyc 25, 76 y 106, comun-pruebas 70 y 11, 0 fallas | HECHO |
| H3.S1.M57 | E14 -h6, d907a8184 | Veredicto enviado: Aprobada por R6; importes R1 | ERP 19, 212 y 59; 283 de pantalla y 15 recorridos simulados, 0 fallas; muestra de capturas revisada | HECHO |
| H3.S1.M58 | Condición 104 de E14, importes, 21595388b | Veredicto enviado: Aprobada | modelo propio: 80.000 historias, unas 300.000 facturas, ningún cobro de más; CU-114 46 de integración, 0 fallas | HECHO |
| H3.S1.M59 | E14 -h6, importes, d907a8184 | Veredicto enviado: Aprobada | cobros a la vez, importes inválidos y presupuesto por centro, contra base real | HECHO |
| H3.S1.M60 | E13 -h15 1b10c18fd y -h20 01eb73241 | Veredicto enviado: Aprobadas | -h15: 32, 55, 18, 70 y 11; -h20: 69, 160, 184, 7, 70 y 11; 0 fallas | HECHO |
| H3.S1.M61 | E13 -h18, hasta 4793d86eb | Veredicto enviado: Aprobada; ca8a60863 se había rechazado | auditoría 121 y 101, comun-dominio 139, cumplimiento 27, entregas 26, 0 fallas; ataque propio de textos y valores | HECHO |
| H3.S1.M62 | #1078 de E11, 59dcdde74, en lugar de R1 | Veredicto enviado: Aprobada | todos los órdenes de llegada de 2, 3 y 4 avisos; grupos 43, 154 y 10, 0 fallas | HECHO |
| H3.S1.M63 | #1081 de E1, ba753c659 y unión 2a9b72914 | Veredicto enviado: Aprobadas | ba753c659: 5 y 22; la unión, primero aprobada solo leyéndola y después ejecutada: núcleo 935, 172, 14 y 16, cumplimiento 423, 48, 141 y 2; 0 fallas | HECHO |
| H3.S1.M64 | E7, reemplazos (64-A), 8c067005a | Veredicto enviado: Aprobada solo esa parte | garantía 129, 239 y 95, 0 fallas; ataque original repetido | HECHO |
| H3.S1.M65 | #1088 de E5, f15955991 | Veredicto enviado: Aprobada; 9c48d2701 se había rechazado | 156, 30, 33, 120 y 14, 0 fallas; ataque propio repetido | HECHO |
| H3.S1.M66 | #1061 de E1, 4ab0eb354, en lugar de R1 | Veredicto enviado: Aprobada; 7c27cee2b se había rechazado | aportes 221 y 140, 0 fallas; ataque propio repetido | HECHO |
| H3.S1.M67 | E16 #1096, 90e255815 | Veredicto enviado: Aprobada | comun-documentos 75, 0 fallas | HECHO |
| H3.S1.M68 | Unión de E14 178b2ba82 | Veredicto enviado: Aprobada | ERP 19, 201 y 59; núcleo 929; humo 169; esquema sobre dev con 0 diferencias en 11.272 elementos | HECHO |
| H3.S1.M69 | #1082 de E13 unida, 282f9922f | Veredicto enviado: Aprobada | 98 permisos y 310 asignaciones sin pérdidas; 13 pares, ningún cargo con los dos lados; CU-08 100, 0 fallas | HECHO |
| H3.S1.M70 | E18, segunda entrega, 958cae3c y eeabc58c3 | Veredicto enviado: Aprobadas; falta R4 | 60 historias con 300 formularios, ninguno de más ni de menos; cumplimiento 60, 470 y 141; núcleo 628; 0 fallas | HECHO |
| H3.S1.M71 | Condición 121 de E15, 938392c84 | Veredicto enviado: Aprobada; importes R1 | 25 facturas en desorden y con seis hilos, 0 diferencias; núcleo 221 y 194, 0 fallas | HECHO |
| H3.S1.M72 | E13 -h22, 3eec6ae3a, sus dos commits | Veredicto enviado: Aprobada; falta R4 por la unión -h21 | semillas 314 a 322 sin pérdidas e idempotentes; 3 millones de textos sin diferencias; 0 fallas en 7 módulos; 12 capturas miradas, servidor simulado | HECHO |
| H3.S1.M73 | E14 -h10, f77d967e4 | Veredicto enviado: Aprobada | ataque propio de páginas, empates y rastro; erp 208, 60 y 19; pantalla 681; 0 fallas | HECHO |
| H3.S1.M74 | E14 -h9, suites para R1, 97a919360 | Veredicto enviado: Conteos enviados a R1, no es aprobación | erp 233, 59 y 20; núcleo 942, 189, 194 y 16; backoffice 2.055; 0 fallas | HECHO |
| H3.S1.M75 | E15, condición 121, 23a7a68dc y eb5f97b5a | Veredicto enviado: 23a7a68dc rechazada; eb5f97b5a aprobada, importes R1 | actualización desde la versión anterior probada con el rol real; 220 de integración dirigidas, 0 fallas | HECHO |
| H3.S1.M76 | E13 -h23 unida, cc4ce49f4 y af371d9d6 | Veredicto enviado: Aprobadas; R4 conforme; falta volver a unir con dev | erp 203, identidad web 236, backoffice 2.039, 0 fallas; semillas sobre base ya sembrada; humo 168 OK | HECHO |
| H3.S1.M77 | E16 -h12, b482f8352 | Veredicto enviado: Aprobada; cuenta R1, base R5 | núcleo 757, auditoría 159, 95 y 107, tableros 112, 0 fallas; capturas miradas, datos simulados | HECHO |
| H3.S1.M78 | E14, balance definitivo, diferencia de 28953535a | Veredicto enviado: Aprobada solo la diferencia | doce meses con pedidos a la vez contra el cierre; base con un balance anterior, actualizada dos veces | HECHO |
| H3.S1.M79 | E14, punta única, e5423285c y 1d660531d | Veredicto enviado: e5423285c aprobada y luego retirada (humo con 1 falla, no lo había corrido); 1d660531d aprobada y luego retirada, ver M84 | erp 291, 62 y 20; núcleo 947, 194, 190 y 16; backoffice 2.063; humo 172 OK; 0 fallas | HECHO |
| H3.S1.M80 | E15 #1075 unida, f010979ba | Veredicto enviado: Aprobada | núcleo 933, erp 138, humo 162 OK, 0 fallas | HECHO |
| H3.S1.M81 | Comparación de esquemas contra test de las puntas aprobadas | Veredicto enviado: Informada a la orquestadora | control con una diferencia puesta: detectada; 0 diferencias en las cuatro; el primer intento no valía, por una consulta rota | HECHO |
| H3.S1.M82 | E13, línea de producción, d1f1be72b | Veredicto enviado: Rechazada | dos pruebas en rojo: humo (tablas selladas) y CU49; el resto de nueve servicios y backoffice 2.057, 0 fallas | HECHO |
| H3.S1.M83 | E16 -h15, fa79aab02 | Veredicto enviado: Aprobada en mi parte; R5 no la aprobó | núcleo 764 y 162, backoffice 1.951, 0 fallas; una visual en rojo por un defecto anterior del buscador, causa hallada con la traza | HECHO |
| H3.S1.M84 | testBarrido de todos los módulos y E14 a84b32761 | Veredicto enviado: Aprobada a84b32761, en lugar de 1d660531d (barrido del servicio en rojo; yo corría solo el general); dinero R1 | a84b32761: erp 291, 62, 20 y 2; barrido de todos los módulos también en f010979ba, eb5f97b5a y af371d9d6; 0 fallas | HECHO |
| H3.S1.M85 | E13 -h31, 243671f1e | Veredicto enviado: Aprobada; reemplaza a -h29, rechazada. Dos P2 de pantalla enviados. La unión con -h23 vuelve a revisión | 5.423 pruebas de siete servicios y contratos, 0 fallas; barrido de todos los módulos; humo 168 OK; deriva 0 en 12.087; backoffice 1.979 y 20 visuales; ataque propio con el rol real | HECHO |
| H3.S1.M86 | E16, buscador (condición 176), 79510d0b5 | Veredicto enviado: Rechazada; el motivo se envió por mensaje a E16 y a la orquestadora | Navegador real, con y sin el arreglo; ui 263, backoffice 1.842, 17 E2E de tableros, 0 fallas en las pruebas de la rama | HECHO |
| H3.S1.M87 | E16 tableros -h17, dcb5959fb | Veredicto enviado: Aprobada; reemplaza a fa79aab02 | Servicios y contratos 0 fallas, humo 159 OK, deriva 0 en 11.845, backoffice 1.844; ataque propio al mayor: 0.9999 con Bs 0,01 de menos; 18 de 19 E2E, el que falla es la condición 176, que ya está en dev | HECHO |
| H3.S1.M88 | E6 #1151, e9028d489, d1f3db3ef y d2b7070fb | Veredicto enviado: Aprobada d2b7070fb; e9028d489 aprobada y reemplazada a pedido de la orquestadora, d1f3db3ef no | 1.864 pruebas y tipos; ataque propio en la cadena de red y en navegador | HECHO |
| H3.S1.M89 | E15 #1075, unión 66075949f | Veredicto enviado: Aprobada la unión; el contenido de #998, #999 y #1114 es de sus revisores | 3.546 pruebas de cinco servicios, 0 fallas; humo 171 OK; deriva 0 en 12.300; 50 facturas con avisos y altas a la vez: una cuenta cada una | HECHO |
| H3.S1.M90 | E16 #1145, condición 176, e3ffe7218 | Veredicto enviado: Aprobada; reemplaza a 79510d0b5, rechazada en M86 | ui 266 y 9, backoffice 1.842, 28 E2E de la rama, 0 fallas; recorrido propio en navegador repetido | HECHO |
| H3.S1.M91 | #1075, unión que se fusiona, f5308c0f2 | Veredicto enviado: Visto en permisos y pantalla; dinero R1. Las suites corrieron en 18581895b, que solo difiere en el formato de una prueba de la app | 3.743 pruebas de cinco servicios, 0 fallas; humo 173 OK; deriva 0 en 12.300; permisos por rol iguales a la suma de las partes (285); backoffice 1.928 y 38 E2E | HECHO |
| H3.S1.M92 | #1163 de E17, 849acba84 | Veredicto enviado: Rechazada; el motivo se envió por mensaje a E17, F1 y la orquestadora | 3.132 pruebas de cinco servicios, 0 fallas; humo 173 OK; deriva 0 en 12.320; backoffice 1.931 y 20 E2E; ataque propio con base real | HECHO |
| H3.S1.M93 | E14, unión del ERP, 7f590752d (antes e754bb290) | Veredicto enviado: Visto en permisos y pantalla; dinero R7. Un P2 de Presupuestos en tablet | 3.980 pruebas de cinco servicios; una prueba de concurrencia se colgó una vez y pasó 4 de 4 después, avisada; humo 186 OK; deriva 0 en 12.591; permisos por rol iguales a la suma (285); backoffice 2.032 y 29 visuales; capturas de Presupuestos miradas | HECHO |
| H3.S1.M94 | #1163 corregida, 99d306f56 | Veredicto enviado: Aprobada; reemplaza a 849acba84 | 2.824 pruebas de cuatro servicios, 0 fallas; humo 173 OK; deriva 0 en 12.322; ataque propio repetido: la reserva de cada parte se conserva | HECHO |
| H3.S1.M95 | E18, la 88 unida, 99ea7709f | Veredicto enviado: Aprobada; reemplaza a eeabc58c3 | cumplimiento 692 y núcleo 1.471, 0 fallas; humo 173 OK; deriva 0 en 12.423; backoffice 1.937 y 30 visuales; ataque propio repetido: 60 historias, 0 de menos y 0 de más | HECHO |
| H3.S1.M96 | #1175 de E13, 67d7ce791 y d9c1ca228 | Veredicto enviado: Visto en d9c1ca228. Un E2E del menú de Contabilidad quedó con la lista vieja, avisado | 4.279 pruebas de siete servicios, 0 fallas; humo 179 OK; deriva 0 en 12.547; permisos: suma exacta, 74 más que la base y 0 menos; 14 pares incompatibles probados uno por uno; backoffice 2.043; 82 de 83 E2E; corte del ERP atacado en un Kong 3.9.1 real, 24 variantes | HECHO |
| H3.S1.M97 | #1173, corrida 6, f95c8e99a | Veredicto enviado: Visto | 4.972 pruebas de seis servicios y 83 de pantalla, 0 fallas; humo 173; deriva 0 en 12.415; permisos 286 contra 285 | HECHO |
| H3.S1.M98 | #1189, unión 8+9 de E13 | Veredicto enviado: Rechazada en 4452dfc2a (dos alarmas sin permiso al unir). Visto en 1c25e8e20, sin efecto: el CI dio 81 rojos de pantalla que mi selección no incluía. Visto en c801b368c, sujeto al CI | 44 consultas de alarmas con el rol real, 0 fallas; 4.182 pruebas de seis servicios; humo 182; deriva 0 en 12.854; permisos 364; 227 E2E de las pruebas cambiadas; entrada con los 37 cargos de la semilla | HECHO |
| H3.S1.M99 | E4, condición 239, 4f0820f48 | Veredicto enviado: Visto en sesión; cuatro P2 avisados por mensaje | 72 pruebas de clave con el rol real, 1.370 de la app y 42 propias en tres anchos y dos temas, 0 fallas | HECHO |
| H3.S1.M100 | E14, ERP para TEST, 578fd82f1 | Veredicto enviado: Visto en pantalla; dinero y alarma, de R7 y R5 | 2.032 del backoffice y 61 visuales sobre 3fba12321, de pantallas idénticas | HECHO |
| H3.S1.M101 | E16, tableros propios, 60294bd29 | Veredicto enviado: Sin veredicto: F1 lo pasó a R3 | Ataque de permisos con el rol real, sin fallas; lo demás lo termina R3 | DESCARTADO |
| H3.S1.M102 | E13, segregación con la 259, b61a68ece | Veredicto enviado: Contenido conforme, sin visto: falta rearmarla sobre dev | 3.538 pruebas sin fallas, humo 169 y ataques de permisos con el rol real | HECHO |
| H3.S1.M103 | E4, app «Cambiar contraseña», a787b1772 | Veredicto enviado: Visto solo a esa pantalla | Suite de la app y capturas miradas con letra normal y grande | HECHO |
| H3.S1.M104 | E5, simulador de retiros, f02c0632d | Veredicto enviado: Un P2 enviado por mensaje; vuelve a revisión en la unión final | Carreras, límites y cuadre con svc_nucleo; E2E completo sin correr en este commit | HECHO |
| H3.S1.M105 | E17, espera al cambiar la clave, 9c383692c | Veredicto enviado: Dejado SIN EFECTO: faltaba la escena con «clave olvidada», que trababa las conexiones; sigue en M106 | Ataque dentro de 88e35be31 con la aplicación entera, svc_identidad y 5 y 20 conexiones | HECHO |
| H3.S1.M106 | E17, espera al cambiar la clave y cupo de «clave olvidada», 4e693df23 | Veredicto enviado: Visto | Ataque con la escena de clave olvidada en 1731913e3 (mismo código del producto) y 1.337 pruebas de identidad; en 4e693df23, 14 de concurrencia | HECHO |
| H3.S1.M107 | Última unión, 61372503e | Veredicto enviado: Conforme sujeto a CI verde: 279, repartos, accesos, alarmas, #1023, 258 y permisos por cargo | 37 cargos por pantalla, 249 pruebas de pantalla y 1.352 de identidad, sin fallas; ataques, alarmas (48 consultas), humo 190 y deriva 0 en 26e19ad9f | HECHO |
| H3.S1.M109 | Última unión corregida, 7db59ce4c | Veredicto enviado: Conforme sujeto a CI verde: cuatro pantallas, permisos por cargo y 302 | 104 pruebas de pantalla con la fuente Inter y 104 sin ella; ataque de invitaciones con svc_grupos y 40 cargos; permisos sin cambios; alarmas y humo sin fallas | HECHO |
| H3.S1.M110 | #1196 hasta a2145cef3, con la 315 | Veredicto enviado: Conforme sujeto a CI verde | Diferencias leídas commit a commit; las pruebas de tableros, 20 de 20 con un núcleo y sin Inter | HECHO |
| H3.S1.M108 | E14 y E1, partes de producción, e2a4d11dd y 46b9cfc38 | Veredicto enviado | `punta.sh` y ataques del ERP y del débito automático | TODO |
| H3.S1.M1 | Ejecutar el resto de E13 | Veredicto enviado | Suite de ataques de roles, padrón y correos | BLOQUEADO |
| H3.S1.M2 | Ejecutar el resto de E14 | Veredicto enviado | Suite de ataques del ERP | BLOQUEADO |
| H3.S1.M3 | Ejecutar el resto de E16 | Veredicto enviado | Suite de ataques de tableros | BLOQUEADO |

Bloqueo de H3: DECISION_REQUIRED (D-1, D-5 y D-8 de E13 definen los permisos) y el código restante no existe todavía; los contratos ya presentes en `dev` se atacaron en los niveles correcto, límite e inválido (H1). Lo destraban E13, E14 y E16.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El código todavía no existe | No hay commit que aprobar | Ataques de línea de base listos para repetir |
