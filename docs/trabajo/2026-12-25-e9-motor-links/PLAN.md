# Plan — E9 · Motor de links: enlaces cortos con QR, página de enlaces, estadísticas y apertura en la app

- Fecha: 2026-12-25 · Repo: este monorepo · Rama: `claude/e9-motor-links-20261225` · Predecesor: inventario §8 (L-1 a L-4) de `claude/happy-hopper-tvzma3`
- Resultado observable: alguien que no es de sistemas crea en el backoffice un enlace corto con su QR, le cambia el destino sin reimprimirlo, lo pausa o le pone vencimiento y ve quién cambió qué; publica una página de enlaces por bloques; mira vistas, clics y escaneos por día; y el enlace abre la app si está instalada.
- Kill-test: pedir `GET /enlaces/ir/{codigo}` con el servicio real y la base real después de cambiar el destino: si no redirige al nuevo, o si redirige a un dominio no permitido que nadie más aprobó, esto NO está hecho.

## Alcance
- IN: módulo `enlaces` dentro del servicio `publicidad` (`bo.aportaya.publicidad.enlaces`), prefijo `/enlaces` en `publicidad.yaml`, tablas nuevas del módulo 14, permisos `ENLACES_*`, backoffice `rutas/enlaces`, página pública en `apps/web`, enlaces de Android e iPhone, ADR-088/089, CU-185 a 188.
- OUT: tienda, socios, campañas y piezas de `publicidad` (E3, E7, E8); `nucleo/menu.ts` (E5) y `lib/navegacion` (E2) salvo acuerdo; elegir el dominio; publicar en las tiendas.
- Ambigüedades:
  - A1 · Dominio de los enlaces: sin decidir. Supuesto: variable `ENLACES_URL_BASE`; vacía, el enlace existe pero no hay URL ni QR para imprimir. Confirmar con el usuario.
  - A2 · Quién administra y quién aprueba. Supuesto: `OPERADOR_PUBLICIDAD` administra y `APROBADOR_PUBLICIDAD` aprueba. Confirmar con el usuario.
  - A3 · Dominios de la lista permitida. Supuesto: variable `ENLACES_DOMINIOS_PERMITIDOS`, vacía por omisión: todo destino pide otra persona. Confirmar con el usuario.

## Hechos (fase 1)
- No existe acortador ni página de enlaces. Lo parecido: la invitación por token de grupos (`apps/movil/lib/navegacion/enlaces_profundos.dart`), que da acceso a un grupo y no se mezcla con esto; y el QR de cobro (`aportes`, `nucleo_financiero`).
- `ap-codigo-qr` (`packages/ui/src/codigo-qr`) ya dibuja un QR como SVG: se reusa.
- Una ruta sin sesión se declara con `@Publico` y Kong la genera desde el contrato (`scripts/generar_gateway.py`); el corte por tasa sale de `RUTAS_SENSIBLES` (`scripts/modelo.py`).
- Android ya declara App Links para `/g/`; en iOS falta el dominio asociado (`Runner.entitlements`).

## Qué cambió por mirar el estándar
| Fuente oficial | Cambio en el diseño |
|---|---|
| [OWASP · Unvalidated Redirects](https://cheatsheetseries.owasp.org/cheatsheets/Unvalidated_Redirects_and_Forwards_Cheat_Sheet.html) | El público manda un código, nunca una URL. El destino se compara por esquema, host exacto y puerto ya interpretados, sin prefijos ni sufijos; se rechazan credenciales en la URL y texto ambiguo |
| [OWASP WSTG · Redirect](https://wstg.owasp.org/latest/11-Injection/23-Server-side_URL_Redirect/) | Casos de prueba: barra invertida, `//host`, `usuario@host`, codificados |
| [RFC 9110](https://www.rfc-editor.org/rfc/rfc9110.html) y [RFC 9111](https://www.rfc-editor.org/rfc/rfc9111.html) | 302 con `Cache-Control: no-store`, nunca 301: un destino guardado por el navegador no se podría cambiar |
| [Android App Links](https://developer.android.com/training/app-links/configure-assetlinks) y [Apple associated domains](https://developer.apple.com/documentation/xcode/supporting-associated-domains) | Los dos archivos de asociación se sirven por https y sin redirección; huella y Team ID son configuración |

## H1 — Enlace corto con su QR (CU-185, ADR-088)
**CA:** Dado un operador, cuando crea un enlace, le cambia el destino o lo pausa, entonces el mismo código lleva al destino vigente aprobado y queda quién hizo cada cambio.
**DoD:** pruebas de `publicidad` en verde con el rol `svc_publicidad` · recorrido con servicio y base reales · capturas en tres anchos y dos temas · verificadores de la bóveda.
**Estado:** HECHO (falta la revisión de R2 sobre el commit final)

### H1.S1 — Modelo, reglas y contrato
**CA:** la base rechaza lo prohibido aunque el servicio falle. **DoD:** `sql/aplicar.sql` dos veces y generadores sin diferencia. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | ADR-088 y CU-185 | dueño justificado sin servicio nuevo | `verificar_boveda.py` → sin errores | HECHO |
| H1.S1.M2 | Tablas y reglas R-ENL | aplicar dos veces termina en 0 | `psql -f sql/aplicar.sql` ×2 → EXIT 0 | HECHO |
| H1.S1.M3 | Permisos `ENLACES_*` en semillas | segunda corrida no inserta | `sembrar.sql` ×2 → mismos conteos | HECHO |
| H1.S1.M4 | Contrato `/enlaces` | genera servidor y clientes | `./gradlew :servicios:publicidad:compileJava` → 0 | HECHO |

### H1.S2 — Servicio
**CA:** ningún destino no permitido se publica sin una segunda persona. **DoD:** pruebas unitarias, web e integración. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Validación del destino | rechaza http, IP, credenciales, puerto, barra invertida, host parecido | `:publicidad:test --tests '*DestinoDeEnlace*'` | HECHO |
| H1.S2.M2 | Crear, editar, pausar, historial | cada cambio deja una fila de historial | `integrationTest --tests '*CU185*'` | HECHO |
| H1.S2.M3 | Aprobación por otra persona | quien propone recibe 422; dos decisiones a la vez, una gana | `integrationTest --tests '*CU185*'` | HECHO |
| H1.S2.M4 | Ruta pública de redirección | 302 sin caché; pausado, vencido e inexistente responden igual | `webTest --tests '*Enlaces*'` | HECHO |
| H1.S2.M5 | Matriz de autorización negativa | 401 y 403 por operación | `webTest --tests '*Enlaces*'` | HECHO |
| H1.S2.M6 | Rol real de base | todo con `svc_publicidad`; no edita ni borra historial | `integrationTest --tests '*RolReal*'` | HECHO |

### H1.S3 — Entrada pública y backoffice
**CA:** se maneja entero desde pantalla. **DoD:** pruebas de componente, axe y capturas miradas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Kong: ruta pública con corte por tasa | la ruta existe sin `jwt` y con límite | `generar_gateway.py --verificar` y sus pruebas | HECHO |
| H1.S3.M2 | nginx: `/e/` y `/q/` | redirige pasando por el gateway | `curl` contra nginx real con doble del gateway | HECHO |
| H1.S3.M3 | Lista y alta | cuatro estados y errores por campo | `ng test` de `rutas/enlaces` | HECHO |
| H1.S3.M4 | Ficha: destino, pausa, vencimiento, aprobación, historial | cada acción pide lo que exige el contrato | `ng test` de `rutas/enlaces` | HECHO |
| H1.S3.M5 | QR descargable, distinto del de pago | lleva «No sirve para pagar» y abre la URL corta | prueba + captura | HECHO |
| H1.S3.M6 | Prueba visual | tres anchos, dos temas, sin desborde | `e2e/visual-enlaces.e2e.ts` → 4 de 4, 36 capturas miradas; en CI quedan como artifact | HECHO |
| H1.S3.M8 | Observaciones de la revisión adelantada de R2 (agregada) | cadenas, HEAD, corte por tasa y código largo resueltos | `evidencia/h1-recorrido-real.txt` filas 11 a 14 | HECHO |
| H1.S3.M7 | Recorrido real | crear → aprobar → abrir → cambiar destino → abrir | servicio y base reales, salida pegada | HECHO |

## H2 — Página de enlaces por bloques (CU-186, ADR-089)
**CA:** Dado un borrador, cuando se publica y después se restaura una versión anterior, entonces el público ve la versión restaurada. **DoD:** como H1. **Estado:** TODO
### H2.S1 — Página completa
**CA:** bloques tipados, sin HTML libre. **DoD:** pruebas y capturas. **Estado:** TODO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Modelo de página y versión inmutable | la base rechaza editar una versión publicada | `integrationTest --tests '*CU186*'` | HECHO: `bc51bcc18b`, `CU186Test` |
| H2.S1.M2 | Borrador, publicar, restaurar, aprobación | destino fuera de lista espera a otra persona | `integrationTest --tests '*CU186*'` | HECHO: `bc51bcc18b`, `CU186Test` |
| H2.S1.M3 | Editor y vista previa | la vista previa usa el mismo componente que el público | `ng test` | HECHO: `9f47ac061f`, `ficha-de-pagina.spec.ts` (mismo componente que la página pública) |
| H2.S1.M4 | Página pública en `apps/web` | un `<script>` en un título se ve como texto | `vitest` de `apps/web` | HECHO: `3425ea72bb`, `pagina-de-enlaces.spec.ts` y `web-pagina-de-enlaces.e2e.ts` |

## H3 — Estadísticas diarias (CU-187)
**CA:** Dado un escaneo, cuando se mira el día, entonces suma uno en escaneos y no hay ningún dato de quién fue. **DoD:** como H1. **Estado:** TODO
### H3.S1 — Contar y mostrar
**CA:** solo totales por día. **DoD:** pruebas y capturas. **Estado:** TODO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Contador diario atómico | 50 aperturas a la vez suman 50 | `integrationTest --tests '*CU187*'` | HECHO: `d19d95f23f`, `CU187Test` |
| H3.S1.M2 | Bots aparte y sin IP | la tabla no tiene columna de IP ni de agente | `integrationTest --tests '*CU187*'` | HECHO: `d19d95f23f`, `CU187Test` |
| H3.S1.M3 | Contar no frena la redirección | con el contador caído igual redirige | `webTest` | HECHO: `d19d95f23f`, `ContadorDeAperturasTest` y `AperturasDeEnlaceWebTest` |
| H3.S1.M4 | Pantalla de estadísticas | dice «aperturas», no «personas» | `ng test` + capturas | HECHO: `352e4bbcb8`, `ficha-de-pagina.spec.ts`, `enlaces.a11y.spec.ts` y capturas |

## H4 — Abrir la app (CU-188)
**CA:** Dado un teléfono con la app, cuando abre el enlace, entonces entra en la app; sin ella, va a la web o a la tienda. **DoD:** pruebas contra dobles, declaradas. **Estado:** TODO
### H4.S1 — Android, iPhone y respaldo
**CA:** lo que falta es configuración. **DoD:** pruebas de la app y de nginx. **Estado:** TODO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Android e iPhone declaran `/e/` y `/q/` | manifiesto y entitlements con dominio variable | `flutter test` | HECHO (confirmado por la revisora S6: su criterio es manifiesto y permisos con dominio variable, más `flutter test`). **No funciona en un iPhone hasta que el dueño firme con `RunnerConEnlaces.entitlements`** desde su cuenta de Apple; la asociación se probó contra doble (`asociacion_ios_doble_test.dart`, `probar-nginx.sh`) |
| H4.S1.M2 | Archivos de asociación por configuración | sin Team ID responde 404, no un valor inventado | `curl` contra nginx real | HECHO: `2eb2b05e99`, `probar-nginx.sh`. Los valores de producción (Team ID, huella, dominio) los pone el dueño |
| H4.S1.M3 | La app resuelve el código | destino propio abre pantalla; ajeno, el navegador | `flutter test` | HECHO: `8e05434f17`, `flutter test test/enlaces` |
| H4.S1.M4 | Sin la app: web o tienda | elegible por enlace; sin tienda configurada va a la web | `integrationTest --tests '*CU188*'` | HECHO: `d19d95f23f`, casos `cu188_*` de `CU187Test` |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un código impreso apunta a un sitio hostil | Estafa con nuestra marca | Lista exacta u otra persona, https, historial, pausa inmediata |
| `publicidad` es nivel N3 y puede apagarse | El QR impreso deja de abrir | Declarado en ADR-088 |
| Conflictos en archivos compartidos con E3, E7 y E8 | Retraso | Bloques propios y regenerar |
