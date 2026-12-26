# Plan — Quitar a un superusuario pide dos personas (condición 268)

- Fecha: 2026-12-26 · Repos afectados: pasanakubackend (identidad, base, backoffice, alarmas) · Predecesor: ADR-095
- Resultado observable: una persona pide quitar `SUPER_ADMIN` y otra lo aprueba; en una emergencia una sola suspende la cuenta en el acto y otra lo revisa.
- Kill-test: con una sola persona, dejar a un superusuario sin su rol sin que quede nada por revisar.

## Alcance
- IN: revocar, dar de baja y suspender a quien tiene `SUPER_ADMIN`; su aprobación o revisión; la alarma ALR-65; la pantalla que lo muestra.
- OUT: los permisos que tiene `SUPER_ADMIN` (los decide el usuario); los demás roles; el vencimiento por fecha, que ya aprobaron dos personas al darlo.
- Ambigüedades registradas: la regla es provisoria hasta que la confirme el usuario. Suspender al último se permite y se avisa (lo dijo la orquestadora), aunque quitarlo no se pueda.
- Se conserva lo decidido el 2026-11-24 (GU-14): suspender retira los roles y reactivar devuelve la cuenta sin ellos.

## H1 — El servidor
**CA:** Dada una persona con `SUPER_ADMIN`, cuando alguien se lo quiere quitar, entonces hace falta otra persona y tiene que quedar al menos otro superusuario que pueda entrar.
**DoD:** suite de `identidad` en verde, con el rol real de la base.
**Estado:** A MEDIAS — falta la suite completa y las revisiones; ver REPORTE

### H1.S1 — Quitar, dar de baja, suspender
**CA:** ningún camino de una sola persona lo quita sin revisión.
**DoD:** la tabla.
**Estado:** A MEDIAS — falta la suite completa y las revisiones; ver REPORTE

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Los tipos `REVOCAR` y `REVISAR` en el modelo | La base nueva y la existente quedan iguales | `esquema_sobre_base_existente.sh` → 0 diferencias | HECHO |
| H1.S1.M2 | Revocar queda pedido (202) y lo aprueba otra persona | Ni quien pide ni la persona afectada lo resuelven | `CU08QuitarSuperusuarioTest` → PASS | HECHO |
| H1.S1.M3 | Nunca se quita al último que puede entrar | Un invitado que no activó su segundo factor no cuenta | `CU08QuitarSuperusuarioTest` → PASS | HECHO |
| H1.S1.M4 | Dos quitas a la vez | De los dos últimos queda uno | `CU08DosQuitasSimultaneasTest` → PASS | HECHO |
| H1.S1.M5 | Dar de baja exige quitar antes el rol | 422 `AP-CU08-22` | `CU08QuitarSuperusuarioTest` → PASS | HECHO |
| H1.S1.M6 | Suspender es inmediato y queda por revisar | Una persona, segundo factor y motivo; otra confirma o la reactiva | `CU08SuspenderSuperusuarioTest` → PASS | HECHO |

## H2 — La alarma
**CA:** Dada una suspensión sin revisar, cuando pasa un minuto, entonces suena ALR-65 y se apaga al revisarla.
**DoD:** `probar_con_el_rol.py` y la función contra PostgreSQL.
**Estado:** A MEDIAS — falta la suite completa y las revisiones; ver REPORTE

### H2.S1 — Regla y procedimiento
**CA:** la guía dice cómo se repone un superusuario.
**DoD:** la tabla.
**Estado:** A MEDIAS — falta la suite completa y las revisiones; ver REPORTE

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Función, regla y guía de ALR-65 | Suena con una revisión pendiente y calla sin ninguna | prueba de alarmas → PASS | HECHO |

## H3 — El backoffice
**CA:** Dada una quita o una suspensión pendiente, cuando la abre otra persona, entonces ve a quién afecta, por qué, y si no queda otro superusuario.
**DoD:** pruebas de la pantalla y capturas miradas.
**Estado:** A MEDIAS — falta la suite completa y las revisiones; ver REPORTE

### H3.S1 — Pantallas
**CA:** los textos dicen qué pasa al aprobar y al rechazar.
**DoD:** la tabla.
**Estado:** A MEDIAS — falta la suite completa y las revisiones; ver REPORTE

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Panel de pendientes con los dos tipos nuevos | Textos propios para aprobar y rechazar | `pantalla-roles-internos.spec.ts` → PASS | HECHO |
| H3.S1.M2 | La ficha de la persona avisa que quedó pedido o por revisar | Nadie lee «revocado» si solo quedó pedido | `pantalla-usuario-interno-detalle.spec.ts` → PASS | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Solo hay dos personas con permiso | Nadie puede revisar la suspensión | La guía dice cómo designar a otra persona |
