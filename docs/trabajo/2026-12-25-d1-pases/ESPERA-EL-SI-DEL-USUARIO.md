# Espera el sí del usuario

Trabajo obligatorio para TEST que ya está escrito, pero vive solo en la máquina de cada sesión. No se subió porque espera el permiso del usuario, **que se da en el chat de cada una**. Sin subir, no lo puede revisar nadie más, y se pierde si esa máquina se apaga.

Todas bloquean TEST salvo la 225. Entran en la última unión si se suben antes de que E15 la cierre; si no, en la corrida chica (orquestadora).

Las puntas son las que dijo cada dueña por mensaje: **no las pude ver**, porque no están en GitHub. «Une limpio» se prueba contra #1189 (la 8+9, hoy en c801b368c; las respuestas de abajo son contra f3214a853) hasta que esté armada la última unión, y lo prueba la dueña.

| Orden | Chat | Condiciones | Punta local | Rama destino | Une limpio | Qué falta además del sí |
|---|---|---|---|---|---|---|
| 1 | E2 | 181, 205, 65, 208, 245, 284, y la parte de la app de la 286 | 151e59329. Reemplaza a 297befa68 | `ensayo-corrida8y9`; la rama la dice F1 | **Sí**, armada sobre f4ba6eaa7 de E17. Así unida compila y pasa la suite de la app: 2689 pruebas y 512 imágenes, sin fallas, según E2 | Vistos de R1 y R4, y la prueba por pantalla con servicios reales (E4 y E8) |
| 2 | E2 | 202 (dinero en la app) | 47b098320. Reemplaza a 51a91b5e6 | `claude/e2-visual-limpia` | **Sí**, pero no compila hasta que esté la rama visual nueva; ahí E2 la rearma | Rearmarla |
| 3 | E2 | 225 (pantalla; no frena) | 0d7ca0e32 | `claude/e2-grupo-en-curso` | **No**: 3 archivos | El servidor de E11 (7bf800bba), con el visto de R7 |
| 4 | E7 | 216, 218, 116, billetera por sucursal y falso conflicto de versión | fdc8a8828, final | `claude/e7-tren-alta-20261225` | **No**: 24 archivos, ninguno en Java ni en pantallas. Se hacen a mano los dos contratos, `prueba_humo.sql`, `TEST.md`, `capturas.e2e.ts`, el cliente Dart de publicidad y el JSON de roles; el resto se regenera | Vistos de R4, R2 y R6. Cambia el esquema |
| 5 | E7 | 120 y 277 | 340c17f53, final | `claude/e7-miembros-chat-20261225` | **No**: 5 archivos, todos generados o cifras | Vistos de R4 y R3. E7 probó ver los chats, no ver los ajenos y quitar a alguien; para la 277, E3 prueba contestar desde el negocio, que el mensaje llegue a la app de quien compra, y que un negocio ajeno no pueda leer ni contestar |
| 6 | E7 | Selector cortado en el alta de negocios (202) | cab7df5be | `claude/e7-selector-alta-20261225` | **Sí** | Visto de R2 |
| 7 | E8, con V1 | 63, 215, 224 | 0bf4680fc, unida con c801b368c. Reemplaza a 045ff96ec. Si fuera sin la 8+9, 7a247dbb5 | `-h5` | **Sí**: los 12 conflictos ya están resueltos en 0bf4680fc | Visto de R2. Suma una fila a la semilla 15; ninguna tabla ni columna |
| 8 | E9 | 111, 127 | 3d6f758c5 (c82a92772 sobre f3214a853, más un ajuste) | `claude/e9-motor-links-20261225-fotos` | **Sí, con el ajuste.** Sin él, el texto une pero no compila: los adjuntos de Soporte usan la forma anterior. Pruebas de servidor sin fallas, según E9; sobre c801b368c, sin probar | Visto de R3 |
| 9 | E10 | 202 (webs), con la 249 adentro | 847e26ce4, contiene todo lo suyo | rama propia (`local/e10-visual-webs`) | **No**: 3 archivos, también contra c801b368c: `preparar.ts` y `vista-de-ventas.ts` del portal, y `singular.ts` de `packages/ui`. Resueltos en 1b30a9b55, que es c801b368c más 847e26ce4. La 249 sola, por si va antes: 7bce0114d, sin probar así de separada | Visto de R6. La suite de pantallas ya pasó: 879 del backoffice y 86 del portal, según E10 |

E10 tiene otras cuatro ramas con el mismo permiso pendiente. **Ninguna va a TEST** (F1), y `e10-archivos` es la 283, de producción. No se traen al día hasta que F1 les dé turno.

| Rama local | Punta | Qué hace |
|---|---|---|
| `e10-archivos` (encima de E9) | f628ce9be | Si el almacén de fotos no responde, corta a los 10 segundos y no a los 5 minutos. E10 dice que es la que más miraría para TEST |
| `e10-saldo` | ea5b2e52d | El saldo se calcula más rápido. **No va:** la cubre la 228 (#1192, de E1) |
| `e10-politicas` | 566a05188 | Políticas de fila más rápidas; revisan R4 y R3 |
| `e10-sello-final` | be0d109da | Complemento del sello de transparencia; va después de #995 y #1048 |

**La fila 1 ya frena el orden:** la cuota con código no puede entrar sin la app de E2, así que tiene su propia corrida, después de la chica (F1, 26/12).

## El día del sí

1. Cada sesión sube su rama, con `[skip ci]`, y avisa la punta a F1 y a D1.
2. D1 comprueba que cada punta sea la de esta tabla y que una sin conflictos, en este orden.
3. Las revisoras miran esa punta exacta.
4. F1 o E15 las junta en una sola unión, y D1 repite la comparación de ramas antes del CI.

**E7 tiene sus tres ramas en un solo commit, 2feae1760** (reemplaza a 6d8f94607; le quita a `COMPLIANCE_MANAGER` un permiso, hasta que el usuario decida), sobre c801b368c. Suites, pantallas y servicios reales en verde, según E7: el recorrido de los chats da 46 de 46, y un negocio ajeno no puede leer, contestar ni abrir archivos. Se sube con el sí; antes no se comparte por otro camino (orquestadora).

Sin la fila 1, «piezas del segundo factor» da FALTA y el pase no puede empezar.
