# Espera el sí del usuario

Trabajo obligatorio para TEST que ya está escrito, pero vive solo en la máquina de cada sesión. No se subió porque espera el permiso del usuario, **que se da en el chat de cada una**. Sin subir, no lo puede revisar nadie más, y se pierde si esa máquina se apaga.

Todas bloquean TEST salvo la 225 y la 249. Entran en la última unión si se suben antes de que E15 la cierre; si no, en la corrida chica (orquestadora).

Las puntas son las que dijo cada dueña por mensaje: **no las pude ver**, porque no están en GitHub. «Une limpio» se prueba contra f3214a853 (la 8+9) hasta que esté armada la última unión, y lo prueba la dueña.

| Orden | Chat | Condiciones | Punta local | Rama destino | Une limpio | Qué falta además del sí |
|---|---|---|---|---|---|---|
| 1 | E2 | 181, 205 | 7472fa57b | `-h4` | Sin respuesta | Visto de R1; E8 la repite con servicios reales |
| 2 | E2 | 65, 208 | adcabfbd0 | `-h7` | Sin respuesta | Visto de R1; E8 la repite con servicios reales |
| 3 | E2 | 202 (dinero en la app) | 51a91b5e6 | por confirmar | Sin respuesta | Pagar la cuota, mirar 412 y 768, regenerar imágenes de referencia |
| 4 | E2 | 245 | sin commit | por confirmar | Sin respuesta | Terminarla |
| 5 | E2 | 225 (pantalla; no frena) | 0d7ca0e32 | por confirmar | Sin respuesta | El servidor de E11 (7bf800bba), con el visto de R7 |
| 6 | E7 | 116, 216, 218 | dc742fa6e, y encima 0d481c6e3 | por confirmar | Sin respuesta | Vistos de R4, R6 y R2. Cambia el esquema: una tabla y tres columnas |
| 7 | E7 | 120 | dc28cc37d | por confirmar | Sin respuesta | Visto de R4 |
| 8 | E7, con E3 | 277 | sin commit | por confirmar | Sin respuesta | Saber si está escrita; R2 y T2 |
| 9 | E8, con V1 | 63, 215, 224 | 045ff96ec | `-h5` | Sin respuesta | Visto de R2 |
| 10 | E9 | 111, 127 | c82a92772 | por confirmar | Sin respuesta | Visto de R3 |
| 11 | E10 | 202 (webs) y 249 (no frena) | ca1d5d9bb, 7b7183a54, 338e69ed6 | por confirmar | Sin respuesta | Mirar el ingreso con la clave incorrecta; visto de R6 |

## El día del sí

1. Cada sesión sube su rama, con `[skip ci]`, y avisa la punta a F1 y a D1.
2. D1 comprueba que cada punta sea la de esta tabla y que una sin conflictos, en este orden.
3. Las revisoras miran esa punta exacta.
4. F1 o E15 las junta en una sola unión, y D1 repite la comparación de ramas antes del CI.

Sin las filas 1 y 2, «piezas del segundo factor» da FALTA y el pase no puede empezar.
