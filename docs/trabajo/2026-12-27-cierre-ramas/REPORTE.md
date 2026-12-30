> **AVANCE: 19 / 19 — 100 %.**

# Reporte — Cerrar el código escrito que no entró a dev

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-ramas-20261227`, desde `dev` 84c61c883. Sin PR: la une la coordinadora.
- Peldaño de evidencia alcanzado: `TESTED` en servidor; web y app con capturas miradas, pero contra dobles. Nada se recorrió en un ambiente levantado.

## Completado
Detalle y números en [evidencia/corridas.txt](./evidencia/corridas.txt).

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Los movimientos se leen sin identificadores internos | Gradle `nucleo-financiero`, `testBarrido` | PASS |
| H1.S1.M2 | Un rechazo deja su código en la bitácora; el disponible, solo a su dueño | Gradle `comun-web`, `nucleo-financiero` | PASS |
| H1.S1.M3 | Preguntar y cerrar una clave en el núcleo (billetera y retiro de negocio) | `*CU11CerrarClave*`, `*CU149CerrarClave*` | PASS |
| H1.S1.M4 | Lo mismo para el pago de una cuota | `*CU21CerrarClave*` | PASS |
| H1.S1.M5 | Una compra en reclamo no vence ni se cancela sola | `*CU13Reclamo*`, `*CU13RetencionesVencidas*` | PASS |
| H1.S1.M6 | Simulador de costo de cargar y retirar saldo en `/tarifas` | web: unitarias, accesibilidad, e2e | PASS |
| H1.S1.M7 | Después de la baja se vuelve al perfil | `destinos_vivos_test` | PASS |
| H1.S1.M8 | `GET /grupos/{grupoId}/invitaciones` | Gradle `grupos` | PASS |
| H1.S1.M9 | Anular una invitación de otra sesión u otro teléfono | pruebas de pantalla | PASS |
| H1.S1.M10 | La lista de movimientos, el detalle, la tabla de escritorio y el aviso de pago igual muestran la frase del extracto | `CU13DescripcionDeMovimientoTest`, `descripcion_del_movimiento_test` | PASS |
| H1.S1.M11 | Botón «Invitar a un número» en la pantalla «Invitar» del grupo | `boton_invitar_a_un_numero_test` | PASS |
| H1.S1.M12 | Contrato de grupos en 3.20.0 | `grupos:contractTest` | PASS |
| H1.S1.M13 | Sexta tanda (ad80daeb74) unida; aportes 4.16.0, núcleo 3.55.0, grupos 3.20.0 | regresión Gradle, `testBarrido`, verificadores | PASS |
| H1.S1.M14 | `AP-CU00-06` suelta la clave en app y backoffice | pruebas dirigidas | PASS |
| H1.S1.M15 | Dos organizadores del mismo grupo no ven las invitaciones del otro | `CU69PendientesTest` | PASS |
| H1.S1.M16 | El pago por QR en un local se lee «Pago en un negocio» y, para el negocio, «Cobro por QR en el local» | `DescripcionDeMovimientoTest` | PASS |
| H1.S2.M1 | Generados al día | `bash scripts/regenerar.sh` | rc=0 |
| H1.S2.M2 | Regresión de lo tocado | Gradle, yarn, Flutter | PASS |
| H1.S2.M3 | Verificadores | `verificar_*.py` | rc=0 |

## A medias
ninguna de este plan. De los planes de origen:

### e11-retencion-en-reclamo · H1.S2.M2
- Qué anda: el código está en esta rama, adaptado al vencimiento de retenciones de `dev`.
- Qué no anda: no hay PR.
- Qué falta exactamente: abrirlo; en este cierre no se abre.
- Dónde quedó: en la rama.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| e1-cerrar-una-clave · H1.S2.M2 | DESCARTADO en su plan | Va en su propia rama |
| Simulador: el caso de cobrar el turno | fuera de alcance | La condición 147 |

## Qué hay que hacer para desplegar
- Variables de entorno: ninguna nueva.
- SQL: tablas `nucleo_financiero.clave_cerrada` y `aportes.clave_de_pago_cerrada`; columnas `reclamo_id` y `reclamo_resuelto_en` en la retención (en `COLUMNAS_AGREGADAS`); restricciones `R-BIL-40`, `R-BIL-60` y `R-BIL-61`. `sql/aplicar.sql` aplica todo y la segunda corrida no falla.
- Orden: esquema → `nucleo-financiero`, `aportes`, `grupos` → web y app. `publicidad` después, cuando empiece a congelar reclamos. Un `nucleo-financiero` viejo con la base nueva hace fallar su vencimiento si hubiera una retención en reclamo.
- Contratos: nucleo-financiero 3.54.0 (con `descripcion`, opcional, en cada movimiento), aportes 4.15.0, grupos 3.20.0.

## Dinero (regla 91.6)
1. **Asientos:** cerrar una clave no mueve plata. Reclamo a favor del negocio: el mismo pago de siempre (persona al debe, obligación con el aliado al haber, por el mismo importe). A favor del cliente no hay asiento: la plata no salió.
2. **Idempotencia:** una clave nunca termina cerrada y hecha (carreras en `*CerrarClave*`); la misma decisión de reclamo repetida ocurre una vez y la contraria responde `AP-CU13-03`.
3. **Cuadre:** `CU13ReclamoDeCompraTest` comprueba desde el libro el saldo tras cada decisión.
4. **Reversa:** el pago al negocio se reversa con CU-14.
5. **Redondeo:** sin cambios.

## Seguridad (regla 90.6)
- **Amenaza:** ver o anular operaciones, saldos o invitaciones ajenos.
- **Control:** cada clave se mira y se cierra solo en lo propio; congelar y resolver reclamos, solo `SERVICIO_PUBLICIDAD`; el disponible, solo a su dueño; las invitaciones, solo a quien administra el grupo, con el celular enmascarado y sin el enlace.
- **Pruebas negativas:** `*CerrarClaveTest`, `PagoAlAliadoWebTest`, `CU40Test`, `ListarInvitacionesWebTest`, `CU69PendientesTest`; matriz negativa sin huecos.
- **Riesgo residual:** el núcleo confía en que `publicidad` manda la decisión de una persona.

## Evidencia
- [evidencia/corridas.txt](./evidencia/corridas.txt).
- Artifact de capturas: ninguno. Las del simulador (tres anchos, dos temas, cinco estados) y las de la lista de invitaciones (tres anchos, dos temas, con datos, vacía y error) se miraron en la sesión y no se versionan.
- Skills de Flutter leídas antes de tocar la app: `movil-flutter`, `flutter-testing`, `pasanaku-app-movil-ux`.

## No cubierto
- Ningún recorrido de punta a punta con servicios levantados. El simulador se probó contra un doble del gateway (el endpoint real, aparte, en `CU30SimulacionPublicaTest`); la lista de invitaciones, contra un doble de `grupos`.
- `publicidad` y `conversaciones` contra el núcleo real para el reclamo. `publicidad` todavía no llama a congelar.
- Web en otros navegadores y TEST desplegado.

## Desvíos del plan
- La sexta se unió antes de entrar a `dev`, a pedido de la coordinadora. Versiones de esta rama después de unirla: aportes 4.16.0, núcleo 3.55.0 (el reclamo quedó en 3.54.0 y las claves cerradas en 3.55.0), grupos 3.20.0. Las cifras de versión de más arriba son las de antes de unir.
- Al unir aparecieron tres fallas de la sexta, corregidas acá: `test_front.sh` sin `despliegue` ni `enlaces`; los códigos CU-185 a 187 sin declarar como ajenos a la app; y «salir» de «frenar recuperación» iba a una ruta que no existe (ahora va al ingreso).
- Después de unir se corrieron sobre 3dd96297dc: app `test:a11y` 36 y `test:goldens` 546; backoffice `test:front` 2646 y `test:a11y` 126, todo en verde.
- La mergeadora marcó cinco rutas sin declarar en `SalidasDeDineroDeclaradas`; se declararon y `SalidasDeDineroContratoTest` pasa (5 de 5).
- La coordinadora sumó tres pedidos después del primer cierre (M10 a M12).
- Cuando la sexta tanda entre a `dev`, hay que unir `dev` en esta rama; al cierre `dev` seguía en 84c61c883.
- La primera corrida completa de la app dejó dos archivos sin cargar (error del corredor); solos pasaron y la segunda corrida completa dio 2697 en verde.
- La clave cerrada responde `AP-CU00-06` (el 05 ya estaba tomado en `dev`) y usa `R-BIL-60/61`. Quien integre clientes debe tratar el 06 como definitivo.
- Invitaciones: quien no administra el grupo recibe 422 `AP-CU69-07` (el plan decía 403); otro rol recibe 403.
- El vencimiento de retenciones de `dev` se ajustó para saltar las que están en reclamo.
- Se actualizaron las cifras de tablas y restricciones citadas en la documentación.

## Riesgos residuales
- Otras ramas de cierre tocan generados: se unen regenerando, no a mano.
- El texto de un movimiento cambió: puede haber guiones que lo buscaban por el identificador (condición 288).

## Decisiones y ambigüedades
| Tema | Supuesto | Confirma |
|---|---|---|
| Separar el texto visible del identificador del movimiento | Se limpia el texto; no se agrega un campo aparte | Orquestadora |
| Cuánto puede durar un reclamo | Sin tope en el núcleo; lo maneja soporte | Orquestadora |
| Pagar la cuota con saldo y comprar entre personas | Sin código, por decisión del dueño; la compra a un aliado sigue como estaba en `dev` | — |
