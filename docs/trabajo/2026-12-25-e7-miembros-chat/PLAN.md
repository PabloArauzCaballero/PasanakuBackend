# Plan — El negocio ve sus chats (condición 120)

- Fecha: 2026-12-25 · Repos afectados: este · Predecesor: `docs/trabajo/2026-12-25-e7-kyp-proveedores/`
- Resultado observable: quien atiende un negocio abre su bandeja de chats en el portal; hoy recibe 404 porque nadie le avisa al chat quién lo atiende.
- Kill-test: entrar como administradora de un negocio aprobado antes de este cambio y pedir su bandeja; si da 404, no está hecho.

## Hechos
- `conversaciones` decide con su réplica `miembro_socio_chat`, que en #977 no la llena nadie (`MiembrosDelSocioPorReplica`).
- `publicidad` es dueña de los vínculos (`representante_socio_comercial`), que ya tienen `version`.
- Paquetes y permisos a medida ya están en #977: de ellos depende quién atiende.

## Alcance
- IN: el evento `publicidad.miembro_de_socio_actualizado`, el trabajo que lo emite, su consumidor, una columna, la regla R-PUB-22, el pacto y sus pruebas.
- OUT: el resto del alta (KYP), pantallas y contratos HTTP.
- Ambigüedades: ninguna nueva.

## H1 — La bandeja se abre y se cierra sola
**CA:** Dado un negocio aprobado, cuando alguien gana o pierde el acceso, entonces ve o deja de ver los chats en segundos, y nunca los de otro negocio.
**DoD:** suites de los dos servicios y recorrido con Kafka real. **Estado:** HECHO

### H1.S1 — Aviso y réplica
**CA:** un aviso por cambio, sin datos personales. **DoD:** pruebas de los dos lados. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Todo cambio de rol o acceso sube la versión en uno, lo escriba quien lo escriba | R-PUB-22 en la base | `CU145DifundirMiembrosTest` | HECHO |
| H1.S1.M2 | El aviso sale por el outbox, una vez por cambio | Correr dos veces da un aviso | `CU145DifundirMiembrosTest` | HECHO |
| H1.S1.M3 | Puesta al día de los vínculos que ya existían, también los revocados | Una vez cada uno | `CU145DifundirMiembrosTest.losQueYaExistian` | HECHO |
| H1.S1.M4 | El chat aplica el aviso: repetido no cambia nada, uno viejo no devuelve el acceso, uno ilegible va a la cola de fallos | Tres pruebas | `CU155MiembrosPorEventoTest` | HECHO |
| H1.S1.M5 | Otro negocio no ve nada, y sin acceso no queda nada | 404 | `CU155MiembrosPorEventoTest.otroNegocioYBaja` | HECHO |
| H1.S1.M6 | Con los servicios y Kafka reales | Alta, puesta al día, baja medida, repetido | `recorrido/recorrido_miembros.py` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El tema no existe al desplegar | El aviso queda sin salir | `scripts/listar_topicos.py` ya lista el tema y su `.DLT`; crearlos antes de levantar |
