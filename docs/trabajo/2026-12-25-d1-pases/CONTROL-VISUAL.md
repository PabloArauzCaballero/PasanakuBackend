# Control visual mínimo para TEST (condición 202)

Las pantallas que E10 no rediseña pasan este control. **Un «sí» exige haber mirado la captura.** Sin respuesta es «no».

Control: iconos donde corresponden · nada cortado ni desbordado a 360 · estados de carga, vacío y error · claro y oscuro · captura mirada.

| Pantallas | La mira | Respuesta | Rama y commit |
|---|---|---|---|
| ERP (backoffice) | E14 | sin respuesta | |
| Tableros · Barra de arriba, en todas | E16 | **NO**: corta el título a 360. La arregla E10, sin subir | 47c6754f7, que no está en `dev` |
| Tableros · Financiero | E16 | **SÍ** | `dev` 9c52b00de |
| Tableros · Comercial | E16 | **SÍ** | `dev` 9c52b00de |
| Tableros · Sistemas | E16 | **SÍ** | `dev` 9c52b00de |
| Tableros · Mis tableros | E16 | **SÍ**. No frena: entra si llega | 60294bd29 (`-h26`), que no está en `dev` |
| Tableros · Armar un tablero | E16 | **SÍ**. No frena: entra si llega | 60294bd29 (`-h26`), que no está en `dev` |
| Tableros · Ver y compartir un tablero propio | E16 | **SÍ**. No frena: entra si llega | 60294bd29 (`-h26`), que no está en `dev` |
| Tableros · Catálogo de datos | E16 | **SÍ**. No miró la pestaña «Esquemas» | `dev` 9c52b00de |
| Tableros · Ficha de una tabla | E16 | **NO**: una tabla que no existe no ofrece cómo volver; la primera tarjeta de «Columnas» no tiene icono; etiquetas, pestañas y tarjeta pegadas. No miró la pantalla de edición. Lo arregla E16 | `dev` 9c52b00de |
| Tableros · Inicio (`/tablero`) | E16 | **SÍ** | `dev` 9c52b00de |
| Soporte · Bandeja de tickets | E5 | **SÍ** | 46ba50976 (`-h24`), encima de #983; no está en `dev` |
| Soporte · Ficha del ticket | E5 | **SÍ**. No miró los diálogos Resolver, Cerrar y Cambiar prioridad | 46ba50976 (`-h24`), encima de #983; no está en `dev` |
| Alta de negocios (backoffice) | E7 | **NO**: se corta el selector «Por qué es beneficiaria». Con su arreglo local (cab7df5be, sin subir), sí | 3d06cb021, ya en `dev` |
| Usuarios (portal del negocio) | E7 | **SÍ** | 3d06cb021, ya en `dev` |
| Ingreso (portal del negocio) | E7 | **NO**: icono pegado al texto en el botón ancho. Es del botón común (`packages/ui`), en todas las webs. Lo arregla E10 | 3d06cb021, ya en `dev` |

Cada fila se abre en una por pantalla cuando la dueña mande su lista.

Tableros: 58 capturas con respuestas simuladas, a 360, en los dos temas; 0 desbordes y 0 fallas de contraste. Si `dev` cambia estas pantallas antes del pase, se repite.
