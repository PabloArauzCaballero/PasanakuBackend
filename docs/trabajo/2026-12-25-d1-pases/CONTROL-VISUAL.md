# Control visual mínimo para TEST (condición 202)

Las pantallas que E10 no rediseña pasan este control. **Un «sí» exige haber mirado la captura.** Sin respuesta es «no».

Control: iconos donde corresponden · nada cortado ni desbordado a 360 · estados de carga, vacío y error · claro y oscuro · captura mirada.

| Pantallas | La mira | Respuesta | Rama y commit |
|---|---|---|---|
| ERP · Compras · Proveedores | E14 | **SÍ** | 3fba12321, encima de #1177; no está en `dev` |
| ERP · Compras · Órdenes de compra | E14 | **SÍ** | 3fba12321, encima de #1177; no está en `dev` |
| ERP · Compras · Facturas de proveedor | E14 | **SÍ**. En 7f590752d, **NO**: una anulada figuraba «Vencida» | 3fba12321, encima de #1177; no está en `dev` |
| ERP · Compras · Anulaciones | E14 | **SÍ** | 3fba12321, encima de #1177; no está en `dev` |
| ERP · Compras · Por reconfirmar | E14 | **SÍ** | 3fba12321, encima de #1177; no está en `dev` |
| ERP · Cuentas por cobrar | E14 | **SÍ** | 3fba12321, encima de #1177; no está en `dev` |
| ERP · Presupuesto por centro de costo | E14 | **SÍ** | 3fba12321, encima de #1177; no está en `dev` |
| ERP · Activos fijos | E14 | **SÍ** | 3fba12321, encima de #1177; no está en `dev` |
| ERP · Estados financieros generados | E14 | **SÍ** | 3fba12321, encima de #1177; no está en `dev` |
| ERP · Períodos contables | E14 | **SÍ**. En 7f590752d, **NO**: el error no ofrecía «Volver a intentar» | 3fba12321, encima de #1177; no está en `dev` |
| ERP · Generar un estado financiero | E14 | **SÍ**. No tiene vacío | 3fba12321, encima de #1177; no está en `dev` |
| Tableros · Barra de arriba, en todas | E16 | **NO**: corta el título a 360. Con el arreglo local de E10 (ca1d5d9bb, dentro de 847e26ce4), sí, según E10, que no miró el contenido de los tableros | 47c6754f7, que no está en `dev` |
| Tableros · Financiero | E16 | **SÍ** | `dev` 9c52b00de |
| Tableros · Comercial | E16 | **SÍ** | `dev` 9c52b00de |
| Tableros · Sistemas | E16 | **SÍ** | `dev` 9c52b00de |
| Tableros · Mis tableros | E16 | **SÍ**. No frena: entra si llega | 60294bd29 (`-h26`); la punta aprobada es c407d95f0; no está en `dev` |
| Tableros · Armar un tablero | E16 | **SÍ**. No frena: entra si llega | 60294bd29 (`-h26`); la punta aprobada es c407d95f0; no está en `dev` |
| Tableros · Ver y compartir un tablero propio | E16 | **SÍ**. No frena: entra si llega | 60294bd29 (`-h26`); la punta aprobada es c407d95f0; no está en `dev` |
| Tableros · Catálogo de datos | E16 | **SÍ**. «Esquemas», mirada a 360 y 1280, claro y oscuro | `dev` 9c52b00de |
| Tableros · Ficha de una tabla y «Configurar tabla» | E16 | **SÍ**, según E16, a 360 y 1280, claro y oscuro: ofrece volver si la tabla no está, y las partes ya no se tocan. Aprobada por R3; va en la corrida visual | 16b8adbb6, que no está en `dev` |
| Tableros · Inicio (`/tablero`) | E16 | **SÍ** | `dev` 9c52b00de |
| Soporte · Bandeja de tickets | E5 | **SÍ** | 46ba50976 (`-h24`), encima de #983; no está en `dev` |
| Soporte · Ficha del ticket | E5 | **SÍ**. No miró los diálogos Resolver, Cerrar y Cambiar prioridad | 46ba50976 (`-h24`), encima de #983; no está en `dev` |
| Alta de negocios (backoffice) | E7 | **NO**: se corta el selector «Por qué es beneficiaria». Con su arreglo local (cab7df5be, sin subir), sí | 3d06cb021, ya en `dev` |
| Usuarios (portal del negocio) | E7 | **SÍ** | 3d06cb021, ya en `dev` |
| Ingreso (portal del negocio) | E7 | **NO**: icono pegado al texto en el botón ancho. Es del botón común (`packages/ui`), en todas las webs. Con el arreglo local de E10 (847e26ce4, sin subir), sí, según E10: a 360 y escritorio, claro y oscuro | 3d06cb021, ya en `dev` |
| Ingreso, las dos webs · código, invitación con QR y códigos de respaldo, recuperar acceso | E10 | **SÍ**, según E10, a 360 y escritorio, claro y oscuro. También el ingreso con la clave incorrecta | 847e26ce4, local sin subir |
| Ingreso, las dos webs · aviso «No pudimos cerrar tu sesión en el servidor» (condición 249) | E10 | **SÍ**, según E10, a 360, 768 y 1280, claro y oscuro | 338e69ed6, dentro de 847e26ce4, local sin subir |

Cada fila se abre en una por pantalla cuando la dueña mande su lista.

Tableros: 58 capturas con respuestas simuladas, a 360, en los dos temas; 0 desbordes y 0 fallas de contraste. Si `dev` cambia estas pantallas antes del pase, se repite.

ERP: 22 comprobaciones de desborde y texto cortado, a 360 y con respuestas simuladas. Vacío, carga y error se miraron en al menos un tema. Los diálogos y cajones se miraron a 390, no a 360.
