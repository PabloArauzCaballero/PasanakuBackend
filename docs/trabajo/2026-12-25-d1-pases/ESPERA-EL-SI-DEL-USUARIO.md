# Espera el sí del usuario

Trabajo obligatorio para TEST que ya está escrito, pero vive solo en la máquina de cada sesión. No se subió porque espera el permiso del usuario, **que se da en el chat de cada una**. Sin subir, no lo puede revisar nadie más, y se pierde si esa máquina se apaga.

Todas bloquean TEST salvo la 225 y la 249. Entran en la última unión si se suben antes de que E15 la cierre; si no, en la corrida chica (orquestadora).

Las puntas son las que dijo cada dueña por mensaje: **no las pude ver**, porque no están en GitHub. «Une limpio» se prueba contra #1189 (la 8+9, hoy en c801b368c; las respuestas de abajo son contra f3214a853) hasta que esté armada la última unión, y lo prueba la dueña.

| Orden | Chat | Condiciones | Punta local | Rama destino | Une limpio | Qué falta además del sí |
|---|---|---|---|---|---|---|
| 1 | E2 | 181, 205 | 7472fa57b | `-h4` | Sin respuesta | Visto de R1; E8 la repite con servicios reales |
| 2 | E2 | 65, 208 | adcabfbd0 | `-h7` | Sin respuesta | Visto de R1; E8 la repite con servicios reales |
| 3 | E2 | 202 (dinero en la app) | 51a91b5e6 | por confirmar | Sin respuesta | Pagar la cuota, mirar 412 y 768, regenerar imágenes de referencia |
| 4 | E2 | 245 | sin commit | por confirmar | Sin respuesta | Terminarla |
| 5 | E2 | 225 (pantalla; no frena) | 0d7ca0e32 | por confirmar | Sin respuesta | El servidor de E11 (7bf800bba), con el visto de R7 |
| 6 | E7 | 216, 218, 116, billetera por sucursal y falso conflicto de versión | c2667a8c3, **provisoria**: corren sus suites. Reemplaza a 6294740e5 y a dc742fa6e | `claude/e7-tren-alta-20261225` | **No**: 24 archivos, ninguno en Java ni en pantallas. Se hacen a mano los dos contratos, `prueba_humo.sql`, `TEST.md`, `capturas.e2e.ts`, el cliente Dart de publicidad y el JSON de roles; el resto se regenera | Terminar las suites; vistos de R4, R2 y R6. Cambia el esquema |
| 7 | E7 | 120 y 277 | 737e695df (el código es el de dc28cc37d; suma pasos al recorrido) | `claude/e7-miembros-chat-20261225` | **No**: 5 archivos, todos generados o cifras | Vistos de R4 y R3. E7 probó ver los chats, no ver los ajenos y quitar a alguien; para la 277, E3 prueba contestar desde el negocio, que el mensaje llegue a la app de quien compra, y que un negocio ajeno no pueda leer ni contestar |
| 8 | E7 | Selector cortado en el alta de negocios (202) | cab7df5be | `claude/e7-selector-alta-20261225` | **Sí** | Visto de R2 |
| 9 | E8, con V1 | 63, 215, 224 | 045ff96ec | `-h5` | Sin respuesta | Visto de R2 |
| 10 | E9 | 111, 127 | c82a92772 | `claude/e9-motor-links-20261225-fotos` | **Sí**, solo el texto; E9 corre las pruebas de los seis módulos sobre esa unión | Esas pruebas y el visto de R3 |
| 11 | E10 | 202 (webs) y 249 (no frena) | 847e26ce4, contiene todo lo suyo | rama propia (`local/e10-visual-webs`) | **No**: 3 archivos, también contra c801b368c: `preparar.ts` y `vista-de-ventas.ts` del portal, y `singular.ts` de `packages/ui`. Resueltos en 1b30a9b55, que es c801b368c más 847e26ce4. La 249 sola, por si va antes: 7bce0114d, sin probar así de separada | La suite de pantallas del backoffice sobre la unión, que está corriendo; visto de R6 |

E10 tiene otras cuatro ramas con el mismo permiso pendiente. **Ninguna tiene número de condición; falta que F1 confirme que no van a TEST.** No se traen al día hasta que F1 les dé turno.

| Rama local | Punta | Qué hace |
|---|---|---|
| `e10-archivos` (encima de E9) | f628ce9be | Si el almacén de fotos no responde, corta a los 10 segundos y no a los 5 minutos. E10 dice que es la que más miraría para TEST |
| `e10-saldo` | ea5b2e52d | El saldo se calcula más rápido. **Puede pisarse con la 228** (#1192, de E1), que busca lo mismo |
| `e10-politicas` | 566a05188 | Políticas de fila más rápidas; revisan R4 y R3 |
| `e10-sello-final` | be0d109da | Complemento del sello de transparencia; va después de #995 y #1048 |

## El día del sí

1. Cada sesión sube su rama, con `[skip ci]`, y avisa la punta a F1 y a D1.
2. D1 comprueba que cada punta sea la de esta tabla y que una sin conflictos, en este orden.
3. Las revisoras miran esa punta exacta.
4. F1 o E15 las junta en una sola unión, y D1 repite la comparación de ramas antes del CI.

**E7 ya tiene sus tres ramas en un solo commit, cf68aacf8**, sobre c801b368c, la punta de #1189, con los conflictos resueltos. Todavía no compiló ni pasó pruebas. Se sube con el sí; antes no se comparte por otro camino (orquestadora).

Sin las filas 1 y 2, «piezas del segundo factor» da FALTA y el pase no puede empezar.
