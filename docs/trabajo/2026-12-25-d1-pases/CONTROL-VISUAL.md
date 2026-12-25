# Control visual mínimo para TEST (condición 202)

Las pantallas que E10 no rediseña pasan este control. **Un «sí» exige haber mirado la captura.** Sin respuesta es «no».

Control: iconos donde corresponden · nada cortado ni desbordado a 360 · estados de carga, vacío y error · claro y oscuro · captura mirada.

| Pantallas | La mira | Respuesta | Rama y commit |
|---|---|---|---|
| ERP (backoffice) | E14 | sin respuesta | |
| Tableros · Barra de arriba, en todas | E16 | **NO**: corta el título a 360. La arregla E10, sin subir | 47c6754f7, que no está en `dev` |
| Tableros · Financiero | E16 | NO: falta el oscuro | 47c6754f7, que no está en `dev` |
| Tableros · Comercial | E16 | NO: falta el claro, y cargando, vacío y error | 47c6754f7, que no está en `dev` |
| Tableros · Sistemas | E16 | NO: falta el oscuro, y cargando, vacío y error | 47c6754f7, que no está en `dev` |
| Tableros · Mis tableros | E16 | NO: falta captura de cargando | 47c6754f7, que no está en `dev` |
| Tableros · Armar un tablero | E16 | NO: falta el claro, cargando y error | 47c6754f7, que no está en `dev` |
| Tableros · Ver y compartir un tablero propio | E16 | NO: falta el oscuro, y cargando, vacío y error | 47c6754f7, que no está en `dev` |
| Tableros · Catálogo de datos | E16 | NO: falta el oscuro y cargando | 47c6754f7, que no está en `dev` |
| Tableros · Ficha de una tabla | E16 | NO: falta el claro, y cargando, vacío y error | 47c6754f7, que no está en `dev` |
| Tableros · Inicio (`/tablero`) | E16 | **NO**: sin ninguna captura | 47c6754f7, que no está en `dev` |
| Soporte (backoffice) | E5, después de la 219 | sin respuesta | |
| Alta de negocios (backoffice) | E7 | sin respuesta | |
| Usuarios (portal del negocio) | E7 | sin respuesta | |
| Ingreso (portal del negocio) | E7 | sin respuesta | |

Cada fila se abre en una por pantalla cuando la dueña mande su lista.

Lo de Tableros se miró en la rama de E16, no en lo que hoy va a TEST. Lo visto hasta ahora está bien, salvo donde dice **NO**.
