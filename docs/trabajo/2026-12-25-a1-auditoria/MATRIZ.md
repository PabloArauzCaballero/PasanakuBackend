# Matriz de la pasada final: cada flujo en tres escenarios

Para las tres sesiones probadoras. 39 flujos, 117 celdas. Se ejecuta contra servicios y base reales, con el rol `svc_*`, sobre `dev` completo.

**Método (orquestadora):** los barridos (`testBarrido`) y las pruebas de contrato (`contractTest`) se corren **forzados con `--rerun`** (o `--rerun-tasks`), porque Gradle puede darlos por hechos desde su caché sin ejecutarlos y entonces un verde no prueba nada.

**Cómo leerla**
- `-F` camino feliz · `-P` peor escenario · `-L` escenario límite.
- Daño: **1** plata · **2** datos personales · **3** bloqueo · **4** molestia. Dentro de cada sesión, los flujos van de mayor a menor daño.
- «Prueba»: clases automáticas que cubren al menos parte de la celda, **identificadas por su nombre, sin auditar su contenido**. `(rama)` = existe en un PR, no en `dev`. «Sin prueba» = no encontré ninguna. «T2» = la recorrió T2 en su unión provisoria.
- Datos base: personas `ana`, `beto`, `caro` con identidad aprobada y 100,00 Bs; negocio `N` aprobado con sucursales A y B; dueña `dina`; cajero `ciro`, solo de la A; operadores con autenticador, uno por rol.

**Se comprueba siempre, en toda celda con plata**
1. Cada asiento cuadra: debe = haber.
2. La suma de los saldos solo cambia por lo que entró o salió del sistema.
3. Repetir el pedido con la misma clave devuelve lo mismo y no mueve nada.
4. Ninguna billetera queda en negativo.
5. Lo que dicen la app, el backoffice y el mayor es el mismo número.
6. Ningún registro muestra montos con nombre, cuentas, códigos ni tokens.

## Reparto en tres sesiones

| Sesión | Flujos | Celdas |
|---|---|---|
| **P1 · Dinero** | D1 a D13 | 39 |
| **P2 · Marketplace, proveedores, publicidad y links** | M1 a M12 | 36 |
| **P3 · Soporte, avisos, autenticador, operación y grupos** | O1 a O14 | 42 |

La cuota, la entrega, la mora y la garantía van con Dinero, aunque sean de grupos: comparten el mayor y las mismas comprobaciones. Las celdas de P3 son más, pero casi todas sin plata y más cortas.
Para no pisarse: cada sesión usa su propio contenedor, sus propias personas y su prefijo de datos (`p1-`, `p2-`, `p3-`). Ninguna prueba lo que escribió.

---

# P1 · Dinero

## D1 · Cargar saldo — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| D1-F | `ana` toca Cargar, 50,00, simula el pago | Saldo 100 → 150. Un asiento de 50 = 50. La recarga aparece en Operación › Recargas y en el libro | CU10Test, CU10AsientoEspejoTest; A1 |
| D1-P | Pagar la misma orden 8 veces a la vez con claves distintas; matar núcleo entre el pago y la respuesta y reintentar; `beto` paga la orden de `ana` | Una sola acreditación; `beto` recibe 404 | CU10ConcurrenciaTest; A1 |
| D1-L | 0,00 · 0,01 · 1,005 · −5 · USD · tope y tope + 0,01 · orden que vence justo al pagarla | 0,01 dice con claridad si está bajo el mínimo. El resto se rechaza sin 500. Pagar vencida no pierde la plata | CU10SimulacionSaldoMaximoTest, CU10ExpiracionTest; A1 |

## D2 · Pagar por QR a un negocio — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| D2-F | `ana` escanea el QR de `N` por 35,50, ve nombre e importe, confirma con código | 100 → 64,50; `N` +35,50 al instante; asiento; `dina` lo ve en el portal | CU12PagoANegocioPorQrTest (rama); T2 |
| D2-P | 6 toques; cortar la red después de mandar y volver a abrir la app; `N` suspendido entre leer y pagar; QR ya pagado por `beto` | Un cobro. La app comprueba leyendo, no repite. Suspendido o usado: rechazo y saldo intacto. Nunca «no se te cobró» si se cobró | CU12SegundoFactorDelPagoTest, operacion_en_duda_test (rama); T2 |
| D2-L | Saldo exacto · un centavo de más · QR sin importe con 0,01 · QR vencido hace 1 s · QR de otra app · texto de 5.000 letras | Exacto deja 0,00. El resto, mensaje entendible y sin 500 | CU12PagoPorQrRechazadoTest (rama) |

## D3 · Retirar — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| D3-F | `ana` retira 40,00 a su cuenta guardada y pasada la espera de 24 h | Retenido 40, después acreditado. Asiento. Seguimiento en la app. **Aviso al teléfono** | CU11RetiroDePuntaAPuntaTest (rama); T2. Aviso: sin prueba y sin código |
| D3-P | Matar núcleo con la orden en proceso; banco que nunca responde; banco que rechaza; cambiar la cuenta y retirar al instante; retirar a cuenta ajena | Nunca se paga dos veces. Rechazo libera la retención con su contra-asiento. Cuenta nueva: bloqueada. Ajena: 404 | CU11RetiroSimultaneoTest, CU11RetiroRechazadoTest (rama) |
| D3-L | Todo el saldo con costo: falta para el costo · 0,01 · costo mayor que el importe · 23 h 59 min y 24 h 01 min de espera | El costo se ve antes. Espera: no y sí | CU11CostoDelRetiroTest |

## D4 · Transferir entre personas — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| D4-F | `ana` manda 10,00 a `beto` con código | 90 y 110; los dos ven el movimiento; `beto` recibe aviso | CU12Test; A1. Aviso: sin prueba y sin código |
| D4-P | 10 a la vez por todo el saldo; 40 cruzadas; matar núcleo a mitad y repetir; `beto` mueve la cuenta de `ana` | Pasa una; ninguna trabada; ninguna doble; `beto` rechazado | CU12DobleGastoTest, CU12ConcurrenciaTest; A1 |
| D4-L | 0,00 · 0,01 · saldo exacto · +0,01 · a sí misma · concepto vacío, 140, 141, emoji, letra nula | Rechazo claro o éxito; nunca 500 | CU12RechazosTest; A1 |

## D5 · Segunda confirmación — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| D5-F | Confirmar QR, transferencia, compra, retiro y cuota con saldo | Los cinco piden código, también por 0,01 | CU12TransferenciaConfirmadaTest, CU13CompraConfirmadaTest (rama). **Cuota: sin código todavía** |
| D5-P | Usar la confirmación de 10,00 para 1.000,00; la de `ana` con la sesión de `beto`; la de una compra en un retiro; usarla dos veces; llamar a la API sin ella con los dos interruptores como quedan en TEST | Todo rechazado, sin gastar saldo | CU12ConfirmacionCruzadaTest (rama) |
| D5-L | Código vencido por 1 s · quinto y sexto intento malo · reloj del teléfono 2 min adelantado · cambio de autenticador hace 23 h 59 min | Mensaje que dice qué hacer y cuándo | CU04EnfriamientoDelFactorTest |

## D6 · Pagar una cuota — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| D6-F | `ana` paga 100,00 con saldo; `beto` con QR | Cuota pagada, asiento, el grupo lo ve, aviso | CU21PagoConSaldoTest; guion del ciclo; T2 |
| D6-P | Doble toque; pagar con saldo y con QR a la vez; aviso de la pasarela repetido, tarde o con firma falsa; tarifas reiniciado y reintento | Un pago. El segundo se devuelve o se rechaza. Firma falsa: 401 | CU21ReintentoConcurrenteTest, CU100WebhookTest; el reinicio, en #991 (rama) |
| D6-L | Pagar 23:59:59 y 00:00:01 del vencimiento, hora de La Paz · cuota con comisión 12,505 · 1 centavo menos | La hora que vale es la de La Paz. El redondeo se asigna, no se pierde | CU21ZonaHorariaTest; A1 (ejecutado banco dev+pila, saldo=cuota−0,01): **el centavo NO cuela: 422 AP-CU21-03, cuota sigue PENDIENTE (mi hallazgo previo era FALSO, retractado)**; idempotencia OK (8 toques misma clave→1 pago; 2 claves a la vez→201+422 AP-CU21-01); cuota ajena→422 AP-CU21-06 |

## D7 · Entrega de la bolsa — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| D7-F | Los 3 pagan, le toca a `ana` | Recibe 300 menos descuentos, con una línea por descuento y su asiento | CU133EntregaAutomaticaTest; guion del ciclo; T2 |
| D7-P | Uno no pagó; matar entregas al desembolsar; banco que responde dos veces; consumo de asientos apagado | No se entrega plata que no está. Una entrega. **Sin asiento tiene que sonar una alarma** | CU133PozoCompletoTest, CU28DesenlaceDesconocidoTest |
| D7-L | Descuentos iguales a la bolsa: neto 0,00 · descuento 1 centavo mayor · 100,00 entre 3 | Neto 0 no manda transferencia. No se pierde el centavo | DeduccionesDeLaEntregaTest; A1: ciclo completo PASS |

## D8 · Mora y recargo — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| D8-F | `beto` no paga; pasan los días de gracia; paga | Recargo según parámetro, plazo de descargo, después queda al día | CU21RecargosDiariosTest, CU25Test |
| D8-P | El reverso llega antes que el recargo; el recargo llega dos veces; el trabajo diario corre dos veces; pagar mientras se calcula | Un recargo, y el fondo termina exacto | CU29ReversoAntesDelRecargoTest (rama #1002) |
| D8-L | Vence un 29 de febrero, un 31 y un feriado · recargo de 0,004 · en el tope | Sin sanción automática antes del plazo | CU21CalendarioTest |

## D9 · Fondo de garantía y disolución — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| D9-F | `beto` no paga y el fondo cubre; después paga y repone | Fondo 200 → 100 → 200, con asientos | CUCoberturaAutomaticaTest, CUSubrogacionTest |
| D9-P | Dos coberturas a la vez con fondo para una; disolver con una entrega en curso; un servicio dueño de la cifra caído | Nunca negativo. No se disuelve con cifras inventadas | DisolucionConCifrasDeDuenosResilienciaTest |
| D9-L | Fondo con 0,00 · con 1 centavo menos que la cuota · 100,00 a devolver entre 3 | Residuo asignado a alguien, siempre igual | ResiduoDeRedondeoTest |

## D10 · Reversos — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| D10-F | Un operador pide y otro autoriza reversar una recarga | Contra-asiento enlazado, los dos números en el libro | CU14ContraAsientoTest |
| D10-P | El mismo operador autoriza; autorizar dos veces a la vez; reversar algo ya reversado; `ana` llama a la ruta | Rechazo; un solo contra-asiento; 403 | CU14CuatroOjosTest; A1 (403) |
| D10-L | Reversar cuando ya gastó la plata · motivo de 19, 20 y 300 letras · período contable cerrado | Queda declarado, sin saldo negativo escondido | CU14ContraAsientoBordesTest |

## D11 · Libro y control de asientos — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| D11-F | Contabilidad abre la recarga y llega a su asiento; filtra y exporta | Totales del archivo = pantalla = base | CU192OperacionTest, CU193ExportarTest (rama) |
| D11-P | Operación sin asiento; asiento que llega 10 min tarde; rol de Sistemas entra por dirección directa | El control la muestra y no dice «todo bien»; 403 | CU192ControlTest, CU192RolRealTest (rama) |
| D11-L | 0, 1 y 100.000 asientos · un asiento a las 23:59:59 del día 31 · concepto que empieza con `=` | Pagina sin repetir ni saltear. El archivo no ejecuta fórmulas | CsvDelLibroTest (rama) |

## D12 · Inversiones — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| D12-F | Con órdenes apagadas, `ana` intenta invertir | La app dice que no está disponible. Quien ya invirtió puede rescatar | CU121ApagadoTest (rama) |
| D12-P | Dos invierten 1.000; una rescata con ganancia y después la otra; dos rescates a la vez | Las dos recuperan su capital completo | CU125CapitalPropioTest (rama) |
| D12-L | Rescatar el mismo día · ganancia 0,00 · capital 0,01 | Capital exacto, ganancia a la vista como pendiente | CU125Test |

## D13 · Extracto, bloqueo y cierre de cuenta — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| D13-F | `ana` pide su extracto; se le bloquea y desbloquea por orden de autoridad | Extracto cuadra con el mayor | CU15Test, CU17Test |
| D13-P | Bloquear mientras hay un retiro en proceso; cerrar con plata retenida; ver el extracto ajeno | Bloqueo gana; no se cierra; 404 | CU16CierreConDeudaTest, CU13CU15CU16RolRealTest (rama); A1 |
| D13-L | Sin movimientos · desde = hasta · 5.000 movimientos · bloqueo parcial igual al saldo | Correcto y en menos de 2 s | CU15RechazosTest |

---

# P2 · Marketplace, proveedores, publicidad y links

## M1 · Comprar en la tienda — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| M1-F | `ana` compra un producto de 80,00 para retirar en A | 80,00 retenidos, no cobrados; compra en «Mis compras»; `dina` la ve y **recibe aviso** | CU139CompraRolRealTest (rama); T2. Aviso: sin prueba y sin código |
| M1-P | Núcleo caído al comprar; cerrar la app al confirmar; último en stock comprado por dos a la vez; el precio cambia entre ver y pagar | Una compra; uno solo se lo lleva; nunca se cobra el precio nuevo sin avisar | CU139ComprasAMediasTest, compra_en_duda_test (rama); T2 |
| M1-L | Saldo exacto · un centavo menos · stock 0 · precio 0,01 · negocio suspendido hace 1 s | Mensaje claro, saldo intacto | CU139CompraAAliadoTest |

## M2 · Entregar con código y cobrar — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| M2-F | `ana` muestra el código, `dina` lo confirma | `N` cobra una vez, con asiento; las dos partes lo ven | CU167EntregarConCodigoTest (rama); T2 |
| M2-P | `ciro`, de A, entrega una compra de B; probar 100 códigos; confirmar dos veces a la vez; núcleo caído al confirmar; pago rechazado para siempre | Rechazado; se bloquea; un pago; se paga solo al volver; **alguien del backoffice lo puede resolver** | CU167QuienConfirmaTest, CU139ComprasAMediasTest (rama). Lo último: sin código |
| M2-L | Código a los 9:59 y 10:01 min · día 7 a las 23:59 · con espacios o guiones | Vence bien; nada queda sin dueño | CodigoSecretoTest (rama) |

## M3 · Cancelar, vencer y reclamar — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| M3-F | `ana` cancela antes de la entrega | 80,00 vuelven, el stock también, una vez | CU139EntregaDeCompraTest; T2 |
| M3-P | Cancelar y entregar a la vez; el aviso de liberación llega dos veces; el negocio reclama y vence el día 7 | Gana uno. Con reclamo abierto la plata no se libera sola | reclamo_test (rama); T2 |
| M3-L | Reclamo a las 23:59 del día 7 · sin texto · con 2.000 letras | Regla única y dicha en pantalla | Sin prueba |

## M4 · Alta del proveedor (KYP) — daño 2
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| M4-F | Una persona carga datos y documentos, otra aprueba | Negocio activo, con rastro de quién hizo cada cosa | CU143CargarExpedienteTest (rama); T2 |
| M4-P | Quien cargó aprueba; dos editan a la vez; servicio de listas caído; **coincidencia en listas**; un tercero abre un documento ajeno | Rechazo; el segundo se entera; falla cerrado; el oficial la resuelve **desde una pantalla**; 404 | CU143ResolverExpedienteTest. La pantalla: sin código |
| M4-L | NIT repetido · beneficiarios que suman 100,01 % · 19,99 y 20 % · archivo de 0 bytes, en el tope y +1 byte · PDF que es un programa | Error junto a su campo; se conserva lo escrito | DocumentoDeSocioWebTest, TipoRealDeArchivoTest |

## M5 · Accesos y subusuarios — daño 2
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| M5-F | `dina` invita a `ciro` solo para entregar en A | Le llega el correo, entra, ve solo Ventas de A | CU145UsuariosDelSocioRolRealTest (rama); T2 |
| M5-P | `ciro` prueba por API billetera, usuarios, productos y otro negocio; se le quita el acceso con la sesión abierta; `ciro` se da permisos a sí mismo | 403 o 404 en todo; pierde el acceso en el próximo pedido | CU145PermisosDelUsuarioTest (rama) |
| M5-L | Invitación vencida · usada dos veces · mismo correo en dos negocios · tope de usuarios del paquete y +1 · quitar a la última administradora | Rechazo claro; nunca un negocio sin administradora | CU145EdicionDeAccesoTest (rama) |

## M6 · Billetera y retiro del negocio — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| M6-F | `dina` retira 50,00 a la cuenta del negocio | Pagado, con asiento | CU149RetiroDelSocioTest |
| M6-P | Dos administradoras retiran todo a la vez; cambiar la cuenta y retirar; representante dado de baja a mitad | Uno pasa; espera obligatoria; rechazo | CU149RetiroRechazosTest |
| M6-L | Saldo 0,00 · «Por liberar» con ventas sin entregar · 0,01 | «Por liberar» suma solo lo entregado | Sin prueba del cálculo |

## M7 · Paquetes de productos — daño 3
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| M7-F | Se habilita un paquete con 5 productos y 2 sucursales | `dina` publica dentro del tope | CU175PaquetesDeSocioTest (rama); T2 |
| M7-P | Bajar el paquete a 2 con 5 publicados; publicar a la vez en el último lugar | No se borra nada sin avisar; el tope vale | CU175PaquetesDeSocioTest (rama) |
| M7-L | Tope exacto y +1 · 0 · paquete sin chat | La app no ofrece «Escribir» si nadie puede contestar | Sin prueba. E7 declara que hoy sí lo ofrece |

## M8 · Chat con el proveedor — daño 2
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| M8-F | `ana` pregunta por un producto, `dina` contesta | Llega en vivo, con el producto citado, y avisa al teléfono | CU151IniciarConversacionTest, CU152EnviarMensajeTest; T2 |
| M8-P | Sin internet al enviar y volver; Kafka caído; leer el chat ajeno; bajar una foto ajena por su dirección | Se envía una vez; 404 | AislamientoDelChatTest, CU153SocketTest |
| M8-L | Mensaje vacío, de tope y +1 · emoji · foto en el tope · 1.000 mensajes | Sin 500; carga por páginas | CU152AdjuntoGrandePorHttpTest |

## M9 · Buscar, filtrar y guardar — daño 4
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| M9-F | Buscar «lampara», ordenar por cercanía, guardar | Encuentra «Lámpara»; el guardado aparece en Guardados | CU140CercaniaTest, CU169GuardadosTest (rama) |
| M9-P | Servicio caído; ubicación negada; cambiar filtro mientras carga | Mensaje con reintentar; nunca mezcla resultados | dominio_de_la_tienda_test |
| M9-L | 0, 1 y 5.000 productos · búsqueda con emoji, `%` y 500 letras · producto dado de baja y guardado | Vacío que orienta; sin repetidos | CursorDelCatalogoTest |

## M10 · Sucursales, fotos y productos — daño 3
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| M10-F | `dina` crea B con horario y sube 10 fotos | Se ven en la app con mapa y horario | CU168SucursalesTest, CU147FotosDelProductoTest (rama) |
| M10-P | Cerrar B con compras pendientes; subir una foto de otro negocio; almacén caído | No deja compras sin lugar de retiro; 404; se conserva lo escrito | CU147ProductosAjenosTest |
| M10-L | 11.ª foto · foto con ubicación en sus datos · horario que cruza medianoche · nombre de 200 letras | Rechazo; se borran los datos ocultos | ImagenSinMetadatosTest, HorarioDeAtencionTest (rama) |

## M11 · Crear publicidad y medir el consumo — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| M11-F | Alguien que no es de sistemas crea un anuncio con imagen, otra persona lo aprueba, `ana` lo ve en la app | Se muestra marcado como anuncio; impresiones y clics en pantalla | CU111Test, CU113Test. **La app y la pantalla: sin código** |
| M11-P | Mil clics del mismo teléfono; presupuesto que se agota con 10 a la vez; campaña en USD; factura generada dos veces | No se cobra de más; una factura; nunca se mezclan monedas | CU113IdempotenciaTest; #998, no aprobado |
| M11-L | Presupuesto 0,01 · último centavo · último día a las 23:59 · 0 impresiones | «Sin medición», no 0 %. El redondeo suma igual que el total | CU114Test |

## M12 · Enlaces cortos y QR — daño 2
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| M12-F | Crear, imprimir el QR, cambiar el destino | El mismo QR abre el destino nuevo; queda en el historial | CU185Test (rama) |
| M12-P | Destino a red interna, a `javascript:` o a otro acortador; quien propone aprueba; publicidad caída | Rechazo; 422; página que orienta | CU185RechazosTest, DestinoDeEnlaceTest (rama) |
| M12-L | Vence a medianoche · pausado · código inexistente · dirección de 2.048 letras y +1 | Los tres responden igual | EnlacesWebTest (rama) |

---

# P3 · Soporte, avisos, autenticador, operación y grupos

## O1 · Alta de una persona — daño 2
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| O1-F | Alta con correo, documento y 5 fotos; un operador aprueba | Cuenta activa con billetera; aviso | CU01Test, CU02RevisionTest; guion del ciclo |
| O1-P | Correo ya usado; dos altas a la vez con el mismo documento; almacén caído al subir; cerrar la app en la foto 3; el operador aprueba sin fotos | No revela si el correo existe; una cuenta; retoma donde quedó; rechazo | CU01CorreoDeCuentaAjenaTest, CU01CuentaYaExisteTest |
| O1-L | 17 años y 364 días · 18 justos · documento que vence hoy · nombre de 1 letra, con ñ y de 100 · foto en el tope | Rechazo en la app y en el servidor. Regla dicha en palabras | A1: **FAIL, falta validación en el servidor** |

## O2 · Ingreso y sesión — daño 2
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| O2-F | Entrar, salir, volver a entrar | Sesión nueva; la vieja no sirve | CU04Test; A1 |
| O2-P | Diez claves malas de un tercero, y entra la dueña desde su teléfono; usar el token cerrado para transferir; token alterado; refresco robado usado dos veces | Se frena al tercero sin dejar afuera a la dueña; 401; se cierra todo | CU04RenovacionTest, CU04SinEnumeracionTest; A1: **FAIL** |
| O2-L | Sesión que vence mientras se escribe un pago · 14:59 y 15:01 min sin uso · código al borde de 30 s | No se pierde lo escrito ni se paga doble | CU04InactividadTest |

## O3 · Recuperar el acceso de una persona — daño 2
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| O3-F | `ana` olvidó la clave y la cambia con su correo | Entra; las otras sesiones se cierran; aviso | **Sin código: no existe para una persona (P0, ejecutado por A1)**. CU09Test cubre operadores y el cambio con la clave actual |
| O3-P | Pedir para un correo que no existe; usar el código dos veces; cambiar la clave y retirar al instante | Misma respuesta; rechazo; espera obligatoria | CU09RechazosTest, CU04EnfriamientoDelFactorTest |
| O3-L | Código vencido por 1 s · 5 pedidos en un minuto · clave igual a la anterior | Límite claro | Sin confirmar |

## O4 · Primer ingreso al backoffice con autenticador — daño 2
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| O4-F | Llega la invitación, define clave, escanea el QR, guarda 10 códigos, entra | Entra con su rol y ve solo lo suyo | CU194SesionDeEnrolamientoTest, CU197InvitacionTest (rama) |
| O4-P | Abrir dos veces la invitación; usar el permiso de enrolar para otra cosa; Gmail caído; usar un código de respaldo para autorizar plata | Rechazo; se ve que no salió y se reenvía; rechazo | CU195CodigosDeRespaldoTest, CU197SiembraTest (rama) |
| O4-L | Invitación a las 71:59 y 72:01 h · último código de respaldo · sembrar dos veces 35 roles | No duplica; avisa que se terminan | CU197SiembraTest (rama) |

## O5 · Recuperar el autenticador de un operador — daño 2
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| O5-F | Pierde el teléfono; otra persona aprueba; activa el nuevo | Sesiones viejas cerradas; 24 h sin operaciones sensibles | CU196RecuperacionTest (rama) |
| O5-P | Se aprueba a sí mismo; el dueño real entra mientras está pendiente; pide clave y autenticador juntos | Rechazo; se cancela; 72 h entre los dos | CU196RecuperacionTest (rama) |
| O5-L | Queda una sola persona que aprueba | Se avisa antes de quedar sin salida | Sin prueba |

## O6 · Grupos: crear, invitar y entrar — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| O6-F | `ana` crea un grupo de 4, entran 3, inicia | Achica a 3, todos firman la versión nueva | CU69IniciarGrupoTest; guion del ciclo |
| O6-P | Dos toman el último cupo; retirarse con el grupo iniciado; ver un grupo ajeno; iniciar dos veces | Uno entra; regla dicha; 404; un inicio | CU68AdmisionConcurrenteTest, CU69IniciarGrupoConcurrenciaTest |
| O6-L | 2, 3 y máximo de cupos · cuota mínima y máxima · nombre con emoji · fecha de hoy y de ayer · 74 y 75 % | Rechazo claro | CU20LimiteDelPilotoTest |

## O7 · Sorteo — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| O7-F | Pagada la primera cuota, se sortea | Orden publicado, verificable, con sello de transparencia | CU63Test; guion del ciclo. **Sello: roto en `dev` (condición 18)** |
| O7-P | Sortear dos veces a la vez; transparencia caída; la organizadora pide otro sorteo | Un orden; queda pendiente y se sella solo; rechazo | DesempateSorteadoTest |
| O7-L | 3 personas · antes de la cuota · empate total | Reproducible con los mismos datos | EntropiaDeParticipantesTest |

## O8 · Tickets de soporte — daño 2
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| O8-F | `ana` pide ayuda desde un movimiento; un operador contesta y resuelve | En vivo, con el movimiento a la vista, y aviso al teléfono | CU160PedirAyudaTest, CU161AtenderTest (rama); T2 |
| O8-P | Dos operadores lo toman; la nota interna; leer el ticket ajeno; adjuntar la operación de otra persona; cortar el vivo | Uno gana; nunca la ve; 404; se marca; se pone al día | AtencionPermisoWebTest, avisos_de_soporte_test (rama); T2 |
| O8-L | Vence en feriado y a las 18:00 · texto vacío y larguísimo · 0 y 5.000 en la bandeja · reabrir cerrado | Plazo en horario de atención | HorarioDeAtencionTest, CU161PlazosTest (rama) |

## O9 · Reclamo formal — daño 2
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| O9-F | `ana` reclama y ve número, plazo y respuesta | Aparece en Operación › Reclamos y en «Mis reclamos» | mis_reclamos_test (rama) |
| O9-P | Doble envío; cumplimiento caído; ver el ajeno | Un número; se conserva lo escrito; 404 | reclamo_test (rama) |
| O9-L | Monto sin moneda · 0,00 · plazo que cruza fin de año | Error junto a su campo | reclamo_test (rama) |

## O10 · Avisos por hechos de la cuenta — daño 1
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| O10-F | Retiro, recarga, transferencia recibida, venta, entrega, cambio de clave | Un aviso por hecho; al tocarlo abre su pantalla; sin montos con pantalla bloqueada | PushPorHechoRolRealResilienciaTest (rama). **Retiro, recarga, transferencia y venta: sin código** |
| O10-P | Evento repetido; notificaciones apagado una hora; teléfono de dos cuentas; proveedor caído | Uno solo; llega después; solo a la cuenta activa; otro canal | CU80CadenaDeRespaldoD16Test, CU80ColaMuertaKafkaTest |
| O10-L | 07:59 y 08:00 de La Paz · nombre larguísimo · 0 y 1.000 en la bandeja | Seguridad no espera el horario | VentanaDeEnvioTest (rama) |

## O11 · Campañas al teléfono — daño 2
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| O11-F | Alguien de publicidad crea, prueba, pide aprobación; otra persona aprueba; se mide | Sale solo a quien aceptó | CU180CampanaPushTest, CU182MedirCampanaPushTest (rama) |
| O11-P | Quien creó aprueba; retirar el permiso con el envío en curso; cortar a mitad; dos réplicas | Rechazo; no le llega; una por persona | CU181EnviarCampanaPushTest (rama) |
| O11-L | 19:59, 20:00 y 09:00 · 2.º y 3.er aviso en 7 días · público de 0 personas · título de tope y +1 | Se respeta en hora de La Paz | CU181PermisoTest (rama) |

## O12 · Proveedores externos — daño 3
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| O12-F | Ver salud, demora y costo; pedir apagar uno; otra persona aprueba | Cambia y queda el rastro | CU83CambioDeProveedorTest (rama) |
| O12-P | Aprobar lo propio; apagar el único que manda códigos; reusar la confirmación; dos cambios a la vez | Rechazo; advierte que nadie podrá entrar; un cambio | CU83RegistroDeCambiosTest (rama) |
| O12-L | Sin mediciones · uno que falla el 100 % · prioridad repetida | «Sin medición», no 0 | MedicionDeProveedoresTest (rama) |

## O13 · Errores, pendientes y tableros — daño 3
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| O13-F | Provocar un error en la app; verlo agrupado, resolverlo; abrir el tablero | Se llega desde el menú; Grafana abre con clave | CU189Test, CU190Test (rama). **Menú y acceso: faltan** |
| O13-P | Un emisor manda 1.000 errores; error con un nombre y una cuenta adentro; apagar un servicio; mensaje en cola muerta | No tapa a los demás; nada personal guardado; suena la alarma; se puede reprocesar | ErrorDeClienteTest (rama). **Reproceso: sin código** |
| O13-L | 0 errores · uno que vuelve tras resolverse · 90 y 91 días | «Reapareció»; se borra el detalle | CU190Test (rama) |

## O14 · Velocidad y falta de conexión — daño 3
| ID | Pasos y datos | Resultado esperado | Prueba |
|---|---|---|---|
| O14-F | Abrir Inicio con 6 grupos; segunda visita a cada web | Inicio en menos de 1 s con red de 150 ms; la segunda visita no vuelve a bajar el código | latencia_de_inicio_test (rama) |
| O14-P | Sin internet en cada pantalla con plata; servicio lento de 30 s; desplegar con la pestaña abierta | Dice qué pasa, conserva lo escrito y no ofrece pagar | conexion_test |
| O14-L | 200 transferencias a la vez · primer pedido después de una hora quieto · red 3G | Se mide y se anota; ninguna queda sin respuesta | Medición previa: 3,7 a 20,6 s |

---

## Por dónde empezar

Las celdas de mayor daño que hoy no tienen prueba, no tienen código o ya fallaron:
0. O3-F: recuperar la clave de una persona. **Sin código, P0.** O1-L y O2-P: **ya fallaron**.
1. D3-F, D4-F y M1-F: aviso de que la plata se movió. **Sin código.**
2. M2-P: resolver un pago rechazado al negocio. **Sin código.**
3. D5-F: confirmar la cuota pagada con saldo. **Sin código.**
4. D5-P: los dos interruptores apagados en TEST.
5. D7-P: entrega sin asiento cuando el consumo está apagado, sin nada que lo avise.
6. D3-P: núcleo muerto con un retiro en proceso, con los servicios juntos.
7. D2-P: cortar la red después de pagar, en un teléfono.
8. M4-P: coincidencia en listas. **Sin pantalla.**
9. M6-L: «Por liberar» suma ventas sin entregar.
10. O10-P: dos cuentas en el mismo teléfono.

---

# Bloque de la segunda tanda (E13–E16) y flujos agregados en vivo

Se suman a la pasada final. Los flujos en vivo (G-*) ya los ejecutó A1 contra `dev`; los de la segunda tanda (ST-*) se ejecutan cuando sus ramas entren.

## G1 · Recuperar el acceso de una persona — daño 3 (ejecutado por A1; dueña E17)
| ID | Pasos | Resultado esperado | Estado |
|---|---|---|---|
| G1-F | Persona que olvidó la clave pide recuperarla desde la app | Recupera y entra | A confirmar la corrección (control pendiente, E17) |
| G1-P | Pedir para un correo inexistente; dos pedidos seguidos | Misma respuesta neutra, sin revelar cuentas | OK: respuesta neutra |
| G1-L | Correo con mayúsculas y espacios | Normaliza y responde igual | Sin cubrir |

## G2 · Datos del alta en el servidor — daño 2 (ejecutado por A1; dueña E17)
| ID | Pasos | Resultado esperado | Estado |
|---|---|---|---|
| G2-F | Alta de una persona adulta con datos válidos | Cuenta activa | CU01Test; A1 |
| G2-P | Alta por la API con fecha o nombre fuera de rango | Validación en el servidor | Control pendiente (E17) |
| G2-L | 18 justos vs. 17 y 364 días; nombre de 60 vs. 61; clave de 7 | Límite dicho en palabras | A1: largo y clave sí se validan; la fecha, pendiente |

## G3 · Freno de ingreso — daño 3 (ejecutado por A1; dueña E17)
| ID | Pasos | Resultado esperado | Estado |
|---|---|---|---|
| G3-F | La persona se equivoca y vuelve a entrar | Entra con su clave | A1 |
| G3-P | Intentos fallidos repetidos contra una cuenta | Frenar el abuso sin bloquear a la titular legítima | Control pendiente (E17) |
| G3-L | 4.º y 5.º intento; minuto 29 y 31 del bloqueo | Límite y liberación claros | A1: los umbrales existen |

## G6 · Impago y la promesa del fondo de garantía — daño 2 (ejecutado por A1; dueñas E6 y landing)
El fondo de garantía (Modelo A) está **apagado**: `AporteAlFondoDelModeloA` es `@ConditionalOnProperty(aportaya.modelo-a.habilitado=true)` y el compose trae `MODELO_A_HABILITADO:-false`. Nadie nutre el fondo.
Ejecutado (grupo de 3, le toca a «beto» el turno 1; pagan 2, el tercero no): el período 1 queda ABIERTO con 2 PAGADO / 1 PENDIENTE; **no** se emite `aportes.periodo_recaudado`; entregas **no crea ninguna entrega**; el turno 1 sigue PROGRAMADO; «beto» (beneficiario) queda con saldo 0,00: **no cobra**. No se entrega menos ni se adelanta; la empresa no pone plata; el fondo no cubre (está apagado). Ningún aviso le dice al beneficiario que su entrega espera por un impago; sí salen avisos de cuota (varios SUPRIMIDA por el correo sin canal verificado).
| ID | Pasos | Resultado esperado | Estado |
|---|---|---|---|
| G6-F | Grupo de 3, todos pagan, le toca a uno | Cobra el período completo | OK (ciclo verde) |
| G6-P | Uno no paga y llega la fecha de entrega | La entrega espera; el beneficiario sabe por qué y cuándo; el moroso entra en mora | A1: la entrega no se crea y el beneficiario no cobra (correcto que espere), **pero nada le avisa por qué**; el fondo no cubre porque está apagado |
| G6-L | Texto público sobre el fondo | Solo promete lo que hoy es verdad | **La landing afirma cobertura activa que hoy no existe** (ver abajo); el tour de la app es honesto |

### Escalera de mora a 30+ días, EJECUTADA con el fondo apagado (A1)
Grupo de 3, una cuota impaga, calendario del período corrido 40 días atrás, `aportes` recreado con el cron de mora cada minuto.
- La cuota pasó **PENDIENTE → EN_MORA** (cron de mora corrió).
- Se emitió `aportes.cuota_en_mora`; garantía lo consumió (`evento_consumido garantia.cuotas-en-mora=1`) y **abrió el expediente**: `garantia.registro_incumplimiento` del grupo = 1 fila, estado **NOTIFICADO**. **El expediente NO depende del fondo** (`expediente-automatico.habilitado=true`); corre con el Modelo A apagado.
- **Descargo:** el participante lo presenta por `POST /incumplimientos/{id}/descargo` (CU-25); el operador lo resuelve en `cumplimiento/descargos/pantalla-de-descargo.ts`. Estado NOTIFICADO = plazo de descargo abierto. **La app NO tiene pantalla para que el moroso presente su descargo** (confirmado): solo existe la ruta del servidor y la pantalla del operador en el backoffice.
- **Firmeza y restricción (CU-27):** se calculan al vencer el plazo de descargo (`Firmeza.de`: FIRME cuando `ahora > limiteDeDescargo`). No alcanzadas en runtime porque no se puede adelantar el reloj del servicio; por diseño quedarían FIRME → restricción. La app muestra la restricción al moroso (`estado_de_mora.dart`, `restriccionVigenteProvider`, `AvisoDeRestriccion`) cuando exista.
- **Recargo: SÍ se aplica** (corrección: mi primer hallazgo era falso). No se escribe en `monto_recargo` de la cuota (eso queda 0), sino como **otra obligación tipo `RECARGO_MORA`** con `obligacion_origen_id` = la cuota, monto 2,00 (2% de 100), PENDIENTE, porque `fecha_fin_gracia` (2026-12-02) ya pasó. El log de aportes confirma «1 recargo(s) por mora». Funciona con el fondo apagado.

### Impago permanente, EJECUTADO contra `dev` (A1): la salida no existe hoy
Grupo de 3, período 1 con 2 pagadas y 1 impaga, sin entregar. Saldos de las 3 personas 0,00/0,00; 2 asientos de PAGO cuadrados (100=100); grupo CONFORMADO; 0 descuadrados.
- **Disolución CU-67 por la organizadora (ana):** 403 AP-SEG-01. Quien crea el grupo es solo `PARTICIPANTE`; `GRUPO_ADMINISTRAR` lo tiene el rol de sistema ORGANIZADOR, no ella.
- **Disolución con un operador que SÍ tiene `GRUPO_ADMINISTRAR`:** 404 AP-CU67-05. `garantia.fondo_garantia` del grupo = 0 filas: el fondo del grupo **nunca se creó** (nace por `IngresoAlFondo` ← `ConsumidorDeAportesAplicados`, del Modelo A, apagado). Sin ese registro, garantía no conoce el grupo y la disolución —y el reemplazo, que vive en garantía— responden 404.
- Antes = después: nada cambió. La disolución **no arranca**.
Conclusión: con el fondo apagado (estado de dev/TEST), **no alcanza con hacer pantallas**: el servidor rechaza reemplazo y disolución (404) porque garantía no tiene registro del grupo. Hay que decidir a nivel arquitectura (encender el fondo, o que garantía registre el grupo sin depender del Modelo A). No ejecutado en runtime: la mora a 30 días y el expediente/firmeza/restricción (corren por `@Scheduled` sin cron acelerado ni endpoint en este stack); ejecutado después: el expediente automático y el **recargo de aportes SÍ corren** con el fondo apagado (el recargo nace como obligación `RECARGO_MORA`); solo la **cobertura del fondo** depende del Modelo A (apagada).

### Impago permanente: ¿el grupo queda trabado? (lectura, A1)
Sí, en la práctica. Plazos: `dias_gracia=3`, `mora_grave=15`, `incumplimiento=30` (`sql/60_semillas/02-politicas.sql:20`). El expediente por mora corre (`ExpedientePorCuotaEnMora.java:19`, compose `:496` en true) → firmeza → restricción (CU-27). Pero: no hay entrega parcial (`CU22EntregarPozoCompleto.java`); cobertura y recargo están apagados con el fondo (`CoberturaAutomatica.java:37`, `RecargoPorMoraAutomatico.java:29`, `MODELO_A_HABILITADO:-false`); el reemplazo (CU-66) y la disolución (CU-67) existen como endpoints pero **sin pantalla** en app ni backoffice (el **descargo del expediente SÍ** tiene pantalla: `cumplimiento/descargos/pantalla-de-descargo.ts`); la disolución por votación del grupo existe en el servidor (`proponerAcuerdo`/`votarAcuerdo` → garantía `ConsumidorDeAcuerdosKafka`), pero la app solo vota **traspasos de cupo**, no disolución; y el fin del ciclo está roto (G5). Salida hoy: solo que el moroso pague, o llamar los endpoints a mano. Dueñas: E6 (reemplazo/disolución operables) y E11 (cierre).

### Promesas del fondo, con ruta y si hoy es verdad
| Dónde | Texto | ¿Verdad hoy? |
|---|---|---|
| App, tour 4 (`apps/movil/lib/pantallas/identidad/textos.dart`, `tour4Texto`) | «Si el fondo del grupo alcanza, cubre la cuota y la deuda pasa a deberse al fondo; si no, la entrega espera. La empresa no pone plata.» | **Sí** (honesto: no garantiza cobertura; con el fondo apagado siempre «espera») |
| App, portada (`garantias_de_portada.dart`/`textos.dart`) | «Plata en custodia · Todo queda registrado · Tu turno a la vista» | Sí (no promete fondo) |
| Landing `landing/index.html:389` «Fondo del grupo» | «Cada integrante aporta un poco extra a un fondo del propio grupo… Si alguien no paga, el fondo cubre su cuota y esa persona queda debiéndole al fondo.» | **No**: el aporte al fondo está apagado; el fondo no se nutre ni cubre |
| Landing `landing/index.html:123` y ejemplo `:445` | sección «Fondo de garantía»; «el fondo de garantía cubrió el que faltó» | **No** (presentado como función activa; es un ejemplo) |
| Avisos sembrados `COBERTURA_APLICADA` (IN_APP/PUSH/CORREO/WA) | «El fondo de garantía cubrió tu aporte» | Nunca se disparan (fondo apagado) |

## G5 · Fin del ciclo del grupo — daño 1 (ejecutado por A1; dueñas E11 y E6)
Confirmado en `dev`: la cadena de cierre está cortada. Tras entregar el fondo del primer turno, el turno sigue PROGRAMADO (no COBRADO), el período sigue ABIERTO (no LIQUIDADO/CERRADO), el grupo sigue CONFORMADO (no FINALIZADO) y el evento `grupos.ciclo_cerrado` no se emite nunca (0 en la base). Causa (leída): nadie escribe turno COBRADO ni cierra un período; grupos no consume el evento de entrega; `CierreDelCicloDiaria` cierra solo grupos cuyo último período ya esté CERRADO, y ninguno lo está. Garantía espera `grupos.ciclo_cerrado`, que no llega.
| ID | Pasos | Resultado esperado | Estado |
|---|---|---|---|
| G5-F | Grupo de 3; pagar y entregar los 3 turnos hasta el último período | Cada turno COBRADO, cada período LIQUIDADO, grupo FINALIZADO; el fondo de garantía se cierra y devuelve; reputación y etapas de cierre recalculadas; avisos de cierre; las 3 personas quedan libres para otro grupo | **FAIL (A1): nada de esto ocurre.** Turno 1 entregado pero PROGRAMADO; período 1 ABIERTO; grupo CONFORMADO; `ciclo_cerrado`=0 |
| G5-P | Último período con una cuota impaga y el fondo cubriéndola; cierre con una entrega en curso; `CierreDelCicloDiaria` corre dos veces | Cierra una sola vez, con el fondo saldado; no cierra con plata en vuelo | No se llega: el ciclo no cierra ni en el camino feliz |
| G5-L | Grupo de período único; grupo perfecto (nadie en mora); grupo con el fondo en cero | Cierra igual, con sus asientos y su devolución | No se llega |

## G4 · Reembolso de un aporte — daño 1
| ID | Pasos | Resultado esperado | Prueba |
|---|---|---|---|
| G4-F | Operador reversa un aporte cobrado; se reembolsa | Contra-asiento, saldo devuelto, aviso | CU14RevertirAporte, CU19ReembolsarPago; A1: reversa del ciclo PASS |
| G4-P | Reembolsar dos veces; reembolsar uno ya reembolsado; reversa con el dependido caído | Un solo reembolso; rechazo claro | CU14ReversaDeAporteTest |
| G4-L | Reembolso de 0,01; de una cuota con mora; período cerrado | No se pierde el centavo | CU14ReversaConReembolsoSolicitadoTest |

## ST1 · RBAC raíz y segregación de funciones — daño 2
| ID | Pasos | Resultado esperado | Prueba |
|---|---|---|---|
| ST1-F | Un usuario raíz opera dentro de su rol; otro de risk, en el suyo | Cada uno ve y hace solo lo suyo | CU08ParesIncompatiblesTest (rama E13) |
| ST1-P | Asignar dos roles incompatibles a la vez; un raíz intenta una acción de otro dominio; dato sensible sin justificación | Rechazo; el acceso al dato queda en bitácora | pendiente E13 |
| ST1-L | Quitar el último raíz; rol sin permisos; 0 y todos los permisos | Nunca queda el sistema sin administrador | pendiente E13 |

## ST2 · Correos obligatorios a superusuarios — daño 2
| ID | Pasos | Resultado esperado | Prueba |
|---|---|---|---|
| ST2-F | Un hecho sensible dispara correo a cada superusuario | Llega a todos | **hoy FALLA: notificaciones suprime el correo sin canal verificado** (E12, leído) |
| ST2-P | Correo del proveedor caído; dos hechos iguales; superusuario sin correo verificado | Reintenta; no duplica; queda registrado que no salió | pendiente E13/E12 |
| ST2-L | 0, 1 y muchos superusuarios; correo larguísimo | Sin pérdida silenciosa | pendiente |

## ST3 · Asiento automático y extracto descargable — daño 1
| ID | Pasos | Resultado esperado | Prueba |
|---|---|---|---|
| ST3-F | Cada hecho de dinero deja su asiento; la persona descarga su extracto como archivo | Asiento por hecho; archivo que cuadra con el mayor | pendiente E15. Hoy: recarga y entrega sí; transferencia y publicidad no; extracto solo en pantalla |
| ST3-P | Hecho sin cuenta en el plan; descarga con el servicio caído; dos descargas a la vez | No se inventa cuenta; el archivo no miente | pendiente E15 |
| ST3-L | Extracto de 0, 1 y miles de movimientos; mes sin movimientos; importe con `=` al inicio en el CSV | Pagina y no ejecuta fórmulas | pendiente E15 |

## ST4 · ERP comercial — daño 1
| ID | Pasos | Resultado esperado | Prueba |
|---|---|---|---|
| ST4-F | Un usuario de finanzas abre un período, carga una compra y cobra una cuenta | Queda con su asiento | CU100–106 (dev); UI comercial pendiente E14 |
| ST4-P | Cobrar dos veces el mismo documento; período cerrado; rol sin permiso | Un cobro; 403 | pendiente E14 |
| ST4-L | Monto 0; moneda extranjera; redondeo | Residuo asignado | pendiente E14 |

## ST5 · Motor de tableros — daño 3
| ID | Pasos | Resultado esperado | Prueba |
|---|---|---|---|
| ST5-F | Un usuario no técnico abre un tablero y ve sus números | Carga con datos reales, sin túnel | pendiente E16. Hoy Grafana solo por túnel |
| ST5-P | Tablero sin datos; fuente caída; permiso insuficiente | «Sin medición»; 403 | pendiente E16 |
| ST5-L | Rango de fechas vacío; miles de puntos; medianoche y fin de mes | Sin romper ni mentir | pendiente E16 |

---

# Superficie de contratos entre servicios (de T1, `3dd4a8694`)

Lista de trabajo, **no inventario cerrado** (T1): llamadas HTTP y eventos entre servicios sin pacto consumer-driven. Hoy la ruta existe en el dueño y los campos de primer nivel coinciden; falta la prueba que avise cuando se rompan. Cada dueña escribe el pacto de lo que consume. Ordenado por daño:

1. **Mueven dinero** (arriba de todo): **nucleo → tarifas** (cotización y aceptación de comisión) y la mitad de nucleo del evento **nucleo → aportes `transaccion_reversada`** siguen sin pacto. La compra **publicidad → nucleo** (retener, marcar entrega, pagar, liberar, cuenta del negocio) **sí tiene pacto en ramas** (corrección de T1): `contratos/pactos/publicidad-nucleo-financiero.json`, consumidor en #977 (`BilleteraPorHttpPactoContratoTest`), productor en E1 `-h6` (`BaseDePactoDeCompra`); falta que entren a `dev` y correr sus pruebas.
2. **Deciden si sale o a quién**: entregas → kyc/identidad (titularidad, medida vigente); garantia → aportes (recaudo); nucleo → publicidad (representante, perfil, expediente del socio); nucleo → grupos (resolver-alias); publicidad → nucleo (cuenta bancaria del socio).
3. **Límites, control y cierre**: cumplimiento → nucleo (consumo de límites); erp → nucleo (saldos del libro, cuentas contables); garantia/organizador → cumplimiento (efecto de reclamos); nucleo → aportes/grupos (cierre de billetera).
4. **Crear grupo o entrar**: grupos → tarifas (vigentes, ya en prueba por T1); aportes → grupos (admisibilidad); grupos → aportes/garantia/cumplimiento/transparencia/identidad/notificaciones.
5. **Accesos y vista**: publicidad → identidad (invitar/revocar socio); transparencia → identidad/grupos; conversaciones → publicidad; identidad → kyc; kyc → identidad.

Pactos sin prueba del dueño ni comparación con su contrato (puede romperse en silencio): nucleo → notificaciones (aporte aplicado/no aplicado, saldo); notificaciones → aportes/entregas/grupos; identidad → entregas (step-up de cuenta destino); `identidad-kyc-documento-disponibilidad` y `cumplimiento-publicidad-cribado-resuelto` (sin prueba en ningún lado).
