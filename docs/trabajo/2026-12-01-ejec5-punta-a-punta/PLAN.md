# Plan — EJEC5 · M-03 S2: recorrido de punta a punta del ciclo central del MVP

- Fecha: 2026-12-01 · Repos afectados: PasanakuBackend (solo `postman/**`, `scripts/ciclo_central_*`,
  `despliegue/ensayos/ciclo_central_*`, esta carpeta) · Rama: `claude/mvp-ejec5-punta-a-punta` (desde `dev` `da44e755`)
- Predecesor: `postman/recorrido.postman_collection.json` (8 pasos con cuerpos de relleno, sin aporte ni entrega).
- Resultado observable: con **un solo comando** (`python3 scripts/ciclo_central_recorrido.py`) se recorre por API,
  contra el stack local REAL (gateway + servicios + Postgres + Kafka), alta+KYC → organizador → grupo →
  participantes ≥75 % → inicio + sorteo → aportes del periodo (con duplicado) → entrega → desembolso, y queda
  en `evidencia/` cada request/response (sin PII), el veredicto por paso y el cuadre del mayor.
- Kill-test: correr el comando dos veces; si la tabla paso→veredicto no sale idéntica o algún PASS no tiene su
  response pegada, no está hecho.

## Alcance
- IN: levantar el stack local real (guion `despliegue/ensayos/ciclo_central_stack.sh`), el recorrido
  (`scripts/ciclo_central_recorrido.py`), su evidencia y este PLAN/REPORTE.
- OUT: `servicios/**`, `apps/**`, `sql/**`, `seeders/**`, `scripts/generar_postman.py` (otras sesiones / generadores).
  Un bug de backend NO se corrige: se registra con reproducción y clase (regla 80.4).
- Ambigüedades registradas:
  - A1. `postman/**` es emitido por `generar_postman.py` («no se edita a mano»). Supuesto: el recorrido real vive en
    `scripts/ciclo_central_recorrido.py` (Python stdlib) y NO se agrega una colección a mano bajo `postman/` que el
    generador no conoce. Confirmar con Pablo si quiere además una colección Postman exportada.
  - A2. MinIO (`quay.io`) no es alcanzable desde este contenedor. Supuesto: si un paso exige almacenamiento de
    objetos (fotos del KYC), se usa un doble S3 declarado; lo que dependa de él se marca «contra doble» (regla 65).
  - A3. El OTP del correo de alta no sale del servicio en perfil `local` (solo su HMAC con la pimienta local). El
    guion actúa como **buzón de prueba**: lee el HMAC de `identidad.token_verificacion` (solo lectura) y recupera el
    código de 6 dígitos. Es un doble del canal de correo, declarado.

## H0 — Stack local real arriba
**CA:** Dado el repo en `dev`, cuando se corre el guion de arranque, entonces Postgres/PgBouncer/Redis/Kafka, los
15 servicios y el gateway quedan `healthy` con el esquema y las semillas (mínimas + dev) aplicados.
**DoD:** salida del guion con `docker ps` en healthy · segunda corrida de semillas sin error.
**Estado:** HECHO (re-verificado desde cero tras el último cambio del guion: `--bajar` + arranque, evidencia/stack-arranque.txt)

### H0.S1 — Guion de arranque `despliegue/ensayos/ciclo_central_stack.sh`
**CA:** Dado Docker disponible, cuando se corre el guion, entonces infra, esquema, semillas, imágenes, tópicos, cuentas de servicio y los 16 procesos quedan arriba.
**DoD:** salida del guion con «servicios healthy: 16/16» y «nginx /nginx-vivo -> 200».
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H0.S1.M1 | Infra base (postgres, pgbouncer, redis, kafka) | 4 contenedores healthy | `docker compose -f despliegue/compose/base.yml --profile base up -d --wait postgres pgbouncer redis kafka` → rc 0 | HECHO (evidencia/stack-arranque.txt) |
| H0.S1.M2 | Esquema + semillas mínimas + dev, idempotentes | `aplicar.sql`, `sembrar.sql`, `sembrar_dev.sql` rc 0 dos veces | psql `-v ON_ERROR_STOP=1` ×2 → rc 0 | HECHO (evidencia/stack-arranque.txt) |
| H0.S1.M3 | Jars de 15 servicios + gateway e imágenes `aportaya/<svc>:local` | 16 imágenes | `docker images aportaya/*` → 16 | HECHO (evidencia/stack-arranque.txt) |
| H0.S1.M4 | Servicios + gateway healthy | readiness UP en los 16 | `ciclo_central_stack.sh` → «16/16 healthy» | HECHO (evidencia/stack-arranque.txt) |

## H1 — Recorrido del ciclo central por API
**CA:** Dado el stack de H0, cuando se corre `python3 scripts/ciclo_central_recorrido.py`, entonces cada paso imprime
PASS/FAIL/BLOCKED con su request/response y, en los FAIL, la reproducción con `correlationId` y la clase del fallo.
**DoD:** salida literal del recorrido en `evidencia/recorrido-*.txt`, segunda corrida con la misma tabla.
**Estado:** A MEDIAS — el recorrido existe y reporta la verdad; H1.S1.M4 queda A MEDIAS por un defecto de `grupos` (fuera de alcance).

### H1.S1 — Guion `scripts/ciclo_central_recorrido.py`, un paso por microtarea
**CA:** Dado el stack, cuando se corre el guion, entonces imprime la tabla paso → veredicto con evidencia enmascarada.
**DoD:** dos corridas con la misma tabla (`diff`).
**Estado:** A MEDIAS (H1.S1.M4)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | P1 alta (CU-01, con OTP de correo) + documento + KYC aprobado por backoffice (`/identidad/verificaciones/{id}/decision`) · inválido: RECHAZAR sin motivo / decisión por un PARTICIPANTE | `estado=APROBADA`; inválido → 4xx | recorrido `--hasta 1` | HECHO (recorrido P1 PASS) |
| H1.S1.M2 | P2 organizador habilitado (habilitación básica + activar rol) y `POST /grupos` (CU-20) · inválido: `cupos: 2` → 400 | grupo creado y `ABIERTO_A_INSCRIPCION` | recorrido `--hasta 2` | HECHO (P2 PASS) |
| H1.S1.M3 | P3 participantes se unen hasta ≥75 % (CU-68/69) · inválido: iniciar con <75 % | cupos ocupados ≥75 % | recorrido `--hasta 3` | HECHO (P3 PASS) |
| H1.S1.M4 | P4 `POST /grupos/{id}/inicio` + sorteo CU-60 (compromiso + revelación) · inválido: revelar dos veces / sin compromiso | turnos creados; verificación pública coincide | recorrido `--hasta 4` | DESCARTADO (2026-12-07, conciliación) — la fila describe el sorteo CU-60 (compromiso + revelación), que ya no existe: decisión de la orquestadora 2026-12-01 («el orden ya no es por sorteo», ver `2026-12-01-ejec3-movil-ciclo/PLAN.md` H1.S1.M4) y ADR-059/P-19; las rutas `POST /grupos/{id}/sorteo` y `/sorteo/revelacion` responden 404 (`OperacionesDelSorteoQuitadasWebTest` 3/3). El bug B2 que la dejó abierta (`paqueteDelSorteo` → 422 AP-DOM-01) está cubierto hoy sobre PostgreSQL real por `CU137DesempateSorteadoTest` 7/7, 0 fallos ([evidencia](../2026-12-07-conciliacion-planes/evidencia/ejec5-h1s1m4-sorteo-grupos.txt)). No cubierto: el recorrido `ciclo_central_recorrido.py --hasta 4` sobre el stack completo no se re-ejecutó (su paso P4b sigue escrito contra rutas de sorteo que ya no existen) |
| H1.S1.M5 | P5 aportes CU-21 con `Idempotency-Key` por QR_INTEROP para todos los cupos del periodo · duplicado · inválido sin clave · asientos debe=haber desde el mayor | 1 asiento por aporte, Σdebe=Σhaber; duplicado no crea filas | recorrido `--hasta 5` + consultas de cuadre | HECHO — real, sin doble (corregido en H3.S1.M1: la 1.ª vuelta usaba un doble innecesario) |
| H1.S1.M6 | P6 cuenta bancaria registrada y verificada (CU-18), `POST /entregas/pozo-completo` → autorización → ejecución → `POST /desembolsos` (CU-28) · inválido: desembolso a cuenta sin verificar / autorizar dos veces | orden de desembolso emitida | recorrido completo | HECHO (P6 PASS, contra doble de tiempo del enfriamiento; acreditación BLOCKED por diseño) |
| H1.S1.M7 | Segunda corrida completa: misma tabla de veredictos | tabla idéntica | `diff` de las tablas | HECHO (evidencia/diff-tablas.txt) |

## H2 — Entrega
### H2.S1 — Reporte y publicación
**CA:** Dado el trabajo, cuando se publica, entonces el reporte y la rama están en el remoto.
**DoD:** `report_gate.py --self-test` y `git ls-remote`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | REPORTE.md (avance primero, tabla paso→veredicto, asientos con su suma, consulta de cuadre, bugs con clase) | las tres secciones + evidencia | `python3 .claude/hooks/report_gate.py --self-test` y lectura | HECHO |
| H2.S1.M2 | Commit + push a `claude/mvp-ejec5-punta-a-punta` y aviso a la orquestadora | SHA en remoto | `git ls-remote origin claude/mvp-ejec5-punta-a-punta` | HECHO (`7086e060` en el remoto) |

## H3 — Segunda vuelta: correcciones de REV-5 (`docs/trabajo/2026-12-01-rev5-punta-a-punta/INFORME.md`, rama `claude/mvp-rev5-punta-a-punta` @ 9684980b)
**CA:** Dado el INFORME de REV-5, cuando se re-corre stack + recorrido desde un clon limpio, entonces cada hallazgo Alta/Media/Baja
queda corregido o registrado con su evidencia, y el recorrido sale 0 solo si todo coincide con los fallos conocidos.
**DoD:** `--bajar` + arranque sin `servicios.yml` RC 0 · dos corridas RC 0 con tablas normalizadas iguales · REPORTE actualizado.
**Estado:** HECHO

### H3.S1 — Correcciones
**CA:** cada R5-xx tiene su cambio o su registro. **DoD:** evidencia/stack-arranque.txt y evidencia/diff-tablas.txt. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | R5-01: quitar el doble de apertura; P5 paga la cuota 1 que crea `grupo_iniciado` con el periodo como lo deja el producto; tramo P7 del periodo 2 | P5 PASS sin `UPDATE`; P7 informa el código real | recorrido | HECHO (P5 PASS real; P7 FAIL `AP-CU21-04`) |
| H3.S1.M2 | R5-02/08c/e: el guion genera `servicios.yml` (también en `--bajar`), falla si NGINX ≠ 200 y prueba la idempotencia de semillas por conteo de filas | arranque desde clon sin `servicios.yml` RC 0 | `ciclo_central_stack.sh --bajar && ciclo_central_stack.sh` | HECHO (RC_BAJAR=0, «filas … 1846 · despues = 1846», RC=0) |
| H3.S1.M3 | R5-03: NGINX conserva el `X-Request-Id` entrante (map + directiva en `despliegue/nginx/aportaya.conf`) y el recorrido verifica la traza en aportes, en la cabecera Kafka y en el consumo de nucleo-financiero | la traza del cliente llega a aportes y a Kafka | paso «Traza» | HECHO (aportes sí, Kafka sí; nucleo no → B5 registrado) |
| H3.S1.M4 | R5-04: peldaño bajado a TESTED (sin caída de servicio de negocio, duplicado de mensaje Kafka ni reversa) | el REPORTE no dice VERIFIED | lectura | HECHO |
| H3.S1.M5 | R5-05: el cuadre compara el MAYOR contra el contrato del grupo y el pozo de entregas contra el mayor; pozo fuera del mayor registrado | Cuadre PASS con las tres cifras | recorrido | HECHO |
| H3.S1.M6 | R5-06/07: teléfonos en rango no asignable `+591001…`; `huellaDispositivo` enmascarada | 0 teléfonos/huellas en claro | barrido `grep` | HECHO |
| H3.S1.M7 | R5-08a/b/d: salida 0 solo si todo coincide con `ESPERADOS`, ≠0 si algo cambia; `--evidencia` por argumento | RC 0 en dos corridas | recorrido ×2 | HECHO |
| H3.S1.M8 | R5-11: P1–P3 marcados «contra doble (buzón, S3)» y niveles de los dobles: OTP equivocado, OTP reusado, S3 fuera de la red y recuperación | P1 PASS con los niveles | recorrido | HECHO |
| H3.S1.M9 | R5-09: diff de tablas con el comando y la normalización pegados | `rc=0` del diff | evidencia/diff-tablas.txt | HECHO |
| H3.S1.M10 | Push y aviso a la orquestadora | SHA en remoto | `git ls-remote origin claude/mvp-ejec5-punta-a-punta` | HECHO (`3fca437f` en el remoto) |

## H4 — Tercera vuelta: segunda revisión de REV-5 (rama `claude/mvp-rev5-punta-a-punta` @ 38538258, §«Segunda vuelta»)
**CA:** Dado R5-12..R5-16 y R5-05 parcial, cuando se re-corre desde un clon limpio, entonces ninguna rotura nueva queda escondida en un
fallo conocido (la mutación da RC≠0), un id inválido no tira 500, y `ci_pasos.sh` dice «FALLOS: ninguno».
**DoD:** evidencia/diff-tablas.txt (normal ×2 RC 0, mutación RC 1) · evidencia/ci_pasos.txt · evidencia/stack-cuentas-sin-clave.txt.
**Estado:** HECHO

### H4.S1 — Correcciones
**CA:** cada R5-1x con su cambio y su prueba. **DoD:** las del hito. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | R5-12: NGINX conserva el `X-Request-Id` solo si es UUID o 32 hex (map con regex); paso «Traza·id invalido» | `rev5-no-es-uuid` → 202 sin 500 y trazaId propio | recorrido | HECHO |
| H4.S1.M2 | R5-13: `ESPERADOS` con la firma exacta (ruta, HTTP, código, sub-resultados); `--mutar transparencia` | normal RC 0; mutación RC 1 con DESVIO de firma | recorrido ×2 + `--mutar transparencia` | HECHO |
| H4.S1.M3 | R5-14: el guion corta si el aprovisionamiento falla o falta un `.env` | sin los `.env` → `RC=9` antes de arrancar | `stack-cuentas-sin-clave.txt` | HECHO |
| H4.S1.M4 | R5-15: cuadre con `Decimal`, sin `float` para dinero | `grep float` solo en tiempos | lectura + recorrido | HECHO |
| H4.S1.M5 | R5-16: (1) de Traza determinista (trazaId del rechazo de aportes); (3) espera por condición; el log queda informativo | Traza con la misma firma en dos corridas | `diff` de firmas `rc=0` | HECHO |
| H4.S1.M6 | R5-05: cuadre solo con el mayor (`asiento_contable.grupo_id`, sin glosa) y reversa por cuatro ojos | Cuadre PASS; Reversa ejercitada | recorrido | HECHO (Reversa FAIL por B7, nuevo) |
| H4.S1.M7 | `ci_pasos.sh` (de EJEC-7) sobre el árbol commiteado | «FALLOS: ninguno» | `bash evidencia/ci_pasos.sh` | HECHO |
| H4.S1.M8 | Push y aviso a la orquestadora | SHA en remoto | `git ls-remote origin claude/mvp-ejec5-punta-a-punta` | HECHO (`e7265bbe` en el remoto) |

## Cambios al plan durante la ejecución (regla 20.6.7)
- **REV-5 (segunda vuelta):** la 1.ª vuelta afirmó que el ciclo se cortaba en la apertura del periodo 1 y usó un doble para «abrirlo».
  Era falso: la cuota 1 la crea `grupo_iniciado` y se paga con el periodo `PROGRAMADO`. Se quitó el doble (H3.S1.M1).
- **Orden P4/P5:** el sorteo exige la primera cuota cobrada (`AP-CU60-11`, R-GRP-20). P4 se partió en **P4a** (inicio) y
  **P4b** (sorteo), con P5 (aportes) en el medio. El orden del pedido (sorteo antes del aporte) no lo admite el sistema.
- **Participantes:** las cuentas sembradas `+59171000002/3` llegan al tope de grupos tras pocas corridas (`AP-CU69-15`); para que
  el recorrido sea repetible, organizadora y participantes nacen por alta + KYC en cada corrida.
- **Operadores:** los TOTP sembrados de los operadores (incluida `+59171000091`) son marcadores `enc:v1:demo-` que no se pueden
  descifrar: ningún operador sembrado inicia sesión. Se crean cuatro operadores sintéticos con TOTP real (OFICIAL_CUMPLIMIENTO,
  ADMIN_PLATAFORMA, RESPONSABLE_RIESGOS, TESORERIA), como hace `aprovisionar_cuentas_servicio_test.sh` con las cuentas de servicio.
- **Stack:** se agregaron al guion la creación de tópicos (`despliegue/host/crear-topicos.sh`), las cuentas de servicio
  (`aprovisionar_cuentas_servicio_test.sh`) y el doble S3; sin tópicos el lector de revocaciones deja todo token en 401.
- **Ejecución del entrega (CU-22):** `POST /entregas/{id}/ejecucion` está RETIRADA en el contrato (410 `AP-CU22-11`); se ejercita y
  se espera el 410.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Registry rate-limit / quay bloqueado | sin imágenes de infra | `mirror.gcr.io` + retag; MinIO con doble S3 |
| 15 JVM en 15 GB | OOM | `-Xmx` acotado por servicio |
| Bug de backend en un paso | el ciclo no cierra | se registra con reproducción y clase; los pasos siguientes se marcan BLOCKED con la causa |
