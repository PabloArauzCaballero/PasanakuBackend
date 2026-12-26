> **AVANCE: 112 / 117 — 95,7 %.**

# Reporte — Revisión R6: roles, ERP comercial y tableros

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama(s): `claude/r6-revision-20261225`
- Peldaño: `TESTED` para los ataques sobre `dev` d3d7f9ca5; `DISCOVERED` para las propuestas

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 a M4 | Cuatro ataques ejecutados sobre `dev` d3d7f9ca5 | Pruebas dirigidas de integración, PostgreSQL real | Ejecutados; hallazgos enviados a sus dueñas, salida reservada |
| H2.S1.M1 a M3 | Propuestas de E13 (9fa8f1927), E14 (e7f4890135) y E16 (8e23e3894) respondidas | `send_message` | Entregado |
| H3.S1.M4 | #1013 de E14 aprobado en fd02bcef6, solo su último commit | `:servicios:erp:integrationTest` | 135 pruebas, 0 fallas, más ataques dirigidos |
| H3.S1.M5 | Primera parte de E13 revisada en 474868c3b | Ataques dirigidos con `svc_identidad` | No aprobada; detalle enviado a su dueña |
| H3.S1.M6 | Primera parte de E13 aprobada en f073f3cb3 | `:servicios:identidad:integrationTest`, clases dirigidas | 28 pruebas, 0 fallas, más ataques dirigidos |
| H3.S1.M7 | Cambio chico de E16 aprobado en a3e3e6940 | `:servicios:auditoria:integrationTest`, clases dirigidas, y `visual-reportes` | 47 pruebas y 8 recorridos, 0 fallas |
| H3.S1.M8 | Escritor de CSV de E16 revisado en 492de188c | `:plataforma:comun-archivos:test` y apertura en una planilla | No aprobado; detalle enviado a su dueña |
| H3.S1.M9 | Padrón y avisos de E13 revisados en e728b5237 | `:servicios:identidad:integrationTest`, clases dirigidas | No aprobado; detalle enviado a su dueña |
| H3.S1.M10 | Permisos y control de rutas de E13 revisados en 3febc0677 | `:plataforma:comun-pruebas:contractTest --rerun` y siembra doble | No aprobado; detalle enviado a su dueña |
| H3.S1.M11 | CSV (00ed94ab0) y PDF (f8eea730f) de E16 aprobados | `:plataforma:comun-documentos:test`, LibreOffice y `pdftoppm` | 58 pruebas, 0 fallas; la dependencia la revisa R4 |
| H3.S1.M12 | ADR-098 aprobado en 0c14d5e4c | Lectura | Diseño, sin código |
| H3.S1.M13 | Correcciones de E13 aprobadas en d32d9e38f y 9f6095c51 | `:servicios:identidad:integrationTest` y `:plataforma:comun-pruebas:contractTest` | Aprobadas por separado; juntas dan conflicto, avisado |
| H3.S1.M14 | Segunda persona de E13 revisada en 6d7af26e2 | `:servicios:identidad:integrationTest`, clases dirigidas | No aprobada; detalle enviado a su dueña |
| H3.S1.M15 | Documentos de E16 revisados en 3da62db0e | `:plataforma:comun-documentos:test` y LibreOffice | No aprobado; detalle enviado a su dueña |
| H3.S1.M16 | Días recuperados de E16 aprobados en 39c8d65c7 | `:servicios:auditoria` y `:servicios:kyc`, pruebas dirigidas | 34 y 3 pruebas, 0 fallas |
| H3.S1.M17 | Lote nuevo de E14 revisado en de9df1ef2 | `:servicios:erp:integrationTest` y dos sesiones de base | No aprobado; 160 pruebas suyas sin fallas; detalle enviado a su dueña |
| H3.S1.M18 | Unión de E13 aprobada en 727121b83 | `contractTest` de `comun-pruebas` y dirigidas de identidad | 57 pruebas, 0 fallas |
| H3.S1.M19 | E13 aprobada en 576f65b6f | Ataques con `svc_identidad`, dirigidas de identidad y Playwright | 14 pruebas suyas y 36 recorridos, 0 fallas; pantallas con backend simulado |
| H3.S1.M20 | E13, suite completa forzada de 576f65b6f | Suite de identidad forzada | 1 falla intermitente; aprobación retirada; detalle enviado a su dueña |
| H3.S1.M21 | #1028, 48bc3410a | `aplicar-esquema.sh` sobre PostgreSQL 16 desechable | Frena sin tocar la base; aprobado |
| H3.S1.M22 | #1031, bc770d705 | `test_entradas_de_pruebas.py` y corridas posteriores | 94 tareas, 10 de 10 casos; aprobado con una mejora |
| H3.S1.M23 | #1029, 629b55b72 | `:servicios:erp` y `:servicios:nucleo-financiero` | 943 pruebas en eb4fe3998 y 52 en la punta final, 0 fallas |
| H3.S1.M24 | E16, PDF y CSV en e453efed9 | `:plataforma:comun-documentos:test` | 74 pruebas, 0 fallas |
| H3.S1.M25 | E16, correcciones en 89e6b3720 | `:servicios:auditoria` y subida de esquema | 327 pruebas sin fallas; un hallazgo enviado a su dueña |
| H3.S1.M26 | #1038, 8179b88fa | Arranque real con perfil de producción | Ninguno arranca sin su cuenta; aprobado |
| H3.S1.M27 | #1018, 5362aacbc | 42 variantes de ruta y guardia propia | Ninguna llega al ERP; aprobado |
| H3.S1.M28 | E13, 4cdd55acf | `probar_duenio_del_esquema.sh` y 24 dirigidas | 0 fallas; aprobado |
| H3.S1.M29 | E13, 9e6462d82 y 86f5a577f | `:servicios:identidad` completa | 1.029 pruebas de identidad sin fallas; esperan integrar #993 |
| H3.S1.M30 | E14, d28ad8ad3 | `:servicios:erp` y recorrido real en pantalla | 269 pruebas sin fallas; tres hallazgos enviados a su dueña |
| H3.S1.M31 | #1038, repaso de 8179b88fa | `integrationTest` de arranque, doce servicios | 3 de 5 fallan en nucleo-financiero por falta de una cuenta sintética; los otros once sin fallas. Se retiró la aprobación |
| H3.S1.M32 | #1051, 8400a3777 | Pruebas dirigidas | Aprobado con una mejora |
| H3.S1.M33 | #1055, 36202e55c | El guion, ejecutado | Aprobado con una mejora |
| H3.S1.M34 | E13, f5978bd1a, d9c0e0bac y 76f36c433 | Dirigidas de identidad y `testBarrido` | Lo propio sin fallas; esperan integrar #993 |
| H3.S1.M35 | E16, 734fc2559 | `:plataforma:comun-documentos:test` | 75 pruebas, 0 fallas; aprobado con una mejora |
| H3.S1.M36 | E7, reemplazo y disolución en 3b5790b75 | `:servicios:garantia` completa y Playwright | 446 pruebas sin fallas; tres hallazgos enviados a su dueña |
| H3.S1.M37 | E13, 5aac5b99c, f6a2fe65a y 156c9f8cc | `:servicios:identidad` y `testBarrido` | 1.066 pruebas de identidad en la última punta y dirigidas en las otras dos, 0 fallas |
| H3.S1.M38 | E14, dd83d2f8d | `:servicios:erp`, pruebas de contabilidad y Playwright | 276 de servidor, 572 de pantalla y 36 recorridos con backend simulado, 0 fallas; importes a cargo de R1 |
| H3.S1.M39 | #1018, ec219af2a | `git merge-tree` | Mismo árbol que la fusión automática |
| H3.S1.M40 | #1038, 9bb3ecab3 | `:servicios:nucleo-financiero`, arranque y unitarias | 7 y 161 pruebas, 0 fallas; aprobado |
| H3.S1.M41 | Cargos con E13 y E14 juntas | `sembrar.sql` sobre la unión local y pruebas dirigidas | Ningún cargo reúne un par declarado; dos hallazgos previos a estas ramas, enviados a la orquestadora |
| H3.S1.M42 | #1038, 41d863abb | `git merge-tree` | Mismo árbol; aprobado |
| H3.S1.M43 | E13, dd421336a, 7a6298572, 63108ab50, a63d36000 y 4c7130dae | `:servicios:identidad`, `:servicios:cumplimiento` y `:servicios:organizador` | 0 fallas; tres mejoras enviadas |
| H3.S1.M44 | Cruce de cargos repetido y tres circuitos de dinero | Pruebas dirigidas de aportes, nucleo-financiero y publicidad | Enviado a la orquestadora y a sus dueñas |
| H3.S1.M45 | E18, 84bd9edf4 y 0a00ab02e | `:servicios:nucleo-financiero` y `:servicios:cumplimiento` | Suites sin fallas; un hallazgo en cada punta, enviado a su dueña |
| H3.S1.M46 | #1069, 6a6d4891e y 9613f4a2a | `antes_de_subir.sh --rapido` y cuatro suites | Encuentra los cuatro; dos mejoras enviadas |
| H3.S1.M47 | E14, 63ccc4657 | `:servicios:erp` y pruebas de contabilidad | 278 de servidor y 572 de pantalla, 0 fallas |
| H3.S1.M48 | E13, f434c474c | `:servicios:nucleo-financiero`, web y dirigidas | 460 pruebas y 578 de pantalla, 0 fallas |
| H3.S1.M49 | #1075, f2f951107 | `prueba_humo.sql` y suites contables | 162 comprobaciones sin fallas; importes a cargo de R1 |
| H3.S1.M50 | Condición 104 de E14, permisos y separación de funciones, hasta 21595388b | CU-114 y rol real en fe79418c4: 56 de integración y 185 web, 0 fallas; 21595388b solo leída, no cambia permisos | Aprobada en permisos |
| H3.S1.M51 | #1081 de E1, condición 106, 4da3df460 | CU-02: 9 y 5 de núcleo, 20 y 5 de cumplimiento, 0 fallas; 12 vueltas de recargas a la vez que el cambio de nivel, 0 diferencias | Aprobada |
| H3.S1.M52 | #1075 de E15, unión 57fdc6aa0 | lectura de la unión, sin ejecutar | Aprobada con condición: suites de la unión sin fallas |
| H3.S1.M53 | E18, puntas 047635e99 y b5aeffd91 | 110 vueltas de operaciones a la vez, 0 registros de menos; núcleo 942 y 172 en 047635e99, 387 dirigidas en b5aeffd91, 0 fallas; 368 funciones iguales tras subir desde dev | Correcta en exactitud; reemplazada por rendimiento, no entra |
| H3.S1.M54 | #1088 de E5, condición 105, 9c48d2701 | 137, 33, 120, 14 y 8 pruebas sin fallas; el ataque propio encontró un P1, enviado por mensaje | No aprobada |
| H3.S1.M55 | E13 -h15, 954bd59af | tarifas 32, organizador 34, grupos 74, identidad 13, cumplimiento 18, comun-pruebas 70 y 11, 0 fallas; ataque con el rol real de base | Aprobada |
| H3.S1.M56 | E13 -h16, condición 116, 41c120afc | kyc 25, 76 y 106, comun-pruebas 70 y 11, 0 fallas | Aprobada por R6; falta R4 |
| H3.S1.M57 | E14 -h6, d907a8184 | ERP 19, 212 y 59; 283 de pantalla y 15 recorridos simulados, 0 fallas; muestra de capturas revisada | Aprobada por R6; importes R1 |
| H3.S1.M58 | Condición 104 de E14, importes, 21595388b | modelo propio: 80.000 historias, unas 300.000 facturas, ningún cobro de más; CU-114 46 de integración, 0 fallas | Aprobada |
| H3.S1.M59 | E14 -h6, importes, d907a8184 | cobros a la vez, importes inválidos y presupuesto por centro, contra base real | Aprobada |
| H3.S1.M60 | E13 -h15 1b10c18fd y -h20 01eb73241 | -h15: 32, 55, 18, 70 y 11; -h20: 69, 160, 184, 7, 70 y 11; 0 fallas | Aprobadas |
| H3.S1.M61 | E13 -h18, hasta 4793d86eb | auditoría 121 y 101, comun-dominio 139, cumplimiento 27, entregas 26, 0 fallas; ataque propio de textos y valores | Aprobada; ca8a60863 se había rechazado |
| H3.S1.M62 | #1078 de E11, 59dcdde74, en lugar de R1 | todos los órdenes de llegada de 2, 3 y 4 avisos; grupos 43, 154 y 10, 0 fallas | Aprobada |
| H3.S1.M63 | #1081 de E1, ba753c659 y unión 2a9b72914 | ba753c659: 5 y 22; la unión, primero aprobada solo leyéndola y después ejecutada: núcleo 935, 172, 14 y 16, cumplimiento 423, 48, 141 y 2; 0 fallas | Aprobadas |
| H3.S1.M64 | E7, reemplazos (64-A), 8c067005a | garantía 129, 239 y 95, 0 fallas; ataque original repetido | Aprobada solo esa parte |
| H3.S1.M65 | #1088 de E5, f15955991 | 156, 30, 33, 120 y 14, 0 fallas; ataque propio repetido | Aprobada; 9c48d2701 se había rechazado |
| H3.S1.M66 | #1061 de E1, 4ab0eb354, en lugar de R1 | aportes 221 y 140, 0 fallas; ataque propio repetido | Aprobada; 7c27cee2b se había rechazado |
| H3.S1.M67 | E16 #1096, 90e255815 | comun-documentos 75, 0 fallas | Aprobada |
| H3.S1.M68 | Unión de E14 178b2ba82 | ERP 19, 201 y 59; núcleo 929; humo 169; esquema sobre dev con 0 diferencias en 11.272 elementos | Aprobada |
| H3.S1.M69 | #1082 de E13 unida, 282f9922f | 98 permisos y 310 asignaciones sin pérdidas; 13 pares, ningún cargo con los dos lados; CU-08 100, 0 fallas | Aprobada |
| H3.S1.M70 | E18, segunda entrega, 958cae3c y eeabc58c3 | 60 historias con 300 formularios, ninguno de más ni de menos; cumplimiento 60, 470 y 141; núcleo 628; 0 fallas | Aprobadas; falta R4 |
| H3.S1.M71 | Condición 121 de E15, 938392c84 | 25 facturas en desorden y con seis hilos, 0 diferencias; núcleo 221 y 194, 0 fallas | Aprobada; importes R1 |
| H3.S1.M72 | E13 -h22, 3eec6ae3a, sus dos commits | semillas 314 a 322 sin pérdidas e idempotentes; 3 millones de textos sin diferencias; 0 fallas en 7 módulos; 12 capturas miradas, servidor simulado | Aprobada; falta R4 por la unión -h21 |
| H3.S1.M73 | E14 -h10, f77d967e4 | ataque propio de páginas, empates y rastro; erp 208, 60 y 19; pantalla 681; 0 fallas | Aprobada |
| H3.S1.M74 | E14 -h9, suites para R1, 97a919360 | erp 233, 59 y 20; núcleo 942, 189, 194 y 16; backoffice 2.055; 0 fallas | Conteos enviados a R1, no es aprobación |
| H3.S1.M75 | E15, condición 121, 23a7a68dc y eb5f97b5a | actualización desde la versión anterior probada con el rol real; 220 de integración dirigidas, 0 fallas | 23a7a68dc rechazada; eb5f97b5a aprobada, importes R1 |
| H3.S1.M76 | E13 -h23 unida, cc4ce49f4 y af371d9d6 | erp 203, identidad web 236, backoffice 2.039, 0 fallas; semillas sobre base ya sembrada; humo 168 OK | Aprobadas; R4 conforme; falta volver a unir con dev |
| H3.S1.M77 | E16 -h12, b482f8352 | núcleo 757, auditoría 159, 95 y 107, tableros 112, 0 fallas; capturas miradas, datos simulados | Aprobada; cuenta R1, base R5 |
| H3.S1.M78 | E14, balance definitivo, diferencia de 28953535a | doce meses con pedidos a la vez contra el cierre; base con un balance anterior, actualizada dos veces | Aprobada solo la diferencia |
| H3.S1.M79 | E14, punta única, e5423285c y 1d660531d | erp 291, 62 y 20; núcleo 947, 194, 190 y 16; backoffice 2.063; humo 172 OK; 0 fallas | e5423285c aprobada y luego retirada (humo con 1 falla, no lo había corrido); 1d660531d aprobada y luego retirada, ver M84 |
| H3.S1.M80 | E15 #1075 unida, f010979ba | núcleo 933, erp 138, humo 162 OK, 0 fallas | Aprobada |
| H3.S1.M81 | Comparación de esquemas contra test de las puntas aprobadas | control con una diferencia puesta: detectada; 0 diferencias en las cuatro; el primer intento no valía, por una consulta rota | Informada a la orquestadora |
| H3.S1.M82 | E13, línea de producción, d1f1be72b | dos pruebas en rojo: humo (tablas selladas) y CU49; el resto de nueve servicios y backoffice 2.057, 0 fallas | Rechazada |
| H3.S1.M83 | E16 -h15, fa79aab02 | núcleo 764 y 162, backoffice 1.951, 0 fallas; una visual en rojo por un defecto anterior del buscador, causa hallada con la traza | Aprobada en mi parte; R5 no la aprobó |
| H3.S1.M84 | testBarrido de todos los módulos y E14 a84b32761 | a84b32761: erp 291, 62, 20 y 2; barrido de todos los módulos también en f010979ba, eb5f97b5a y af371d9d6; 0 fallas | Aprobada a84b32761, en lugar de 1d660531d (barrido del servicio en rojo; yo corría solo el general); dinero R1 |
| H3.S1.M85 | E13 -h31, 243671f1e | 5.423 pruebas de siete servicios y contratos, 0 fallas; barrido de todos los módulos; humo 168 OK; deriva 0 en 12.087; backoffice 1.979 y 20 visuales; ataque propio con el rol real | Aprobada; reemplaza a -h29, rechazada. Dos P2 de pantalla enviados. La unión con -h23 vuelve a revisión |
| H3.S1.M86 | E16, buscador (condición 176), 79510d0b5 | Navegador real, con y sin el arreglo; ui 263, backoffice 1.842, 17 E2E de tableros, 0 fallas en las pruebas de la rama | Rechazada; el motivo se envió por mensaje a E16 y a la orquestadora |
| H3.S1.M87 | E16 tableros -h17, dcb5959fb | Servicios y contratos 0 fallas, humo 159 OK, deriva 0 en 11.845, backoffice 1.844; ataque propio al mayor: 0.9999 con Bs 0,01 de menos; 18 de 19 E2E, el que falla es la condición 176, que ya está en dev | Aprobada; reemplaza a fa79aab02 |
| H3.S1.M88 | E6 #1151, e9028d489, d1f3db3ef y d2b7070fb | 1.864 pruebas y tipos; ataque propio en la cadena de red y en navegador | Aprobada d2b7070fb; e9028d489 aprobada y reemplazada a pedido de la orquestadora, d1f3db3ef no |
| H3.S1.M89 | E15 #1075, unión 66075949f | 3.546 pruebas de cinco servicios, 0 fallas; humo 171 OK; deriva 0 en 12.300; 50 facturas con avisos y altas a la vez: una cuenta cada una | Aprobada la unión; el contenido de #998, #999 y #1114 es de sus revisores |
| H3.S1.M90 | E16 #1145, condición 176, e3ffe7218 | ui 266 y 9, backoffice 1.842, 28 E2E de la rama, 0 fallas; recorrido propio en navegador repetido | Aprobada; reemplaza a 79510d0b5, rechazada en M86 |
| H3.S1.M91 | #1075, unión que se fusiona, f5308c0f2 | 3.743 pruebas de cinco servicios, 0 fallas; humo 173 OK; deriva 0 en 12.300; permisos por rol iguales a la suma de las partes (285); backoffice 1.928 y 38 E2E | Visto en permisos y pantalla; dinero R1. Las suites corrieron en 18581895b, que solo difiere en el formato de una prueba de la app |
| H3.S1.M92 | #1163 de E17, 849acba84 | 3.132 pruebas de cinco servicios, 0 fallas; humo 173 OK; deriva 0 en 12.320; backoffice 1.931 y 20 E2E; ataque propio con base real | Rechazada; el motivo se envió por mensaje a E17, F1 y la orquestadora |
| H3.S1.M93 | E14, unión del ERP, 7f590752d (antes e754bb290) | 3.980 pruebas de cinco servicios; una prueba de concurrencia se colgó una vez y pasó 4 de 4 después, avisada; humo 186 OK; deriva 0 en 12.591; permisos por rol iguales a la suma (285); backoffice 2.032 y 29 visuales; capturas de Presupuestos miradas | Visto en permisos y pantalla; dinero R7. Un P2 de Presupuestos en tablet |
| H3.S1.M94 | #1163 corregida, 99d306f56 | 2.824 pruebas de cuatro servicios, 0 fallas; humo 173 OK; deriva 0 en 12.322; ataque propio repetido: la reserva de cada parte se conserva | Aprobada; reemplaza a 849acba84 |
| H3.S1.M95 | E18, la 88 unida, 99ea7709f | cumplimiento 692 y núcleo 1.471, 0 fallas; humo 173 OK; deriva 0 en 12.423; backoffice 1.937 y 30 visuales; ataque propio repetido: 60 historias, 0 de menos y 0 de más | Aprobada; reemplaza a eeabc58c3 |
| H3.S1.M96 | #1175 de E13, 67d7ce791 y d9c1ca228 | 4.279 pruebas de siete servicios, 0 fallas; humo 179 OK; deriva 0 en 12.547; permisos: suma exacta, 74 más que la base y 0 menos; 14 pares incompatibles probados uno por uno; backoffice 2.043; 82 de 83 E2E; corte del ERP atacado en un Kong 3.9.1 real, 24 variantes | Visto en d9c1ca228. Un E2E del menú de Contabilidad quedó con la lista vieja, avisado |
| H3.S1.M97 | #1173, corrida 6, f95c8e99a | 4.972 pruebas de seis servicios y 83 de pantalla, 0 fallas; humo 173; deriva 0 en 12.415; permisos 286 contra 285 | Visto |
| H3.S1.M98 | #1189, unión 8+9 de E13 | 44 consultas de alarmas con el rol real, 0 fallas; 4.182 pruebas de seis servicios; humo 182; deriva 0 en 12.854; permisos 364; 227 E2E de las pruebas cambiadas; entrada con los 37 cargos de la semilla | Rechazada en 4452dfc2a (dos alarmas sin permiso al unir). Visto en 1c25e8e20, sin efecto: el CI dio 81 rojos de pantalla que mi selección no incluía. Visto en c801b368c, sujeto al CI |
| H3.S1.M99 | E4, condición 239, 4f0820f48 | 72 pruebas de clave con el rol real, 1.370 de la app y 42 propias en tres anchos y dos temas, 0 fallas | Visto en sesión; cuatro P2 avisados por mensaje |
| H3.S1.M100 | E14, ERP para TEST, 578fd82f1 | 2.032 del backoffice y 61 visuales sobre 3fba12321, de pantallas idénticas | Visto en pantalla; dinero y alarma, de R7 y R5 |
| H3.S1.M102 | E13, segregación con la 259, b61a68ece | 3.538 pruebas sin fallas, humo 169 y ataques de permisos con el rol real | Contenido conforme, sin visto: falta rearmarla sobre dev |
| H3.S1.M103 | E4, app «Cambiar contraseña», a787b1772 | Suite de la app y capturas miradas con letra normal y grande | Visto solo a esa pantalla |
| H3.S1.M104 | E5, simulador de retiros, f02c0632d | Carreras, límites y cuadre con svc_nucleo; E2E completo sin correr en este commit | Un P2 enviado por mensaje; vuelve a revisión en la unión final |
| H3.S1.M105 | E17, espera al cambiar la clave, 9c383692c | Ataque dentro de 88e35be31 con la aplicación entera, svc_identidad y 5 y 20 conexiones | Dejado SIN EFECTO: faltaba la escena con «clave olvidada», que trababa las conexiones; sigue en M106 |
| H3.S1.M106 | E17, espera al cambiar la clave y cupo de «clave olvidada», 4e693df23 | Ataque con la escena de clave olvidada en 1731913e3 (mismo código del producto) y 1.337 pruebas de identidad; en 4e693df23, 14 de concurrencia | Visto |
| H3.S1.M107 | Última unión, 61372503e | 37 cargos por pantalla, 249 pruebas de pantalla y 1.352 de identidad, sin fallas; ataques, alarmas (48 consultas), humo 190 y deriva 0 en 26e19ad9f | Conforme sujeto a CI verde: 279, repartos, accesos, alarmas, #1023, 258 y permisos por cargo |
| H3.S1.M109 | Última unión corregida, 7db59ce4c | 104 pruebas de pantalla con la fuente Inter y 104 sin ella; ataque de invitaciones con svc_grupos y 40 cargos; permisos sin cambios; alarmas y humo sin fallas | Conforme sujeto a CI verde: cuatro pantallas, permisos por cargo y 302 |
| H3.S1.M110 | #1196 hasta a2145cef3, con la 315 | Diferencias leídas commit a commit; las pruebas de tableros, 20 de 20 con un núcleo y sin Inter. La versión anterior tampoco falló acá: la carrera no se reprodujo | Conforme sujeto a CI verde |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S1.M1 a M3 | BLOQUEADO | Las partes siguientes de E13, E14 y E16 |
| H3.S1.M101 | DESCARTADO | La orquestación pasó los tableros a otra revisora |
| H3.S1.M108 | TODO | Pausado por la orquestación hasta nuevo aviso. En e2a4d11dd ya corrieron el ataque y 433 pruebas del ERP sin fallas; quedó en rojo el control de permisos: `CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE` falta en `infra/seeders/minimos/10-roles-y-permisos.json`. Faltan sus pantallas y todo lo de E1 |

## Evidencia
La salida literal no se publica: el repositorio es público y hay correcciones en curso. Capturas de la pantalla de reportes miradas en tres anchos y dos temas, con backend simulado; no se publicaron.

## No cubierto
La rama base de T1 (#989), la suite completa de identidad, servicios completos levantados, gateway, pantallas, correos y tableros.

En #1189, las tres partes completas del E2E del backoffice (quedan al CI); en el ERP para TEST, el E2E completo. En la condición 239, un teléfono real.

En la última unión (M107), el E2E completo: mi corrida llegó a 64 de 1.138 pruebas sin fallas y quedó a cargo del CI, que después dio rojo en 8 visuales de 61372503e. Ese conforme no se cumplió; la punta corregida es M109. En M109 tampoco corrí el E2E completo ni una invitación con los servicios levantados. Tampoco miré la app ni los demás servicios.

## Desvíos del plan
El visto de 1c25e8e20 (M98) se apoyó en una selección de pruebas de pantalla y no en el E2E entero: el CI encontró 81 rojos. Desde entonces el visto de una unión se condiciona al E2E completo.

Se agregaron H1.S1.M4, y H3.S1.M4 a M110 (M36 y M64, de E7, M41, M44, M45, M58, M59, M62 y M66 a pedido de la orquestadora). La aprobación de M19 se retiró en M20, y la de M26 en M31: no se habían ejecutado las pruebas de arranque de los servicios. La orquestadora pasó a R5 las partes 6 y 7 de E16. En M22, M23 y M24 la base local quedó con un esquema de otro commit: solo afecta a la generación de clases jOOQ; M23 y M25 se repitieron con el esquema correcto, M22 no depende de él y M24 no usa base. La primera corrida ejecutó toda la suite de identidad por un filtro mal puesto.

## Riesgos residuales
Hay hallazgos sin corregir en `dev`, comunicados a la orquestadora. El detalle se agrega cuando estén corregidos.

## Decisiones y ambigüedades
D-1 a D-8 de E13, las 7 preguntas de E14 y las 6 de E16 las decide el usuario, por medio de la orquestadora.
