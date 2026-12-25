# Auditoría del pedido original

- Foto: 2026-12-25, 05:10 a 05:25 UTC. `dev` = `d3d7f9ca5`. Cada rama se miró en su última punta de esa hora.
- **Todo lo de esta tabla está LEÍDO en el código, salvo donde dice «ejecutado».** Leído no quiere decir que funcione: las pruebas están en `MATRIZ.md` y `evidencia/`.
- «Se encuentra»: si una persona no técnica llega desde el Inicio de la app o el menú del backoffice.
- Un PR en rama no está hecho para el usuario hasta que se fusiona y se despliega.

## Resumen
En `dev` hay poco de lo pedido: la tienda de la app, el QR del autenticador al ingresar y la caché del backoffice. Casi todo lo demás está en 23 PR abiertos o en ramas sin PR. **Ningún punto de los 11 está completo hoy en `dev`.**

## Pedido, frase por frase

| # | Qué pidió | Veredicto | Evidencia | Se encuentra |
|---|---|---|---|---|
| 1a | Cargar saldo, lo primerísimo | HECHO EN DEV (servidor y pantalla) | `apps/movil/lib/pantallas/billetera/acciones_del_cobro.dart:10` | Sí, con identidad verificada |
| 1b | Simular saldo | HECHO EN RAMA #980; en la web de TEST no va a salir | `simular_carga.dart:18`; ningún guion de `despliegue/` pasa `PAGOS_DE_PRUEBA` | App: sí. Web de TEST: no |
| 2a | Pagar con saldo a un negocio | HECHO EN RAMA #976, #1006 y #980 | `lib/dominio/cu12_pagar_qr.dart:47` | Sí, «Pagar» en Inicio |
| 2b | Retirar | HECHO EN RAMA #976 y #980 | `trabajos/DespachoDeRetiros.java:27` | Sí, «Retirar» en Inicio |
| 2c | Retirar solo a la cuenta configurada en la app | HECHO EN RAMA #980 | `pantalla_retirar_flujo.dart:43` lee la cuenta guardada | Sí |
| 2d | Botón de simular pagos | A MEDIAS | App: `pagos_de_prueba.dart:53` (E2 `-h3`). Backoffice: la pantalla solo simula cuotas y no está en el menú | App sí, backoffice no |
| 3a | Que todo genere su asiento | A MEDIAS | Recarga, retiro, pago por QR y compra: sí. Transferencia entre personas y cobro de publicidad: no | — |
| 3b | Verlo en el backoffice | HECHO EN RAMA, sin PR (`e11-libro-asientos`) | `menu.ts`: «Libro de asientos» y «Control de asientos» | Sí, en Contabilidad |
| 4a | Google Authenticator en el backoffice | A MEDIAS: QR en `dev`, primer ingreso en #993 | `app.routes.ts:19`; `CU04Autenticar.java:185` | Sí, al ingresar |
| 4b | Usuarios reales por correo, que les llegue | HECHO EN RAMA #993. **Correo real sin probar** | `ListaDeSiembra.java:20`. Falta cargar la lista y las llaves de Gmail | Llega por correo |
| 5a | Tienda como la de Facebook | HECHO EN DEV (#975) | `galeria_de_fotos.dart:13`, `pantalla_guardados.dart:18` | Sí |
| 5b | Mensajería con el proveedor | A MEDIAS | App en `dev`: `acciones_de_la_oferta.dart:27`. En vivo depende de #983 y el negocio contesta desde un portal sin desplegar | Persona sí, negocio no |
| 5c | Sucursales para recoger | HECHO EN RAMA #977 | `CU168Sucursales.java:31`; la app ya las muestra (`detalle_de_la_oferta.dart:13`) | Sí |
| 6a | Controlar el push sin ser de sistemas | HECHO EN RAMA #999, no aprobado (4 P1) | `CU180GestionarCampanaPush.java:38` | Sí, Publicidad › Avisos al teléfono |
| 6b | Medir el push | A MEDIAS | `CU182MedirCampanaPush.java:26`. La app no informa el toque del aviso | Sí |
| 6c | Crear publicidad | A MEDIAS | Pide identificadores técnicos: `formulario-de-campana.ts:43`. Sin subida de imagen. **La app no muestra anuncios** | Sí, pero no se puede completar sin ayuda |
| 6d | Medir el consumo | A MEDIAS #998, no aprobado (5 P1) | Factura por campaña. Sin impresiones, clics ni porcentaje en pantalla | Sí |
| 7a | Tickets y hablar con un operador | HECHO EN RAMA #983 | `pantalla_nuevo_ticket.dart:21` | Sí, Ayuda › Escribinos y Soporte › Tickets |
| 8 | Motor de links como el de la casa | A MEDIAS #985 | Solo enlace corto con QR. Sin página por bloques, sin estadísticas | Sí, Enlaces y QR |
| 9a | Control de adaptadores y proveedores | HECHO EN RAMA #979 y #986 | `columnas-de-proveedores.ts:17`. Cambios solo de mensajería | Sí, Sistemas › Integraciones |
| 9b | Sacar lo del entorno, dejar los demás datos | HECHO: el selector no existe | Búsqueda en `rutas/sistemas/proveedores` de `dev` | — |
| 10a | Medición profunda de errores | HECHO EN RAMA #995 | `manejador-de-errores.ts:15` | **No: falta en el menú** |
| 10b | Cosas pendientes | A MEDIAS | Outbox es de solo lectura. Sin bandeja de fallidos ni reproceso | Sí, pero no se puede actuar |
| 10c | Chat que no funcionaba | HECHO EN RAMA #983 | El boleto del chat en vivo daba 500 con el rol real (lo dice el PR) | — |
| 10d | Grafana | HECHO EN RAMA #979 | `docker-compose.coolify.yml:192`: puerto solo en 127.0.0.1 | **No: se entra por túnel SSH** |
| 10e | «Necesito un grafana y…» | DEPENDE DE UNA DECISIÓN: la frase quedó cortada | — | — |
| 11 | Demasiada latencia | A MEDIAS | `dev`: caché del backoffice y del sitio. #980: Inicio. Falta: peso de la app web, conexiones a la base, caché de lecturas | — |
| 12 | Inventario de brechas | HECHO | `INVENTARIO.md`, 70 brechas con ID | — |
| 13 | Estándar internacional en cada área | A MEDIAS | Hay fuentes oficiales citadas en los planes de once trabajos. En el de E3 (servidor del marketplace) y en el de E12 (autenticador) no encontré ninguna con enlace | — |
| 14 | KYP: subir los datos | HECHO EN RAMA #977 | `formulario-de-datos.ts` | Sí, Publicidad › Socios |
| 15 | KYP: habilitar paquetes | HECHO EN RAMA #977. Solo existe el paquete GENERAL | `CU175PaquetesDeSocio.java:26` | Sí |
| 16 | KYP: dar accesos | A MEDIAS | El acceso lleva a un portal que no está desplegado | No todavía |
| 17 | KYP: subusuarios con permisos | HECHO EN RAMA #977 | `usuarios/dominio/permisos.ts:21` | Sí, en el portal |
| 18 | Segunda confirmación «Siempre» | A MEDIAS | #1006 y #977 (servidor), #980 y E4 `-h2` (app). Falta la cuota pagada con saldo. En TEST los dos interruptores están en `false` | Sí |
| 19 | «PIN, huella o código» | A MEDIAS | Solo hay código (autenticador, correo). No encontré PIN ni huella en la hoja de confirmar | Sí |
| 20 | Todo generando avisos a la persona (derivado de 1, 2 y 6) | **NO HECHO, sin dueño** | Ningún oyente de `notificaciones` consume retiros, recargas ni transferencias | — |

## Inventario, ID por ID

| ID | Veredicto | Dónde |
|---|---|---|
| E-1 | Descartada por el usuario | — |
| E-2 | A MEDIAS | #1001, #1003 y D1; depende de 21 condiciones |
| E-3 | DEPENDE del usuario: cargar variables | `docs/operacion/ingreso-al-backoffice.md` (#993) |
| S-1 | A MEDIAS | El Dockerfile acepta la opción (#980); falta el guion del host |
| S-2 | HECHO EN RAMA | #980 |
| S-3 | HECHO EN RAMA | #980: la acción se ve y explica qué falta |
| S-4 | **NO HECHO, sin dueño** | — |
| P-1 | HECHO EN RAMA | #977 y #975 |
| P-2 | HECHO EN RAMA | #980 y #976 |
| P-3 | HECHO EN RAMA | E1 `-h3` y E2 `-h3` |
| P-4 | HECHO EN DEV (pantalla) | `hoja_de_cancelar.dart:19`. En `dev` comprar falla: necesita #977 o #989 |
| R-1 | HECHO EN RAMA | #980 |
| R-2 | HECHO EN RAMA | #976; la parte de identidad ya está en `dev` (#982) |
| R-3 | HECHO EN RAMA | #976 |
| R-4 | **NO HECHO, sin dueño** | Ni la lista en el servidor ni la pantalla |
| C-1 | HECHO EN RAMA | #976 |
| C-2 | HECHO; falta confirmar la variable en TEST | Condición 19 |
| C-3 | DEPENDE de Contabilidad | — |
| C-4 | HECHO EN RAMA, sin PR | `e11-libro-asientos` |
| C-5 | HECHO EN RAMA en parte | #1004; la ganancia depende de Contabilidad |
| A-1 | HECHO EN DEV | `app.routes.ts:19` |
| A-2 | HECHO EN RAMA | #993 |
| A-3 | HECHO EN RAMA | #993: sin la dirección, identidad no arranca |
| A-4 | HECHO EN RAMA, sin correo real probado | #993 |
| A-5 | HECHO EN RAMA | #993, `estado-de-invitacion.ts:35` |
| A-6 | HECHO EN RAMA | #993 |
| M-1 | HECHO EN DEV | `perfil_del_socio.dart:24` |
| M-2 | A MEDIAS | #977: listo para desplegar; crear la aplicación es manual |
| M-3 | HECHO EN RAMA | #977 |
| M-4 | HECHO EN DEV | #975 |
| M-5 | A MEDIAS | App en `dev`; subir las fotos, en #977 |
| M-6 | A MEDIAS | App en `dev`; el servidor ordena por distancia en #977 |
| M-7 | A MEDIAS | Código con QR; el portal no lee con la cámara, se escriben los dígitos |
| M-8 | A MEDIAS | Pantalla en `dev`; servidor en #977 |
| K-1 | HECHO EN RAMA | #977. **Una coincidencia en listas deja el alta trabada: sin pantalla y sin dueño** |
| K-2 | HECHO EN RAMA | #977 |
| K-3 | HECHO EN RAMA | #977 |
| N-1 | HECHO EN RAMA | #978 |
| N-2 | HECHO EN RAMA, no aprobado | #999 |
| N-3 | A MEDIAS | #999; falta el toque desde la app |
| N-4 | HECHO EN RAMA | #999 |
| N-5 | DEPENDE del usuario: credenciales de Firebase y Apple | — |
| D-1 | **NO HECHO**; E8 lo tiene en su plan sin empezar | 0 archivos de anuncios en `apps/movil/lib` |
| D-2 | HECHO EN RAMA | #978 |
| D-3 | **NO HECHO**; E8, sin empezar | `formulario-de-campana.ts:43` en su última punta |
| D-4 | **NO HECHO**; E8, sin empezar | — |
| T-1 | HECHO EN RAMA | #983 |
| T-2 | HECHO EN RAMA | #983 |
| T-3 | HECHO EN RAMA | #983 |
| T-4 | HECHO EN RAMA, sin PR | E5 `-h2` |
| T-5 | HECHO EN RAMA | #980 (app) y #983 (backoffice) |
| T-6 | **NO HECHO, sin dueño** | — |
| L-1 | HECHO EN RAMA | #985 |
| L-2 | **NO HECHO**; E9, sin empezar | — |
| L-3 | **NO HECHO**; E9, sin empezar | — |
| L-4 | **NO HECHO**; E9, sin empezar | — |
| X-1 | HECHO EN RAMA | #979 |
| X-2 | HECHO EN RAMA | #979 |
| X-3 | HECHO EN RAMA | #979 y #986, solo mensajería |
| X-4 | HECHO EN RAMA | #979; el costo es estimado |
| O-1 | HECHO EN RAMA | #995 |
| O-2 | HECHO EN DEV, sin desplegar | `docker-compose.coolify.yml:140` |
| O-3 | HECHO EN RAMA, no accesible sin túnel | #979 |
| O-4 | HECHO EN RAMA | #979 |
| O-5 | **NO HECHO**; E10, sin empezar | — |
| V-1 | HECHO EN RAMA | #980 |
| V-2 | A MEDIAS | Backoffice y sitio en `dev` (#984); app web en #980 |
| V-3 | **NO HECHO**; E10, sin empezar | — |
| V-4 | **NO HECHO**; E10, sin empezar | — |
| V-5 | DEPENDE: se decidió mantener el candado | — |

## Mejoras de experiencia del inventario

| Mejora | Veredicto |
|---|---|
| 1. Inicio con saldo y acciones claras | HECHO EN RAMA #980 |
| 2. Comprobante compartible y línea de tiempo | A MEDIAS: seguimiento del retiro sí; compartir, **sin dueño** (hoy solo se comparte la invitación a un grupo) |
| 3. Retiro en dos toques y fecha estimada | A MEDIAS: retiro en #980; no encontré fecha estimada de llegada |
| 4. Verificación explicada por nivel | A MEDIAS: #980 dice qué falta; no encontré qué habilita cada nivel |
| 5. Ayuda dentro de cada movimiento | HECHO EN RAMA #983, `lista_de_movimientos.dart:115` |
| 6. Monto y destinatario antes de autorizar | HECHO EN RAMA #980 |

## Huecos sin dueño, por gravedad

| Prio | Hueco | Propuesta |
|---|---|---|
| **P0** | **Quien olvida su clave no puede volver a entrar** (ejecutado): `sesion_pie.dart` no navega y el servidor solo recupera operadores | E17 |
| P1 | Validación de los datos del alta en el servidor (ejecutado) | E17 |
| P1 | Ajustar el freno por claves malas (ejecutado) | E17 |
| P1 | Ninguna alarma avisa de una operación sin asiento (leído) | E6 con E15 |
| P1 | Nadie avisa a la persona de un retiro, una recarga o una transferencia | E8 con E1 |
| P1 | El negocio no recibe aviso de una venta, ni la persona de su entrega o cancelación | E3 y E8 |
| P1 | Bandeja de retiros en el backoffice (R-4) | E1 y E11 |
| P1 | Pantalla para una compra con el pago al negocio rechazado | E3 |
| P1 | Pantalla para resolver una coincidencia en listas durante el alta | E7 |
| P1 | Simular recarga y desembolso desde el backoffice (S-4) | E2 o E1 |
| P1 | «Simular» en la web de TEST: el guion del host | quien lleva `despliegue/host` |
| P1 | Grafana accesible sin túnel | decisión del usuario |
| P1 | Desplegar el portal del proveedor | quien opera TEST |
| P2 | Sistemas › Errores en el menú | E5 |
| P2 | Comprobante compartible | E2 |
| P2 | Respuestas guardadas y encuesta de soporte (T-6) | E5 |

## Decisiones que solo puede tomar el usuario
1. Qué seguía después de «necesito un grafana y».
2. Si alcanza con código, o quiere además PIN y huella.
3. Grafana publicado en internet con clave, o solo por túnel.
4. Asiento de las transferencias y del cobro de publicidad (con Contabilidad).
5. Dominio de los enlaces cortos, y contenido y precio de los paquetes.

## Segunda tanda (pedido del 2026-12-25, 05:15 UTC — `SEGUNDA-TANDA.md`)

Bloque aparte, no frena la primera tanda. Reparto del usuario: E13 (RBAC raíz y segregación), E14 (ERP comercial), E15 (asiento automático y extracto descargable), E16 (motor de tableros). Todo LEÍDO en `dev` d3d7f9ca5.

| # | Qué pidió | Veredicto | Evidencia | Se encuentra |
|---|---|---|---|---|
| ST-1 | RBAC con roles raíz y segregación de funciones (risk, marketing y los de una app bancaria) | A MEDIAS | 51 roles en `infra/seeders/minimos/10-roles-y-permisos.json` (SUPER_ADMIN, RISK_MANAGER, FINANCE_MANAGER, AUDITOR_READONLY…); pares incompatibles en `ReglasDeGobiernoDeRoles.java` y CU08ParesIncompatiblesTest. Falta ver si cubren la matriz de SoD que pide el usuario | Sistemas › Personal y accesos |
| ST-2 | Padrón de usuarios con datos ofuscados | HECHO EN DEV (parcial) | `apps/backoffice/src/app/rutas/cumplimiento/participantes/`: `directorio-de-participantes.ts`, `revelar-dato.ts` (contacto enmascarado, revelar con justificación) | Cumplimiento › Participantes |
| ST-3 | Correos obligatorios a los superusuarios del backoffice | **NO HECHO** | Problema conocido de #993/E12: `notificaciones` suprime todo aviso por correo porque ningún servicio registra el correo como canal verificado. Afecta también a estos correos | — |
| ST-4 | ERP comercial (backoffice comercial) con esos roles | A MEDIAS | `servicios/erp` (CU-100 a 106) y pantallas en `apps/backoffice/src/app/rutas/contabilidad/` (presupuesto, compras, cobros, activos, estados). Es contabilidad, no un backoffice comercial separado con los roles nuevos. Lo arma E14 | Contabilidad |
| ST-5 | Asiento contable automático para cada hecho, contabilidad bancaria al depositar | A MEDIAS | Recarga y entrega dejan asiento; transferencia entre personas y cobro de publicidad, no (ejecutado en la primera tanda). «Para cada cosa» no está. Lo completa E15 | Libro de asientos (rama E11) |
| ST-6 | Extracto de movimientos descargable por la persona, como banco | A MEDIAS | `GET /billetera/{cuentaId}/extracto` (CU-15) y pantalla `lista_del_extracto.dart` en la app. No encontré exportación a archivo (PDF/CSV) descargable; es lectura en pantalla. Lo completa E15 | Billetera › Extracto |
| ST-7 | Motor de tableros como el de alovida | A MEDIAS | Grafana con cuatro tableros (#979, rama E6), accesible solo por túnel. Un motor de tableros propio en el producto lo arma E16 | Sistemas › Proveedores (enlace) |

**No se copia nada de alovida** (regla de la casa): «como el de alovida» se toma como referencia de alcance, no de código.
