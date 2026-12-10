---
tags:
  - arquitectura
  - adr
  - grupos
  - organizador
titulo: "ADR-072 — Retiro del organizador profesional; el creador administra sin custodia"
estado: propuesta
fecha: 2026-12-09
---

# ADR-072 — Retiro del organizador profesional

> Decisión D25 de Pablo (2026-12-09): «Se elimina el organizador profesional (postulación, habilitación, contrato,
> evaluación, CU-90). El creador del grupo, con KYC aprobado, lo administra sin custodia (regla 91.5)». Este ADR fija
> qué hace el servicio `organizador` mientras tanto (regla 98.7). **Pendiente de confirmación de Pablo** en los puntos
> marcados.

## Contexto

D25 retira al organizador profesional, pero el servicio `organizador` aloja además automatización (CU-95/96), sanciones (CU-93) y el estado que consume `publicidad`. Hay que decidir qué hace el servicio mientras tanto (regla 98.7).

## Decisión

1. **Quien crea un grupo es un participante con KYC aprobado (mínimo `BASICO`) y queda como su administrador**
   (`participante.es_organizador`, el nombre de la columna no cambia). `grupo.organizador_id` queda nulo en los grupos
   nuevos. `grupos` 3.0.0 lo implementa (CU-20 sin `AP-CU20-02` de habilitación ni `AP-CU20-06`).
2. **El servicio `organizador` NO se retira todavía.** Hoy sostiene tres cosas que D25 no nombra:
   - CU-95/CU-96 (reglas y tareas de automatización): D25 de hecho las deja («lo que sobreviva (automatización)»).
   - `consultarEstadoDeOrganizador`, que `publicidad` usa en CU-110/CU-112 (un anunciante cuelga de `organizador_id`).
   - CU-93 (sanción al organizador y su apelación): D25 no la nombra. Sancionar a quien administra un grupo pasa por
     el debido proceso general (regla 91.4); si CU-93 sobrevive o se absorbe ahí es decisión de Pablo.
3. **Lo que sí se retira**: postulación, habilitación básica y profesional, contrato, evaluación de desempeño y
   CU-90/91/92. Backoffice y app, hechos (2026-12-09). **Contrato y código, hechos el 2026-12-10**: `organizador` 2.0.0
   (17 operaciones fuera del contrato; decisión A de Pablo, 2026-12-10: 2.1.0 las vuelve a declarar solo para responder `410` con `AP-CU90-08`/`AP-CU91-07`/`AP-CU92-06`, CU-93 se conserva y `publicidad` dejó de consumir `consultarEstadoDeOrganizador`; casos de uso, repositorios y configuración huérfanos), `identidad` 2.0.0
   (`activarRolOrganizador`, que firmaba el contrato retirado) y el cliente muerto de `grupos`. Siguen las tablas y
   semillas (`CONTRAER_*` con respaldo, punto de abajo) y el rol `ORGANIZADOR`.
4. Un servicio que queda con automatización y poco más es candidato a **módulo de otro servicio** (regla 98.7: «si la
   razón es para que no crezca el otro, es un módulo»). Decidirlo cuando se resuelva el punto 2 de publicidad.

## Motivo

Retirarlo hoy rompe a `publicidad` (CU-110/112) y deja sin dueño a la automatización. Las tablas de `organizador`
tienen datos de desarrollo y el `DROP` exige backup restaurado y conteo previo (regla 97.3.6), que esta sesión no
hizo. Se hace en una tanda propia con `CONTRAER_*` y verificación de deriva.

## Alternativas descartadas

- **Retirar el servicio y todas sus tablas ya:** rompe `publicidad` y la automatización, y exige backup restaurado (regla 97.3.6) que no existe.
- **Mantener la habilitación como opcional:** contradice D25.

## Consecuencias

- Sin tope de grupos simultáneos por creador: el límite salía de la habilitación y no hay fuente para uno nuevo
  (regla 97.5.4). **A confirmar con Pablo.**
- El cliente HTTP muerto de `grupos` hacia `organizador` (`HechosPorHttp`) se retiró el 2026-12-10.
- `consultarMisLimites.limiteDeOrganizar` llega siempre nulo (campo conservado por compatibilidad dentro de 3.0.0).
- El rol `ORGANIZADOR` y las semillas `17-organizador-y-emparejamiento.sql` siguen vigentes hasta la tanda del punto 3 (ver el addendum del 2026-12-10).

## Cómo se verifica

`CU20Test.elCreadorSinFilaDeOrganizadorCreaElGrupoYQuedaComoAdministrador` (sin fila en `organizador.organizador`) y `GruposControllerWebTest` (sin KYC → `AP-CU20-05`). El retiro del backend se verificará con la deriva del esquema y los tests de contrato de `organizador` v2.

## Addendum 2026-12-10 (H2.S1.M6, dec9-lote1) — supuestos a confirmar con Pablo

Decisiones tomadas con la recomendación de la fila H2.S1.M6 y de D25, sin respuesta de Pablo; cada una se puede revertir:

1. **El servicio `organizador` NO se retira (regla 98.7).** Sobrevive con dos casos de uso que tienen ciclo de vida de datos propio
   y obligación normativa: CU-93 (sanción y apelación, regla 91.4.3: la ruta de apelación tiene que existir en el código) y
   CU-95/96 (automatización). Contrato `organizador` 3.0.0: sale `consultarEstadoDeOrganizador` (sin consumidores desde
   publicidad 1.6.0). Fusionarlo como módulo de otro servicio queda como deuda a decidir, no como pendiente de esta fila.
2. **CU-93 se conserva** y cambia solo el sujeto: quien administra un grupo (el creador con KYC) puede ser sancionado, con causal,
   descargo y apelación.
3. **`publicidad`**: el anunciante tipo `ORGANIZADOR` ya no se valida contra `organizador` (publicidad 1.6.0, D25): se identifica por
   `usuario_dueno_id`. No se renombra `anunciante.organizador_id` (cambio de esquema sin valor funcional; queda como deuda).
4. **El rol `ORGANIZADOR` deja de ser necesario**: `PARTICIPANTE` recibe `GRUPO_CREAR` y `GRUPO_ADMINISTRAR` (antes solo el rol
   `ORGANIZADOR` los traía y ya nada lo asignaba, así que un participante con KYC no podía abrir un grupo) y `organizador` exige
   `GRUPO_ADMINISTRAR`; la propiedad del grupo la valida cada servicio (`AdministradoresDeGrupo`, H1.S2.M3). El retiro del rol en
   bases existentes es el contract `sql/15_infra/contract_h2s1m6_rol_organizador.sql` (`-v contraer_h2s1m6=1`), que aborta si alguien
   perdería acceso. **Riesgo residual a confirmar con Pablo:** `GRUPO_ADMINISTRAR` abre a todo participante con KYC rutas que antes
   eran de organizadores habilitados, entre ellas la búsqueda de una persona por teléfono (`buscarUsuarioPorTelefono`, con rastro de
   lectura D9). Si no es aceptable, el camino es una asignación de rol con ámbito GRUPO al crear el grupo.
