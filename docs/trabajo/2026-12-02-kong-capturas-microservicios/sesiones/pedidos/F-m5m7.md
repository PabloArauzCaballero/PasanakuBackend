# Pedidos de EJEC-F6 (lote F, H4.S3.M5–M7) a otros dueños

No se tocaron: están fuera del lote. Cada uno con su evidencia y el rodeo declarado que usé.

## P-F6-1 · `scripts/generar_compose.py`: `IDENTIDAD_STEP_UP_V1_HASTA` sin comillas → identidad no arranca en compose

- **Qué pasa:** `despliegue/compose/servicios.yml:332` queda `IDENTIDAD_STEP_UP_V1_HASTA: 2026-12-15T00:00:00Z`. El YAML
  de Compose lo lee como *timestamp* y al contenedor le llega `2026-12-15 00:00:00 +0000 UTC`. identidad muere al
  arrancar: `IllegalStateException: aportaya.step-up.gobierno.v1-hasta no es una fecha ISO-8601 con zona`
  (`EvidenciaDeStepUpJwt.java:85`). Reproducido el 2026-12-04 con Docker 29.9.3 / Compose v5.7.1 (`evidencia/H4.S3.M6.txt`).
- **Arreglo sugerido:** que el generador emita los valores de entorno entre comillas (al menos los que YAML tipa:
  fechas, `true/false`, números con ceros a la izquierda). Origen: `scripts/generar_compose.py:63`.
- **Rodeo usado:** override con el mismo valor entre comillas en `evidencia/H4.S3.M6-stack.sh` (paso 5).

## P-F6-2 · RESUELTO por Pablo (`785ab9401`, `1d044f1c7`; M6 6/6 el 2026-12-04 22:29) · `identidad` `ConsultarTitulares` escribe la bitácora de lectura con `app.rol=sistema` y la política la rechaza

- **Qué pasa:** `ConsultarTitulares` (H4.S3.M4) inserta en `comun.registro_acceso_datos` dentro de `Datos.comoSistema`
  (`app.rol='sistema'`). La política `pol_registro_acceso_datos_reservado` sólo admite `BACKOFFICE`, `CUMPLIMIENTO` y
  `AUDITOR`, y `pol_registro_acceso_datos_propio` exige consultor = afectado. Bajo `svc_identidad` el INSERT falla:
  `new row violates row-level security policy` (`evidencia/H4.S3.M5.txt` §2). Las pruebas de identidad no lo ven porque
  conectan como dueño de la base, que omite la RLS.
- **Efecto:** `POST /usuarios/titulares/consulta` → 500 → kyc responde `AP-CU01-13` en la cola del backoffice y en la
  respuesta de la decisión (lo que se ve en M6 está en `evidencia/H4.S3.M6.txt`).
- **Decisión que hace falta (dueño de identidad / Pablo):** escribir el rastro con el contexto de la credencial que
  pregunta (rol `BACKOFFICE` de la cuenta de servicio, sin `comoSistema` alrededor del INSERT) o ampliar la política.
  No es mío decidirlo: es seguridad de una tabla compartida.

## P-F6-4 · Al orquestador: el candado `blocker_gate.py` frena el cierre por una microtarea AJENA

- `H9.S1.M5` (BLOQUEADO) de `docs/trabajo/2026-12-04-corr-b-alta/PLAN.md` llegó a esta rama con el merge de
  `origin/claude/kong-f-separacion` (commit `ce8de62fe`). No es del lote F: EJEC-F6 no la toca (contrato del ejecutor,
  punto 1; regla 00 §3).
- El candado (regla 65) pide que su plan declare la simulación del contrato en tres niveles. Hay que pasárselo al dueño
  de `corr-b-alta`. Las microtareas de EJEC-F6 no están en BLOQUEADO ni en EN CURSO (ver `entregas/F-m5m7.md`).

## P-F6-5 · Dueño de la base `claude/kong-f-separacion`: CI «Bóveda, seguridad…» en rojo

- `scripts/verificar_seguridad.py` (prohibición 2, SQL concatenado) marca
  `servicios/identidad/src/test/java/bo/aportaya/identidad/CUConsultarTitularesConRolRealTest.java:157` y `:164`
  (entró con `5af676d0f`). Rojo también en la base `0c2858ed7`. Arreglo probado en local (text block en vez de
  `"…" + "…"`: el gate pasa de exit 1 a exit 0), publicado como diff en el comentario del PR #605. No se aplica desde esta
  rama: el archivo es de otro ejecutor.

## P-F8-1 · Semillas de desarrollo con URL `https://demo.local/...` en `kyc.documento_identidad` (EJEC-F8, 2026-12-04)

- **Qué pasa:** en el stack vivo, 6 filas de `kyc.documento_identidad` traen `url_anverso`/`url_reverso` con
  `https://demo.local/...`; las del alta real del flujo traen clave de objeto `s3://...` (ADR-034: en la columna nunca va
  una URL). Origen: `sql/61_dev/02-usuarios-y-billeteras.sql` y `sql/61_dev/15-usuarios-dev.sql`, generadas desde
  `seeders/dev/*.json`. Evidencia: `evidencia/H4.S3.M3-minio-vivo.txt` §3.5.
- **Por qué importa:** son datos de demostración, no objetos reales, pero enseñan el formato prohibido y cualquier
  consumidor que «resuelva» esa columna como URL lo haría también con las reales.
- **Arreglo sugerido (dueño de los seeders):** que el generador de semillas dev emita claves `s3://identidad/<usuario>/...`
  sintéticas. No se tocó: fuera del lote F.

## P-F8-2 · Al orquestador: `scripts/test_generar_gateway.py` falla 2 tests SOLO al juntar lote F con `kong-b-error-borde`

- **Qué pasa:** B sola (`5369e6bd8`) 30/30 OK; `claude/kong-f-m5m7` sola 28/28 OK; el merge de las dos (worktree de
  EJEC-F8, `7082a8ada`, no pusheado) 34 tests, 2 FAIL. Salida en `evidencia/H4.S3.M7.txt` §F8.D.
  1. `test_kyc_gana_sus_sub_rutas_e_identidad_conserva_las_vecinas`: el `_ganadora` de B (sin método) exige la MISMA
     route para todos los métodos de CORS; en `/usuarios/{id}/documentos` el POST gana `kyc--publico--subirdocumento` y
     el resto `kyc--usuarios-usuarioid-documentos`. Las dos son de kyc: el ruteo es correcto, el test es más estricto
     de lo que el caso necesita (pedir dueño por método, no nombre de route).
  2. `test_cada_operacion_de_cada_contrato_llega_a_su_dueno`: en `produccion`, `POST /cuentas-bancarias/{id}/verificacion-de-prueba`
     gana la route de B que la bloquea fuera de test (H3.S2.M6), y el test de F espera `entregas`. Decidir: el test
     excluye las operaciones solo-test en produccion (lo que B quiso), no al revés.
- **Clase:** `TEST_BUG` de integración. El Kong del merge rutea bien en vivo (M7 9/9, §F8.B).
- **Quién:** quien haga el merge de F y B a `dev` (orquestador / EJEC-B13). No lo toqué: el archivo cruza los dos lotes y
  el merge no es de esta rama.
