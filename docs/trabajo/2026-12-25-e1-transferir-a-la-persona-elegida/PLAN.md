# Plan — Al transferir se sabe a quién, y un nombre repetido lo dice

- Fecha: 2026-12-25 · Servicios: `grupos`, `nucleo-financiero` · Predecesor: #1113 (b54635335) · Origen: condición 159 (PRODUCCIÓN)
- Resultado observable: con dos compañeros del mismo nombre, quien envía lee que hay más de uno y elige de la lista; antes de confirmar ve el nombre y el grupo.
- Kill-test: transferir a un nombre repetido y recibir «ese destino no existe».

## Hallazgos
- `grupos` ya distingue el nombre repetido (AP-CU12-20), pero el cliente de `nucleo-financiero` convierte ese 422 en «nadie» y responde AP-CU12-02.
- Con la plata nunca hubo riesgo: un nombre repetido no se le manda a ninguno.
- Elegir de la lista no alcanza con el nombre: el destino solo admite ALIAS o GRUPO. Falta la participación (pedido de E2).

## Diseño
1. `grupos`: `identificarCompanero` contesta UNA, NINGUNA o VARIAS, con el nombre y el grupo compartido. Usa la política de fila de quien pregunta: solo compañeros activos, nunca uno mismo.
2. `nucleo-financiero`: destino `PARTICIPANTE`; VARIAS es AP-CU12-20 antes de mover nada; el destino por confirmar suma nombre y grupo, opcionales.
3. El detalle del grupo suma `participanteId` a cada integrante, salvo cupos libres, sin activar y uno mismo.
4. Si `grupos` todavía no tiene la ruta nueva, por nombre se resuelve como hoy.

## Alcance
- IN: los dos servicios y sus contratos. OUT: la app (E2).
- Ambigüedades: si comparten varios grupos se muestra uno, el primero por nombre.

## H1 — A quién le mando
**CA:** Dado un nombre repetido, cuando alguien transfiere, entonces no se mueve nada y se le dice que elija. **DoD:** los de abajo. **Estado:** HECHO

### H1.S1 — Los cambios
**CA:** ningún dato que quien envía no vea ya. **DoD:** los de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Identificar al compañero | Ajeno, retirado, inexistente y uno mismo: nadie, sin distinguirlos | `*CompaneroParaTransferir*`, `*GruposPostulacionWeb*` | HECHO |
| H1.S1.M2 | Transferir | AP-CU12-20 sin mover saldo; elegida de la lista, se ve nombre y grupo | `*ResolverDestino*`, `*HechosPorHttpAlias*`, `*CU12TransferenciaConfirmada*` | HECHO |
| H1.S1.M3 | Regresión | 0 fallas | cinco corredores y `testBarrido` | HECHO |
