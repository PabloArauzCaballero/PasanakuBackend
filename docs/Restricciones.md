---
tags:
  - moc
  - restricciones
titulo: "Catálogo de restricciones — AportaYa"
motor: PostgreSQL 15+
total_restricciones: 174
fecha: 2026-10-14
---

# Catálogo de restricciones

> [!abstract] Qué es este documento
> El conjunto de **reglas que la base de datos hace cumplir por sí misma**, con su
> DDL listo para aplicar, el requisito normativo que las obliga y el caso de uso
> donde se verifican. Si una regla de negocio con dinero o con cumplimiento solo
> vive en el código de la aplicación, **no está garantizada**: está esperando el
> día que alguien corra un script, use otro cliente o despliegue un bug.

## Principios

1. **La base de datos es la última línea, no la única.** La aplicación valida para
   dar buenos mensajes; la base impide.
2. **Denegar por omisión.** Si falta un límite, una licencia o una política, la
   operación se rechaza. Nunca se permite "porque no había regla".
3. **Nada se edita.** El dinero, la auditoría y los reportes se corrigen con el
   movimiento inverso, nunca con `UPDATE`.
4. **Los plazos se guardan.** Toda fecha límite legal se calcula al inicio y se
   persiste; jamás se recalcula al consultar.
5. **Las cifras regulatorias son datos con vigencia**, no constantes ni `CHECK`
   con números adentro. Un umbral que cambia no puede requerir una migración.

## Nomenclatura

```
ck_<tabla>_<regla>     CHECK
uq_<tabla>_<columnas>  UNIQUE
ex_<tabla>_<regla>     EXCLUDE
fk_<tabla>_<destino>   FOREIGN KEY
ix_<tabla>_<columnas>  índice (parcial cuando aplica)
tg_<tabla>_<regla>     trigger
fn_<dominio>_<accion>  función
```

## Familias

| Prefijo | Dominio | Cantidad |
| --- | --- | --: |
| `R-AUD` | Auditoría, inmutabilidad y conservación | 8 |
| `R-BIL` | Billetera, saldo y custodia | 18 |
| `R-LIM` | Límites operativos | 3 |
| `R-TAR` | Tarifas, comisiones y facturación | 13 |
| `R-UIF` | Prevención de LGI/FT y reportes | 17 |
| `R-CON` | Consumidor financiero | 8 |
| `R-SEG` | Seguridad y datos personales | 8 |
| `R-LIC` | Licencia y gobierno | 4 |
| `R-GRP` | Circuito del pasanaku y gobernanza | 16 |
| `R-RIS` | Riesgo operativo y continuidad | 3 |
| `R-REP` | Reputación y transparencia | 7 |
| `R-NOT` | Notificaciones | 3 |
| `R-GAR` | Garantía, incumplimiento y cobranza | 13 |
| `R-DES` | Desembolsos y entregas | 6 |
| `R-ORG` | Organizador y automatización | 7 |
| `R-CTB` | Contabilidad financiera y ERP | 20 |
| `R-PUB` | Publicidad y campañas | 6 |
| `R-INV` | Inversiones voluntarias | 10 |
| `R-CHT` | Conversaciones del marketplace | 7 |
| `R-TKT` | Tickets de soporte | 7 |

---

## R-AUD — Auditoría, inmutabilidad y conservación

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-AUD-01 | Las tablas de dinero y auditoría no admiten `UPDATE` ni `DELETE` | Ley 393 · ISO 27001 A.5.33 | [[CU-14 Reversar una transacción]] |
| R-AUD-02 | La bitácora está encadenada por hash | ASFI Seguridad de la Información | [[CU-04 Autenticar con MFA y registrar dispositivo]] |
| R-AUD-03 | Las transacciones de billetera están encadenadas por hash | ASFI · ISO 27001 | [[CU-10 Recargar saldo]] |
| R-AUD-04 | Todo cambio relevante emite evento de dominio en la misma transacción | Trazabilidad | todos |
| R-AUD-05 | Todo asiento contable cuadra: `SUM(debe) = SUM(haber)` | Contabilidad | [[CU-24 Registrar el asiento contable de una operación]] |
| R-AUD-06 | Un asiento confirmado solo se corrige por reversa | Contabilidad | [[CU-24 Registrar el asiento contable de una operación]] |
| R-AUD-07 | Los saldos diarios se cierran encadenados y son únicos por cuenta y fecha | Prueba de saldo histórico | [[CU-51 Ejecutar el cierre diario]] |
| R-AUD-08 | Nada se depura antes de su fecha de conservación | Ley 393 (10 años) | [[CU-07 Ejercer derechos sobre datos personales]] |
| R-AUD-09 | Los hashes de la bitácora los calcula la base, no la aplicación | ASFI · prueba ante el regulador | [[CU-73 Verificar la cadena de transparencia]] |
| R-AUD-10 | Las cadenas se verifican en el control diario, no sólo al auditar | ASFI Seguridad de la Información | [[CU-73 Verificar la cadena de transparencia]] |
| R-AUD-11 | El asiento que reversa se marca `REVERSADO` y apunta al original; y también tiene que cuadrar | Contabilidad · Ley 393 | [[CU-24 Registrar el asiento contable de una operación]] |
| R-AUD-12 | Un asiento no mezcla monedas, y en su moneda el debe iguala al haber | Contabilidad · 91.1.2 (sin tipo de cambio no se suman monedas) | [[CU-24 Registrar el asiento contable de una operación]] |
| R-AUD-13 | Cada línea del mayor va al debe o al haber, nunca a los dos, y nunca es negativa | Contabilidad · 91.2.2 (el signo lo da la cuenta, no el número) | [[CU-24 Registrar el asiento contable de una operación]] |
| R-AUD-14 | Un asiento en firme no recibe líneas nuevas: las líneas entran en la misma transacción que lo crea, y el cuadre se revalida desde cada línea | Contabilidad · 91.1.3 (se corrige con contra-asiento) | [[CU-24 Registrar el asiento contable de una operación]] |
| R-AUD-15 | Un asiento se reversa una sola vez: a lo sumo un contra-asiento por original | Contabilidad · 91.1.3 · idempotencia de dinero (91.1.4, 91.2.4) | [[CU-14 Reversar una transacción]] |
| R-AUD-16 | Los estados terminales de identidad y cumplimiento quedan sellados: un consentimiento revocado, un reporte regulatorio enviado y un caso LFT cerrado no se vuelven a escribir ni se borran; los intentos de validación, las aceptaciones de contrato y los envíos regulatorios son append-only | Ley 393 · ASFI (prueba ante el regulador) · regla 91.1.3 (F1.L4.M24) | [[CU-05 Aceptar contrato de adhesión y tarifario]] |
| R-AUD-17 | Un hecho grave que detecta el sistema tiene a lo sumo un incidente sin resolver | Regla 96.3 · que un aviso repetido no tape a los demás | [[CU-159 Declarar un incidente operativo y llevarlo hasta resuelto]] |
| R-AUD-18 | Toda fila de la bitácora que escribe el servicio de cumplimiento nace reservada, lo diga o no quien la escribe | Deber de reserva: que una fila nueva no quede a la vista por un olvido | [[CU-58 Definir, programar y exportar un reporte]] |

```sql
-- R-AUD-01 · append-only por privilegios, no por convención
REVOKE UPDATE, DELETE ON
    transaccion_billetera, movimiento_billetera, movimiento_custodia,
    saldo_diario_billetera, devengo_comision, asiento_contable,
    movimiento_contable, bitacora_evento, evento_dominio,
    registro_acceso_datos, movimiento_fondo, abono_recuperacion,
    registro_operacion_relevante, evento_riesgo_operativo, acta_comite
FROM rol_aplicacion;

-- Refuerzo: incluso un superusuario distraído choca con el trigger
CREATE OR REPLACE FUNCTION fn_aud_bloquear_mutacion() RETURNS trigger AS $$
BEGIN
  RAISE EXCEPTION 'R-AUD-01: % es append-only; corrija con el movimiento inverso',
        TG_TABLE_NAME;
END $$ LANGUAGE plpgsql;

-- El disparador se crea para CADA tabla de la lista. No se escribe a mano:
-- `scripts/generar_ddl.py` lo emite en sql/35_append_only/append_only.sql a
-- partir de la lista APPEND_ONLY del modelo, de modo que agregar una tabla a
-- esa lista alcanza para que quede sellada.

-- R-AUD-02 / R-AUD-03 · cadena de hash verificable
-- El bloqueo consultivo NO es opcional. Sin él, dos inserciones concurrentes
-- leen el mismo `hash_registro` predecesor y producen dos eslabones hermanos:
-- la cadena deja de ser una cadena y la verificación de CU-73 no puede
-- distinguir una bifurcación legítima de un registro eliminado. Además
-- `secuencia` es BIGSERIAL: los valores se asignan al pedirlos, pero los COMMIT
-- pueden ocurrir en otro orden, así que "el último por secuencia" no es
-- necesariamente el último confirmado. El bloqueo resuelve las dos cosas: sólo
-- un escritor de la cadena a la vez.
--
-- El hash cubre TODO lo que hay que poder probar, no un subconjunto cómodo. La
-- versión anterior dejaba fuera `estado`, `moneda` y `clave_idempotencia`, y
-- sobre todo dejaba fuera las patas: se podía cambiar a quién se le debitó sin
-- que el hash de la transacción cambiara. Las patas entran por su digest en el
-- sellado diferido de abajo, porque al momento del INSERT todavía no existen.
CREATE OR REPLACE FUNCTION fn_aud_encadenar_transaccion() RETURNS trigger AS $$
DECLARE v_anterior VARCHAR(64);
BEGIN
  PERFORM pg_advisory_xact_lock(hashtext('cadena_transaccion_billetera'));
  -- El número se toma con el candado ya tomado: así la secuencia es el orden en que las transacciones se confirman, que es
  -- el que usan la cadena y la medición de operaciones en `cumplimiento`. El que trae la fila salió del DEFAULT, antes de
  -- esperar.
  NEW.secuencia := nextval('nucleo_financiero.transaccion_billetera_secuencia_seq');
  SELECT hash_registro INTO v_anterior
    FROM transaccion_billetera ORDER BY secuencia DESC LIMIT 1;
  NEW.hash_anterior := v_anterior;
  NEW.hash_registro := encode(public.digest(
      NEW.id::text || COALESCE(NEW.secuencia::text,'') || NEW.tipo ||
      NEW.estado || NEW.moneda || NEW.monto_total::text ||
      COALESCE(NEW.origen_tipo,'') || COALESCE(NEW.origen_id::text,'') ||
      NEW.clave_idempotencia || COALESCE(NEW.iniciada_por::text,'') ||
      NEW.canal || NEW.ocurrida_en::text ||
      COALESCE(v_anterior,''), 'sha256'), 'hex');
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_transaccion_billetera_hash
  BEFORE INSERT ON transaccion_billetera
  FOR EACH ROW EXECUTE FUNCTION fn_aud_encadenar_transaccion();

-- Las patas quedan fuera del hash del encabezado por una razón física: al
-- ejecutarse el BEFORE INSERT de la transacción, los movimientos todavía no
-- existen. Sellarlas después exigiría un UPDATE sobre `transaccion_billetera`,
-- que es append-only (R-AUD-01) y lo rechazaría —el sello se bloquearía a sí
-- mismo—. No hace falta: `movimiento_billetera` es append-only por derecho
-- propio, así que una pata no se puede alterar ni borrar después de escrita. Lo
-- que sí hay que poder detectar es una pata huérfana o un conjunto que no
-- cuadre, y de eso se ocupan las consultas de verificación (R-AUD-10).

-- R-AUD-09 · la bitácora se encadena sola: la aplicación no firma su propia huella
--
-- `hash_registro` y `hash_anterior` los escribía la aplicación. Una bitácora que
-- firma la aplicación no prueba nada contra la aplicación, que es exactamente el
-- adversario del que hay que defenderse ante un regulador. Ahora los calcula la
-- base y el rol de aplicación no puede alterarlos (la tabla es append-only).
CREATE OR REPLACE FUNCTION fn_aud_encadenar_bitacora() RETURNS trigger AS $$
DECLARE v_anterior VARCHAR(64);
BEGIN
  PERFORM pg_advisory_xact_lock(hashtext('cadena_bitacora_evento'));
  SELECT hash_registro INTO v_anterior
    FROM bitacora_evento ORDER BY secuencia DESC LIMIT 1;
  NEW.hash_anterior := COALESCE(v_anterior, repeat('0', 64));
  NEW.hash_registro := encode(public.digest(
      NEW.entidad || NEW.entidad_id::text || NEW.accion ||
      COALESCE(NEW.actor_usuario_id::text,'') || COALESCE(NEW.actor_rol,'') ||
      COALESCE(NEW.suplantando_a_usuario_id::text,'') || NEW.origen ||
      NEW.correlation_id::text || COALESCE(NEW.valor_anterior::text,'') ||
      COALESCE(NEW.valor_nuevo::text,'') || COALESCE(NEW.motivo,'') ||
      NEW.fecha_hora::text || NEW.hash_anterior, 'sha256'), 'hex');
  RETURN NEW;
END $$ LANGUAGE plpgsql;

-- R-AUD-18 · lo que escribe cumplimiento nace reservado. Lo decide la base por el rol que escribe, y no cada INSERT. Otro
-- servicio que anote algo reservado pone la marca él. No entra en el hash: la fórmula de la cadena no cambia. La
-- condición va en el trigger y no en la función: la función corre como su dueño (03_permisos) y no sabría quién escribe.
CREATE OR REPLACE FUNCTION fn_aud_reservar_lo_de_cumplimiento() RETURNS trigger AS $$
BEGIN
  NEW.reservada := true;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_bitacora_evento_reservada
  BEFORE INSERT ON bitacora_evento
  FOR EACH ROW WHEN (current_user = 'svc_cumplimiento') EXECUTE FUNCTION fn_aud_reservar_lo_de_cumplimiento();

CREATE TRIGGER tg_bitacora_evento_hash
  BEFORE INSERT ON bitacora_evento
  FOR EACH ROW EXECUTE FUNCTION fn_aud_encadenar_bitacora();

-- R-AUD-05 · invariante de partida doble contable
--
-- Un asiento en firme sin líneas "cuadraba" como 0 = 0 (TYA-DINERO-001): se exige
-- además que tenga al menos dos. Una sola línea nunca cuadra (R-AUD-13 le da un solo
-- lado), así que el mínimo real es dos.
CREATE OR REPLACE FUNCTION fn_aud_asiento_cuadrado() RETURNS trigger AS $$
DECLARE v_debe NUMERIC(16,2); v_haber NUMERIC(16,2); v_lineas INT;
BEGIN
  SELECT count(*), COALESCE(SUM(debe),0), COALESCE(SUM(haber),0)
    INTO v_lineas, v_debe, v_haber
    FROM movimiento_contable WHERE asiento_id = NEW.id;
  IF v_lineas < 2 THEN
    RAISE EXCEPTION 'R-AUD-05: asiento % en firme con % lineas; necesita al menos dos',
                    NEW.id, v_lineas;
  END IF;
  IF v_debe <> v_haber THEN
    RAISE EXCEPTION 'R-AUD-05: asiento % descuadrado (debe=%, haber=%)',
                    NEW.id, v_debe, v_haber;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

-- El cuadre se le exige a los DOS estados que dejan un asiento en firme. Con la
-- condición puesta solo en 'CONFIRMADO', un asiento marcado 'REVERSADO' entraba sin
-- que nadie verificara su partida doble: la corrección de un error contable era
-- justamente el único movimiento que podía descuadrar impunemente.
CREATE CONSTRAINT TRIGGER tg_asiento_cuadrado
  AFTER INSERT OR UPDATE ON asiento_contable
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW WHEN (NEW.estado IN ('CONFIRMADO', 'REVERSADO'))
  EXECUTE FUNCTION fn_aud_asiento_cuadrado();

-- R-AUD-06 · la reversa apunta a un asiento distinto y confirmado
ALTER TABLE asiento_contable
  ADD CONSTRAINT ck_asiento_reversa_distinta
  CHECK (asiento_reversa_id IS NULL OR asiento_reversa_id <> id);

-- R-AUD-11 · qué asiento lleva el estado REVERSADO
--
-- El CHECK de `estado` admitía 'REVERSADO' y ningún caso de uso decía a cuál de los
-- dos asientos le tocaba. La lectura natural —marcar el ORIGINAL— es imposible:
-- `asiento_contable` es append-only (R-AUD-01), así que su estado no se puede
-- cambiar después. De modo que 'REVERSADO' solo puede escribirse al insertar, y el
-- único asiento que se inserta sabiendo que es una corrección es el inverso.
--
-- Queda entonces una equivalencia, y se hace cumplir en las dos direcciones: un
-- asiento está REVERSADO si y solo si apunta al que corrige. Sin esto, "reversado"
-- era una palabra que cada carril iba a interpretar a su manera.
ALTER TABLE asiento_contable
  ADD CONSTRAINT ck_asiento_reversado_enlazado CHECK (
        (estado = 'REVERSADO') = (asiento_reversa_id IS NOT NULL));

-- R-AUD-12 · un asiento no mezcla monedas, y en su moneda cuadra
--
-- R-AUD-05 suma debe y haber sin mirar la moneda: un asiento que debita 100 USD y
-- acredita 100 BOB cuadra numericamente y descuadra economicamente (la misma fuga que
-- R-BIL-20 cierra en la billetera). Mientras no se registre un tipo de cambio con su
-- fecha (91.1.2) el mayor no suma monedas distintas: una operacion en dos monedas son
-- dos asientos, cada uno cuadrado en la suya. Se verifica al COMMIT por lo mismo que
-- R-AUD-05: las lineas no existen todavia cuando se inserta el encabezado.
CREATE OR REPLACE FUNCTION fn_aud_asiento_una_moneda() RETURNS trigger AS $$
DECLARE v_monedas INT; v_descuadradas INT;
BEGIN
  SELECT count(DISTINCT moneda) INTO v_monedas
    FROM movimiento_contable WHERE asiento_id = NEW.id;
  IF v_monedas > 1 THEN
    RAISE EXCEPTION 'R-AUD-12: el asiento % mezcla % monedas', NEW.id, v_monedas;
  END IF;
  SELECT count(*) INTO v_descuadradas FROM (
    SELECT moneda FROM movimiento_contable WHERE asiento_id = NEW.id
     GROUP BY moneda HAVING SUM(debe) <> SUM(haber)) d;
  IF v_descuadradas > 0 THEN
    RAISE EXCEPTION 'R-AUD-12: el asiento % no cuadra en su moneda', NEW.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE CONSTRAINT TRIGGER tg_asiento_una_moneda
  AFTER INSERT OR UPDATE ON asiento_contable
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW WHEN (NEW.estado IN ('CONFIRMADO', 'REVERSADO'))
  EXECUTE FUNCTION fn_aud_asiento_una_moneda();

-- R-AUD-13 · cada línea va al debe o al haber, nunca a los dos, y nunca es negativa
--
-- El cuadre de R-AUD-05 solo suma: dos líneas de -10 "cuadran" (TYA-DINERO-001, reproducido). El signo
-- lo da la cuenta y el lado, no el número (regla 91.2.2). `Partida` ya lo exige en el
-- dominio de nucleo-financiero; esto lo hace cumplir a cualquiera que escriba.
ALTER TABLE movimiento_contable
  ADD CONSTRAINT ck_movimiento_contable_un_lado CHECK (
        debe >= 0 AND haber >= 0 AND (debe = 0) <> (haber = 0));

-- R-AUD-14 · un asiento en firme no recibe líneas nuevas
--
-- Los controles R-AUD-05 y R-AUD-12 se disparan al insertar el ENCABEZADO. Una línea insertada
-- después, en otra transacción, no volvía a disparar nada: un asiento CONFIRMADO
-- aceptaba una línea suelta que lo descuadraba, o un par cuadrado que cambiaba los
-- saldos sin asiento nuevo (TYA-DINERO-001, reproducido). Corregir un asiento en firme
-- es un contra-asiento (R-AUD-06, regla 91.1.3), nunca una línea más.
--
-- Cómo se sabe que el asiento es "de esta transacción": la fila del encabezado es
-- visible y su xmin sigue en curso. Bajo MVCC, una fila no confirmada de OTRA
-- transacción no es visible, así que un xmin en curso solo puede ser de esta (o de
-- una de sus subtransacciones). El xid de 32 bits se lleva a xid8 por su distancia
-- con signo (módulo 2^32) al xid de la transacción actual: el de una subtransacción
-- es MAYOR que el de la principal, así que no alcanza con suponer "anterior". Si la
-- fila es vieja o está congelada, pg_xact_status no devuelve 'in progress' y la
-- línea se rechaza.
CREATE OR REPLACE FUNCTION fn_aud_linea_en_asiento_abierto() RETURNS trigger AS $$
DECLARE v_estado VARCHAR(15); v_xmin BIGINT; v_actual BIGINT; v_dif BIGINT;
BEGIN
  SELECT a.estado, a.xmin::text::bigint INTO v_estado, v_xmin
    FROM asiento_contable a WHERE a.id = NEW.asiento_id;
  IF v_estado IS NULL OR v_estado NOT IN ('CONFIRMADO', 'REVERSADO') THEN
    RETURN NEW;
  END IF;
  v_actual := pg_current_xact_id()::text::bigint;
  v_dif := (((v_actual & 4294967295) - v_xmin) % 4294967296 + 4294967296) % 4294967296;
  IF v_dif >= 2147483648 THEN
    v_dif := v_dif - 4294967296;
  END IF;
  IF v_actual - v_dif < 0
     OR pg_xact_status((v_actual - v_dif)::text::xid8) IS DISTINCT FROM 'in progress' THEN
    RAISE EXCEPTION 'R-AUD-14: el asiento % ya esta en firme; una linea nueva no entra (corrija con un contra-asiento)',
                    NEW.asiento_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

-- R-AUD-14 · la línea se rechaza antes de entrar
CREATE TRIGGER tg_movimiento_contable_asiento_abierto
  BEFORE INSERT ON movimiento_contable
  FOR EACH ROW EXECUTE FUNCTION fn_aud_linea_en_asiento_abierto();

-- R-AUD-14 · el cuadre se revalida también desde cada línea. Sin esto, dentro de la MISMA
-- transacción alcanzaba con `SET CONSTRAINTS ALL IMMEDIATE` después de las primeras
-- líneas: los triggers del encabezado se adelantaban, pasaban, y una línea posterior
-- descuadraba el asiento sin que nada volviera a mirar (reproducido sobre dev). Con
-- este trigger, cualquier línea que se agregue vuelve a exigir R-AUD-05 y R-AUD-12
-- al momento en que se evalúen sus restricciones diferidas.
CREATE OR REPLACE FUNCTION fn_aud_linea_cuadra() RETURNS trigger AS $$
DECLARE v_estado VARCHAR(15); v_debe NUMERIC(16,2); v_haber NUMERIC(16,2); v_monedas INT;
BEGIN
  SELECT estado INTO v_estado FROM asiento_contable WHERE id = NEW.asiento_id;
  IF v_estado IS NULL OR v_estado NOT IN ('CONFIRMADO', 'REVERSADO') THEN
    RETURN NULL;
  END IF;
  SELECT COALESCE(SUM(debe),0), COALESCE(SUM(haber),0), count(DISTINCT moneda)
    INTO v_debe, v_haber, v_monedas
    FROM movimiento_contable WHERE asiento_id = NEW.asiento_id;
  IF v_monedas > 1 THEN
    RAISE EXCEPTION 'R-AUD-12: el asiento % mezcla % monedas', NEW.asiento_id, v_monedas;
  END IF;
  IF v_debe <> v_haber THEN
    RAISE EXCEPTION 'R-AUD-05: asiento % descuadrado (debe=%, haber=%)',
                    NEW.asiento_id, v_debe, v_haber;
  END IF;
  RETURN NULL;
END $$ LANGUAGE plpgsql;

-- R-AUD-14 · revalidación diferida desde la línea
CREATE CONSTRAINT TRIGGER tg_movimiento_contable_cuadra
  AFTER INSERT ON movimiento_contable
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW EXECUTE FUNCTION fn_aud_linea_cuadra();

-- R-AUD-15 · un asiento se reversa una sola vez (B-47, EJEC-7). CU-14 escribe el
-- contra-asiento en la misma transacción que el espejo en billetera; dos autorizaciones
-- del mismo reverso, un reintento de la cola o un INSERT a mano no pueden dejar dos
-- inversos del mismo original. Un SELECT previo no alcanza: entre el SELECT y el INSERT
-- entra el duplicado (regla 91.2.4). Parcial: los asientos que no reversan nada quedan fuera.
-- Chequeo previo (R7-16): sobre una base con datos, un duplicado haría fallar el índice
-- con un error genérico. Este bloque corta antes, con el conteo y la consulta que lo lista.
DO $chequeo_r_aud_15$
DECLARE v_dup INT;
BEGIN
  SELECT count(*) INTO v_dup FROM (
    SELECT asiento_reversa_id FROM asiento_contable
     WHERE asiento_reversa_id IS NOT NULL
     GROUP BY asiento_reversa_id HAVING count(*) > 1) d;
  IF v_dup > 0 THEN
    RAISE EXCEPTION 'R-AUD-15: % asiento(s) con más de un contra-asiento; no se crea uq_asiento_contable_reversa_unica. Listarlos: SELECT asiento_reversa_id, count(*) FROM asiento_contable WHERE asiento_reversa_id IS NOT NULL GROUP BY 1 HAVING count(*) > 1', v_dup;
  END IF;
END $chequeo_r_aud_15$;
CREATE UNIQUE INDEX uq_asiento_contable_reversa_unica
  ON asiento_contable (asiento_reversa_id)
  WHERE asiento_reversa_id IS NOT NULL;

-- R-AUD-16 · estados terminales sellados (F1.L4.M24, IDCU-DATOS-047)
--
-- Tres tablas se actualizan por diseno mientras su hecho esta vivo, y dejan de poder cambiar cuando llega a su estado
-- terminal; ningun rol del servicio las borra nunca. El UPDATE/DELETE sobre las que son solo hechos (intento de
-- validacion de token, aceptacion de contrato, envio regulatorio) lo rechaza el REVOKE + trigger de R-AUD-01.
--   * consentimiento: lo unico que cambia es `revocado_en`, una sola vez (NULL -> instante); revocado, queda sellado.
--   * reporte_regulatorio: desde ENVIADO no se toca (el envio aceptado es lo que se le probo al organismo).
--   * caso_investigacion_lft: desde CERRADO no se toca (la decision del revisor es la prueba del debido proceso).
CREATE OR REPLACE FUNCTION fn_aud_sellar_terminal() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'R-AUD-16: % no se borra', TG_TABLE_NAME;
  END IF;
  IF TG_TABLE_NAME = 'consentimiento' THEN
    IF OLD.revocado_en IS NOT NULL THEN
      RAISE EXCEPTION 'R-AUD-16: un consentimiento revocado esta sellado';
    END IF;
    IF NEW.revocado_en IS NULL
       OR to_jsonb(NEW) - 'revocado_en' IS DISTINCT FROM to_jsonb(OLD) - 'revocado_en' THEN
      RAISE EXCEPTION 'R-AUD-16: de un consentimiento solo se escribe su revocacion (revocado_en)';
    END IF;
  ELSIF TG_TABLE_NAME = 'reporte_regulatorio' AND OLD.estado = 'ENVIADO' THEN
    RAISE EXCEPTION 'R-AUD-16: un reporte regulatorio ENVIADO esta sellado';
  ELSIF TG_TABLE_NAME = 'caso_investigacion_lft' AND OLD.estado = 'CERRADO' THEN
    RAISE EXCEPTION 'R-AUD-16: un caso LFT CERRADO esta sellado';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_consentimiento_sellado ON identidad.consentimiento;
CREATE TRIGGER tg_consentimiento_sellado
  BEFORE UPDATE OR DELETE ON identidad.consentimiento
  FOR EACH ROW EXECUTE FUNCTION fn_aud_sellar_terminal();
DROP TRIGGER IF EXISTS tg_reporte_regulatorio_sellado ON cumplimiento.reporte_regulatorio;
CREATE TRIGGER tg_reporte_regulatorio_sellado
  BEFORE UPDATE OR DELETE ON cumplimiento.reporte_regulatorio
  FOR EACH ROW EXECUTE FUNCTION fn_aud_sellar_terminal();
DROP TRIGGER IF EXISTS tg_caso_investigacion_lft_sellado ON cumplimiento.caso_investigacion_lft;
CREATE TRIGGER tg_caso_investigacion_lft_sellado
  BEFORE UPDATE OR DELETE ON cumplimiento.caso_investigacion_lft
  FOR EACH ROW EXECUTE FUNCTION fn_aud_sellar_terminal();

-- R-AUD-07 · un cierre de saldo por cuenta y día
ALTER TABLE saldo_diario_billetera
  ADD CONSTRAINT uq_saldo_diario_cuenta_fecha UNIQUE (cuenta_billetera_id, fecha);

-- ADR-098 · la unicidad de un indicador suma la unidad (una fila por moneda) y la correccion. La nueva la genera el modelo
-- desde <<UQ+...>> en 30_indices; aca se retira la vieja, que descartaba en silencio la segunda moneda y la correccion.
DROP INDEX IF EXISTS auditoria.uq_indicador_kpi_dimension_dimension_id_periodo_defini_d9c645;

-- R-AUD-08 · no se depura antes de tiempo
ALTER TABLE expediente_cliente
  ADD CONSTRAINT ck_expediente_retencion_futura
  CHECK (retencion_hasta >= ultima_actualizacion::date);

-- R-AUD-08 · la estructura de control declarada (CU-03) se sustituye, no se borra (B-27).
-- Re-declarar marca `sustituido_en` en las filas vigentes e inserta las nuevas: la declaracion anterior
-- es evidencia de debida diligencia y se conserva. Vigente = `sustituido_en IS NULL`.
CREATE INDEX ix_beneficiario_final_vigentes
  ON beneficiario_final (usuario_id)
  WHERE (sustituido_en IS NULL);

ALTER TABLE beneficiario_final
  ADD CONSTRAINT ck_beneficiario_final_sustitucion
  CHECK (sustituido_en IS NULL OR sustituido_en >= registrado_en);

-- Una fila ya sustituida es historia: no se edita ni se "revive".
CREATE OR REPLACE FUNCTION fn_aud_beneficiario_sustituido_inmutable() RETURNS trigger AS $$
BEGIN
  IF OLD.sustituido_en IS NOT NULL THEN
    RAISE EXCEPTION 'R-AUD-08: un beneficiario final sustituido no se modifica';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_beneficiario_sustituido_inmutable
  BEFORE UPDATE ON beneficiario_final
  FOR EACH ROW EXECUTE FUNCTION fn_aud_beneficiario_sustituido_inmutable();

-- R-AUD-17 · un solo incidente sin resolver por hecho detectado
CREATE UNIQUE INDEX IF NOT EXISTS uq_incidente_operativo_origen_abierto
  ON incidente_operativo (origen_evento, origen_id)
  WHERE origen_evento IS NOT NULL AND estado <> 'RESUELTO';

ALTER TABLE incidente_operativo ADD CONSTRAINT ck_incidente_operativo_origen_completo
  CHECK ((origen_evento IS NULL) = (origen_id IS NULL));
```

---

## R-BIL — Billetera, saldo y custodia

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-BIL-01 | Toda transacción cuadra: `SUM(débitos) = SUM(créditos)` | Integridad del dinero | [[CU-10 Recargar saldo]] |
| R-BIL-02 | El saldo disponible nunca es negativo | No dar crédito sin licencia | [[CU-11 Retirar saldo]] |
| R-BIL-03 | `saldo_total = saldo_disponible + saldo_retenido` | Consistencia | [[CU-13 Retener y liberar saldo]] |
| R-BIL-04 | Una cuenta por titular, moneda y tipo | Unicidad de titularidad | [[CU-01 Registro y apertura de billetera]] |
| R-BIL-05 | La titularidad es coherente con el tipo de cuenta | Separación patrimonial | [[CU-20 Crear grupo y congelar tarifario]] |
| R-BIL-06 | Idempotencia de toda operación con dinero | Evitar doble acreditación | [[CU-10 Recargar saldo]] |
| R-BIL-07 | `saldo_retenido` = suma de retenciones vigentes | Consistencia | [[CU-13 Retener y liberar saldo]] |
| R-BIL-16 | El saldo disponible se deriva del libro, no lo escribe la aplicación | Integridad del dinero | [[CU-10 Recargar saldo]] |
| R-BIL-08 | Toda retención expira, salvo orden de autoridad | Nada queda congelado sin fin | [[CU-13 Retener y liberar saldo]] |
| R-BIL-09 | El retiro exige MFA e instrumento verificado del titular | Antifraude · UIF | [[CU-11 Retirar saldo]] |
| R-BIL-10 | La referencia externa de recarga es única | Evitar doble acreditación | [[CU-10 Recargar saldo]] |
| R-BIL-11 | El encaje se verifica a diario y debe ser ≥ 1 | Respaldo de fondos | [[CU-50 Conciliar la custodia y verificar el encaje]] |
| R-BIL-12 | No se cierra el día con descuadre o excepciones abiertas | Contabilidad · ASFI | [[CU-51 Ejecutar el cierre diario]] |
| R-BIL-13 | No se cierra una cuenta con obligaciones, retenciones o bloqueos | Consumidor financiero | [[CU-16 Cerrar billetera y devolver saldo]] |
| R-BIL-14 | Un oficio, un bloqueo | Trazabilidad legal | [[CU-17 Bloquear saldo por orden de autoridad]] |
| R-BIL-15 | Una transacción se reversa una sola vez | Integridad | [[CU-14 Reversar una transacción]] |
| R-BIL-17 | Una cuenta de destino por titular y número, y una sola principal | ASFI seguridad · UIF titularidad | [[CU-18 Registrar y verificar una cuenta bancaria de destino]] |
| R-BIL-19 | El reintento devuelve la primera respuesta, no un error de unicidad | Idempotencia extremo a extremo | [[CU-10 Recargar saldo]] |
| R-BIL-20 | La partida doble también cuadra en moneda | Integridad del dinero | [[CU-12 Transferir saldo entre billeteras]] |
| R-BIL-24 | Una orden de inversión se debita una sola vez, un rescate se acredita una sola vez y una compra del mercado o a un aliado se paga una sola vez; una entrega sale una sola vez mientras el banco no devuelva la salida anterior | Integridad del dinero · idempotencia | [[CU-13 Retener y liberar saldo]] |
| R-BIL-25 | Hay una sola cuenta de custodia de inversión, y una sola de obligación con aliados, activa por moneda | Integridad del dinero | [[CU-13 Retener y liberar saldo]] |
| R-BIL-26 | Una retención de inversión, de compra del mercado o de compra a un aliado nombra la orden, oferta o compra que la motiva | Trazabilidad | [[CU-13 Retener y liberar saldo]] |
| R-BIL-27 | El reverso lo pide una persona y lo autoriza otra, cada una desde su token; una sola solicitud viva por transacción, que se ejecuta, se rechaza con quién y por qué, o caduca si quien la pidió tiene parte | Cuatro ojos reales (R-SEG-04, P-13) | [[CU-14 Reversar una transacción]] |
| R-BIL-28 | Un reembolso por pago y clave de idempotencia: reintentar la solicitud no crea otra | Idempotencia de dinero (regla 91.1.4, 91.2.4) | [[CU-19 Reembolsar un pago y atender una disputa]] |
| R-BIL-29 | Reembolso, disputa, conciliación, excepción de conciliación, extracto bancario, cierre diario, liquidación de ingresos, entorno de prueba regulado, reclamo de cliente, reporte regulatorio y límite de monto del organizador llevan su moneda ISO-4217 al lado del importe; y toda columna de moneda que la aplicación convierte a su enumerado está en el dominio BOB/USD (R7-26) | Ningún importe sin moneda (regla 91.1.2) | [[CU-19 Reembolsar un pago y atender una disputa]] |
| R-BIL-30 | El pago y el reembolso no se editan: su estado vigente es la última fila de su historial append-only, y desde cada estado se sale una sola vez | Hechos de dinero inmutables (regla 91.1.3, R-AUD-01) | [[CU-19 Reembolsar un pago y atender una disputa]] |
| R-BIL-31 | Un alta de proveedor por clave de idempotencia: reintentar el alta devuelve el mismo proveedor | Idempotencia de las operaciones con efecto (regla 91.1.4, 91.2.4) | [[CU-99 Dar de alta un proveedor de pago y enrutar el cobro]] |
| R-BIL-32 | El bloqueo de saldo por autoridad lo levanta una persona distinta de quien lo registró, cada una desde su token, y al levantarlo vuelve el saldo retenido | Segregación de funciones (R-SEG-04, regla 91.4) | [[CU-17 Bloquear saldo por orden de autoridad]] |
| R-BIL-33 | Una transacción de billetera enlaza su propio asiento: dos transacciones no comparten el mismo asiento del mayor | Contabilidad · 91.1.5 (billetera y mayor 1:1, sin sobre-reversa) | [[CU-14 Reversar una transacción]] |
| R-BIL-34 | Una cuenta de billetera de tipo SOCIO_COMERCIAL lleva su socio y solo ella lo lleva; una viva por socio y moneda | Saldo por socio desde el mayor (regla 91.1.5) · ADR-065 | [[CU-148 Consultar las ventas y la billetera del socio]] |
| R-BIL-35 | Un instrumento de fondeo es de una persona o de un socio, nunca de los dos ni de ninguno, y la cuenta del negocio es de un solo socio | Retiro a cuenta verificada (regla 91.3.3) · ADR-065 | [[CU-149 Retirar el saldo del socio]] |
| R-BIL-37 | La comisión de Pasanaku en una orden de cobro es una línea aparte dentro del mismo QR: nunca negativa, nunca toda la orden (la cuota al pozo, `monto_exacto - monto_comision`, queda positiva: no sale del pozo) y, si es mayor que cero, trae la cotización de `tarifas` que la fijó | RN-18 · D21 (comisión única, sin descuentos ni exenciones, nunca del pozo) · regla 91.1 | [[CU-21 Cobrar el aporte del período]] |
| R-BIL-38 | La retención de un retiro la cierra solo su orden: liberada únicamente si la orden está RECHAZADA, ejecutada únicamente si está PAGADA, y no vence mientras la orden esté viva | Nada del retiro se libera ni se gasta dos veces (F1.L4.M21, regla 91.1.5) | [[CU-13 Retener y liberar saldo]] |
| R-BIL-39 | Un rescate de inversión dice de qué orden sale y nunca acredita más que el capital de esa orden que todavía está en la custodia, contando los reversos | El rescate de una persona no se paga con capital de otra | [[CU-125 Liquidar el rescate y acreditar al titular]] |
| R-BIL-46 | Quien tiene una billetera en una transacción no pide ni autoriza su reverso, ni rechaza el que pidió otra persona; el titular de una billetera bloqueada no levanta el bloqueo. Lo del negocio y lo del grupo (sus miembros viven en `publicidad` y `grupos`) lo exige el servicio, que sin respuesta no opera | Nadie decide sobre su propia plata (R-SEG-04, regla 91.4; condición 105) | [[CU-14 Reversar una transacción]] · [[CU-17 Bloquear saldo por orden de autoridad]] |
| R-BIL-50 | Al terminar un grupo hay un solo pago por turno y uno por retiro; figura pagado únicamente con su transacción, y cada persona ve solo los suyos | Nadie cobra dos veces ni figura pagado sin estarlo (CU-215) | [[CU-215 Repartir lo que queda al terminar el grupo]] |
| R-BIL-51 | Por cada movimiento original, lo devuelto por todas las vías juntas (reembolso, reverso, cierre del grupo y las que se agreguen) nunca supera su importe, contando lo que un reverso sin saldo dejó como restitución (pendiente o cerrada); lo que se devolvió al cierre no admite ninguna otra devolución | Lo devuelto de más saldría de la plata de otra persona (CU-14, CU-19, CU-215) | [[CU-14 Reversar una transacción]] |
| R-BIL-52 | Un grupo que terminó tiene un solo cierre, y lo que queda en su billetera sin dueño figura con su importe | Ninguna plata se queda en un grupo terminado sin que se vea (CU-215) | [[CU-215 Repartir lo que queda al terminar el grupo]] |
| R-BIL-41 | Un pago confirmado que no se pudo aplicar deja una sola fila por aviso, no se edita y se resuelve una vez; si lo resuelven personas, quien propone no aprueba | Ningún pago sin registro (regla 91.1, 91.3) · R-SEG-04 | [[CU-173 Resolver un pago por QR sin aplicar]] |
| R-BIL-42 | Una recarga cobrada que no se pudo acreditar deja una sola fila por cobro del banco, no se edita y se resuelve una vez entre dos personas | Ningún pago sin registro (regla 91.1, 91.3) · R-SEG-04 | [[CU-174 Resolver una recarga sin acreditar]] |
| R-BIL-53 | Un reverso no se deshace, sea de lo que sea; solo podría si su tipo entra a una lista cerrada, hoy vacía | Billetera, libro y servicio dueño no vuelven atrás juntos: la plata cambiaría de lado y lo demás no (CU-14) | [[CU-14 Reversar una transacción]] |
| R-BIL-56 | Un reembolso que rechaza una persona dice por qué, y de ese estado no sale | Rechazo con rastro y sin vuelta atrás (condición 160) | [[CU-19 Reembolsar un pago y atender una disputa]] |
| R-BIL-57 | Quien pagó una cuota no aprueba su reembolso ni rechaza el que pidió otra persona. De quién es la cuota, cuando el pago fue automático, lo sabe `grupos` y lo comprueba el servicio | Segregación de funciones · la plata la autoriza quien no la recibe | [[CU-19 Reembolsar un pago y atender una disputa]] |
| R-BIL-58 | El caso de origen de un reembolso va entero o no va: clase (`RECLAMO` o `TICKET`) e identificador. Los pedidos sin caso, y los de antes, quedan sin origen | A quién avisar si se rechaza (condición 160) | [[CU-19 Reembolsar un pago y atender una disputa]] |
| R-BIL-40 | Una retención de compra con un reclamo de entrega abierto solo se cierra resolviendo ese reclamo, en la misma escritura; el reclamo no se cambia ni se quita | El dinero en disputa no vence solo ni vuelve por otra vía | [[CU-13 Retener y liberar saldo]] |
| R-BIL-60 | Una clave de idempotencia cerrada no admite ninguna operación después, y no se cierra la de una operación que ya existe | «No se hizo» tiene que seguir siendo cierto cuando llega el pedido demorado: si no, la persona pide otro y salen dos | [[CU-11 Retirar saldo]] |
| R-BIL-61 | Una clave cerrada no admite después ningún pago de esa cuota, y no se cierra la de un pago que ya existe | Lo mismo que R-BIL-60, para la cuota: si no, la persona paga dos veces | [[CU-21 Cobrar el aporte del período]] |
| R-BIL-62 | Un acto que cierra una restitución lo pide una persona y lo autoriza otra; ninguna participó en el reverso ni tiene una billetera en la operación, y lo resuelto no se edita | Debido control sobre plata de terceros (condición 200) | [[CU-245 Cerrar una restitución pendiente]] |
| R-BIL-63 | Por una restitución no se registra más de lo que falta, un acuerdo suma justo lo que falta y una constancia respalda un solo pago | El saldo que falta es uno solo y sale de los actos autorizados (condición 200) | [[CU-245 Cerrar una restitución pendiente]] |
| R-BIL-64 | El reclamo de quien debe por un reverso se presenta solo con el aviso guardado, lo resuelve otra persona y, resuelto, no se edita; el aviso no se borra, y a un reclamo resuelto solo se le pueden sumar negocios representados | No se cobra a alguien que no se enteró ni pudo reclamar (condición 200) | [[CU-245 Cerrar una restitución pendiente]] |
| R-BIL-65 | De un negocio frenado sale una devolución solo con un permiso de una sola vez, pedido por una persona y aprobado por otra | Plata de terceros · condición 84 | [[CU-14 Reversar una transacción]] |
| R-BIL-66 | Una cuota tiene a lo sumo una orden de cobro viva, y la viva se cierra en la misma transacción en que la cuota cambia lo que debe, deja de cobrarse o nace un pago con saldo en proceso | Dos QR vivos, o un QR de una cuota ya pagada, invitan a pagar dos veces | [[CU-21 Cobrar el aporte del período]] |

```sql
-- R-BIL-01 · partida doble interna (diferido: se valida al COMMIT)
CREATE OR REPLACE FUNCTION fn_bil_transaccion_cuadrada() RETURNS trigger AS $$
DECLARE v_debitos NUMERIC(16,2); v_creditos NUMERIC(16,2);
BEGIN
  SELECT COALESCE(SUM(monto) FILTER (WHERE sentido='DEBITO'),0),
         COALESCE(SUM(monto) FILTER (WHERE sentido='CREDITO'),0)
    INTO v_debitos, v_creditos
    FROM movimiento_billetera WHERE transaccion_id = NEW.id;
  IF v_debitos <> v_creditos THEN
    RAISE EXCEPTION 'R-BIL-01: transacción % descuadrada (D=%, C=%)',
                    NEW.id, v_debitos, v_creditos;
  END IF;
  IF v_debitos = 0 THEN
    RAISE EXCEPTION 'R-BIL-01: transacción % sin movimientos', NEW.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE CONSTRAINT TRIGGER tg_transaccion_cuadrada
  AFTER INSERT OR UPDATE ON transaccion_billetera
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW WHEN (NEW.estado = 'APLICADA')
  EXECUTE FUNCTION fn_bil_transaccion_cuadrada();

-- R-BIL-02 y R-BIL-03 · saldos coherentes y no negativos
ALTER TABLE cuenta_billetera
  ADD CONSTRAINT ck_cuenta_saldo_no_negativo
    CHECK (permite_saldo_negativo OR saldo_disponible >= 0),
  ADD CONSTRAINT ck_cuenta_retenido_no_negativo
    CHECK (saldo_retenido >= 0);
-- saldo_total es GENERATED ALWAYS AS (saldo_disponible + saldo_retenido) STORED

-- R-BIL-04 · unicidad por tipo de titular
CREATE UNIQUE INDEX uq_cuenta_usuario_moneda
  ON cuenta_billetera (usuario_id, moneda, tipo)
  WHERE tipo = 'USUARIO' AND estado <> 'CERRADA';
CREATE UNIQUE INDEX uq_cuenta_grupo_moneda
  ON cuenta_billetera (grupo_id, moneda)
  WHERE tipo = 'GRUPO' AND estado <> 'CERRADA';
-- D34 · el fondo del grupo tiene su propia billetera, una por grupo y moneda (el recargo cobrado va ahi)
CREATE UNIQUE INDEX uq_cuenta_fondo_grupo_moneda
  ON cuenta_billetera (grupo_id, moneda)
  WHERE tipo = 'FONDO_GRUPO' AND estado <> 'CERRADA';

-- R-BIL-05 · titularidad coherente con el tipo
ALTER TABLE cuenta_billetera
  ADD CONSTRAINT ck_cuenta_titularidad CHECK (
      (tipo = 'USUARIO' AND usuario_id IS NOT NULL AND grupo_id IS NULL)
   OR (tipo IN ('GRUPO','FONDO_GRUPO') AND grupo_id IS NOT NULL AND usuario_id IS NULL)
   OR (tipo NOT IN ('USUARIO','GRUPO','FONDO_GRUPO') AND usuario_id IS NULL AND grupo_id IS NULL)
  );

-- R-BIL-06 · idempotencia extremo a extremo
--
-- La clave se ampara SIEMPRE en el titular de la operación, nunca sola. Una
-- unicidad global convierte la clave en un recurso compartido entre usuarios:
-- quien reutilice —por azar o a propósito— la clave de otro hace que la
-- operación legítima del otro sea rechazada. El espacio de claves es de cada
-- titular. Se usa el centinela en `COALESCE` para que la unicidad también
-- alcance a las operaciones sin usuario (lotes, sistema), donde `NULL` dejaría
-- pasar duplicados.
CREATE UNIQUE INDEX uq_tx_idem ON transaccion_billetera (
    COALESCE(iniciada_por, '00000000-0000-0000-0000-000000000000'::uuid),
    origen_tipo, clave_idempotencia);
CREATE UNIQUE INDEX uq_recarga_idem
  ON orden_recarga (cuenta_billetera_id, clave_idempotencia);
CREATE UNIQUE INDEX uq_retiro_idem
  ON orden_retiro (cuenta_billetera_id, clave_idempotencia);
CREATE UNIQUE INDEX uq_devengo_idem ON devengo_comision (
    COALESCE(grupo_id, '00000000-0000-0000-0000-000000000000'::uuid),
    clave_idempotencia);

-- La misma regla, en el resto del sistema. Cada clave se ampara en el objeto
-- del que depende la operación. `webhook_pasarela` se ampara en el proveedor
-- porque la clave la emite él: dos pasarelas distintas pueden mandar el mismo
-- identificador de evento sin que eso signifique que sea el mismo hecho.
CREATE UNIQUE INDEX uq_orden_cobro_idem
  ON orden_cobro (obligacion_id, clave_idempotencia);
CREATE UNIQUE INDEX uq_intento_pago_idem
  ON intento_pago (orden_cobro_id, clave_idempotencia);
CREATE UNIQUE INDEX uq_pago_idem
  ON pago (obligacion_id, clave_idempotencia);
CREATE UNIQUE INDEX IF NOT EXISTS uq_solicitud_retiro_idem
  ON solicitud_retiro (participante_id, clave_idempotencia);
-- F1.L1.M16 · la idempotencia del aviso de la pasarela es GLOBAL (proveedor + clave), no por mes. `webhook_pasarela`
-- esta particionada por `recibido_en` y un UNIQUE de una tabla particionada tiene que incluir la columna de particion:
-- el mismo aviso reenviado en otro mes entraria. La unicidad la ampara `webhook_clave` (PK proveedor + clave, sin
-- particionar; Opcion A de M08-propuesta-particion-webhook.md). Este trigger la reserva en la MISMA sentencia del
-- INSERT del aviso, cualquiera sea el camino que inserte: entre un SELECT previo y el INSERT entra el duplicado (91.2.4).
-- Si el codigo ya la reservo con el mismo id (WebhookRepositorio.registrar), el conflicto es el propio aviso y pasa;
-- si la tiene OTRO aviso, es duplicado: unique_violation sobre pk_webhook_clave.
CREATE OR REPLACE FUNCTION aportes.fn_webhook_reservar_clave() RETURNS trigger AS $$
DECLARE v_dueno UUID;
BEGIN
  INSERT INTO aportes.webhook_clave (proveedor_id, clave_idempotencia, webhook_id, recibido_en)
  VALUES (NEW.proveedor_id, NEW.clave_idempotencia, NEW.id, NEW.recibido_en)
  ON CONFLICT (proveedor_id, clave_idempotencia) DO NOTHING;
  IF NOT FOUND THEN
    SELECT c.webhook_id INTO v_dueno FROM aportes.webhook_clave c
     WHERE c.proveedor_id = NEW.proveedor_id AND c.clave_idempotencia = NEW.clave_idempotencia;
    IF v_dueno IS DISTINCT FROM NEW.id THEN
      RAISE EXCEPTION 'aviso duplicado: la clave de idempotencia ya pertenece a otro aviso'
        USING ERRCODE = 'unique_violation', CONSTRAINT = 'pk_webhook_clave';
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

DROP TRIGGER IF EXISTS tg_webhook_pasarela_reservar_clave ON aportes.webhook_pasarela;
CREATE TRIGGER tg_webhook_pasarela_reservar_clave
  BEFORE INSERT ON aportes.webhook_pasarela
  FOR EACH ROW EXECUTE FUNCTION aportes.fn_webhook_reservar_clave();

-- F1.L1.M16 · `historial_estado_webhook.webhook_id` ya no es FK: apuntaba a `webhook_pasarela(id)` y una PK compuesta
-- (id, recibido_en) la rompe (supuesto D-M16 a confirmar con Pablo: se quita la FK, no se compone con recibido_en,
-- porque el UNIQUE `uq_historial_estado_webhook_salida (webhook_id, estado_anterior)` tiene que seguir siendo de UNA
-- sola salida por aviso y no puede incluir una columna de fecha). La integridad queda en la base, no en la app:
-- no se registra el cierre de un aviso que no existe. Sin DELETE sobre el aviso no hay huerfanos nuevos; lo que la
-- purga de 24 meses suelta es la particion del aviso y el historial (append-only, sin payload) queda como constancia.
CREATE OR REPLACE FUNCTION aportes.fn_historial_webhook_aviso_existe() RETURNS trigger AS $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM aportes.webhook_pasarela w WHERE w.id = NEW.webhook_id) THEN
    RAISE EXCEPTION 'historial_estado_webhook: el aviso no existe'
      USING ERRCODE = 'foreign_key_violation', CONSTRAINT = 'fk_historial_estado_webhook_webhook_id';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

DROP TRIGGER IF EXISTS tg_historial_estado_webhook_aviso_existe ON aportes.historial_estado_webhook;
CREATE TRIGGER tg_historial_estado_webhook_aviso_existe
  BEFORE INSERT ON aportes.historial_estado_webhook
  FOR EACH ROW EXECUTE FUNCTION aportes.fn_historial_webhook_aviso_existe();

-- F1.L1.M16 · mantenimiento mensual de las particiones de `webhook_pasarela` (P-15: 24 meses). Lo llama el trabajo
-- mensual de `aportes` (MantenimientoDeParticionesWebhook, con ShedLock). SECURITY DEFINER porque DETACH/DROP de una
-- particion exige ser dueno de la tabla y `svc_aportes` no lo es (solo EXECUTE). La purga NUNCA hace DELETE sobre el
-- aviso: suelta la particion vencida (DETACH) y, si p_eliminar, la descarta (DROP). `webhook_clave` (un indice, no un
-- hecho de dinero) si pierde las claves del rango soltado, para que no crezca para siempre.
--   · crea las particiones del mes de p_hoy y de los p_meses_adelante siguientes (UTC);
--   · suelta las particiones mensuales cuyo limite superior es <= p_hoy - p_meses_retencion;
--   · nunca toca la de desborde (DEFAULT): lo que cayo ahi (mas viejo que la primera particion) no se purga solo;
--   · con lock_timeout de 5 s: si no obtiene el lock, la deja para la proxima corrida y avisa.
CREATE OR REPLACE FUNCTION aportes.fn_webhook_mantener_particiones(
  p_hoy DATE DEFAULT current_date,
  p_meses_retencion INT DEFAULT 24,
  p_meses_adelante INT DEFAULT 3,
  p_eliminar BOOLEAN DEFAULT TRUE)
RETURNS TABLE (creadas INT, sueltas INT, eliminadas INT, claves_purgadas BIGINT, pendientes INT)
AS $$
DECLARE
  v_mes DATE;
  v_desde TIMESTAMPTZ;
  v_hasta TIMESTAMPTZ;
  v_corte TIMESTAMPTZ := (p_hoy - make_interval(months => p_meses_retencion))::timestamp AT TIME ZONE 'UTC';
  v_part RECORD;
  v_n BIGINT;
BEGIN
  IF p_meses_retencion < 1 OR p_meses_adelante < 0 THEN
    RAISE EXCEPTION 'parametros fuera de rango' USING ERRCODE = 'invalid_parameter_value';
  END IF;
  creadas := 0; sueltas := 0; eliminadas := 0; claves_purgadas := 0; pendientes := 0;
  PERFORM set_config('lock_timeout', '5s', true);

  FOR i IN 0..p_meses_adelante LOOP
    v_mes := (date_trunc('month', p_hoy) + make_interval(months => i))::date;
    v_desde := v_mes::timestamp AT TIME ZONE 'UTC';
    v_hasta := (v_mes + interval '1 month')::timestamp AT TIME ZONE 'UTC';
    IF to_regclass(format('aportes.%I', 'webhook_pasarela_' || to_char(v_mes, 'YYYYMM'))) IS NULL THEN
      BEGIN
        EXECUTE format('CREATE TABLE aportes.%I PARTITION OF aportes.webhook_pasarela FOR VALUES FROM (%L) TO (%L)',
                       'webhook_pasarela_' || to_char(v_mes, 'YYYYMM'), v_desde, v_hasta);
        creadas := creadas + 1;
      EXCEPTION
        WHEN invalid_object_definition OR check_violation OR lock_not_available THEN
          -- Solapa con otra particion, o hay avisos del mes en el desborde, o no hubo lock: el aviso NO se pierde
          -- (queda en el desborde) y la proxima corrida lo reintenta.
          RAISE WARNING 'webhook_pasarela: no se pudo crear la particion %: %', to_char(v_mes, 'YYYYMM'), SQLSTATE;
          pendientes := pendientes + 1;
      END;
    END IF;
  END LOOP;

  FOR v_part IN
    SELECT c.relname AS nombre,
           (regexp_match(pg_get_expr(c.relpartbound, c.oid), 'FROM \(''([^'']+)''\)'))[1]::timestamptz AS desde,
           (regexp_match(pg_get_expr(c.relpartbound, c.oid), 'TO \(''([^'']+)''\)'))[1]::timestamptz AS hasta
      FROM pg_inherits i
      JOIN pg_class c ON c.oid = i.inhrelid
     WHERE i.inhparent = 'aportes.webhook_pasarela'::regclass
       AND pg_get_expr(c.relpartbound, c.oid) <> 'DEFAULT'
     ORDER BY 2 LOOP
    CONTINUE WHEN v_part.hasta > v_corte;
    BEGIN
      EXECUTE format('ALTER TABLE aportes.webhook_pasarela DETACH PARTITION aportes.%I', v_part.nombre);
      sueltas := sueltas + 1;
      DELETE FROM aportes.webhook_clave k WHERE k.recibido_en >= v_part.desde AND k.recibido_en < v_part.hasta;
      GET DIAGNOSTICS v_n = ROW_COUNT;
      claves_purgadas := claves_purgadas + v_n;
      IF p_eliminar THEN
        EXECUTE format('DROP TABLE aportes.%I', v_part.nombre);
        eliminadas := eliminadas + 1;
      END IF;
    EXCEPTION WHEN lock_not_available THEN
      RAISE WARNING 'webhook_pasarela: sin lock para soltar la particion %; queda para la proxima corrida', v_part.nombre;
      pendientes := pendientes + 1;
    END;
  END LOOP;
  RETURN NEXT;
END $$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp;

REVOKE ALL ON FUNCTION aportes.fn_webhook_mantener_particiones(DATE, INT, INT, BOOLEAN) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION aportes.fn_webhook_mantener_particiones(DATE, INT, INT, BOOLEAN) TO svc_aportes;
-- R-TAR-23 · la clave es de quien cotiza: otra cuenta con la misma referencia y la misma clave tiene SU cotizacion, no
-- recibe la ajena ni la traba. El indice anterior no miraba la cuenta.
DROP INDEX IF EXISTS tarifas.uq_cotizacion_idem;
CREATE UNIQUE INDEX uq_cotizacion_idem_por_cuenta
  ON cotizacion_comision (cotizada_por, referencia_id, clave_idempotencia) NULLS NOT DISTINCT;
CREATE UNIQUE INDEX uq_token_verificacion_idem ON token_verificacion (
    COALESCE(usuario_id, '00000000-0000-0000-0000-000000000000'::uuid),
    clave_idempotencia);

-- R-BIL-19 · el reintento devuelve la primera respuesta, no un error
--
-- La unicidad sola no alcanza. El caso para el que existe la idempotencia es el
-- reintento tras un timeout: el cliente no sabe si la operación se aplicó. Con
-- sólo un UNIQUE, ese reintento choca contra la violación y devuelve un error,
-- que es indistinguible de "falló". Hay que poder devolver la respuesta original.
--
-- `hash_solicitud` cierra el hueco restante: la misma clave con otro cuerpo es un
-- conflicto (409), nunca una reejecución silenciosa con parámetros distintos.
ALTER TABLE respuesta_idempotente
  ADD CONSTRAINT ck_respuesta_idem_hash CHECK (length(hash_solicitud) = 64),
  ADD CONSTRAINT ck_respuesta_idem_expira CHECK (expira_en > registrada_en),
  ADD CONSTRAINT ck_respuesta_idem_http CHECK (codigo_http BETWEEN 100 AND 599);

CREATE INDEX ix_respuesta_idem_expiradas ON respuesta_idempotente (expira_en);

-- R-BIL-07 y R-BIL-16 · los dos saldos se derivan, no se escriben
--
--   saldo_retenido   = SUM(retenciones VIGENTES)
--   saldo_disponible = SUM(movimientos) - saldo_retenido
--   saldo_total      = disponible + retenido  (columna generada)
--
-- Mantenerlos por trigger elimina toda una clase de defecto: una aplicación que
-- olvide actualizar la caché, un script suelto, o un reintento a medias.
--
-- El `FOR UPDATE` de la primera línea NO es decorativo: es la regla. Sin él, dos
-- transacciones concurrentes sobre la misma cuenta leen cada una un snapshot que
-- no contiene el movimiento de la otra, calculan el mismo saldo, y la segunda
-- pisa a la primera al despertar del bloqueo de fila. Se pierde un movimiento
-- del saldo, y como `ck_cuenta_saldo_no_negativo` se evalúa sobre esta columna,
-- el control de saldo no negativo pasa a evaluarse contra un saldo falso: dos
-- retiros simultáneos sobregiran la cuenta. Tomar el bloqueo ANTES de leer
-- obliga a la segunda transacción a releer el libro ya completo.
--
-- `FOR NO KEY UPDATE` y no `FOR UPDATE`, por lo mismo que en `fn_ctb_recalcular_saldo`:
-- esta función escribe `saldo_*` y `version`, ninguna de ellas clave, así que `FOR UPDATE`
-- pide un nivel más alto del que el `UPDATE` de abajo toma solo — y esa diferencia de
-- nivel bloquea la fila DOS veces en la misma transacción, con lo que dos movimientos
-- simultáneos sobre la misma cuenta se pueden esperar en círculo. Con el nivel parejo la
-- exclusión es la misma (la segunda transacción sigue esperando su turno para releer el
-- libro completo) y el interbloqueo desaparece. El gemelo contable fallaba cinco de cinco
-- veces en una máquina con varios núcleos; acá no hay una prueba de concurrencia que lo
-- haya cazado todavía, y es el camino del dinero.
CREATE OR REPLACE FUNCTION fn_bil_recalcular_saldos(p_cuenta UUID) RETURNS VOID AS $$
DECLARE v_movimientos NUMERIC(16,2); v_retenido NUMERIC(16,2);
BEGIN
  PERFORM 1 FROM cuenta_billetera WHERE id = p_cuenta FOR NO KEY UPDATE;

  SELECT COALESCE(SUM(CASE WHEN sentido = 'CREDITO' THEN monto ELSE -monto END), 0)
    INTO v_movimientos
    FROM movimiento_billetera WHERE cuenta_billetera_id = p_cuenta;
  SELECT COALESCE(SUM(monto), 0) INTO v_retenido
    FROM retencion_saldo
   WHERE cuenta_billetera_id = p_cuenta AND estado = 'VIGENTE';
  UPDATE cuenta_billetera
     SET saldo_retenido   = v_retenido,
         saldo_disponible = v_movimientos - v_retenido,
         version          = version + 1
   WHERE id = p_cuenta;
END $$ LANGUAGE plpgsql;

-- El saldo histórico se fija ANTES de insertar: el libro es inmutable.
-- El bloqueo precede a la lectura para serializar movimientos concurrentes.
CREATE OR REPLACE FUNCTION fn_bil_fijar_saldo_posterior() RETURNS trigger AS $$
DECLARE v_movimientos NUMERIC(16,2); v_retenido NUMERIC(16,2);
BEGIN
  PERFORM 1 FROM cuenta_billetera WHERE id = NEW.cuenta_billetera_id
    FOR NO KEY UPDATE;
  SELECT COALESCE(SUM(CASE WHEN sentido = 'CREDITO' THEN monto ELSE -monto END), 0)
    INTO v_movimientos FROM movimiento_billetera
    WHERE cuenta_billetera_id = NEW.cuenta_billetera_id;
  SELECT COALESCE(SUM(monto), 0) INTO v_retenido FROM retencion_saldo
    WHERE cuenta_billetera_id = NEW.cuenta_billetera_id AND estado = 'VIGENTE';
  NEW.saldo_retenido_posterior := v_retenido;
  NEW.saldo_disponible_posterior := v_movimientos - v_retenido
    + CASE WHEN NEW.sentido = 'CREDITO' THEN NEW.monto ELSE -NEW.monto END;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_movimiento_fija_saldo_posterior
  BEFORE INSERT ON movimiento_billetera
  FOR EACH ROW EXECUTE FUNCTION fn_bil_fijar_saldo_posterior();

CREATE OR REPLACE FUNCTION fn_bil_sincronizar_saldos() RETURNS trigger AS $$
BEGIN
  PERFORM fn_bil_recalcular_saldos(
    COALESCE(NEW.cuenta_billetera_id, OLD.cuenta_billetera_id));
  RETURN NULL;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_retencion_sincroniza_saldo
  AFTER INSERT OR UPDATE OF estado, monto ON retencion_saldo
  FOR EACH ROW EXECUTE FUNCTION fn_bil_sincronizar_saldos();

CREATE TRIGGER tg_movimiento_sincroniza_saldo
  AFTER INSERT ON movimiento_billetera
  FOR EACH ROW EXECUTE FUNCTION fn_bil_sincronizar_saldos();

-- R-BIL-20 · la partida doble también cuadra en moneda
--
-- R-BIL-01 suma importes sin mirar la moneda: una transacción que debita 100 USD
-- y acredita 100 BOB cuadra numéricamente y descuadra económicamente. Mientras
-- el sistema sea de una sola moneda el defecto está latente; el día que entre la
-- segunda es una fuga de valor silenciosa. Se verifica al COMMIT porque las
-- patas no existen todavía al insertar el encabezado.
CREATE OR REPLACE FUNCTION fn_bil_moneda_coherente() RETURNS trigger AS $$
DECLARE v_distintas INT;
BEGIN
  SELECT count(*) INTO v_distintas
    FROM movimiento_billetera m
    JOIN cuenta_billetera c ON c.id = m.cuenta_billetera_id
   WHERE m.transaccion_id = NEW.id AND c.moneda <> NEW.moneda;
  IF v_distintas > 0 THEN
    RAISE EXCEPTION
      'R-BIL-20: la transacción % toca % cuenta(s) en moneda distinta de %',
      NEW.id, v_distintas, NEW.moneda;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE CONSTRAINT TRIGGER tg_transaccion_moneda
  AFTER INSERT OR UPDATE ON transaccion_billetera
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW WHEN (NEW.estado = 'APLICADA')
  EXECUTE FUNCTION fn_bil_moneda_coherente();

-- La orden y la cuenta que debita comparten moneda, o el neto no significa nada.
CREATE OR REPLACE FUNCTION fn_bil_moneda_orden() RETURNS trigger AS $$
DECLARE v_moneda CHAR(3);
BEGIN
  SELECT moneda INTO v_moneda FROM cuenta_billetera WHERE id = NEW.cuenta_billetera_id;
  IF v_moneda IS DISTINCT FROM NEW.moneda THEN
    RAISE EXCEPTION 'R-BIL-20: la orden está en % y la cuenta en %', NEW.moneda, v_moneda;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_retiro_moneda
  BEFORE INSERT OR UPDATE OF moneda ON orden_retiro
  FOR EACH ROW EXECUTE FUNCTION fn_bil_moneda_orden();

CREATE TRIGGER tg_recarga_moneda
  BEFORE INSERT OR UPDATE OF moneda ON orden_recarga
  FOR EACH ROW EXECUTE FUNCTION fn_bil_moneda_orden();

-- R-BIL-24 · una orden se debita una vez, un rescate se acredita una vez
--
-- La clave de idempotencia ampara el reintento del MISMO llamador (R-BIL-06). Pero la
-- orden de inversion o el rescate pueden llegar con otra clave —otro proceso, otro
-- operador— y entonces la unicidad por clave no alcanza: el dinero se mueve dos veces
-- por el mismo hecho. El origen (la orden, el rescate, la oferta) es lo que identifica
-- el hecho economico, y la base es el ultimo lugar donde esa unicidad todavia vale.
CREATE UNIQUE INDEX uq_tx_inversion_origen
  ON transaccion_billetera (origen_id) WHERE tipo = 'INVERSION';
CREATE UNIQUE INDEX uq_tx_rescate_origen
  ON transaccion_billetera (origen_id) WHERE tipo = 'RESCATE_INVERSION';
CREATE UNIQUE INDEX uq_tx_compra_mercado_origen
  ON transaccion_billetera (origen_id) WHERE tipo = 'COMPRA_EN_MERCADO';
-- CORR-C H5 · una compra a un aliado (su retencion) se paga una sola vez.
CREATE UNIQUE INDEX uq_tx_compra_aliado_origen
  ON transaccion_billetera (origen_id) WHERE tipo = 'COMPRA_A_ALIADO';
-- Una entrega sale de la billetera del grupo una sola vez, llegue el aviso que llegue; salvo que el banco haya devuelto
-- la salida anterior, que se sabe porque su asiento tiene contra-asiento. Un indice no puede mirar otra fila: es un
-- trigger, con el mismo candado por origen que toma quien asienta, para que dos salidas simultaneas no pasen juntas.
DROP INDEX IF EXISTS uq_tx_entrega_origen;
CREATE INDEX ix_tx_entrega_origen
  ON transaccion_billetera (origen_id) WHERE tipo = 'ENTREGA_DE_FONDO';

CREATE OR REPLACE FUNCTION fn_bil_una_salida_por_entrega() RETURNS trigger AS $$
BEGIN
  PERFORM pg_advisory_xact_lock(hashtextextended('mayor:ENTREGA:' || NEW.origen_id::text, 0));
  IF EXISTS (
    SELECT 1 FROM transaccion_billetera t
     WHERE t.tipo = 'ENTREGA_DE_FONDO' AND t.origen_id = NEW.origen_id
       AND NOT EXISTS (SELECT 1 FROM asiento_contable r WHERE r.asiento_reversa_id = t.asiento_contable_id)
  ) THEN
    RAISE EXCEPTION 'R-BIL-24: la entrega % ya salio de la billetera del grupo y esa salida no fue devuelta', NEW.origen_id
      USING ERRCODE = 'unique_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_tx_una_salida_por_entrega
  BEFORE INSERT ON transaccion_billetera
  FOR EACH ROW WHEN (NEW.tipo = 'ENTREGA_DE_FONDO')
  EXECUTE FUNCTION fn_bil_una_salida_por_entrega();

-- Y una cobertura sale del fondo hacia el grupo una sola vez.
CREATE UNIQUE INDEX uq_tx_cobertura_origen
  ON transaccion_billetera (origen_id) WHERE tipo = 'COBERTURA_GARANTIA';

-- R-BIL-25 · una custodia de inversion activa por moneda
--
-- Es el unico bolsillo del sistema donde se reune el dinero invertido de todos; dos
-- cuentas activas en la misma moneda partirian esa verdad sin que nadie lo decida.
CREATE UNIQUE INDEX uq_cuenta_custodia_inversion_moneda
  ON cuenta_billetera (moneda)
  WHERE tipo = 'CUSTODIA_INVERSION' AND estado <> 'CERRADA';
-- CORR-C H5 · una obligacion con aliados activa por moneda: lo que se debe a los
-- comercios por entregas confirmadas, hasta su liquidacion (mismo criterio que la custodia).
CREATE UNIQUE INDEX uq_cuenta_obligacion_aliados_moneda
  ON cuenta_billetera (moneda)
  WHERE tipo = 'OBLIGACION_ALIADOS' AND estado <> 'CERRADA';

-- R-BIL-39 · el rescate de una inversion sale del capital de ESA inversion
--
-- La custodia es una sola cuenta por moneda (R-BIL-25): su saldo es de todos los que invirtieron. Comparar el rescate
-- contra ese total deja que la ganancia de una persona, que el aliado todavia no entrego, se pague con el capital de otra.
-- La orden de inversion es el `origen_id` de la transaccion INVERSION.
--
-- Un reverso (CU-14) NO cambia el estado del original: agrega otra transaccion y su fila en `reverso_transaccion`. Por eso se
-- sigue esa cadena: cada reverso deshace el efecto de lo que reversa, y reversar un reverso lo vuelve a poner. Reversar una
-- inversion ya rescatada se rechaza (se pagaria dos veces) y reversar un rescate devuelve ese capital a la orden.
--
-- El candado consultivo es por orden: rescates y reversos simultaneos se turnan y cada uno ve lo que hizo el otro.
CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_capital_en_custodia(p_orden UUID, p_moneda TEXT) RETURNS NUMERIC AS $$
  WITH RECURSIVE efecto AS (
    SELECT t.id, CASE WHEN t.tipo = 'INVERSION' THEN t.monto_total ELSE -t.monto_total END AS monto
      FROM nucleo_financiero.transaccion_billetera t
     WHERE t.estado = 'APLICADA' AND t.moneda = p_moneda
       AND ((t.tipo = 'INVERSION' AND t.origen_id = p_orden)
         OR (t.tipo = 'RESCATE_INVERSION' AND t.orden_inversion_id = p_orden))
    UNION ALL
    SELECT r.transaccion_reverso_id, -e.monto
      FROM efecto e
      JOIN nucleo_financiero.reverso_transaccion r ON r.transaccion_original_id = e.id
     WHERE r.transaccion_reverso_id IS NOT NULL AND r.estado <> 'RECHAZADO'
  )
  SELECT COALESCE(SUM(monto), 0) FROM efecto
$$ LANGUAGE sql SET search_path = pg_catalog, pg_temp;

-- La orden de inversion de una transaccion, aunque sea el reverso (de un reverso...) de una inversion o de un rescate.
CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_orden_de_inversion(p_transaccion UUID) RETURNS UUID AS $$
  WITH RECURSIVE origen AS (
    SELECT p_transaccion AS id
    UNION
    SELECT r.transaccion_original_id
      FROM origen o JOIN nucleo_financiero.reverso_transaccion r ON r.transaccion_reverso_id = o.id
  )
  SELECT CASE WHEN t.tipo = 'INVERSION' THEN t.origen_id ELSE t.orden_inversion_id END
    FROM origen o JOIN nucleo_financiero.transaccion_billetera t ON t.id = o.id
   WHERE t.tipo IN ('INVERSION', 'RESCATE_INVERSION')
$$ LANGUAGE sql SET search_path = pg_catalog, pg_temp;

CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_exigir_capital_propio(p_orden UUID, p_moneda TEXT) RETURNS void AS $$
DECLARE
  v_queda NUMERIC;
BEGIN
  PERFORM pg_advisory_xact_lock(hashtextextended('orden_inversion:' || p_orden::text, 0));
  v_queda := nucleo_financiero.fn_bil_capital_en_custodia(p_orden, p_moneda);
  IF v_queda < 0 THEN
    RAISE EXCEPTION 'R-BIL-39: la orden de inversion % devolveria % mas que su capital', p_orden, -v_queda;
  END IF;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_rescate_dentro_del_capital() RETURNS trigger AS $$
DECLARE
  v_orden UUID;
BEGIN
  v_orden := CASE WHEN NEW.tipo = 'INVERSION' THEN NEW.origen_id ELSE NEW.orden_inversion_id END;
  IF v_orden IS NULL THEN
    -- Los rescates anteriores a esta regla no dicen su orden: se pueden reversar, no crear.
    IF TG_OP = 'INSERT' THEN
      RAISE EXCEPTION 'R-BIL-39: el rescate % no dice de que orden de inversion sale', NEW.id;
    END IF;
    RETURN NULL;
  END IF;
  PERFORM nucleo_financiero.fn_bil_exigir_capital_propio(v_orden, NEW.moneda);
  RETURN NULL;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_transaccion_rescate_dentro_del_capital
  AFTER INSERT OR UPDATE OF estado ON transaccion_billetera
  FOR EACH ROW WHEN (NEW.tipo IN ('INVERSION', 'RESCATE_INVERSION'))
  EXECUTE FUNCTION nucleo_financiero.fn_bil_rescate_dentro_del_capital();

CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_reverso_dentro_del_capital() RETURNS trigger AS $$
DECLARE
  v_orden UUID;
BEGIN
  v_orden := nucleo_financiero.fn_bil_orden_de_inversion(NEW.transaccion_original_id);
  IF v_orden IS NOT NULL THEN
    PERFORM nucleo_financiero.fn_bil_exigir_capital_propio(v_orden, t.moneda)
       FROM nucleo_financiero.transaccion_billetera t WHERE t.id = NEW.transaccion_original_id;
  END IF;
  RETURN NULL;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_reverso_dentro_del_capital
  AFTER INSERT OR UPDATE OF transaccion_reverso_id, estado ON reverso_transaccion
  FOR EACH ROW EXECUTE FUNCTION nucleo_financiero.fn_bil_reverso_dentro_del_capital();

-- R-BIL-40 · la plata de una compra en reclamo no se mueve hasta que se resuelve
--
-- Abierto = `reclamo_id` con `reclamo_resuelto_en` nulo, y la retencion sigue VIGENTE. Cerrarla exige resolver en el mismo
-- UPDATE: un vencimiento, una cancelacion o un script que no sepan del reclamo chocan aca en vez de llevarse la plata.
ALTER TABLE retencion_saldo
  ADD CONSTRAINT ck_retencion_reclamo CHECK (
      (reclamo_id IS NULL AND reclamo_resuelto_en IS NULL)
      OR (reclamo_id IS NOT NULL AND motivo = 'COMPRA_A_ALIADO'
          AND (estado = 'VIGENTE') = (reclamo_resuelto_en IS NULL))
  );

CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_reclamo_inmutable() RETURNS trigger AS $$
BEGIN
  RAISE EXCEPTION 'R-BIL-40: el reclamo de la retencion % no se cambia ni se quita', OLD.id;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_retencion_reclamo_inmutable
  BEFORE UPDATE OF reclamo_id, reclamo_resuelto_en ON retencion_saldo
  FOR EACH ROW WHEN (
      (OLD.reclamo_id IS NOT NULL AND NEW.reclamo_id IS DISTINCT FROM OLD.reclamo_id)
      OR (OLD.reclamo_resuelto_en IS NOT NULL AND NEW.reclamo_resuelto_en IS DISTINCT FROM OLD.reclamo_resuelto_en))
  EXECUTE FUNCTION nucleo_financiero.fn_bil_reclamo_inmutable();

-- R-BIL-26 · una retencion de inversion o de compra nombra lo que la motiva
ALTER TABLE retencion_saldo
  ADD CONSTRAINT ck_retencion_referencia_motivo CHECK (
      motivo NOT IN ('INVERSION_VOLUNTARIA', 'COMPRA_EN_MERCADO', 'COMPRA_A_ALIADO')
      OR (referencia_tipo IS NOT NULL AND referencia_id IS NOT NULL)
  );

-- R-BIL-08 · toda retención expira salvo orden de autoridad
-- F1.L4.M21 · la retención de un retiro (referencia_tipo = 'ORDEN_RETIRO') no vence por política: la cierra su orden
-- (R-BIL-38). Es la única excepción además de la orden de autoridad.
ALTER TABLE retencion_saldo
  ADD CONSTRAINT ck_retencion_expira CHECK (
      motivo = 'ORDEN_AUTORIDAD' OR expira_en IS NOT NULL OR COALESCE(referencia_tipo = 'ORDEN_RETIRO', FALSE)
  );

-- R-BIL-09 · condiciones duras del retiro
ALTER TABLE orden_retiro
  ADD CONSTRAINT ck_retiro_mfa CHECK (
      estado IN ('BORRADOR','RECHAZADA') OR mfa_verificado = TRUE
  );

CREATE OR REPLACE FUNCTION fn_bil_validar_instrumento_retiro() RETURNS trigger AS $$
DECLARE v_ok BOOLEAN;
BEGIN
  SELECT (estado_verificacion = 'VERIFICADO'
          AND titular_coincide
          AND (bloqueado_hasta IS NULL OR bloqueado_hasta < now()))
    INTO v_ok FROM instrumento_fondeo WHERE id = NEW.instrumento_destino_id;
  IF NOT COALESCE(v_ok,FALSE) THEN
    RAISE EXCEPTION 'R-BIL-09: instrumento destino no habilitado para retiro';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_retiro_instrumento
  BEFORE INSERT ON orden_retiro
  FOR EACH ROW EXECUTE FUNCTION fn_bil_validar_instrumento_retiro();

-- R-BIL-10 · una referencia externa, una acreditación
ALTER TABLE orden_recarga
  ADD CONSTRAINT uq_recarga_referencia UNIQUE (referencia_externa);

-- R-BIL-11b · con el encaje roto no sale dinero
--
-- Registrar que el encaje no se cumple y seguir pagando retiros es el escenario
-- clásico de la corrida: se le paga a los primeros que llegan y no queda para
-- los demás. `AP-CU11-06` estaba declarado como error del caso de uso pero
-- ninguna regla lo aplicaba. El modo restringido lo aplica la base.
--
-- Se mira la última conciliación de cada cuenta de custodia de la moneda: si
-- alguna no cumple encaje, no se autorizan salidas nuevas. Las órdenes ya
-- autorizadas siguen su curso: frenar a mitad de camino dejaría dinero retenido
-- sin pagar ni devolver, que es peor.
CREATE OR REPLACE FUNCTION fn_bil_exigir_encaje() RETURNS trigger AS $$
DECLARE v_incumple INT;
BEGIN
  IF NEW.estado IN ('BORRADOR','RECHAZADA') THEN
    RETURN NEW;
  END IF;
  -- F1.L4.M22 (IDCU-DEFECTO-041): el encaje frena el ALTA y la transicion hacia AUTORIZADA, no
  -- el resto de la vida de la orden: una EN_PROCESO que pasa a PAGADA o REVERSADA tiene que
  -- poder cerrarse aun con el encaje roto (frenarla dejaria dinero retenido sin pagar ni devolver).
  IF TG_OP = 'UPDATE' AND NOT (NEW.estado = 'AUTORIZADA' AND OLD.estado IS DISTINCT FROM 'AUTORIZADA') THEN
    RETURN NEW;
  END IF;
  -- Y solo cuentan las custodias de la moneda de la orden (igual que OrdenRetiroRepositorio.encajeCumplido).
  SELECT count(*) INTO v_incumple
    FROM (SELECT DISTINCT ON (c.cuenta_custodia_id) c.cumple_encaje
            FROM conciliacion_custodia c
            JOIN cuenta_custodia cc ON cc.id = c.cuenta_custodia_id
           WHERE cc.moneda = NEW.moneda
           ORDER BY c.cuenta_custodia_id, c.fecha DESC) ultima
   WHERE NOT ultima.cumple_encaje;
  IF v_incumple > 0 THEN
    RAISE EXCEPTION
      'R-BIL-11: encaje incumplido en % cuenta(s) de custodia; salidas suspendidas',
      v_incumple;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_retiro_encaje
  BEFORE INSERT OR UPDATE OF estado ON orden_retiro
  FOR EACH ROW EXECUTE FUNCTION fn_bil_exigir_encaje();

-- R-BIL-11 · encaje mínimo y unicidad diaria de la conciliación
ALTER TABLE conciliacion_custodia
  ADD CONSTRAINT uq_conciliacion_cuenta_fecha UNIQUE (cuenta_custodia_id, fecha),
  ADD CONSTRAINT ck_conciliacion_encaje
    CHECK (cumple_encaje = (ratio_cobertura >= 1.0));

-- R-BIL-12 · no se cierra el día con problemas abiertos
CREATE OR REPLACE FUNCTION fn_bil_validar_cierre_diario() RETURNS trigger AS $$
DECLARE v_excepciones INT; v_descuadres INT;
BEGIN
  SELECT count(*) INTO v_excepciones
    FROM excepcion_conciliacion e
    JOIN conciliacion c ON c.id = e.conciliacion_id
   WHERE e.estado <> 'RESUELTA' AND c.fecha_conciliacion::date = NEW.fecha;
  SELECT count(*) INTO v_descuadres
    FROM conciliacion_custodia WHERE fecha = NEW.fecha AND estado = 'DESCUADRADA';
  IF NEW.cuadrado AND (v_excepciones > 0 OR v_descuadres > 0) THEN
    RAISE EXCEPTION 'R-BIL-12: no se puede cuadrar el % (excepciones=%, descuadres=%)',
                    NEW.fecha, v_excepciones, v_descuadres;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_cierre_diario_valido
  BEFORE INSERT OR UPDATE ON cierre_diario
  FOR EACH ROW EXECUTE FUNCTION fn_bil_validar_cierre_diario();

-- R-BIL-13 · condiciones para cerrar una billetera
CREATE OR REPLACE FUNCTION fn_bil_validar_cierre_cuenta() RETURNS trigger AS $$
DECLARE v_bloqueos INT; v_retenciones INT; v_saldo NUMERIC(16,2);
BEGIN
  IF NEW.estado <> 'CERRADA' THEN RETURN NEW; END IF;
  SELECT count(*) INTO v_bloqueos FROM bloqueo_saldo
    WHERE cuenta_billetera_id = NEW.id AND estado = 'VIGENTE';
  SELECT count(*) INTO v_retenciones FROM retencion_saldo
    WHERE cuenta_billetera_id = NEW.id AND estado = 'VIGENTE';
  v_saldo := NEW.saldo_disponible + NEW.saldo_retenido;
  IF v_bloqueos > 0 OR v_retenciones > 0 OR v_saldo <> 0 THEN
    RAISE EXCEPTION 'R-BIL-13: cuenta % no cerrable (bloqueos=%, retenciones=%, saldo=%)',
                    NEW.id, v_bloqueos, v_retenciones, v_saldo;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_cuenta_cierre_valido
  BEFORE UPDATE OF estado ON cuenta_billetera
  FOR EACH ROW EXECUTE FUNCTION fn_bil_validar_cierre_cuenta();

-- R-BIL-14 · un oficio, un bloqueo
ALTER TABLE bloqueo_saldo
  ADD CONSTRAINT uq_bloqueo_oficio UNIQUE (numero_oficio);

-- R-BIL-15 · una transacción se reversa una sola vez
CREATE UNIQUE INDEX uq_reverso_original
  ON reverso_transaccion (transaccion_original_id)
  WHERE estado <> 'RECHAZADO';

-- R-BIL-21 · QR interno: el dinámico fija importe y vencimiento y se usa una vez
--
-- Un QR dinámico es una promesa de cobro por un importe y hasta un momento: sin
-- los dos no es dinámico. Uno estático (el del comercio, el de la persona) no
-- fija importe y no se consume. "Usado" solo se puede decir con la transacción
-- que lo saldó, y esa transacción no puede saldar dos QR.
ALTER TABLE qr_transferencia
  ADD CONSTRAINT ck_qr_modalidad CHECK (
      (modalidad = 'DINAMICO' AND monto IS NOT NULL AND expira_en IS NOT NULL)
   OR (modalidad = 'ESTATICO' AND monto IS NULL)
  ),
  ADD CONSTRAINT ck_qr_uso CHECK (
      (estado = 'USADO') = (transaccion_id IS NOT NULL AND usado_en IS NOT NULL)
  ),
  ADD CONSTRAINT ck_qr_estatico_no_se_consume CHECK (
      modalidad = 'DINAMICO' OR estado <> 'USADO'
  );

CREATE TRIGGER tg_qr_moneda
  BEFORE INSERT OR UPDATE OF moneda ON qr_transferencia
  FOR EACH ROW EXECUTE FUNCTION fn_bil_moneda_orden();

-- R-BIL-22 · una discrepancia con el proveedor que menciona importes, menciona su moneda
ALTER TABLE discrepancia_proveedor
  ADD CONSTRAINT ck_discrepancia_moneda CHECK (
      (monto_esperado IS NULL AND monto_informado IS NULL) OR moneda IS NOT NULL
  );
-- R-BIL-17 · cuenta de destino: unicidad por hash y una sola principal
ALTER TABLE cuenta_bancaria_beneficiario
  ADD CONSTRAINT uq_cuenta_benef_hash UNIQUE (usuario_id, hash_numero_cuenta),
  ADD CONSTRAINT ck_cuenta_benef_hash_completo CHECK (length(hash_numero_cuenta) = 64),
  ADD CONSTRAINT ck_cuenta_benef_verificada CHECK (
        estado_verificacion <> 'VERIFICADA' OR verificada_en IS NOT NULL);

-- R10-14 (EJEC10, 2026-12-02) · VERIFICADA exige la referencia del VERIFICADOR de titularidad. El propio
-- titular no verifica su cuenta (regla 91.3.3); las autodeclaradas de antes las corrige
-- sql/15_infra/correccion_r1014_cuentas_autodeclaradas.sql antes de que llegue este CHECK.
ALTER TABLE cuenta_bancaria_beneficiario
  ADD CONSTRAINT ck_cuenta_benef_verificada_ref CHECK (
        estado_verificacion <> 'VERIFICADA' OR verificacion_ref IS NOT NULL);

CREATE UNIQUE INDEX uq_cuenta_benef_principal
  ON cuenta_bancaria_beneficiario (usuario_id)
  WHERE (es_principal);

-- R-BIL-27 · cuatro ojos reales en el reverso (P-13): la solicitud guarda a quien
-- la pidio; la autorizacion, a otra persona. Ejecutada exige autorizador y reverso; rechazada, quien y por que; caducada,
-- por que (la cierra el sistema al querer autorizarla, si quien la pidio tiene parte en la transaccion).
-- Los estados se declaran también acá porque una base existente no vuelve a crear la tabla.
ALTER TABLE solicitud_reverso DROP CONSTRAINT IF EXISTS ck_solicitud_reverso_estado;
ALTER TABLE solicitud_reverso
  ADD CONSTRAINT ck_solicitud_reverso_estado
    CHECK (estado IN ('CADUCADA', 'EJECUTADA', 'RECHAZADA', 'SOLICITADA'));
ALTER TABLE solicitud_reverso
  ADD CONSTRAINT ck_solicitud_reverso_cuatro_ojos CHECK (
      autorizada_por IS NULL OR autorizada_por <> solicitada_por
  ),
  ADD CONSTRAINT ck_solicitud_reverso_resuelta CHECK (
      (estado = 'SOLICITADA' AND autorizada_por IS NULL
         AND reverso_transaccion_id IS NULL AND resuelta_en IS NULL)
   OR (estado = 'EJECUTADA' AND autorizada_por IS NOT NULL
         AND reverso_transaccion_id IS NOT NULL AND resuelta_en IS NOT NULL)
   OR (estado IN ('RECHAZADA', 'CADUCADA') AND autorizada_por IS NULL
         AND reverso_transaccion_id IS NULL AND resuelta_en IS NOT NULL)
  ),
  ADD CONSTRAINT ck_solicitud_reverso_rechazo CHECK (
      (estado = 'RECHAZADA') = (rechazada_por IS NOT NULL)
      AND (estado IN ('RECHAZADA', 'CADUCADA')) = (motivo_rechazo IS NOT NULL)
  );

CREATE UNIQUE INDEX uq_solicitud_reverso_viva
  ON solicitud_reverso (transaccion_original_id)
  WHERE estado = 'SOLICITADA';
-- R-BIL-28 · un reembolso por pago y clave (F1.L1.M09). Parcial porque las filas de
-- antes no tienen clave; toda solicitud nueva la escribe. Un SELECT previo no alcanza:
-- entre el SELECT y el INSERT entra el duplicado (regla 91.2.4).
CREATE UNIQUE INDEX uq_reembolso_clave
  ON reembolso (pago_id, clave_idempotencia)
  WHERE clave_idempotencia IS NOT NULL;

-- R-PUB-15 · una impresion por clave (F1.L5.M29, regla 91.1.4). Parcial porque las filas de antes no tienen
-- clave; el reintento con la misma clave devuelve la impresion original y no vuelve a cobrar. Un SELECT previo
-- no alcanza: entre el SELECT y el INSERT entra el duplicado (regla 91.2.4).
CREATE UNIQUE INDEX uq_impresion_clave
  ON impresion_anuncio (clave_idempotencia)
  WHERE clave_idempotencia IS NOT NULL;

-- R-PUB-16 · un clic por clave (F1.L5.M29, regla 91.1.4). Mismo criterio que R-PUB-15.
CREATE UNIQUE INDEX uq_clic_clave
  ON clic_anuncio (clave_idempotencia)
  WHERE clave_idempotencia IS NOT NULL;

-- R-BIL-29 · moneda al lado del importe (F1.L1.M12). Se declara aca y no en el modelo
-- porque la columna llega a las bases existentes por 15_infra/columnas_agregadas.sql,
-- que corre DESPUES de las tablas: este bloque corre despues de los dos. NULL solo en
-- las filas de antes; CU-19 copia la moneda del pago en toda fila nueva.
ALTER TABLE reembolso
  ADD CONSTRAINT ck_reembolso_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));
ALTER TABLE disputa_pago
  ADD CONSTRAINT ck_disputa_pago_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));
ALTER TABLE conciliacion
  ADD CONSTRAINT ck_conciliacion_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));
ALTER TABLE excepcion_conciliacion
  ADD CONSTRAINT ck_excepcion_conciliacion_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));
ALTER TABLE extracto_bancario
  ADD CONSTRAINT ck_extracto_bancario_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));
-- EJEC-7 (UX-P-02, 2026-12-01) · cierre_diario.moneda, mismo patron: NULL solo en los
-- cierres de antes y en un dia sin recaudo; CU-51 guarda la del recaudo que informa aportes.
ALTER TABLE cierre_diario
  ADD CONSTRAINT ck_cierre_diario_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));
-- EJEC-7b (B-10, 2026-12-02) · liquidacion_ingresos.moneda, mismo patron: NULL solo en las
-- liquidaciones de antes y en un mes sin movimientos; CU-35 guarda la unica moneda del mes.
ALTER TABLE liquidacion_ingresos
  ADD CONSTRAINT ck_liquidacion_ingresos_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));
-- EJEC-7c (P-27 de Pablo, 2026-12-02) · un mes con dos monedas se liquida POR SEPARADO, una
-- liquidacion por moneda y sin tipo de cambio. La unicidad pasa de (periodo) a (moneda, periodo)
-- NULLS NOT DISTINCT, que el modelo genera desde <<UQ+moneda>> en 30_indices; aca se retira el
-- unico viejo, que impedia la segunda moneda del mismo mes. Un mes vacio (moneda NULL) sigue
-- siendo uno solo.
DROP INDEX IF EXISTS tarifas.uq_liquidacion_ingresos_periodo;
-- Y un mes cerrado sin movimientos (moneda NULL) es el mes ENTERO: no convive con liquidaciones
-- por moneda del mismo periodo, ni al reves (NULLS NOT DISTINCT no lo impide: (NULL, p) y (BOB, p)
-- son claves distintas). btree_gist ya esta instalado (00_extensiones).
ALTER TABLE liquidacion_ingresos DROP CONSTRAINT IF EXISTS ex_liquidacion_ingresos_mes_vacio;
ALTER TABLE liquidacion_ingresos
  ADD CONSTRAINT ex_liquidacion_ingresos_mes_vacio
  EXCLUDE USING gist (periodo WITH =, (moneda IS NULL) WITH <>);
-- EJEC-7b (B-10, 2026-12-02) · cumplimiento, mismo patron. entorno_prueba_regulado.moneda:
-- NULL hasta que cumplimiento la cargue con procedencia (dato regulatorio, DECISION_REQUIRED;
-- no se siembra ni se supone BOB). reclamo_cliente.moneda: la que declara CU-52 junto al monto;
-- NULL en los de antes y en un monto sin moneda (A-7). reporte_regulatorio.moneda: CU-43 la
-- escribe con la moneda de lo que suma (monto_equivalente_usd: USD); NULL en los de antes.
ALTER TABLE entorno_prueba_regulado
  ADD CONSTRAINT ck_entorno_prueba_regulado_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));
ALTER TABLE reclamo_cliente
  ADD CONSTRAINT ck_reclamo_cliente_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));
ALTER TABLE reporte_regulatorio
  ADD CONSTRAINT ck_reporte_regulatorio_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));
-- EJEC-7b (B-10, 2026-12-02) · organizador.moneda, mismo patron: la del limite de monto del
-- nivel. NULL hasta que CU-92 la guarde con el limite que la trae; el limite inicial de CU-90
-- no tiene moneda con procedencia (regla 97.5.4, DECISION_REQUIRED): no se supone BOB.
ALTER TABLE organizador.organizador
  ADD CONSTRAINT ck_organizador_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));

-- R7-26 (EJEC-7b) · el dominio también en las columnas de moneda NOT NULL que la aplicación
-- convierte con Moneda.valueOf / MonedaEnum.fromValue: un código fuera de BOB/USD hoy da un 500
-- en una respuesta que exige `moneda`. Con chequeo previo: sobre una base con datos fuera de
-- dominio, `aplicar` corta con el conteo y la consulta que los lista, en vez de un error genérico.
DO $chequeo_ck_deuda_participante_moneda$
DECLARE v_fuera INT;
BEGIN
  SELECT count(*) INTO v_fuera FROM garantia.deuda_participante WHERE moneda NOT IN ('BOB', 'USD');
  IF v_fuera > 0 THEN
    RAISE EXCEPTION 'R-BIL-29: % fila(s) de garantia.deuda_participante con moneda fuera de BOB/USD; no se crea ck_deuda_participante_moneda. Listarlas: SELECT moneda, count(*) FROM garantia.deuda_participante WHERE moneda NOT IN (''BOB'', ''USD'') GROUP BY 1', v_fuera;
  END IF;
END $chequeo_ck_deuda_participante_moneda$;
ALTER TABLE garantia.deuda_participante
  ADD CONSTRAINT ck_deuda_participante_moneda CHECK (moneda IN ('BOB', 'USD'));
DO $chequeo_ck_tarifario_moneda_base$
DECLARE v_fuera INT;
BEGIN
  SELECT count(*) INTO v_fuera FROM catalogo.tarifario WHERE moneda_base NOT IN ('BOB', 'USD');
  IF v_fuera > 0 THEN
    RAISE EXCEPTION 'R-BIL-29: % fila(s) de catalogo.tarifario con moneda_base fuera de BOB/USD; no se crea ck_tarifario_moneda_base. Listarlas: SELECT moneda_base, count(*) FROM catalogo.tarifario WHERE moneda_base NOT IN (''BOB'', ''USD'') GROUP BY 1', v_fuera;
  END IF;
END $chequeo_ck_tarifario_moneda_base$;
ALTER TABLE catalogo.tarifario
  ADD CONSTRAINT ck_tarifario_moneda_base CHECK (moneda_base IN ('BOB', 'USD'));
DO $chequeo_ck_posicion_inversion_moneda$
DECLARE v_fuera INT;
BEGIN
  SELECT count(*) INTO v_fuera FROM inversiones.posicion_inversion WHERE moneda NOT IN ('BOB', 'USD');
  IF v_fuera > 0 THEN
    RAISE EXCEPTION 'R-BIL-29: % fila(s) de inversiones.posicion_inversion con moneda fuera de BOB/USD; no se crea ck_posicion_inversion_moneda. Listarlas: SELECT moneda, count(*) FROM inversiones.posicion_inversion WHERE moneda NOT IN (''BOB'', ''USD'') GROUP BY 1', v_fuera;
  END IF;
END $chequeo_ck_posicion_inversion_moneda$;
ALTER TABLE inversiones.posicion_inversion
  ADD CONSTRAINT ck_posicion_inversion_moneda CHECK (moneda IN ('BOB', 'USD'));
DO $chequeo_ck_limite_operativo_billetera_moneda$
DECLARE v_fuera INT;
BEGIN
  SELECT count(*) INTO v_fuera FROM catalogo.limite_operativo_billetera WHERE moneda NOT IN ('BOB', 'USD');
  IF v_fuera > 0 THEN
    RAISE EXCEPTION 'R-BIL-29: % fila(s) de catalogo.limite_operativo_billetera con moneda fuera de BOB/USD; no se crea ck_limite_operativo_billetera_moneda. Listarlas: SELECT moneda, count(*) FROM catalogo.limite_operativo_billetera WHERE moneda NOT IN (''BOB'', ''USD'') GROUP BY 1', v_fuera;
  END IF;
END $chequeo_ck_limite_operativo_billetera_moneda$;
ALTER TABLE catalogo.limite_operativo_billetera
  ADD CONSTRAINT ck_limite_operativo_billetera_moneda CHECK (moneda IN ('BOB', 'USD'));
DO $chequeo_ck_transaccion_billetera_moneda$
DECLARE v_fuera INT;
BEGIN
  SELECT count(*) INTO v_fuera FROM nucleo_financiero.transaccion_billetera WHERE moneda NOT IN ('BOB', 'USD');
  IF v_fuera > 0 THEN
    RAISE EXCEPTION 'R-BIL-29: % fila(s) de nucleo_financiero.transaccion_billetera con moneda fuera de BOB/USD; no se crea ck_transaccion_billetera_moneda. Listarlas: SELECT moneda, count(*) FROM nucleo_financiero.transaccion_billetera WHERE moneda NOT IN (''BOB'', ''USD'') GROUP BY 1', v_fuera;
  END IF;
END $chequeo_ck_transaccion_billetera_moneda$;
ALTER TABLE nucleo_financiero.transaccion_billetera
  ADD CONSTRAINT ck_transaccion_billetera_moneda CHECK (moneda IN ('BOB', 'USD'));

-- R-BIL-30 · una sola salida por estado (F1.L1.M08). El pago y el reembolso son
-- append-only (R-AUD-01); su estado cambia agregando una fila de historial. Dos
-- transiciones simultaneas desde el mismo estado chocan aca, no en un if previo.
CREATE UNIQUE INDEX uq_historial_estado_pago_salida
  ON historial_estado_pago (pago_id, estado_anterior);
CREATE UNIQUE INDEX uq_historial_estado_reembolso_salida
  ON historial_estado_reembolso (reembolso_id, estado_anterior);

-- R-BIL-56 · un reembolso rechazado dice por qué, y de ese estado no sale (condición 160). Que lo ejecuten y lo rechacen a la
-- vez lo resuelve uq_historial_estado_reembolso_salida: de SOLICITADO se sale una sola vez. El motivo se le pide a la persona: el
-- cierre automatico (la cuota se reverso, o termino el grupo) no tiene quien, y su causa queda en la bitacora.
ALTER TABLE historial_estado_reembolso DROP CONSTRAINT IF EXISTS ck_historial_estado_reembolso_rechazo;
ALTER TABLE historial_estado_reembolso
  ADD CONSTRAINT ck_historial_estado_reembolso_rechazo CHECK (
      estado_anterior <> 'RECHAZADO'
      AND (estado_nuevo <> 'RECHAZADO' OR ejecutado_por IS NULL OR motivo IS NOT NULL)
  );

-- R-BIL-58 · el caso de origen va entero o no va. Sin clave foranea: el reclamo es de `cumplimiento` y el ticket de `conversaciones`.
ALTER TABLE aportes.reembolso DROP CONSTRAINT IF EXISTS ck_reembolso_origen_entero;
ALTER TABLE aportes.reembolso ADD CONSTRAINT ck_reembolso_origen_entero CHECK ((origen_clase IS NULL) = (origen_id IS NULL));

-- ALR-75 · reembolsos aprobados que el libro todavía no confirmó: la plata figura en camino y puede haberse trabado (un reintento
-- que no sale, o el mensaje en la cola muerta). Solo cuántos y desde cuándo.
CREATE OR REPLACE FUNCTION aportes.fn_ops_reembolsos_sin_confirmar(p_minutos INTEGER)
RETURNS TABLE (cuantos BIGINT, desde TIMESTAMPTZ) AS $$
  SELECT count(*), min(h.fecha_hora)
    FROM aportes.historial_estado_reembolso h
   WHERE h.estado_nuevo = 'APROBADO'
     AND h.fecha_hora <= now() - make_interval(mins => p_minutos)
     AND NOT EXISTS (SELECT 1 FROM aportes.historial_estado_reembolso d
                      WHERE d.reembolso_id = h.reembolso_id AND d.estado_anterior = 'APROBADO')
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;
REVOKE ALL ON FUNCTION aportes.fn_ops_reembolsos_sin_confirmar(INTEGER) FROM PUBLIC;
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'rol_alarmas') THEN
    GRANT EXECUTE ON FUNCTION aportes.fn_ops_reembolsos_sin_confirmar(INTEGER) TO rol_alarmas;
  END IF;
END $$;

-- R-BIL-57 · quien pagó la cuota no decide su reembolso. SECURITY DEFINER de alcance mínimo: contesta sin depender de las
-- políticas de fila de la sesión. Retirar el propio pedido sigue permitido. Un pago automático no dice quién pagó: eso lo
-- comprueba el servicio con `grupos`.
CREATE OR REPLACE FUNCTION aportes.fn_apo_reembolso_de_otra_persona() RETURNS trigger AS $$
BEGIN
  IF NEW.ejecutado_por IS NOT NULL AND EXISTS (
       SELECT 1 FROM aportes.reembolso r JOIN aportes.pago p ON p.id = r.pago_id
        WHERE r.id = NEW.reembolso_id AND p.registrado_por = NEW.ejecutado_por
          AND (NEW.estado_nuevo <> 'RECHAZADO' OR r.solicitado_por <> NEW.ejecutado_por)) THEN
    RAISE EXCEPTION 'R-BIL-57: quien pago la cuota no decide el reembolso %', NEW.reembolso_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp;

DROP TRIGGER IF EXISTS tg_reembolso_de_otra_persona ON historial_estado_reembolso;
CREATE TRIGGER tg_reembolso_de_otra_persona
  BEFORE INSERT ON historial_estado_reembolso
  FOR EACH ROW EXECUTE FUNCTION aportes.fn_apo_reembolso_de_otra_persona();
-- R-BIL-36 · el aviso de la pasarela se cierra una sola vez (F1.L1.M08, parte webhook): se sale de RECIBIDO por un
-- solo estado, y dos procesamientos simultaneos del mismo aviso chocan aca, no en un if previo.
CREATE UNIQUE INDEX uq_historial_estado_webhook_salida
  ON historial_estado_webhook (webhook_id, estado_anterior);

-- R-BIL-31 · un alta de proveedor por clave (F1.L1.M09). Parcial por las filas de antes,
-- que no la tienen; toda alta nueva la escribe (CU-99).
CREATE UNIQUE INDEX uq_proveedor_pago_clave
  ON proveedor_pago (clave_idempotencia)
  WHERE clave_idempotencia IS NOT NULL;

-- R-BIL-32 · cuatro ojos en el bloqueo por autoridad (F1.L1.M10). registrado_por llega
-- por 15_infra/columnas_agregadas.sql; NULL solo en las filas de antes.
ALTER TABLE bloqueo_saldo
  ADD CONSTRAINT ck_bloqueo_saldo_cuatro_ojos
  CHECK (levantada_por IS NULL OR registrado_por IS NULL OR levantada_por <> registrado_por);

-- R-BIL-41 · la plata que la pasarela confirmó y no se pudo acreditar (E6, condición 74). Lo recibido es un hecho: no se
-- edita ni se borra. Sale de PENDIENTE una sola vez, y a la cuota solo con el pago que la acreditó.
ALTER TABLE pago_sin_aplicar
  ADD CONSTRAINT ck_pago_sin_aplicar_importe CHECK (
        (monto IS NULL AND moneda IS NULL AND motivo = 'IMPORTE_ILEGIBLE')
     OR (monto > 0 AND moneda IN ('BOB', 'USD') AND motivo <> 'IMPORTE_ILEGIBLE')),
  ADD CONSTRAINT ck_pago_sin_aplicar_orden CHECK (
        (orden_cobro_id IS NULL AND motivo IN ('ORDEN_INEXISTENTE', 'IMPORTE_DISTINTO', 'IMPORTE_ILEGIBLE'))
     OR (orden_cobro_id IS NOT NULL AND motivo <> 'ORDEN_INEXISTENTE')),
  ADD CONSTRAINT ck_pago_sin_aplicar_cierre CHECK (
        (estado = 'PENDIENTE' AND resuelto_en IS NULL AND pago_id IS NULL)
     OR (estado = 'APLICADO' AND resuelto_en IS NOT NULL AND pago_id IS NOT NULL)
     OR (estado = 'ANULADO' AND resuelto_en IS NOT NULL AND pago_id IS NULL));
CREATE UNIQUE INDEX uq_pago_sin_aplicar_pago
  ON pago_sin_aplicar (pago_id) WHERE pago_id IS NOT NULL;

CREATE OR REPLACE FUNCTION fn_bil_sellar_pago_sin_aplicar() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'R-BIL-41: un pago sin aplicar no se borra';
  ELSIF TG_OP = 'INSERT' THEN
    IF NEW.estado <> 'PENDIENTE' THEN
      RAISE EXCEPTION 'R-BIL-41: un pago sin aplicar nace PENDIENTE';
    END IF;
  ELSIF OLD.estado <> 'PENDIENTE' THEN
    RAISE EXCEPTION 'R-BIL-41: el pago sin aplicar % ya esta resuelto', OLD.id;
  ELSIF to_jsonb(NEW) - ARRAY['estado', 'pago_id', 'resuelto_en']
        IS DISTINCT FROM to_jsonb(OLD) - ARRAY['estado', 'pago_id', 'resuelto_en'] THEN
    RAISE EXCEPTION 'R-BIL-41: lo recibido no se edita, solo se resuelve';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;
CREATE TRIGGER tg_pago_sin_aplicar_sellado
  BEFORE INSERT OR UPDATE OR DELETE ON pago_sin_aplicar
  FOR EACH ROW EXECUTE FUNCTION fn_bil_sellar_pago_sin_aplicar();

ALTER TABLE resolucion_pago_sin_aplicar
  ADD CONSTRAINT ck_resolucion_pago_sin_aplicar_cuatro_ojos CHECK (revisada_por IS NULL OR revisada_por <> propuesta_por),
  ADD CONSTRAINT ck_resolucion_pago_sin_aplicar_revision CHECK (
        (estado = 'PENDIENTE' AND revisada_por IS NULL AND revisada_en IS NULL)
     OR (estado <> 'PENDIENTE' AND revisada_por IS NOT NULL AND revisada_en IS NOT NULL)),
  ADD CONSTRAINT ck_resolucion_pago_sin_aplicar_rechazo CHECK (estado <> 'RECHAZADA' OR motivo_rechazo IS NOT NULL);
CREATE UNIQUE INDEX uq_resolucion_pago_sin_aplicar_viva
  ON resolucion_pago_sin_aplicar (pago_sin_aplicar_id) WHERE estado = 'PENDIENTE';

CREATE OR REPLACE FUNCTION fn_bil_sellar_resolucion_de_pago() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'R-BIL-41: una resolucion no se borra';
  ELSIF TG_OP = 'INSERT' THEN
    IF NEW.estado <> 'PENDIENTE' THEN
      RAISE EXCEPTION 'R-BIL-41: una resolucion nace PENDIENTE';
    END IF;
  ELSIF OLD.estado <> 'PENDIENTE' THEN
    RAISE EXCEPTION 'R-BIL-41: esa resolucion ya esta revisada';
  ELSIF to_jsonb(NEW) - ARRAY['estado', 'revisada_por', 'revisada_en', 'motivo_rechazo']
        IS DISTINCT FROM to_jsonb(OLD) - ARRAY['estado', 'revisada_por', 'revisada_en', 'motivo_rechazo'] THEN
    RAISE EXCEPTION 'R-BIL-41: de una resolucion solo se escribe su revision';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;
CREATE TRIGGER tg_resolucion_pago_sin_aplicar_sellada
  BEFORE INSERT OR UPDATE OR DELETE ON resolucion_pago_sin_aplicar
  FOR EACH ROW EXECUTE FUNCTION fn_bil_sellar_resolucion_de_pago();

-- R-BIL-42 · la recarga que el banco cobró y no se pudo sumar al saldo (E6, condición 123). Mismas reglas que R-BIL-41, en
-- el esquema de la billetera: un servicio no escribe en el de otro.
ALTER TABLE nucleo_financiero.recarga_sin_acreditar
  ADD CONSTRAINT ck_recarga_sin_acreditar_cierre CHECK (
        (estado = 'PENDIENTE' AND resuelta_en IS NULL AND transaccion_id IS NULL)
     OR (estado = 'ACREDITADA' AND resuelta_en IS NOT NULL AND transaccion_id IS NOT NULL)
     OR (estado = 'ANULADA' AND resuelta_en IS NOT NULL AND transaccion_id IS NULL));
CREATE UNIQUE INDEX uq_recarga_sin_acreditar_transaccion
  ON nucleo_financiero.recarga_sin_acreditar (transaccion_id) WHERE transaccion_id IS NOT NULL;

CREATE OR REPLACE FUNCTION fn_bil_sellar_recarga_sin_acreditar() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'R-BIL-42: una recarga sin acreditar no se borra';
  ELSIF TG_OP = 'INSERT' THEN
    IF NEW.estado <> 'PENDIENTE' THEN
      RAISE EXCEPTION 'R-BIL-42: una recarga sin acreditar nace PENDIENTE';
    END IF;
  ELSIF OLD.estado <> 'PENDIENTE' THEN
    RAISE EXCEPTION 'R-BIL-42: la recarga sin acreditar % ya esta resuelta', OLD.id;
  ELSIF to_jsonb(NEW) - ARRAY['estado', 'transaccion_id', 'resuelta_en']
        IS DISTINCT FROM to_jsonb(OLD) - ARRAY['estado', 'transaccion_id', 'resuelta_en'] THEN
    RAISE EXCEPTION 'R-BIL-42: lo recibido no se edita, solo se resuelve';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;
CREATE TRIGGER tg_recarga_sin_acreditar_sellada
  BEFORE INSERT OR UPDATE OR DELETE ON nucleo_financiero.recarga_sin_acreditar
  FOR EACH ROW EXECUTE FUNCTION fn_bil_sellar_recarga_sin_acreditar();

ALTER TABLE nucleo_financiero.resolucion_recarga_sin_acreditar
  ADD CONSTRAINT ck_resolucion_recarga_cuatro_ojos CHECK (revisada_por IS NULL OR revisada_por <> propuesta_por),
  ADD CONSTRAINT ck_resolucion_recarga_revision CHECK (
        (estado = 'PENDIENTE' AND revisada_por IS NULL AND revisada_en IS NULL)
     OR (estado <> 'PENDIENTE' AND revisada_por IS NOT NULL AND revisada_en IS NOT NULL)),
  ADD CONSTRAINT ck_resolucion_recarga_rechazo CHECK (estado <> 'RECHAZADA' OR motivo_rechazo IS NOT NULL);
CREATE UNIQUE INDEX uq_resolucion_recarga_sin_acreditar_viva
  ON nucleo_financiero.resolucion_recarga_sin_acreditar (recarga_sin_acreditar_id) WHERE estado = 'PENDIENTE';

CREATE OR REPLACE FUNCTION fn_bil_sellar_resolucion_de_recarga() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'R-BIL-42: una resolucion no se borra';
  ELSIF TG_OP = 'INSERT' THEN
    IF NEW.estado <> 'PENDIENTE' THEN
      RAISE EXCEPTION 'R-BIL-42: una resolucion nace PENDIENTE';
    END IF;
  ELSIF OLD.estado <> 'PENDIENTE' THEN
    RAISE EXCEPTION 'R-BIL-42: esa resolucion ya esta revisada';
  ELSIF to_jsonb(NEW) - ARRAY['estado', 'revisada_por', 'revisada_en', 'motivo_rechazo']
        IS DISTINCT FROM to_jsonb(OLD) - ARRAY['estado', 'revisada_por', 'revisada_en', 'motivo_rechazo'] THEN
    RAISE EXCEPTION 'R-BIL-42: de una resolucion solo se escribe su revision';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;
CREATE TRIGGER tg_resolucion_recarga_sellada
  BEFORE INSERT OR UPDATE OR DELETE ON nucleo_financiero.resolucion_recarga_sin_acreditar
  FOR EACH ROW EXECUTE FUNCTION fn_bil_sellar_resolucion_de_recarga();

-- Las vencidas que todavía se le preguntan al banco: pocas entre muchas ya cerradas.
CREATE INDEX ix_orden_recarga_por_preguntar
  ON nucleo_financiero.orden_recarga (expira_en) WHERE estado IN ('PENDIENTE', 'EXPIRADA');

-- R-BIL-33 · una transacción, su asiento (R7-14, EJEC-7). El 1:1 entre billetera y mayor no
-- puede depender de que hoy haya solo dos escritores (ConsumoDeAportes y CU-14): si dos
-- transacciones apuntaran al mismo asiento, reversar una revertiría el asiento entero
-- (sobre-reversa) y la otra chocaría con R-AUD-15. Parcial: las transacciones sin asiento
-- (una transferencia entre personas) quedan fuera. Con chequeo previo, como R-AUD-15.
DO $chequeo_r_bil_33$
DECLARE v_dup INT;
BEGIN
  SELECT count(*) INTO v_dup FROM (
    SELECT asiento_contable_id FROM transaccion_billetera
     WHERE asiento_contable_id IS NOT NULL
     GROUP BY asiento_contable_id HAVING count(*) > 1) d;
  IF v_dup > 0 THEN
    RAISE EXCEPTION 'R-BIL-33: % asiento(s) enlazados por más de una transacción de billetera; no se crea uq_transaccion_billetera_asiento. Listarlos: SELECT asiento_contable_id, count(*) FROM transaccion_billetera WHERE asiento_contable_id IS NOT NULL GROUP BY 1 HAVING count(*) > 1', v_dup;
  END IF;
END $chequeo_r_bil_33$;
CREATE UNIQUE INDEX uq_transaccion_billetera_asiento
  ON transaccion_billetera (asiento_contable_id)
  WHERE asiento_contable_id IS NOT NULL;

-- R-BIL-34 · saldo por socio (MKT Ola 2, ADR-065): la cuenta SOCIO_COMERCIAL lleva su socio,
-- ninguna otra lo lleva, y hay una viva por socio y moneda. pagarAlAliado la abre si falta: sin
-- el indice, dos aperturas simultaneas partirian el saldo del socio en dos cuentas.
ALTER TABLE nucleo_financiero.cuenta_billetera
  ADD CONSTRAINT ck_cuenta_billetera_socio_coherente CHECK (
        (tipo = 'SOCIO_COMERCIAL') = (socio_comercial_id IS NOT NULL));
CREATE UNIQUE INDEX uq_cuenta_billetera_socio_moneda
  ON nucleo_financiero.cuenta_billetera (socio_comercial_id, moneda)
  WHERE tipo = 'SOCIO_COMERCIAL' AND estado <> 'CERRADA';

-- R-BIL-35 · cuenta del negocio de un socio (MKT Ola 2, CU-149): de una persona o de un socio,
-- exactamente uno. Que la misma cuenta (por su hash) no se registre para dos socios ni dos veces
-- para el mismo lo hace YA uq_instrumento_fondeo_usuario_id_hash_identificador: es NULLS NOT
-- DISTINCT y en la fila de un socio usuario_id es NULL. Una cuenta bancaria es de un solo negocio
-- (decision A2-12, a confirmar con cumplimiento): compartirla entre socios es el patron de fraude.
ALTER TABLE nucleo_financiero.instrumento_fondeo
  ADD CONSTRAINT ck_instrumento_fondeo_un_titular CHECK (num_nonnulls(usuario_id, socio_comercial_id) = 1);

-- R-BIL-37 · la comision de Pasanaku viaja como linea aparte del mismo QR (H3.S8.M3, D21) y nunca sale del pozo: la
-- cuota que llega al pozo es monto_exacto - monto_comision, y esa resta tiene que quedar positiva. Una orden sin
-- comision (0, todas las de antes) no cambia. La comision mayor que cero trae su cotizacion de `tarifas` (referencia
-- logica, sin FK: es de otro servicio): sin cotizacion no hay de donde salga el importe (97.5.4).
ALTER TABLE aportes.orden_cobro
  ADD CONSTRAINT ck_orden_cobro_comision_aparte
  CHECK (monto_comision = 0 OR (monto_comision < monto_exacto AND cotizacion_comision_id IS NOT NULL));

-- R-BIL-38 · la retención de un retiro la cierra solo su orden (F1.L4.M21, IDCU-DINERO-037)
--
-- Sin esto, el titular que pide un retiro podía cerrar su retención por el endpoint genérico y gastar la plata que ya
-- salía hacia su cuenta (doble gasto), o la retención vencía por política con la orden todavía viva. Ahora la base
-- decide: una retención referida por una orden de retiro solo pasa a LIBERADA/VENCIDA si la orden está RECHAZADA y a
-- EJECUTADA si está PAGADA, sea quien sea el que escribe (API, trabajo programado o un UPDATE directo).
CREATE OR REPLACE FUNCTION fn_bil_retencion_de_retiro() RETURNS trigger AS $$
DECLARE v_orden TEXT;
BEGIN
  IF OLD.estado = 'VIGENTE' AND NEW.estado <> 'VIGENTE' THEN
    SELECT estado INTO v_orden FROM orden_retiro WHERE retencion_id = NEW.id;
    IF FOUND THEN
      IF NEW.estado IN ('LIBERADA', 'VENCIDA') AND v_orden <> 'RECHAZADA' THEN
        RAISE EXCEPTION 'R-BIL-38: la retencion de un retiro solo se libera si la orden esta RECHAZADA (esta %)', v_orden;
      END IF;
      IF NEW.estado = 'EJECUTADA' AND v_orden <> 'PAGADA' THEN
        RAISE EXCEPTION 'R-BIL-38: la retencion de un retiro solo se ejecuta si la orden esta PAGADA (esta %)', v_orden;
      END IF;
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_retencion_de_retiro ON retencion_saldo;
CREATE TRIGGER tg_retencion_de_retiro
  BEFORE UPDATE OF estado ON retencion_saldo
  FOR EACH ROW EXECUTE FUNCTION fn_bil_retencion_de_retiro();

-- R-BIL-46 · quien tiene una billetera en la transacción no decide su reverso (condición 105). Se suma a los cuatro ojos
-- (R-BIL-27) y vale para quien pide y para quien autoriza, sea quien sea el que escribe. SECURITY DEFINER de alcance mínimo:
-- contesta una sola pregunta, sin depender de las políticas de fila de la sesión. Los miembros de un negocio y de un grupo no
-- están en esta base (98.1): los comprueba el servicio.
CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_tiene_billetera_en(p_transaccion UUID, p_persona UUID)
RETURNS BOOLEAN AS $$
  SELECT EXISTS (
    SELECT 1 FROM nucleo_financiero.movimiento_billetera m
      JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
     WHERE m.transaccion_id = p_transaccion AND c.usuario_id = p_persona);
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp;
REVOKE ALL ON FUNCTION nucleo_financiero.fn_bil_tiene_billetera_en(UUID, UUID) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION nucleo_financiero.fn_bil_tiene_billetera_en(UUID, UUID) TO svc_nucleo_financiero;

-- Cerrar una solicitud sin ejecutarla no reversa nada: solo se mira a quien la rechaza, salvo que retire la propia. Quien la
-- pidió puede haber pasado a tener parte después, y esa solicitud tiene que poder cerrarse para que otra persona la pida.
CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_solicitud_sin_interes() RETURNS trigger AS $$
BEGIN
  IF NEW.estado IN ('RECHAZADA', 'CADUCADA') THEN
    IF NEW.rechazada_por <> NEW.solicitada_por
       AND nucleo_financiero.fn_bil_tiene_billetera_en(NEW.transaccion_original_id, NEW.rechazada_por) THEN
      RAISE EXCEPTION 'R-BIL-46: quien tiene una billetera en la transaccion % no rechaza su reverso',
        NEW.transaccion_original_id;
    END IF;
    RETURN NEW;
  END IF;
  IF nucleo_financiero.fn_bil_tiene_billetera_en(NEW.transaccion_original_id, NEW.solicitada_por)
     OR nucleo_financiero.fn_bil_tiene_billetera_en(NEW.transaccion_original_id, NEW.autorizada_por) THEN
    RAISE EXCEPTION 'R-BIL-46: quien tiene una billetera en la transaccion % no pide ni autoriza su reverso',
      NEW.transaccion_original_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

DROP TRIGGER IF EXISTS tg_solicitud_reverso_sin_interes ON solicitud_reverso;
CREATE TRIGGER tg_solicitud_reverso_sin_interes
  BEFORE INSERT OR UPDATE ON solicitud_reverso
  FOR EACH ROW EXECUTE FUNCTION nucleo_financiero.fn_bil_solicitud_sin_interes();

CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_reverso_sin_interes() RETURNS trigger AS $$
BEGIN
  IF nucleo_financiero.fn_bil_tiene_billetera_en(NEW.transaccion_original_id, NEW.autorizada_por) THEN
    RAISE EXCEPTION 'R-BIL-46: quien tiene una billetera en la transaccion % no autoriza su reverso',
      NEW.transaccion_original_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

DROP TRIGGER IF EXISTS tg_reverso_transaccion_sin_interes ON reverso_transaccion;
CREATE TRIGGER tg_reverso_transaccion_sin_interes
  BEFORE INSERT ON reverso_transaccion
  FOR EACH ROW EXECUTE FUNCTION nucleo_financiero.fn_bil_reverso_sin_interes();

CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_levanta_otra_persona() RETURNS trigger AS $$
BEGIN
  IF NEW.levantada_por IS NOT NULL AND EXISTS (
       SELECT 1 FROM nucleo_financiero.cuenta_billetera
        WHERE id = NEW.cuenta_billetera_id AND usuario_id = NEW.levantada_por) THEN
    RAISE EXCEPTION 'R-BIL-46: el titular de la billetera no levanta su propio bloqueo %', NEW.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp;

DROP TRIGGER IF EXISTS tg_bloqueo_saldo_levanta_otra ON bloqueo_saldo;
CREATE TRIGGER tg_bloqueo_saldo_levanta_otra
  BEFORE INSERT OR UPDATE ON bloqueo_saldo
  FOR EACH ROW EXECUTE FUNCTION nucleo_financiero.fn_bil_levanta_otra_persona();

-- R-BIL-66 · una sola orden de cobro viva por cuota, y se cierra junto con lo que la deja sin sentido (CU-21). El indice
-- decide la carrera; los disparadores cubren todos los caminos que mueven el saldo (pago, cobertura, condonacion,
-- recargo, retiro, reversa) sin que cada servicio tenga que acordarse. Las vencidas sin marcar salen como EXPIRADA.
-- Cerrar la orden NO rechaza un aviso de pago que llegue despues: la plata recibida sigue el camino de siempre.
CREATE UNIQUE INDEX uq_orden_cobro_viva
  ON aportes.orden_cobro (obligacion_id)
  WHERE estado IN ('GENERADA', 'ENTREGADA', 'ESCANEADA');

CREATE OR REPLACE FUNCTION aportes.fn_bil_cerrar_orden_viva() RETURNS trigger AS $$
DECLARE v_cuota UUID;
BEGIN
  IF TG_TABLE_NAME = 'pago' THEN v_cuota := NEW.obligacion_id; ELSE v_cuota := NEW.id; END IF;
  UPDATE aportes.orden_cobro
     SET estado = CASE WHEN expira_en <= now() THEN 'EXPIRADA' ELSE 'ANULADA' END
   WHERE obligacion_id = v_cuota AND estado IN ('GENERADA', 'ENTREGADA', 'ESCANEADA');
  RETURN NULL;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_obligacion_cierra_orden ON aportes.obligacion_aporte;
CREATE TRIGGER tg_obligacion_cierra_orden
  AFTER UPDATE ON aportes.obligacion_aporte
  FOR EACH ROW
  WHEN (OLD.saldo_pendiente IS DISTINCT FROM NEW.saldo_pendiente
        OR (OLD.estado IS DISTINCT FROM NEW.estado
            AND NEW.estado IN ('PAGADO', 'ANULADO', 'CONDONADO', 'EXONERADO', 'CUBIERTO_POR_GARANTIA')))
  EXECUTE FUNCTION aportes.fn_bil_cerrar_orden_viva();

DROP TRIGGER IF EXISTS tg_pago_en_proceso_cierra_orden ON aportes.pago;
CREATE TRIGGER tg_pago_en_proceso_cierra_orden
  AFTER INSERT ON aportes.pago
  FOR EACH ROW
  WHEN (NEW.estado = 'EN_PROCESO')
  EXECUTE FUNCTION aportes.fn_bil_cerrar_orden_viva();
```

---

## R-LIM — Límites operativos

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-LIM-01 | Ninguna operación se aplica sin evaluar límites; sin límite configurado se deniega | Límites BCB · UIF | [[CU-40 Evaluar límites antes de una operación]] |
| R-LIM-02 | Un consumo por cuenta, límite y ventana | Consistencia | [[CU-40 Evaluar límites antes de una operación]] |
| R-LIM-03 | Los límites se versionan por vigencia y no se borran | Reproducibilidad | [[CU-40 Evaluar límites antes de una operación]] |

```sql
-- R-LIM-01 · denegar por omisión
CREATE OR REPLACE FUNCTION fn_lim_evaluar(
    p_cuenta UUID, p_concepto TEXT, p_monto NUMERIC) RETURNS VOID AS $$
DECLARE v_nivel TEXT; v_lim RECORD; v_acumulado NUMERIC; v_hay BOOLEAN := FALSE;
BEGIN
  SELECT nivel_debida_diligencia INTO v_nivel
    FROM cuenta_billetera WHERE id = p_cuenta;

  FOR v_lim IN
      SELECT * FROM limite_operativo_billetera
       WHERE concepto = p_concepto AND nivel_debida_diligencia = v_nivel
         AND activo AND vigente_desde <= current_date
         AND (vigente_hasta IS NULL OR vigente_hasta >= current_date)
  LOOP
    v_hay := TRUE;
    -- Si no hay fila de consumo, la variable queda en NULL y la comparación
    -- devuelve NULL: el límite dejaría de aplicarse en la primera operación de
    -- la ventana. Se inicializa en cero de forma explícita.
    v_acumulado := 0;
    -- FOR UPDATE por el mismo motivo que en fn_bil_recalcular_saldos: leer el
    -- acumulado sin bloquear la fila permite que dos operaciones simultáneas
    -- lean el mismo valor y ambas pasen el tope diario. Un límite que se evade
    -- corriendo dos veces el mismo request no es un límite.
    SELECT COALESCE(monto_acumulado, 0) INTO v_acumulado
      FROM consumo_limite
     WHERE cuenta_billetera_id = p_cuenta AND limite_id = v_lim.id
       AND now() BETWEEN ventana_inicio AND ventana_fin
       FOR UPDATE;
    v_acumulado := COALESCE(v_acumulado, 0);
    IF v_lim.monto_maximo IS NOT NULL
       AND v_acumulado + p_monto > v_lim.monto_maximo THEN
      RAISE EXCEPTION 'R-LIM-01: límite % (%) superado: disponible %',
        v_lim.concepto, v_lim.ventana, v_lim.monto_maximo - v_acumulado;
    END IF;
  END LOOP;

  IF NOT v_hay THEN
    RAISE EXCEPTION 'R-LIM-01: no hay límite configurado para % en nivel %; se deniega por omisión',
                    p_concepto, v_nivel;
  END IF;
END $$ LANGUAGE plpgsql;

-- R-LIM-02 · un consumo por ventana
ALTER TABLE consumo_limite
  ADD CONSTRAINT uq_consumo_ventana
  UNIQUE (cuenta_billetera_id, limite_id, ventana_inicio);

-- R-LIM-03 · vigencias sin solape por concepto, nivel y ventana
ALTER TABLE limite_operativo_billetera
  ADD CONSTRAINT ex_limite_vigencia
  EXCLUDE USING gist (
    concepto WITH =, nivel_debida_diligencia WITH =, ventana WITH =,
    daterange(vigente_desde, vigente_hasta, '[]') WITH &&
  ) WHERE (activo);
```

---

## R-TAR — Tarifas, comisiones y facturación

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-TAR-01 | Un solo tarifario vigente por código y rango de fechas | Transparencia ASFI | [[CU-34 Publicar un tarifario nuevo con preaviso]] |
| R-TAR-02 | Un tarifario vigente, sustituido o ya avisado es inmutable: conceptos, tramos, moneda y redondeo | Reproducibilidad | [[CU-34 Publicar un tarifario nuevo con preaviso]] |
| R-TAR-03 | Coherencia entre método de cálculo y valores, y un solo concepto activo por hecho y orden | Correctitud | [[CU-30 Cotizar la comisión antes de operar]] |
| R-TAR-04 | Un devengo por hecho y concepto | Evitar doble cobro | [[CU-31 Devengar y cobrar la comisión]] |
| R-TAR-05 | Idempotencia del devengo | Evitar doble cobro | [[CU-31 Devengar y cobrar la comisión]] |
| R-TAR-06 | Una deducción de entrega respalda un solo cargo | Trazabilidad | [[CU-22 Liquidar y entregar el fondo]] |
| R-TAR-07 | Un grupo tiene una sola tarifa congelada | Precio pactado | [[CU-20 Crear grupo y congelar tarifario]] |
| R-TAR-08 | Un incremento no entra en vigencia sin preaviso cumplido. Es incremento si cobra más, o algo nuevo, respecto de la versión que rige, sea cual sea la anterior de la cadena, o si cobra más de lo que se avisó. Un preaviso de cero días no cuenta | ASFI Consumidor Financiero | [[CU-34 Publicar un tarifario nuevo con preaviso]] |
| R-TAR-09 | CUF y numeración de factura únicos, y un devengo tiene a lo sumo una factura sin anular | SIN | [[CU-32 Emitir factura electrónica]] |
| R-TAR-10 | Una factura validada no se modifica | SIN | [[CU-32 Emitir factura electrónica]] |
| R-TAR-11 | No se devuelve más de lo cobrado | Contabilidad | [[CU-33 Devolver comisión y emitir nota de crédito]] |
| R-TAR-12 | El precio publicado incluye impuestos cuando corresponde | ASFI transparencia | [[CU-30 Cotizar la comisión antes de operar]] |
| R-TAR-13 | Toda factura offline tiene evento significativo con plazo | SIN | [[CU-32 Emitir factura electrónica]] |
| R-TAR-14 | Una versión de parámetro financiero la aprueba o la rechaza otra persona que quien la propuso; aprobada lleva quién y cuándo, rechazada lleva quién, cuándo y el motivo | Cuatro ojos (DECISIONES tanda 7) | F3.S8.M2 Registro de parámetros |
| R-TAR-15 | Un parámetro financiero no es negativo, lleva moneda solo si es un monto y nivel solo si es por nivel; sin unidad decidida no se aprueba | Regla 91.1; DECISION_REQUIRED de unidades | F3.S8.M2 Registro de parámetros |
| R-TAR-16 | Una versión aprobada es inmutable: se corrige con una versión nueva | Reproducibilidad | F3.S8.M2 Registro de parámetros |
| R-TAR-17 | Un grupo congela una sola versión por parámetro y nivel | ADR-056 §6: rige solo para grupos nuevos | F3.S8.M6 Congelamiento por grupo |
| R-TAR-18 | Una devolución de comisión por devengo y clave de idempotencia: reintentar la devolución no devuelve dos veces | Idempotencia de dinero (regla 91.1.4, 91.2.4) | [[CU-33 Devolver comisión y emitir nota de crédito]] |
| R-TAR-19 | Un devengo tiene a lo sumo un cargo cobrado: la misma comisión no se cobra dos veces | Integridad del dinero (regla 91.2) | [[CU-31 Devengar y cobrar la comisión]] |
| R-TAR-20 | Un cargo se cobra en la moneda de su devengo: un cobro en otra moneda no cae en ninguna liquidación por moneda | Regla 91.1.2 y P-27 (REV-7 R7-32) | [[CU-31 Devengar y cobrar la comisión]] |
| R-TAR-21 | Una versión de tarifario por clave de idempotencia: reintentar la publicación no clona otra versión ni emite otro evento | Idempotencia (regla 91.1.4, 91.2.4) · dec7 H1.S1.M4 | [[CU-34 Publicar un tarifario nuevo con preaviso]] |
| R-TAR-22 | Quien solicita la devolución de una comisión no la autoriza: dos personas, dos peticiones | Cuatro ojos reales (P-13) · dec7 H1.S1.M3 | [[CU-33 Devolver comisión y emitir nota de crédito]] |
| R-TAR-23 | Una cotización es de quien la pidió: con la misma clave, otra cuenta obtiene la suya, y la misma cuenta con otro importe, hecho o tarifario se rechaza | Idempotencia (regla 91.1.4) · revisión de #991, 2026-12-25 | [[CU-30 Cotizar la comisión antes de operar]] |
| R-TAR-24 | Quien pagó una comisión no pide ni autoriza su devolución | Nadie decide sobre su propia plata (R-SEG-04, regla 91.4; condición 105) | [[CU-33 Devolver comisión y emitir nota de crédito]] |
| R-TAR-25 | Una devolución de comisión rechazada dice quién y por qué, no tiene quien la autorice y no cambia más | Rechazo con rastro y sin vuelta atrás (condición 160) | [[CU-33 Devolver comisión y emitir nota de crédito]] |
| R-TAR-29 | Un porcentaje de una tarifa y la alícuota de un impuesto son una fracción entre 0 y 1: 0.0030 es 0,30 %. La base no acepta 30 ni un negativo | Unidad única por columna · condición 147, 2026-12-25 | [[CU-30 Cotizar la comisión antes de operar]] |
| R-TAR-33 | La anulación de una factura se pide y la resuelve otra persona; hay un solo pedido vivo por factura validada y, resuelto, no cambia. Aprobarlo no anula la factura | Segregación de funciones · decisión del dueño, 2026-12-30 | [[CU-32 Emitir factura electrónica]] |
| R-TAR-34 | A un proveedor de pago lo activa o lo rechaza otra persona que quien lo dio de alta: nace apagado y queda escrito quién hizo cada cosa | Segregación de funciones · E13/E17 | [[CU-99 Dar de alta un proveedor de pago y enrutar el cobro]] |
| R-TAR-32 | Un impuesto tiene una sola fila por código para cada día: se cambia cerrando la anterior | Una sola vigencia por código | Siembra de catálogos; [[CU-30 Cotizar la comisión antes de operar]] |
| R-TAR-28 | Una cotización cargada a mano la pide una persona y la autoriza otra, con su fuente; hay una sola autorizada por día, resuelta no cambia, y se corrige con otra que la reemplaza | Cuatro ojos (regla 90.1.2) · condición 102 | [[CU-30 Cotizar la comisión antes de operar]] |
| R-TAR-30 | Un tarifario lo pone en vigencia otra persona que quien lo publicó; queda escrito quién fue, y quién lo publicó no se cambia después | Segregación de funciones · control interno | [[CU-34 Publicar un tarifario nuevo con preaviso]] |
| R-TAR-31 | Un tarifario se propone y lo publica o devuelve con motivo otra persona; lo propuesto no rige ni se corrige, y lo resuelto no cambia | Segregación de funciones · decisión D-2 del dueño, 2026-12-28 | [[CU-34 Publicar un tarifario nuevo con preaviso]] |

```sql
-- R-TAR-01 · un solo tarifario vigente por código y rango
ALTER TABLE tarifario
  ADD CONSTRAINT ex_tarifario_vigente
  EXCLUDE USING gist (
    codigo WITH =,
    tstzrange(vigente_desde, vigente_hasta, '[)') WITH &&
  ) WHERE (estado = 'VIGENTE');

-- R-TAR-32 · un impuesto rige una sola vez por código y día. Los repetidos los cierra antes
-- 15_infra/correccion_303_semillas_sin_repetidos.sql.
ALTER TABLE impuesto DROP CONSTRAINT IF EXISTS ex_impuesto_vigencia;
ALTER TABLE impuesto
  ADD CONSTRAINT ex_impuesto_vigencia
  EXCLUDE USING gist (codigo WITH =, daterange(vigente_desde, vigente_hasta, '[]') WITH &&);

-- R-TAR-22 · cuatro ojos en la devolucion de una comision (dec7 H1.S1.M3, P-13): quien la solicita no la autoriza, y
-- una devolucion AUTORIZADA o EJECUTADA siempre dice quien la autorizo. Las filas de antes tienen `solicitada_por`
-- NULL y no se tocan.
ALTER TABLE devolucion_comision DROP CONSTRAINT IF EXISTS ck_devolucion_comision_cuatro_ojos;
ALTER TABLE devolucion_comision
  ADD CONSTRAINT ck_devolucion_comision_cuatro_ojos CHECK (
      solicitada_por IS NULL OR autorizada_por IS NULL OR autorizada_por <> solicitada_por
  );
ALTER TABLE devolucion_comision DROP CONSTRAINT IF EXISTS ck_devolucion_comision_autorizante;
ALTER TABLE devolucion_comision
  ADD CONSTRAINT ck_devolucion_comision_autorizante CHECK (
      estado NOT IN ('AUTORIZADA','EJECUTADA') OR autorizada_por IS NOT NULL
  );

-- R-TAR-21 · una version de tarifario por clave (dec7 H1.S1.M4, regla 91.1.4). Parcial porque las versiones de antes y
-- quien no manda la cabecera no tienen clave.
CREATE UNIQUE INDEX uq_tarifario_clave
  ON tarifario (clave_idempotencia)
  WHERE clave_idempotencia IS NOT NULL;

-- R-TAR-02 · inmutabilidad del tarifario vigente, del sustituido y del que ya se avisó: conceptos, tramos, moneda y redondeo
-- La siembra de catálogos completa la versión 1 con lo que le falta. Se declara sola (sql/60_semillas/sembrar.sql) y solo le vale al
-- dueño de las tablas: un servicio no puede usarla.
-- Mira el rol con que se pidio (el de SET ROLE, o el de la sesion), que es el mismo aunque pregunte una funcion SECURITY DEFINER.
CREATE OR REPLACE FUNCTION tarifas.fn_tar_es_semilla() RETURNS BOOLEAN AS $$
  SELECT COALESCE(current_setting('aportaya.semilla', true), '') = 'si'
     AND pg_has_role(current_user, d.dueno, 'MEMBER')
     AND pg_has_role(COALESCE(NULLIF(current_setting('role', true), 'none'), session_user)::name, d.dueno, 'MEMBER')
    FROM (SELECT c.relowner AS dueno FROM pg_class c WHERE c.oid = 'tarifas.concepto_tarifa'::regclass) d;
$$ LANGUAGE sql STABLE SET search_path = pg_catalog, pg_temp;

-- El estado que congela los precios de una versión, o NULL si todavía se pueden editar.
CREATE OR REPLACE FUNCTION tarifas.fn_tar_congelado(p_tarifario UUID) RETURNS TEXT AS $$
  SELECT t.estado FROM catalogo.tarifario t
   WHERE t.id = p_tarifario
     AND (t.estado IN ('VIGENTE', 'SUSTITUIDO', 'ARCHIVADO')
       OR (t.estado = 'EN_PREAVISO' AND EXISTS (SELECT 1 FROM tarifas.cambio_tarifario c
                                                 WHERE c.tarifario_nuevo_id = t.id AND c.fecha_aviso IS NOT NULL)));
$$ LANGUAGE sql STABLE SET search_path = pg_catalog, pg_temp;

-- Vive en `tarifas` y corre con los permisos de quien la dispara: las de `aportes` pasan a los del dueno (00_base/03_permisos.sql).
CREATE OR REPLACE FUNCTION tarifas.fn_tar_tarifario_inmutable() RETURNS trigger AS $$
DECLARE v_viejo UUID; v_nuevo UUID; v_estado TEXT;
BEGIN
  IF TG_TABLE_NAME = 'concepto_tarifa' THEN
    IF TG_OP <> 'INSERT' THEN v_viejo := OLD.tarifario_id; END IF;
    IF TG_OP <> 'DELETE' THEN v_nuevo := NEW.tarifario_id; END IF;
  ELSE
    IF TG_OP <> 'INSERT' THEN SELECT c.tarifario_id INTO v_viejo FROM tarifas.concepto_tarifa c WHERE c.id = OLD.concepto_tarifa_id; END IF;
    IF TG_OP <> 'DELETE' THEN SELECT c.tarifario_id INTO v_nuevo FROM tarifas.concepto_tarifa c WHERE c.id = NEW.concepto_tarifa_id; END IF;
  END IF;
  -- Editar y publicar a la vez no se cruzan: el que llega segundo espera, y mira el estado que dejo el primero. Es el mismo candado
  -- que toma el aviso: con uno compartido, dos que editan y despues avisan se esperarian uno al otro.
  PERFORM 1 FROM catalogo.tarifario t WHERE t.id IN (v_viejo, v_nuevo) ORDER BY t.id FOR NO KEY UPDATE;
  v_estado := COALESCE(tarifas.fn_tar_congelado(v_viejo), tarifas.fn_tar_congelado(v_nuevo));
  IF v_estado IS NOT NULL AND NOT (TG_OP = 'INSERT' AND tarifas.fn_tar_es_semilla()) THEN
    RAISE EXCEPTION 'R-TAR-02: el tarifario % es inmutable; cree una versión nueva, o vuelva a BORRADOR la que está en preaviso', v_estado;
  END IF;
  RETURN COALESCE(NEW, OLD);
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_concepto_tarifa_inmutable
  BEFORE UPDATE OR DELETE ON concepto_tarifa
  FOR EACH ROW EXECUTE FUNCTION tarifas.fn_tar_tarifario_inmutable();
-- El alta se mira AFTER: con ON CONFLICT DO NOTHING, la fila que ya está no cuenta.
CREATE TRIGGER tg_concepto_tarifa_alta
  AFTER INSERT ON concepto_tarifa
  FOR EACH ROW EXECUTE FUNCTION tarifas.fn_tar_tarifario_inmutable();
CREATE TRIGGER tg_regla_tarifa_inmutable
  BEFORE UPDATE OR DELETE ON regla_tarifa
  FOR EACH ROW EXECUTE FUNCTION tarifas.fn_tar_tarifario_inmutable();
CREATE TRIGGER tg_regla_tarifa_alta
  AFTER INSERT ON regla_tarifa
  FOR EACH ROW EXECUTE FUNCTION tarifas.fn_tar_tarifario_inmutable();

DROP FUNCTION IF EXISTS aportes.fn_tar_tarifario_inmutable();

-- Lo que rigió no vuelve a editarse, y la moneda es parte del precio. El código y la versión dicen contra cuál se compara: se fijan
-- en BORRADOR. Solo lo que rigió pasa a SUSTITUIDO, y la fecha hasta la que rigió no se mueve.
CREATE OR REPLACE FUNCTION tarifas.fn_tar_tarifario_estados() RETURNS trigger AS $$
DECLARE v_ultima TIMESTAMPTZ; v_margen CONSTANT INTERVAL := interval '1 minute';
BEGIN
  IF OLD.estado IN ('VIGENTE', 'SUSTITUIDO', 'ARCHIVADO') AND NEW.estado IN ('BORRADOR', 'EN_PREAVISO') THEN
    RAISE EXCEPTION 'R-TAR-02: un tarifario % no vuelve a %; cree una versión nueva', OLD.estado, NEW.estado;
  END IF;
  IF NEW.estado = 'SUSTITUIDO' AND OLD.estado NOT IN ('VIGENTE', 'SUSTITUIDO') THEN
    RAISE EXCEPTION 'R-TAR-02: un tarifario % nunca rigió: no se sustituye', OLD.estado;
  END IF;
  IF NEW.estado = 'ARCHIVADO' AND OLD.estado IN ('VIGENTE', 'SUSTITUIDO') AND NEW.vigente_hasta IS NULL THEN
    RAISE EXCEPTION 'R-TAR-02: un tarifario % se archiva con la fecha hasta la que rigió', OLD.estado;
  END IF;
  IF NEW.estado = 'ARCHIVADO' AND OLD.estado IN ('BORRADOR', 'EN_PREAVISO') AND NEW.vigente_hasta IS NOT NULL THEN
    RAISE EXCEPTION 'R-TAR-02: un tarifario % nunca rigió: se archiva sin fecha de cierre', OLD.estado;
  END IF;
  IF OLD.estado IN ('SUSTITUIDO', 'ARCHIVADO') AND NEW.estado IN ('SUSTITUIDO', 'ARCHIVADO')
     AND NEW.vigente_hasta IS DISTINCT FROM OLD.vigente_hasta THEN
    RAISE EXCEPTION 'R-TAR-02: la fecha hasta la que rigió un tarifario % no se cambia', OLD.estado;
  END IF;
  -- La que entra se compara con la ultima que rigio: la que se cierra ahora es esa. El cierre no va al futuro ni antes que el ultimo
  -- del mismo codigo; hasta un minuto es diferencia de reloj entre replicas, y entonces queda justo despues del ultimo.
  IF OLD.estado = 'VIGENTE' AND NEW.estado IN ('SUSTITUIDO', 'ARCHIVADO') THEN
    IF NEW.vigente_hasta > clock_timestamp() + v_margen THEN
      RAISE EXCEPTION 'R-TAR-02: el tarifario que regía se cierra ahora, no en una fecha futura';
    END IF;
    SELECT max(t.vigente_hasta) INTO v_ultima FROM catalogo.tarifario t
     WHERE t.codigo = OLD.codigo AND t.id <> OLD.id AND t.estado IN ('SUSTITUIDO', 'ARCHIVADO');
    IF v_ultima > NEW.vigente_hasta + v_margen THEN
      RAISE EXCEPTION 'R-TAR-02: el tarifario que regía no se cierra antes que otro del mismo código que ya se cerró';
    ELSIF v_ultima >= NEW.vigente_hasta THEN
      NEW.vigente_hasta := v_ultima + interval '1 microsecond';
    END IF;
  END IF;
  IF OLD.estado <> 'BORRADOR' AND (NEW.codigo, NEW.version) IS DISTINCT FROM (OLD.codigo, OLD.version) THEN
    RAISE EXCEPTION 'R-TAR-02: el código y la versión de un tarifario % son inmutables', OLD.estado;
  END IF;
  IF NEW.moneda_base <> OLD.moneda_base AND tarifas.fn_tar_congelado(OLD.id) IS NOT NULL THEN
    RAISE EXCEPTION 'R-TAR-02: la moneda de un tarifario % es inmutable; cree una versión nueva', OLD.estado;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_tarifario_estados
  BEFORE UPDATE OF estado, moneda_base, codigo, version, vigente_hasta ON tarifario
  FOR EACH ROW EXECUTE FUNCTION tarifas.fn_tar_tarifario_estados();

-- Una versión en preaviso puede volver a BORRADOR para corregirse: pierde su aviso y hay que darlo de nuevo.
CREATE OR REPLACE FUNCTION tarifas.fn_tar_perder_el_aviso() RETURNS trigger AS $$
BEGIN
  UPDATE tarifas.cambio_tarifario SET fecha_aviso = NULL WHERE tarifario_nuevo_id = NEW.id AND fecha_aviso IS NOT NULL;
  RETURN NULL;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_tarifario_pierde_aviso
  AFTER UPDATE OF estado ON tarifario
  FOR EACH ROW WHEN (OLD.estado = 'EN_PREAVISO' AND NEW.estado = 'BORRADOR')
  EXECUTE FUNCTION tarifas.fn_tar_perder_el_aviso();

-- Un redondeo por debajo del centavo, o que no caiga en centavos justos, no se puede cobrar.
ALTER TABLE politica_redondeo DROP CONSTRAINT IF EXISTS ck_politica_redondeo_centavo;
ALTER TABLE politica_redondeo
  ADD CONSTRAINT ck_politica_redondeo_centavo CHECK (unidad_minima >= 0.01 AND mod(unidad_minima, 0.01) = 0);

-- Avisar o poner en vigencia toma los redondeos y los hechos que la versión usa: nadie los cambia mientras se decide.
CREATE OR REPLACE FUNCTION tarifas.fn_tar_tomar_lo_que_usa(p_tarifario UUID) RETURNS void AS $$
BEGIN
  PERFORM 1 FROM tarifas.politica_redondeo p
    WHERE p.id IN (SELECT c.politica_redondeo_id FROM tarifas.concepto_tarifa c WHERE c.tarifario_id = p_tarifario)
    ORDER BY p.id FOR SHARE;
  PERFORM 1 FROM tarifas.catalogo_hecho_generador h
    WHERE h.id IN (SELECT c.hecho_generador_id FROM tarifas.concepto_tarifa c WHERE c.tarifario_id = p_tarifario)
    ORDER BY h.id FOR SHARE;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE OR REPLACE FUNCTION tarifas.fn_tar_redondeo_en_uso() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'UPDATE' AND (NEW.unidad_minima, NEW.modo, NEW.moneda) IS NOT DISTINCT FROM (OLD.unidad_minima, OLD.modo, OLD.moneda) THEN
    RETURN NEW;
  END IF;
  IF EXISTS (SELECT 1 FROM tarifas.concepto_tarifa c
              WHERE c.politica_redondeo_id = OLD.id AND tarifas.fn_tar_congelado(c.tarifario_id) IS NOT NULL) THEN
    RAISE EXCEPTION 'R-TAR-02: la política de redondeo % la usa un tarifario publicado; cree otra política', OLD.codigo;
  END IF;
  RETURN COALESCE(NEW, OLD);
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_politica_redondeo_en_uso
  BEFORE UPDATE OR DELETE ON politica_redondeo
  FOR EACH ROW EXECUTE FUNCTION tarifas.fn_tar_redondeo_en_uso();

-- El código del hecho dice qué operación se cobra: con un tarifario publicado que lo usa, no cambia.
CREATE OR REPLACE FUNCTION tarifas.fn_tar_hecho_en_uso() RETURNS trigger AS $$
BEGIN
  IF NEW.codigo <> OLD.codigo
     AND EXISTS (SELECT 1 FROM tarifas.concepto_tarifa c
                  WHERE c.hecho_generador_id = OLD.id AND tarifas.fn_tar_congelado(c.tarifario_id) IS NOT NULL) THEN
    RAISE EXCEPTION 'R-TAR-02: el hecho % lo usa un tarifario publicado: su código no cambia', OLD.codigo;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_hecho_generador_en_uso
  BEFORE UPDATE OF codigo ON catalogo_hecho_generador
  FOR EACH ROW EXECUTE FUNCTION tarifas.fn_tar_hecho_en_uso();

-- Una versión sustituida dice hasta cuándo rigió: es contra la última que rigió que se compara la que entra. Consulta previa:
-- despliegue/diagnosticos/tarifario_antes_del_esquema.sql.
ALTER TABLE tarifario DROP CONSTRAINT IF EXISTS ck_tarifario_sustituido_cerrado;
ALTER TABLE tarifario
  ADD CONSTRAINT ck_tarifario_sustituido_cerrado CHECK (estado <> 'SUSTITUIDO' OR vigente_hasta IS NOT NULL);

-- R-TAR-03 · coherencia del método de cálculo
ALTER TABLE concepto_tarifa
  ADD CONSTRAINT ck_concepto_metodo CHECK (
      (metodo_calculo = 'GRATUITO')
   OR (metodo_calculo = 'FIJO'        AND valor_fijo IS NOT NULL)
   OR (metodo_calculo = 'PORCENTUAL'  AND valor_porcentual IS NOT NULL)
   OR (metodo_calculo = 'MIXTO'       AND valor_fijo IS NOT NULL
                                      AND valor_porcentual IS NOT NULL)
   OR (metodo_calculo LIKE 'ESCALONADO%')
  ),
  ADD CONSTRAINT ck_concepto_piso_techo CHECK (
      monto_minimo IS NULL OR monto_maximo IS NULL OR monto_minimo <= monto_maximo
  );

-- R-TAR-03 · un solo concepto activo por hecho y orden: con dos, cuál cotiza depende del azar. Misma consulta previa que R-TAR-02.
CREATE UNIQUE INDEX uq_concepto_tarifa_hecho_orden
  ON concepto_tarifa (tarifario_id, hecho_generador_id, orden_aplicacion)
  WHERE activo;

-- R-TAR-29 · un porcentaje se guarda como fraccion (0.0030 es 0,30 %): un 30 o un negativo no entran. El tope de cada
-- concepto lo cuida scripts/verificar_porcentajes.py sobre lo sembrado
ALTER TABLE concepto_tarifa
  ADD CONSTRAINT ck_concepto_porcentual_fraccion CHECK (valor_porcentual BETWEEN 0 AND 1);
ALTER TABLE regla_tarifa
  ADD CONSTRAINT ck_regla_porcentual_fraccion CHECK (valor_porcentual BETWEEN 0 AND 1);
ALTER TABLE impuesto
  ADD CONSTRAINT ck_impuesto_alicuota_fraccion CHECK (alicuota BETWEEN 0 AND 1);

-- R-TAR-04 y R-TAR-05 · un devengo por hecho
ALTER TABLE devengo_comision
  ADD CONSTRAINT uq_devengo_hecho
  UNIQUE (referencia_tipo, referencia_id, concepto_tarifa_id);

-- R-TAR-06 · una deducción respalda un solo cargo
CREATE UNIQUE INDEX uq_cargo_deduccion
  ON cargo_comision (deduccion_entrega_id)
  WHERE deduccion_entrega_id IS NOT NULL;

-- R-TAR-07 · una tarifa congelada por grupo
ALTER TABLE tarifa_congelada_grupo
  ADD CONSTRAINT uq_tarifa_congelada_grupo UNIQUE (grupo_id);

-- R-TAR-08 · preaviso cumplido antes de entrar en vigencia, y lo que entra es lo que se avisó
-- Los precios de una versión como dato: el concepto que cotiza cada hecho, sus tramos, su redondeo, los impuestos y la moneda. Es lo
-- que se guarda al avisar y lo que se compara al entrar.
CREATE OR REPLACE FUNCTION tarifas.fn_tar_foto(p_tarifario UUID)
RETURNS JSONB AS $$
  SELECT jsonb_build_object(
    'moneda', t.moneda_base,
    'conceptos', COALESCE((
      SELECT jsonb_agg(jsonb_build_object(
               'hecho', c.hecho_generador_id, 'sujeto', c.sujeto_obligado, 'base', c.base_calculo, 'metodo', c.metodo_calculo,
               'fijo', c.valor_fijo, 'porcentual', c.valor_porcentual, 'piso', c.monto_minimo, 'techo', c.monto_maximo,
               'incluye', c.precio_incluye_impuesto, 'gravado_iva', c.gravado_iva, 'gravado_it', c.gravado_it,
               'unidad', COALESCE(p.unidad_minima, 0.01), 'modo', COALESCE(p.modo, 'BANCARIO'),
               'tramos', COALESCE((
                 SELECT jsonb_agg(jsonb_build_object(
                          'orden', r.orden, 'desde', r.monto_base_desde, 'hasta', r.monto_base_hasta, 'fijo', r.valor_fijo,
                          'porcentual', r.valor_porcentual, 'piso', r.monto_minimo, 'techo', r.monto_maximo,
                          'rige_desde', r.vigente_desde, 'rige_hasta', r.vigente_hasta) ORDER BY r.orden, r.id)
                   FROM tarifas.regla_tarifa r WHERE r.concepto_tarifa_id = c.id), '[]'::jsonb))
             ORDER BY c.hecho_generador_id)
        FROM (SELECT DISTINCT ON (x.hecho_generador_id) x.* FROM tarifas.concepto_tarifa x
               WHERE x.tarifario_id = t.id AND x.activo ORDER BY x.hecho_generador_id, x.orden_aplicacion) c
        LEFT JOIN tarifas.politica_redondeo p ON p.id = c.politica_redondeo_id), '[]'::jsonb),
    'impuestos', COALESCE((
      SELECT jsonb_agg(jsonb_build_object('codigo', i.codigo, 'alicuota', i.alicuota, 'metodo', i.tipo_calculo,
                                          'por_tipo', i.segun_tipo_calculo,
                                          'desde', i.vigente_desde, 'hasta', i.vigente_hasta)
                       ORDER BY i.codigo, i.vigente_desde)
        FROM catalogo.impuesto i WHERE i.codigo IN ('IVA', 'IT')), '[]'::jsonb))
    FROM catalogo.tarifario t WHERE t.id = p_tarifario;
$$ LANGUAGE sql STABLE SET search_path = pg_catalog, pg_temp;

-- El mismo redondeo de PoliticaDeRedondeo.java, sin división inexacta: cuántas unidades enteras entran y qué resto queda.
CREATE OR REPLACE FUNCTION tarifas.fn_tar_redondear(p_importe NUMERIC, p_unidad NUMERIC, p_modo TEXT)
RETURNS NUMERIC AS $$
  SELECT (e.enteras + CASE p_modo
            WHEN 'ARRIBA' THEN (e.resto > 0)::int
            WHEN 'ABAJO' THEN 0
            WHEN 'MAS_CERCANO' THEN (2 * e.resto >= p_unidad)::int
            ELSE (2 * e.resto > p_unidad OR (2 * e.resto = p_unidad AND mod(e.enteras, 2) = 1))::int
          END) * p_unidad
    FROM (SELECT div(p_importe, p_unidad) AS enteras, mod(p_importe, p_unidad) AS resto) e;
$$ LANGUAGE sql IMMUTABLE SET search_path = pg_catalog, pg_temp;

-- Cuánto se cobra por un hecho y un importe con esos precios: la misma cuenta de PrecioDeUnaOperacion. `neto` es la comisión sin
-- redondear, `iva` e `it` las alícuotas que se suman al precio (0 si ya lo incluye) y `cobrado` el total redondeado que paga la
-- persona. `neto` es NULL si ese importe no tiene precio.
CREATE OR REPLACE FUNCTION tarifas.fn_tar_precio(
  p_foto JSONB, p_hecho UUID, p_monto NUMERIC, p_momento TIMESTAMPTZ,
  OUT neto NUMERIC, OUT iva NUMERIC, OUT it NUMERIC, OUT cobrado NUMERIC)
AS $$
  -- La misma cuenta de ImpuestosDelImporte.sumadosA. La de siempre suma cada impuesto sobre la comision con redondeo bancario. Desde
  -- que una version vigente enciende `por_tipo`: «por dentro» sobre lo facturado, «por fuera» sobre el neto, mitad hacia arriba. Unos
  -- precios avisados sin `por_tipo` se leen como la de siempre.
  SELECT n.neto, i.iva, i.it,
         r.comision + tarifas.fn_tar_redondear((CASE WHEN i.iva_dentro THEN b2.facturado ELSE r.comision END) * i.iva, 0.01, m.redondeo)
                    + tarifas.fn_tar_redondear((CASE WHEN i.it_dentro THEN b2.facturado ELSE r.comision END) * i.it, 0.01, m.redondeo)
    FROM (SELECT 1) uno
    LEFT JOIN jsonb_to_recordset(p_foto -> 'conceptos') AS c(
           hecho UUID, metodo TEXT, fijo NUMERIC, porcentual NUMERIC, piso NUMERIC, techo NUMERIC, incluye BOOLEAN,
           gravado_iva BOOLEAN, gravado_it BOOLEAN, unidad NUMERIC, modo TEXT, tramos JSONB) ON c.hecho = p_hecho
    LEFT JOIN LATERAL (
      SELECT t.* FROM jsonb_to_recordset(c.tramos) AS t(
               orden INTEGER, desde NUMERIC, hasta NUMERIC, fijo NUMERIC, porcentual NUMERIC, piso NUMERIC, techo NUMERIC,
               rige_desde TIMESTAMPTZ, rige_hasta TIMESTAMPTZ)
       WHERE t.rige_desde <= p_momento AND (t.rige_hasta IS NULL OR t.rige_hasta > p_momento)
         AND (t.desde IS NULL OR t.desde <= p_monto) AND (t.hasta IS NULL OR t.hasta > p_monto)
       ORDER BY t.orden LIMIT 1) t ON true
    CROSS JOIN LATERAL (SELECT COALESCE(t.fijo, c.fijo) AS fijo, COALESCE(t.porcentual, c.porcentual) AS porcentual,
                               COALESCE(t.piso, c.piso) AS piso, COALESCE(t.techo, c.techo) AS techo) v
    CROSS JOIN LATERAL (
      SELECT CASE c.metodo
               WHEN 'GRATUITO' THEN 0
               WHEN 'FIJO' THEN v.fijo
               WHEN 'PORCENTUAL' THEN p_monto * v.porcentual
               WHEN 'MIXTO' THEN v.fijo + p_monto * v.porcentual
               ELSE CASE WHEN v.fijo IS NULL THEN p_monto * v.porcentual
                         ELSE v.fijo + p_monto * COALESCE(v.porcentual, 0) END
             END AS bruto) b
    CROSS JOIN LATERAL (SELECT CASE WHEN b.bruto IS NOT NULL THEN LEAST(GREATEST(b.bruto, v.piso), v.techo) END AS neto) n
    CROSS JOIN LATERAL (
      SELECT COALESCE(sum(x.alicuota) FILTER (WHERE x.codigo = 'IVA' AND c.gravado_iva), 0) AS iva,
             COALESCE(sum(x.alicuota) FILTER (WHERE x.codigo = 'IT' AND c.gravado_it), 0) AS it,
             COALESCE(bool_or(x.metodo = 'INCLUIDO_EN_PRECIO') FILTER (WHERE x.codigo = 'IVA'), false)
               AND COALESCE(bool_or(x.por_tipo), false) AS iva_dentro,
             COALESCE(bool_or(x.metodo = 'INCLUIDO_EN_PRECIO') FILTER (WHERE x.codigo = 'IT'), false)
               AND COALESCE(bool_or(x.por_tipo), false) AS it_dentro,
             COALESCE(bool_or(x.por_tipo), false) AS por_tipo
        FROM jsonb_to_recordset(p_foto -> 'impuestos')
             AS x(codigo TEXT, alicuota NUMERIC, metodo TEXT, por_tipo BOOLEAN, desde DATE, hasta DATE)
       WHERE NOT c.incluye AND x.desde <= (p_momento AT TIME ZONE 'America/La_Paz')::date
         AND (x.hasta IS NULL OR x.hasta >= (p_momento AT TIME ZONE 'America/La_Paz')::date)) i
    CROSS JOIN LATERAL (SELECT tarifas.fn_tar_redondear(n.neto, c.unidad, c.modo) AS comision) r
    CROSS JOIN LATERAL (
      SELECT round(r.comision
                   * (1 + CASE WHEN i.iva_dentro THEN 0 ELSE i.iva END + CASE WHEN i.it_dentro THEN 0 ELSE i.it END)
                   / (1 - CASE WHEN i.iva_dentro THEN i.iva ELSE 0 END - CASE WHEN i.it_dentro THEN i.it ELSE 0 END), 12)
             AS facturado) b2
    CROSS JOIN LATERAL (SELECT CASE WHEN i.por_tipo THEN 'MAS_CERCANO' ELSE 'BANCARIO' END AS redondeo) m;
$$ LANGUAGE sql STABLE SET search_path = pg_catalog, pg_temp;

-- Los importes y los momentos que alcanza con mirar para comparar dos versiones. El precio es lineal por tramos: los bordes de cada
-- uno, donde empiezan el piso y el techo, y los dos extremos; desde ese momento y en cada fecha en que cambia un tramo o un impuesto.
CREATE OR REPLACE FUNCTION tarifas.fn_tar_puntos(p_una JSONB, p_otra JSONB, p_desde TIMESTAMPTZ)
RETURNS TABLE (hecho UUID, monto NUMERIC, cuando TIMESTAMPTZ) AS $$
  WITH valor AS (
    SELECT c.hecho, t.desde, t.hasta, t.rige_desde, t.rige_hasta,
           CASE WHEN c.metodo = 'PORCENTUAL' THEN 0 ELSE COALESCE(t.fijo, c.fijo, 0) END AS fijo,
           NULLIF(COALESCE(t.porcentual, c.porcentual), 0) AS porcentual,
           COALESCE(t.piso, c.piso) AS piso, COALESCE(t.techo, c.techo) AS techo
      FROM (VALUES (p_una), (p_otra)) AS f(foto)
     CROSS JOIN LATERAL jsonb_to_recordset(f.foto -> 'conceptos') AS c(
             hecho UUID, metodo TEXT, fijo NUMERIC, porcentual NUMERIC, piso NUMERIC, techo NUMERIC, tramos JSONB)
     -- El tramo vacio es el concepto sin ninguno que le toque.
     CROSS JOIN LATERAL jsonb_to_recordset(c.tramos || '[{}]'::jsonb) AS t(
             desde NUMERIC, hasta NUMERIC, fijo NUMERIC, porcentual NUMERIC, piso NUMERIC, techo NUMERIC,
             rige_desde TIMESTAMPTZ, rige_hasta TIMESTAMPTZ)
  ), importe AS (
    SELECT DISTINCT v.hecho, x.monto
      FROM valor v
     CROSS JOIN LATERAL (VALUES
             (0.01), (999999999999.99), (v.desde - 0.01), (v.desde), (v.hasta - 0.01), (v.hasta),
             (trunc((v.piso - v.fijo) / v.porcentual, 2)), (trunc((v.piso - v.fijo) / v.porcentual, 2) + 0.01),
             (trunc((v.techo - v.fijo) / v.porcentual, 2)), (trunc((v.techo - v.fijo) / v.porcentual, 2) + 0.01)
           ) AS x(monto)
     WHERE x.monto > 0
  ), momento AS (
    SELECT p_desde AS cuando
    UNION SELECT v.rige_desde FROM valor v WHERE v.rige_desde > p_desde
    UNION SELECT v.rige_hasta FROM valor v WHERE v.rige_hasta > p_desde
    -- Un impuesto rige por dia de Bolivia, como en el servicio: el dia en que empieza y el siguiente al ultimo.
    UNION SELECT b.dia AT TIME ZONE 'America/La_Paz'
            FROM (VALUES (p_una), (p_otra)) AS f(foto)
           CROSS JOIN LATERAL jsonb_to_recordset(f.foto -> 'impuestos') AS i(desde DATE, hasta DATE)
           CROSS JOIN LATERAL (VALUES (i.desde::timestamp), ((i.hasta + 1)::timestamp)) AS b(dia)
           WHERE b.dia AT TIME ZONE 'America/La_Paz' > p_desde
  )
  SELECT i.hecho, i.monto, m.cuando FROM importe i CROSS JOIN momento m;
$$ LANGUAGE sql STABLE SET search_path = pg_catalog, pg_temp;

-- ¿Los precios nuevos cobran más que los de antes, en algún importe? Lo que antes no existía vale cero: un concepto nuevo gratuito no
-- es una suba. Se compara lo que paga la persona, ya redondeado. Donde el precio varía con el importe no se miran todos los centavos:
-- ahí tampoco puede ser mayor la comisión sin redondear, ni un impuesto que se suma, ni un redondeo que pueda dar más que el de antes.
-- Si cambia la moneda, quién paga o sobre qué se calcula, los importes no se comparan y se toma como suba.
CREATE OR REPLACE FUNCTION tarifas.fn_tar_sube_precio(p_antes JSONB, p_nuevo JSONB, p_desde TIMESTAMPTZ)
RETURNS BOOLEAN AS $$
  WITH punto AS (
    SELECT p.hecho, p.monto, p.cuando, n.neto, n.iva, n.it, n.cobrado, COALESCE(a.neto, 0) AS neto_antes,
           COALESCE(a.iva, 0) AS iva_antes, COALESCE(a.it, 0) AS it_antes, COALESCE(a.cobrado, 0) AS cobrado_antes
      FROM tarifas.fn_tar_puntos(p_antes, p_nuevo, p_desde) p
     CROSS JOIN LATERAL tarifas.fn_tar_precio(p_nuevo, p.hecho, p.monto, p.cuando) n
     CROSS JOIN LATERAL tarifas.fn_tar_precio(p_antes, p.hecho, p.monto, p.cuando) a
  ), entre AS (
    SELECT p.*,
           COALESCE(lead(p.monto) OVER w - p.monto > 0.01
             AND (lead(p.neto) OVER w, lead(p.neto_antes) OVER w) IS DISTINCT FROM (p.neto, p.neto_antes), false)
        OR COALESCE(p.monto - lag(p.monto) OVER w > 0.01
             AND (lag(p.neto) OVER w, lag(p.neto_antes) OVER w) IS DISTINCT FROM (p.neto, p.neto_antes), false) AS varia
      FROM punto p WINDOW w AS (PARTITION BY p.hecho, p.cuando ORDER BY p.monto)
  ), forma AS (
    SELECT n.hecho, (n.sujeto, n.base) IS DISTINCT FROM (a.sujeto, a.base) AS otra_base,
           COALESCE((n.unidad = a.unidad AND array_position(m.orden, n.modo) <= array_position(m.orden, a.modo))
             OR (n.modo = 'ABAJO' AND mod(n.unidad, a.unidad) = 0)
             OR (a.modo = 'ARRIBA' AND mod(a.unidad, n.unidad) = 0), false) AS redondea_igual_o_menos
      FROM (SELECT ARRAY['ABAJO', 'BANCARIO', 'MAS_CERCANO', 'ARRIBA'] AS orden) m
     CROSS JOIN jsonb_to_recordset(p_nuevo -> 'conceptos') AS n(hecho UUID, sujeto TEXT, base TEXT, unidad NUMERIC, modo TEXT)
      LEFT JOIN jsonb_to_recordset(p_antes -> 'conceptos') AS a(hecho UUID, sujeto TEXT, base TEXT, unidad NUMERIC, modo TEXT)
             ON a.hecho = n.hecho
  )
  SELECT p_antes ->> 'moneda' IS DISTINCT FROM p_nuevo ->> 'moneda' OR EXISTS (
    SELECT 1 FROM entre e JOIN forma f ON f.hecho = e.hecho
     WHERE e.cobrado > e.cobrado_antes
        OR (e.cobrado > 0 AND f.otra_base)
        OR (e.varia AND e.neto > 0 AND (e.neto > e.neto_antes OR e.iva > e.iva_antes OR e.it > e.it_antes
                                        OR NOT f.redondea_igual_o_menos)));
$$ LANGUAGE sql STABLE SET search_path = pg_catalog, pg_temp;

-- Los hechos que con los precios de antes se cotizan, en algún importe, y con los nuevos se rechazarían (AP-CU34-08).
CREATE OR REPLACE FUNCTION tarifas.fn_tar_sin_precio(p_antes JSONB, p_nuevo JSONB, p_desde TIMESTAMPTZ)
RETURNS SETOF UUID AS $$
  SELECT DISTINCT p.hecho
    FROM tarifas.fn_tar_puntos(p_antes, p_nuevo, p_desde) p
   CROSS JOIN LATERAL tarifas.fn_tar_precio(p_antes, p.hecho, p.monto, p.cuando) a
   CROSS JOIN LATERAL tarifas.fn_tar_precio(p_nuevo, p.hecho, p.monto, p.cuando) n
   WHERE a.neto IS NOT NULL AND n.neto IS NULL;
$$ LANGUAGE sql STABLE SET search_path = pg_catalog, pg_temp;

-- Por qué una versión no puede entrar todavía, o NULL si puede. La usan el servicio (AP-CU34-01) y el trigger: una sola decisión.
CREATE OR REPLACE FUNCTION tarifas.fn_tar_falta_aviso(p_nuevo UUID, p_momento TIMESTAMPTZ)
RETURNS TEXT AS $$
DECLARE v_cambio RECORD; v_nueva JSONB; v_rige UUID;
BEGIN
  SELECT * INTO v_cambio FROM tarifas.cambio_tarifario WHERE tarifario_nuevo_id = p_nuevo;
  IF v_cambio.requiere_preaviso AND (v_cambio.fecha_aviso IS NULL
     OR p_momento < v_cambio.fecha_aviso + make_interval(days => v_cambio.dias_preaviso)) THEN
    RETURN format('el preaviso de %s días todavía no se cumple', v_cambio.dias_preaviso);
  END IF;
  v_nueva := tarifas.fn_tar_foto(p_nuevo);
  IF v_cambio.precios_avisados IS NOT NULL AND tarifas.fn_tar_sube_precio(v_cambio.precios_avisados, v_nueva, p_momento) THEN
    RETURN 'cobra más de lo que se avisó: hace falta un aviso nuevo';
  END IF;
  -- Contra la que se reemplaza, no contra la anterior de la cadena. Si ya se cerró, es la última que rigió.
  SELECT t.id INTO v_rige FROM catalogo.tarifario t
    JOIN catalogo.tarifario n ON n.id = p_nuevo AND n.codigo = t.codigo AND n.id <> t.id
   WHERE t.estado IN ('VIGENTE', 'SUSTITUIDO') OR (t.estado = 'ARCHIVADO' AND t.vigente_hasta IS NOT NULL)
   ORDER BY (t.estado = 'VIGENTE') DESC, t.vigente_hasta DESC NULLS LAST, t.version DESC LIMIT 1;
  IF v_rige IS NOT NULL AND tarifas.fn_tar_sube_precio(tarifas.fn_tar_foto(v_rige), v_nueva, p_momento) THEN
    -- Un preaviso de cero días no es un preaviso.
    IF v_cambio.requiere_preaviso IS NOT TRUE OR v_cambio.dias_preaviso <= 0 THEN
      RETURN 'cobra más que la versión que rige y se publicó sin preaviso';
    ELSIF v_cambio.precios_avisados IS NULL THEN
      RETURN 'cobra más que la versión que rige y no quedó guardado qué precios se avisaron: hace falta un aviso nuevo';
    END IF;
  END IF;
  RETURN NULL;
END $$ LANGUAGE plpgsql STABLE SET search_path = pg_catalog, pg_temp;

CREATE OR REPLACE FUNCTION fn_tar_validar_preaviso() RETURNS trigger AS $$
DECLARE v_falta TEXT;
BEGIN
  IF NEW.estado <> 'VIGENTE' OR OLD.estado = 'VIGENTE' THEN RETURN NEW; END IF;
  PERFORM tarifas.fn_tar_tomar_lo_que_usa(NEW.id);
  v_falta := tarifas.fn_tar_falta_aviso(NEW.id, now());
  IF v_falta IS NOT NULL THEN RAISE EXCEPTION 'R-TAR-08: %', v_falta; END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_tarifario_preaviso
  BEFORE UPDATE OF estado ON tarifario
  FOR EACH ROW EXECUTE FUNCTION fn_tar_validar_preaviso();

-- Al avisar se guardan la hora y los precios. Con el aviso dado no se mueven, ni el plazo: cambiarlos es un aviso nuevo, que pasa por
-- BORRADOR y empieza ahora.
CREATE OR REPLACE FUNCTION tarifas.fn_tar_guardar_lo_avisado() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'UPDATE' AND OLD.fecha_aviso IS NOT NULL THEN
    IF (NEW.fecha_aviso, NEW.dias_preaviso, NEW.requiere_preaviso, NEW.tipo_cambio, NEW.tarifario_nuevo_id)
         IS DISTINCT FROM (OLD.fecha_aviso, OLD.dias_preaviso, OLD.requiere_preaviso, OLD.tipo_cambio, OLD.tarifario_nuevo_id)
       AND (NEW.fecha_aviso IS NOT NULL OR NEW.tarifario_nuevo_id <> OLD.tarifario_nuevo_id
            OR (SELECT t.estado FROM catalogo.tarifario t WHERE t.id = OLD.tarifario_nuevo_id) IS DISTINCT FROM 'BORRADOR') THEN
      RAISE EXCEPTION 'R-TAR-08: el aviso ya se dio: su fecha, su tipo y su plazo no se cambian; vuelva la versión a BORRADOR y avise otra vez';
    END IF;
    NEW.precios_avisados := CASE WHEN NEW.fecha_aviso IS NOT NULL THEN OLD.precios_avisados END;
  ELSIF NEW.fecha_aviso IS NOT NULL THEN
    PERFORM 1 FROM catalogo.tarifario t WHERE t.id = NEW.tarifario_nuevo_id FOR NO KEY UPDATE;
    PERFORM tarifas.fn_tar_tomar_lo_que_usa(NEW.tarifario_nuevo_id);
    NEW.fecha_aviso := now();
    NEW.precios_avisados := tarifas.fn_tar_foto(NEW.tarifario_nuevo_id);
  ELSE
    NEW.precios_avisados := NULL;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_cambio_tarifario_avisado
  BEFORE INSERT OR UPDATE ON cambio_tarifario
  FOR EACH ROW EXECUTE FUNCTION tarifas.fn_tar_guardar_lo_avisado();

-- Una versión nace en BORRADOR o EN_PREAVISO y entra por el cambio de estado, que es donde se controla. AFTER: con ON CONFLICT DO
-- NOTHING la fila que ya está no cuenta.
CREATE OR REPLACE FUNCTION tarifas.fn_tar_tarifario_nace() RETURNS trigger AS $$
BEGIN
  IF NEW.estado IN ('VIGENTE', 'SUSTITUIDO', 'ARCHIVADO') AND NOT tarifas.fn_tar_es_semilla() THEN
    RAISE EXCEPTION 'R-TAR-08: una versión no nace en %; se crea en BORRADOR y entra con su control', NEW.estado;
  END IF;
  RETURN NULL;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_tarifario_nace
  AFTER INSERT ON tarifario
  FOR EACH ROW EXECUTE FUNCTION tarifas.fn_tar_tarifario_nace();

-- Lo que lee la alarma: cuántos precios nuevos están publicados y todavía no consta que se haya avisado a la gente, y desde
-- cuándo. Mientras tanto su preaviso no corre, y nadie se entera si no se mira.
CREATE OR REPLACE FUNCTION fn_ops_tarifarios_sin_aviso()
RETURNS TABLE (cuantos INTEGER, desde TIMESTAMPTZ) AS $$
  SELECT count(*)::int, min(c.publicado_en)
    FROM tarifas.cambio_tarifario c JOIN catalogo.tarifario t ON t.id = c.tarifario_nuevo_id
   WHERE t.estado = 'EN_PREAVISO' AND c.requiere_preaviso AND c.fecha_aviso IS NULL
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;
REVOKE ALL ON FUNCTION fn_ops_tarifarios_sin_aviso() FROM PUBLIC;
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'rol_alarmas') THEN
    GRANT EXECUTE ON FUNCTION fn_ops_tarifarios_sin_aviso() TO rol_alarmas;
  END IF;
END $$;

-- R-TAR-30 · dos personas: quien publica un tarifario no lo pone en vigencia. La semilla inserta el primero ya VIGENTE
-- (no hay a quien cobrarle antes); un servicio no puede insertar uno vigente. Quien lo publico queda fijo al salir de
-- BORRADOR: cambiarlo despues haria que la comparacion no dijera nada. Solo la clave foranea lo vacia, si la cuenta se
-- borra (ON DELETE SET NULL, que corre como el dueno de la tabla).
CREATE OR REPLACE FUNCTION fn_tar_segunda_persona() RETURNS trigger AS $$
BEGIN
  IF TG_NARGS > 0 THEN RAISE EXCEPTION 'R-TAR-30: %', TG_ARGV[0]; END IF;
  IF OLD.estado <> 'BORRADOR' AND NEW.aprobado_por IS DISTINCT FROM OLD.aprobado_por AND NEW.aprobado_por IS NOT NULL THEN
    RAISE EXCEPTION 'R-TAR-30: quien publicó el tarifario no se cambia después de publicarlo';
  END IF;
  IF NEW.estado = 'VIGENTE' AND OLD.estado <> 'VIGENTE' THEN
    IF NEW.aprobado_por IS NULL OR NEW.puesto_vigente_por IS NULL OR NEW.puesto_vigente_por = NEW.aprobado_por THEN
      RAISE EXCEPTION 'R-TAR-30: el tarifario lo pone en vigencia otra persona que quien lo publicó';
    END IF;
  ELSIF NEW.puesto_vigente_por IS DISTINCT FROM OLD.puesto_vigente_por AND NEW.puesto_vigente_por IS NOT NULL THEN
    RAISE EXCEPTION 'R-TAR-30: quién puso en vigencia el tarifario se escribe al ponerlo, y no se cambia';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_tarifario_segunda_persona
  BEFORE UPDATE OF estado, aprobado_por, puesto_vigente_por ON tarifario
  FOR EACH ROW EXECUTE FUNCTION fn_tar_segunda_persona();

-- Lo que solo se le prohibe a un servicio va en el WHEN: la funcion corre como su dueno y adentro no se ve quien escribe.
CREATE TRIGGER tg_tarifario_no_nace_vigente
  BEFORE INSERT ON tarifario
  FOR EACH ROW WHEN (NEW.estado = 'VIGENTE' AND current_user LIKE 'svc\_%')
  EXECUTE FUNCTION fn_tar_segunda_persona('un tarifario no nace vigente, lo pone en vigencia otra persona');

CREATE TRIGGER tg_tarifario_personas_no_se_borran
  BEFORE UPDATE OF aprobado_por, puesto_vigente_por ON tarifario
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND (
        (OLD.aprobado_por IS NOT NULL AND NEW.aprobado_por IS NULL)
     OR (OLD.puesto_vigente_por IS NOT NULL AND NEW.puesto_vigente_por IS NULL)))
  EXECUTE FUNCTION fn_tar_segunda_persona('quién publicó y quién puso en vigencia no se borran');

-- R-TAR-31 · un tarifario se propone y lo publica o devuelve OTRA persona. Nada propuesto rige: la version del tarifario nace
-- al publicarse. Lo propuesto no se corrige (se devuelve y se propone de nuevo) y lo resuelto no cambia.
ALTER TABLE propuesta_tarifario
  ADD CONSTRAINT ck_propuesta_tarifario_dos_personas CHECK (resuelta_por IS NULL OR resuelta_por <> propuesta_por);
ALTER TABLE propuesta_tarifario
  ADD CONSTRAINT ck_propuesta_tarifario_resolucion CHECK (
        (estado = 'PROPUESTA' AND resuelta_por IS NULL AND resuelta_en IS NULL AND motivo_devolucion IS NULL AND tarifario_id IS NULL)
     OR (estado = 'PUBLICADA' AND resuelta_por IS NOT NULL AND resuelta_en IS NOT NULL AND motivo_devolucion IS NULL
         AND tarifario_id IS NOT NULL)
     OR (estado = 'DEVUELTA' AND resuelta_por IS NOT NULL AND resuelta_en IS NOT NULL AND tarifario_id IS NULL
         AND length(btrim(motivo_devolucion)) > 0));

CREATE OR REPLACE FUNCTION fn_tar_propuesta_fija() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    IF NEW.estado <> 'PROPUESTA' THEN RAISE EXCEPTION 'R-TAR-31: una propuesta nace sin resolver'; END IF;
    RETURN NEW;
  END IF;
  IF TG_OP = 'DELETE' THEN
    IF current_user LIKE 'svc\_%' THEN RAISE EXCEPTION 'R-TAR-31: una propuesta no se borra'; END IF;
    RETURN OLD;
  END IF;
  IF OLD.estado <> 'PROPUESTA' THEN RAISE EXCEPTION 'R-TAR-31: la propuesta % ya esta resuelta y no cambia', OLD.id; END IF;
  IF (to_jsonb(NEW) - ARRAY['estado', 'resuelta_por', 'resuelta_en', 'motivo_devolucion', 'tarifario_id'])
     IS DISTINCT FROM (to_jsonb(OLD) - ARRAY['estado', 'resuelta_por', 'resuelta_en', 'motivo_devolucion', 'tarifario_id']) THEN
    RAISE EXCEPTION 'R-TAR-31: lo propuesto no se cambia: se devuelve y se propone de nuevo';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;
CREATE TRIGGER tg_propuesta_tarifario_fija
  BEFORE INSERT OR UPDATE OR DELETE ON propuesta_tarifario
  FOR EACH ROW EXECUTE FUNCTION fn_tar_propuesta_fija();

-- R-TAR-09 · unicidad fiscal
ALTER TABLE factura_electronica
  ADD CONSTRAINT uq_factura_cuf UNIQUE (cuf),
  ADD CONSTRAINT uq_factura_correlativo
    UNIQUE (nit_emisor, sucursal, punto_venta, numero_factura);
ALTER TABLE nota_credito_debito ADD CONSTRAINT uq_nota_cuf UNIQUE (cuf);

-- R-TAR-09 · un devengo, una factura viva. Aditivo y repetible: no borra nada; si ya hubiera dos, se detiene y lo dice.
DO $unica$
BEGIN
  IF EXISTS (SELECT 1 FROM tarifas.factura_electronica
              WHERE devengo_id IS NOT NULL AND estado_fiscal <> 'ANULADA'
              GROUP BY devengo_id HAVING count(*) > 1) THEN
    RAISE EXCEPTION 'R-TAR-09: hay devengos con mas de una factura sin anular; la aplicacion no tiene como anularlas (la nota de credito no anula): no siga y escale a quien responde por la facturacion para anularlas ante el SIN (no se borro nada)';
  END IF;
END $unica$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_factura_devengo_viva ON tarifas.factura_electronica (devengo_id)
  WHERE devengo_id IS NOT NULL AND estado_fiscal <> 'ANULADA';

-- R-TAR-10 · factura validada inmutable
CREATE OR REPLACE FUNCTION fn_tar_factura_inmutable() RETURNS trigger AS $$
BEGIN
  IF OLD.estado_fiscal = 'VALIDADA'
     AND NEW.estado_fiscal NOT IN ('ANULADA','VALIDADA') THEN
    RAISE EXCEPTION 'R-TAR-10: una factura validada solo se anula; emita nota de crédito';
  END IF;
  IF OLD.estado_fiscal = 'VALIDADA' AND NEW.monto_total <> OLD.monto_total THEN
    RAISE EXCEPTION 'R-TAR-10: no se puede modificar el monto de una factura validada';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_factura_inmutable
  BEFORE UPDATE ON factura_electronica
  FOR EACH ROW EXECUTE FUNCTION fn_tar_factura_inmutable();

-- R-TAR-33 · anular una factura: la pide una persona y la resuelve otra, un pedido vivo por factura validada
ALTER TABLE pedido_anulacion_factura
  ADD CONSTRAINT ck_pedido_anulacion_dos_personas CHECK (resuelta_por IS NULL OR resuelta_por <> pedida_por);
ALTER TABLE pedido_anulacion_factura
  ADD CONSTRAINT ck_pedido_anulacion_resuelto CHECK (
      (estado = 'PEDIDA') = (resuelta_por IS NULL) AND (resuelta_por IS NULL) = (resuelta_en IS NULL)
      AND (estado = 'RECHAZADA') = (motivo_rechazo IS NOT NULL)
      AND char_length(btrim(motivo)) BETWEEN 10 AND 200
      AND char_length(btrim(COALESCE(motivo_rechazo, '0123456789'))) BETWEEN 10 AND 500
  );
CREATE UNIQUE INDEX IF NOT EXISTS uq_pedido_anulacion_vivo ON pedido_anulacion_factura (factura_id)
  WHERE estado IN ('PEDIDA', 'APROBADA');

CREATE OR REPLACE FUNCTION fn_tar_pedido_anulacion_fijo() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'R-TAR-33: un pedido de anulación no se borra';
  END IF;
  IF TG_OP = 'INSERT' THEN
    IF NEW.estado <> 'PEDIDA' OR NOT EXISTS (
         SELECT 1 FROM tarifas.factura_electronica f WHERE f.id = NEW.factura_id AND f.estado_fiscal = 'VALIDADA') THEN
      RAISE EXCEPTION 'R-TAR-33: el pedido nace PEDIDA y sobre una factura validada';
    END IF;
    RETURN NEW;
  END IF;
  IF OLD.estado <> 'PEDIDA' OR NEW.estado NOT IN ('APROBADA', 'RECHAZADA')
     OR (NEW.id, NEW.factura_id, NEW.motivo, NEW.pedida_por, NEW.pedida_en, NEW.clave_idempotencia)
        IS DISTINCT FROM (OLD.id, OLD.factura_id, OLD.motivo, OLD.pedida_por, OLD.pedida_en, OLD.clave_idempotencia) THEN
    RAISE EXCEPTION 'R-TAR-33: el pedido de anulación % no cambia salvo al resolverlo', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_pedido_anulacion_fijo
  BEFORE INSERT OR UPDATE OR DELETE ON pedido_anulacion_factura
  FOR EACH ROW EXECUTE FUNCTION fn_tar_pedido_anulacion_fijo();

-- R-TAR-34 · dos personas: quien da de alta un proveedor de pago no lo activa, porque por ahi pasa la plata. Los de la
-- semilla nacen activos y sin autor; un servicio no puede insertar uno activo ni sin autor. Uno apagado sin autor (de
-- antes de esta columna) no se activa: se da de alta de nuevo.
CREATE OR REPLACE FUNCTION fn_tar_segunda_persona_de_proveedor() RETURNS trigger AS $$
BEGIN
  IF TG_NARGS > 0 THEN RAISE EXCEPTION 'R-TAR-34: %', TG_ARGV[0]; END IF;
  -- A uno sin autor (los de la semilla) solo se lo escribe quien administra la base: que un servicio no toque el autor lo
  -- corta tg_proveedor_pago_autor_no_lo_pone_un_servicio, porque aca adentro current_user es el dueno (SECURITY DEFINER).
  -- Activarlo sigue pidiendo dos personas distintas.
  IF OLD.creado_por IS NOT NULL AND NEW.creado_por IS NOT NULL AND NEW.creado_por <> OLD.creado_por THEN
    RAISE EXCEPTION 'R-TAR-34: quien dio de alta al proveedor no se cambia';
  END IF;
  IF OLD.rechazado_por IS NOT NULL AND (NEW.activo OR NEW.rechazado_por <> OLD.rechazado_por) THEN
    RAISE EXCEPTION 'R-TAR-34: un proveedor rechazado no se activa ni se vuelve a decidir';
  END IF;
  IF OLD.rechazado_por IS NULL AND NEW.rechazado_por IS NOT NULL
     AND (OLD.activo OR NEW.activo OR NEW.creado_por IS NULL
          OR length(btrim(coalesce(NEW.motivo_rechazo, ''))) = 0) THEN
    RAISE EXCEPTION 'R-TAR-34: se rechaza o se retira un proveedor que espera, y se dice por qué';
  END IF;
  IF NEW.activo AND NOT OLD.activo THEN
    IF NEW.creado_por IS NULL OR NEW.activado_por IS NULL OR NEW.activado_por = NEW.creado_por THEN
      RAISE EXCEPTION 'R-TAR-34: al proveedor lo activa otra persona que quien lo dio de alta';
    END IF;
  ELSIF NEW.activado_por IS DISTINCT FROM OLD.activado_por AND NEW.activado_por IS NOT NULL THEN
    RAISE EXCEPTION 'R-TAR-34: quién activó al proveedor se escribe al activarlo, y no se cambia';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_proveedor_pago_segunda_persona ON proveedor_pago;
CREATE TRIGGER tg_proveedor_pago_segunda_persona
  BEFORE UPDATE OF activo, creado_por, activado_por, rechazado_por ON proveedor_pago
  FOR EACH ROW EXECUTE FUNCTION fn_tar_segunda_persona_de_proveedor();

DROP TRIGGER IF EXISTS tg_proveedor_pago_no_nace_activo ON proveedor_pago;
CREATE TRIGGER tg_proveedor_pago_no_nace_activo
  BEFORE INSERT ON proveedor_pago
  FOR EACH ROW WHEN ((NEW.activo OR NEW.creado_por IS NULL) AND current_user LIKE 'svc\_%')
  EXECUTE FUNCTION fn_tar_segunda_persona_de_proveedor('un proveedor nace apagado y con quien lo dio de alta');

DROP TRIGGER IF EXISTS tg_proveedor_pago_autor_no_lo_pone_un_servicio ON proveedor_pago;
CREATE TRIGGER tg_proveedor_pago_autor_no_lo_pone_un_servicio
  BEFORE UPDATE OF creado_por ON proveedor_pago
  FOR EACH ROW WHEN (NEW.creado_por IS DISTINCT FROM OLD.creado_por AND NEW.creado_por IS NOT NULL
                     AND current_user LIKE 'svc\_%')
  EXECUTE FUNCTION fn_tar_segunda_persona_de_proveedor('quien dio de alta al proveedor no se cambia');

DROP TRIGGER IF EXISTS tg_proveedor_pago_personas_no_se_borran ON proveedor_pago;
CREATE TRIGGER tg_proveedor_pago_personas_no_se_borran
  BEFORE UPDATE OF creado_por, activado_por, rechazado_por, motivo, motivo_rechazo ON proveedor_pago
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND (
        (OLD.creado_por IS NOT NULL AND NEW.creado_por IS NULL)
     OR (OLD.activado_por IS NOT NULL AND NEW.activado_por IS NULL)
     OR (OLD.rechazado_por IS NOT NULL AND NEW.rechazado_por IS NULL)
     OR (OLD.motivo IS NOT NULL AND NEW.motivo IS DISTINCT FROM OLD.motivo)
     OR (OLD.motivo_rechazo IS NOT NULL AND NEW.motivo_rechazo IS DISTINCT FROM OLD.motivo_rechazo)))
  EXECUTE FUNCTION fn_tar_segunda_persona_de_proveedor('quién dio de alta, quién decidió y por qué no se borran');


-- R-TAR-11 · no devolver más de lo cobrado
-- R1-01 (REV-1): bajo READ COMMITTED dos devoluciones simultáneas no ven la fila sin confirmar de la otra y las
-- dos pasan el tope (8 pedidos de Bs 18 sobre Bs 18 dejaban Bs 144). Se serializa por devengo con un candado
-- consultivo de transacción ANTES de sumar: la suma siguiente toma su propia instantánea y ya ve lo confirmado.
-- No es FOR UPDATE: devengo_comision es append-only y svc_tarifas no tiene UPDATE, sin el cual FOR UPDATE se
-- rechaza. CU-33 toma el mismo candado (misma clave de texto) antes de calcular el disponible.
CREATE OR REPLACE FUNCTION fn_tar_validar_devolucion() RETURNS trigger AS $$
DECLARE v_cobrado NUMERIC(12,2); v_devuelto NUMERIC(12,2);
BEGIN
  PERFORM pg_advisory_xact_lock(hashtextextended('tarifas.devolucion_comision|devengo|' || NEW.devengo_id::text, 0));
  SELECT COALESCE(SUM(monto_cobrado),0) INTO v_cobrado
    FROM cargo_comision WHERE devengo_id = NEW.devengo_id AND estado = 'COBRADO';
  SELECT COALESCE(SUM(monto_devuelto),0) INTO v_devuelto
    FROM devolucion_comision
   WHERE devengo_id = NEW.devengo_id AND estado = 'EJECUTADA' AND id <> NEW.id;
  IF v_devuelto + NEW.monto_devuelto > v_cobrado THEN
    RAISE EXCEPTION 'R-TAR-11: devolución (%) excede lo cobrado (%)',
                    v_devuelto + NEW.monto_devuelto, v_cobrado;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_devolucion_maxima
  BEFORE INSERT OR UPDATE ON devolucion_comision
  FOR EACH ROW EXECUTE FUNCTION fn_tar_validar_devolucion();

-- R-TAR-24 · quien pagó la comisión no decide su devolución (condición 105). Se suma a R-TAR-22. SECURITY DEFINER de alcance
-- mínimo: contesta sin depender de las políticas de fila de la sesión.
CREATE OR REPLACE FUNCTION tarifas.fn_tar_devolucion_ajena() RETURNS trigger AS $$
DECLARE v_obligado UUID;
BEGIN
  SELECT usuario_obligado_id INTO v_obligado FROM tarifas.devengo_comision WHERE id = NEW.devengo_id;
  -- Rechazar no devuelve nada: la solicitud tiene que poder cerrarse.
  IF NEW.estado <> 'RECHAZADA' AND v_obligado IN (NEW.solicitada_por, NEW.autorizada_por) THEN
    RAISE EXCEPTION 'R-TAR-24: quien pago la comision % no pide ni autoriza su devolucion', NEW.devengo_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp;

DROP TRIGGER IF EXISTS tg_devolucion_ajena ON devolucion_comision;
CREATE TRIGGER tg_devolucion_ajena
  BEFORE INSERT OR UPDATE ON devolucion_comision
  FOR EACH ROW EXECUTE FUNCTION tarifas.fn_tar_devolucion_ajena();

-- R-TAR-25 · una devolución rechazada dice quién y por qué, y no cambia más (condición 160). Se puede pedir otra.
ALTER TABLE devolucion_comision DROP CONSTRAINT IF EXISTS ck_devolucion_comision_rechazo;
ALTER TABLE devolucion_comision
  ADD CONSTRAINT ck_devolucion_comision_rechazo CHECK (
      (estado = 'RECHAZADA') = (rechazada_por IS NOT NULL)
      AND (estado <> 'RECHAZADA'
           OR (motivo_rechazo IS NOT NULL AND rechazada_en IS NOT NULL AND autorizada_por IS NULL))
  );
CREATE OR REPLACE FUNCTION tarifas.fn_tar_devolucion_rechazada_final() RETURNS trigger AS $$
BEGIN
  RAISE EXCEPTION 'R-TAR-25: la devolucion % esta rechazada y no cambia', OLD.id;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

DROP TRIGGER IF EXISTS tg_devolucion_rechazada_final ON devolucion_comision;
CREATE TRIGGER tg_devolucion_rechazada_final
  BEFORE UPDATE ON devolucion_comision
  FOR EACH ROW WHEN (OLD.estado = 'RECHAZADA')
  EXECUTE FUNCTION tarifas.fn_tar_devolucion_rechazada_final();

-- R-TAR-12 · consumidor final: precio con impuestos incluidos
ALTER TABLE concepto_tarifa
  ADD CONSTRAINT ck_concepto_precio_final CHECK (
      NOT (gravado_iva AND NOT precio_incluye_impuesto
           AND sujeto_obligado IN ('BENEFICIARIO_DEL_TURNO','PAGADOR_DE_LA_OPERACION'))
  );
-- Decisión del dueño (2026-12-30): con IVA se paga lo mismo, lo pague quien lo pague: el precio lo incluye siempre.
-- NOT VALID y solo si no existe (regla 97.3.5): las filas de antes quedan como se publicaron; ninguna nueva entra así.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_concepto_precio_iva_incluido'
                    AND conrelid = 'tarifas.concepto_tarifa'::regclass) THEN
    ALTER TABLE tarifas.concepto_tarifa
      ADD CONSTRAINT ck_concepto_precio_iva_incluido CHECK (precio_incluye_impuesto OR NOT gravado_iva) NOT VALID;
  END IF;
END $$;

-- R-TAR-13 · toda factura offline bajo un evento significativo
ALTER TABLE factura_electronica
  ADD CONSTRAINT ck_factura_offline_evento CHECK (
      estado_fiscal <> 'EMITIDA_OFFLINE' OR evento_significativo_id IS NOT NULL
  );

-- R-TAR-28 · la cotización cargada a mano: dos personas, fuente a la vista, una autorizada por día, y resuelta no se toca.
-- Una equivocada se corrige con otra entre dos personas: la anterior queda REEMPLAZADA, con las dos a la vista.
ALTER TABLE cotizacion_manual
  ADD CONSTRAINT ck_cotizacion_manual_dos_personas CHECK (resuelta_por IS NULL OR resuelta_por <> pedida_por);
ALTER TABLE cotizacion_manual
  ADD CONSTRAINT ck_cotizacion_manual_fuente CHECK (
      char_length(btrim(fuente_nombre)) >= 3 AND fuente_url ~ '^https://[^[:space:]]+$'
  );
ALTER TABLE cotizacion_manual
  ADD CONSTRAINT ck_cotizacion_manual_resuelta CHECK (
      (estado = 'PEDIDA') = (resuelta_por IS NULL) AND (resuelta_por IS NULL) = (resuelta_en IS NULL)
      AND (estado = 'RECHAZADA') = (motivo_rechazo IS NOT NULL)
      AND (estado = 'REEMPLAZADA') = (reemplazada_en IS NOT NULL)
      AND (motivo_autorizacion IS NULL OR estado IN ('AUTORIZADA', 'REEMPLAZADA'))
      AND (corrige_id IS NULL) = (motivo_correccion IS NULL) AND corrige_id IS DISTINCT FROM id
      AND char_length(btrim(COALESCE(motivo_rechazo, '0123456789'))) BETWEEN 10 AND 500
      AND char_length(btrim(COALESCE(motivo_autorizacion, '0123456789'))) BETWEEN 10 AND 500
      AND char_length(btrim(COALESCE(motivo_correccion, '0123456789'))) BETWEEN 10 AND 500
  );
CREATE UNIQUE INDEX IF NOT EXISTS uq_cotizacion_manual_autorizada ON cotizacion_manual (fecha) WHERE estado = 'AUTORIZADA';
CREATE UNIQUE INDEX IF NOT EXISTS uq_cotizacion_manual_pedida ON cotizacion_manual (fecha) WHERE estado = 'PEDIDA';

CREATE OR REPLACE FUNCTION fn_tar_cotizacion_manual_inmutable() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'R-TAR-28: una cotización manual no se borra';
  END IF;
  IF TG_OP = 'INSERT' THEN
    IF NEW.estado <> 'PEDIDA' THEN
      RAISE EXCEPTION 'R-TAR-28: una cotización manual nace pedida; la autoriza otra persona después';
    END IF;
    RETURN NEW;
  END IF;
  IF NOT ((OLD.estado = 'PEDIDA' AND NEW.estado IN ('AUTORIZADA', 'RECHAZADA'))
          OR (OLD.estado = 'AUTORIZADA' AND NEW.estado = 'REEMPLAZADA'
              AND (NEW.resuelta_por, NEW.resuelta_en, NEW.motivo_autorizacion)
                  IS NOT DISTINCT FROM (OLD.resuelta_por, OLD.resuelta_en, OLD.motivo_autorizacion)))
     OR (NEW.id, NEW.fecha, NEW.bolivianos_por_dolar, NEW.fuente_nombre, NEW.fuente_url, NEW.pedida_por, NEW.pedida_en,
         NEW.clave_idempotencia, NEW.corrige_id, NEW.motivo_correccion)
        IS DISTINCT FROM
        (OLD.id, OLD.fecha, OLD.bolivianos_por_dolar, OLD.fuente_nombre, OLD.fuente_url, OLD.pedida_por, OLD.pedida_en,
         OLD.clave_idempotencia, OLD.corrige_id, OLD.motivo_correccion) THEN
    RAISE EXCEPTION 'R-TAR-28: la cotización manual % no cambia salvo al resolverla; se pide otra', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_cotizacion_manual_inmutable
  BEFORE INSERT OR UPDATE OR DELETE ON cotizacion_manual
  FOR EACH ROW EXECUTE FUNCTION fn_tar_cotizacion_manual_inmutable();

-- La oficial y una manual del mismo día conviven, y una manual corregida deja de regir sin borrarse: una sola vigente por par,
-- fecha y fuente. Se retira la unicidad anterior, que no distinguía la fuente.
DROP INDEX IF EXISTS catalogo.uq_tipo_cambio_moneda_destino_fecha_moneda_origen;
CREATE UNIQUE INDEX IF NOT EXISTS uq_tipo_cambio_vigente
  ON catalogo.tipo_cambio (moneda_destino, fecha, moneda_origen, fuente) WHERE reemplazado_en IS NULL;

-- R-TAR-14 · cuatro ojos en la versión de un parámetro financiero
ALTER TABLE version_parametro
  ADD CONSTRAINT ck_version_parametro_cuatro_ojos CHECK (
      aprobado_por IS NULL OR aprobado_por <> propuesto_por
  );
ALTER TABLE version_parametro
  ADD CONSTRAINT ck_version_parametro_aprobada_completa CHECK (
      estado <> 'APROBADA' OR (aprobado_por IS NOT NULL AND aprobado_en IS NOT NULL)
  );
-- 2026-12-12 · L10: el rechazo también es de otra persona, y lleva quién, cuándo y por qué
ALTER TABLE version_parametro
  ADD CONSTRAINT ck_version_parametro_rechazo_cuatro_ojos CHECK (
      rechazado_por IS NULL OR rechazado_por <> propuesto_por
  );
ALTER TABLE version_parametro
  ADD CONSTRAINT ck_version_parametro_rechazada_completa CHECK (
      estado <> 'RECHAZADA'
      OR (rechazado_por IS NOT NULL AND rechazado_en IS NOT NULL AND motivo_rechazo IS NOT NULL
          AND char_length(btrim(motivo_rechazo)) BETWEEN 10 AND 500)
  );

-- R-TAR-15 · valor no negativo; moneda solo para montos; nivel solo si el parámetro es por nivel;
--            sin unidad decidida (DECISION_REQUIRED) no se aprueba
ALTER TABLE version_parametro
  ADD CONSTRAINT ck_version_parametro_valor CHECK (valor >= 0);

CREATE OR REPLACE FUNCTION fn_tar_version_parametro_coherente() RETURNS trigger AS $$
DECLARE v_param RECORD;
BEGIN
  SELECT codigo, unidad, por_nivel INTO v_param FROM parametro_financiero WHERE id = NEW.parametro_id;
  -- D34 (R-GRP-22): la tasa del recargo es a lo sumo 3 % mensual y su tope a lo sumo la cuota (100 %).
  IF v_param.codigo = 'TASA_DE_RECARGO' AND NEW.valor > 3 THEN
    RAISE EXCEPTION 'R-GRP-22: la tasa de recargo por mora no puede pasar de 3 por ciento mensual (art. 409 del Codigo Civil)';
  END IF;
  IF v_param.codigo = 'TOPE_DEL_RECARGO' AND NEW.valor > 100 THEN
    RAISE EXCEPTION 'R-GRP-22: el tope del recargo no puede pasar de la cuota (art. 534 del Codigo Civil)';
  END IF;
  IF (v_param.unidad = 'MONTO') <> (NEW.moneda IS NOT NULL) THEN
    RAISE EXCEPTION 'R-TAR-15: la moneda va si y solo si la unidad es MONTO';
  END IF;
  IF v_param.por_nivel <> (NEW.nivel_codigo IS NOT NULL) THEN
    RAISE EXCEPTION 'R-TAR-15: el nivel va si y solo si el parámetro es por nivel';
  END IF;
  IF NEW.estado = 'APROBADA' AND v_param.unidad IS NULL THEN
    RAISE EXCEPTION 'R-TAR-15: el parámetro no tiene unidad decidida; no se aprueba un valor';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_version_parametro_coherente
  BEFORE INSERT OR UPDATE ON version_parametro
  FOR EACH ROW EXECUTE FUNCTION fn_tar_version_parametro_coherente();

-- R-TAR-16 · la versión solo transita PROPUESTA -> APROBADA | RECHAZADA; lo demás no se toca
CREATE OR REPLACE FUNCTION fn_tar_version_parametro_inmutable() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'R-TAR-16: una versión de parámetro no se borra';
  END IF;
  IF OLD.estado <> 'PROPUESTA'
     OR NEW.estado NOT IN ('APROBADA', 'RECHAZADA')
     OR NEW.parametro_id <> OLD.parametro_id
     OR NEW.nivel_codigo IS DISTINCT FROM OLD.nivel_codigo
     OR NEW.valor <> OLD.valor
     OR NEW.moneda IS DISTINCT FROM OLD.moneda
     OR NEW.vigente_desde <> OLD.vigente_desde
     OR NEW.propuesto_por <> OLD.propuesto_por
     OR NEW.clave_idempotencia <> OLD.clave_idempotencia THEN
    RAISE EXCEPTION 'R-TAR-16: la versión % es inmutable salvo su resolución; se corrige con una versión nueva', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_version_parametro_inmutable
  BEFORE UPDATE OR DELETE ON version_parametro
  FOR EACH ROW EXECUTE FUNCTION fn_tar_version_parametro_inmutable();

-- R-TAR-17 · una versión congelada por grupo, parámetro y nivel (NULL de nivel cuenta como valor)
CREATE UNIQUE INDEX IF NOT EXISTS uq_parametro_congelado_grupo
  ON parametro_congelado_grupo (grupo_id, parametro_id, COALESCE(nivel_codigo, ''));

-- R-TAR-18 · una devolución por devengo y clave (CU-33 la recibe de la Idempotency-Key).
-- Parcial porque las filas de antes (y las semillas de dev/volumen) no tienen clave; todo escritor
-- nuevo la escribe. Un SELECT previo no alcanza: entre el SELECT y el INSERT entra el duplicado
-- (regla 91.2.4). B-02 · EJEC1 2026-12-01.
CREATE UNIQUE INDEX IF NOT EXISTS uq_devolucion_comision_clave
  ON devolucion_comision (devengo_id, clave_idempotencia)
  WHERE clave_idempotencia IS NOT NULL;
-- R1-02 (REV-1): el UNIQUE parcial no frena a un escritor que omite la clave. El CHECK obliga a toda fila
-- NUEVA; NOT VALID deja sin validar las anteriores a la columna (regla 97.3.5: expandir, migrar, contraer).
-- R2-03: se agrega SOLO si no existe. Antes se reescribía (DROP + ADD NOT VALID) en cada aplicación y deshacía
-- un VALIDATE hecho después del backfill. Plan de contracción: REPORTE de EJEC1 § R2-03.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_devolucion_comision_clave') THEN
    ALTER TABLE devolucion_comision
      ADD CONSTRAINT ck_devolucion_comision_clave CHECK (clave_idempotencia IS NOT NULL) NOT VALID;
  END IF;
END $$;

-- R-TAR-19 · un solo cargo COBRADO por devengo (EJ1-N1). CU-31 lo cuida con un candado consultivo por devengo, pero
-- el candado vive en la aplicación; la invariante tiene que vivir acá (regla 91.2): un script o un servicio que se
-- saltee el caso de uso no puede cobrar dos veces la misma comisión.
CREATE UNIQUE INDEX IF NOT EXISTS uq_cargo_comision_cobrado
  ON cargo_comision (devengo_id)
  WHERE estado = 'COBRADO';

-- R-TAR-20 · un cargo se cobra en la moneda de su devengo (REV-7 R7-32, EJEC-7d 2026-12-03). Con P-27 cada liquidacion
-- filtra devengos y cargos por SU moneda: un cargo USD sobre un devengo BOB no entraba ni en la de BOB ni en la de USD,
-- y con saldos en cero las dos cerraban con ese cobro en ningun lado. CU-31 siempre escribe la del devengo, pero esa
-- invariante vivia en la aplicacion (regla 91.2). Prechequeo: si ya hay filas fuera de la regla, aplicar corta con el
-- conteo en vez de dejar el trigger sobre datos que lo violan.
DO $$
DECLARE v_fuera INT;
BEGIN
  SELECT count(*) INTO v_fuera
    FROM cargo_comision c JOIN devengo_comision d ON d.id = c.devengo_id
   WHERE c.moneda <> d.moneda;
  IF v_fuera > 0 THEN
    RAISE EXCEPTION 'R-TAR-20: % cargo(s) en otra moneda que su devengo; se corrigen con su contra-asiento antes de aplicar', v_fuera;
  END IF;
END $$;

CREATE OR REPLACE FUNCTION fn_tar_cargo_moneda_del_devengo() RETURNS trigger AS $$
DECLARE v_moneda CHAR(3);
BEGIN
  SELECT d.moneda INTO v_moneda FROM devengo_comision d WHERE d.id = NEW.devengo_id;
  IF v_moneda IS DISTINCT FROM NEW.moneda THEN
    RAISE EXCEPTION 'R-TAR-20: el cargo de % va en la moneda de su devengo (%), no en %', NEW.devengo_id, v_moneda, NEW.moneda;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_cargo_comision_moneda_del_devengo
  BEFORE INSERT OR UPDATE OF moneda, devengo_id ON cargo_comision
  FOR EACH ROW EXECUTE FUNCTION fn_tar_cargo_moneda_del_devengo();

-- R-TAR-21 · una cotizacion del BCB lleva la URL de la que se descargo (D29, Pablo 2026-12-09; regla 97.4.2:
-- procedencia registrada). Con `fecha` y `cargado_en` (la hora) es lo que permite reconstruir de donde salio el valor.
-- La URL no se infiere: la tarea de descarga la escribe junto con la cotizacion y la base rechaza la que no la trae.
ALTER TABLE tipo_cambio DROP CONSTRAINT IF EXISTS ck_tipo_cambio_url_del_bcb;
ALTER TABLE tipo_cambio
  ADD CONSTRAINT ck_tipo_cambio_url_del_bcb CHECK (fuente <> 'BCB' OR (fuente_url IS NOT NULL AND length(btrim(fuente_url)) > 0));
```

---

## R-UIF — Prevención de LGI/FT y reportes

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-UIF-01 | Los umbrales son datos con vigencia y base normativa | UIF | [[CU-41 Detectar umbral y registrar formulario PCC-01]] |
| R-UIF-02 | Superar un umbral genera registro obligatorio | UIF arts. 52 y 53 | [[CU-41 Detectar umbral y registrar formulario PCC-01]] |
| R-UIF-03 | La ventana de acumulación reinicia tras superar el umbral | UIF | [[CU-41 Detectar umbral y registrar formulario PCC-01]] |
| R-UIF-04 | Se guarda el tipo de cambio aplicado | Reproducibilidad | [[CU-41 Detectar umbral y registrar formulario PCC-01]] |
| R-UIF-05 | Cada registro pertenece a un período de remisión | UIF (día 15) | [[CU-43 Remitir los reportes mensuales a la UIF]] |
| R-UIF-06 | Si no hubo operaciones, se informa en cero | UIF | [[CU-43 Remitir los reportes mensuales a la UIF]] |
| R-UIF-07 | Una alerta no se cierra sin conclusión | UIF | [[CU-44 De alerta de monitoreo a reporte de operación sospechosa]] |
| R-UIF-08 | Todo caso e investigación tiene plazo guardado | UIF | [[CU-44 De alerta de monitoreo a reporte de operación sospechosa]] |
| R-UIF-09 | No se opera sin debida diligencia vigente | UIF | [[CU-02 Elevar nivel de debida diligencia]] |
| R-UIF-10 | Un PEP exige diligencia reforzada y doble revisión | UIF | [[CU-03 Declaración PEP y beneficiario final]] |
| R-UIF-11 | Una sola calificación de riesgo vigente por cliente | UIF | [[CU-02 Elevar nivel de debida diligencia]] |
| R-UIF-12 | Un solo oficial de cumplimiento titular activo | UIF designación | [[CU-49 Designar al oficial de cumplimiento y capacitar]] |
| R-UIF-14 | Un cribado de contraparte resuelto lleva quién y cuándo lo resolvió, el de una persona natural dice quién es, SIN_COINCIDENCIA equivale a cero coincidencias, y solo una coincidencia potencial se resuelve (una vez): lo resuelto o limpio no cambia más | UIF debida diligencia · cuatro ojos | [[CU-143 Dar de alta un socio comercial con su expediente KYB]] |
| R-UIF-15 | La respuesta a un requerimiento de autoridad la prepara una persona y la aprueba otra; lo aprobado es lo que se preparó —el enlace y la huella SHA-256 del archivo— y ya no cambia. Sin responder no se archiva, y su plazo no se corre | Reserva de la información del cliente · segregación de funciones | [[CU-45 Atender un requerimiento de autoridad]] |
| R-UIF-20 | Toda operación confirmada se evalúa una vez, y la que no se pudo medir queda pendiente con su motivo | UIF arts. 52 y 53 | [[CU-41 Detectar umbral y registrar formulario PCC-01]] |
| R-UIF-29 | Un freno de salidas por coincidencia lo libera una persona distinta de quien la descartó y de la propia persona, y solo si fue descartada; el de alta termina cuando se la criba; liberado, no cambia más | Segregación de funciones | [[CU-06 Revisión periódica de conocimiento del cliente]] |
| R-UIF-27 | Una coincidencia ya descartada se da por resuelta solo mientras ese descarte siga vigente; si no, la revisa una persona. Los parámetros los define Cumplimiento | Debida diligencia continua | [[CU-06 Revisión periódica de conocimiento del cliente]] |
| R-UIF-24 | Un registro de un mes ya reportado que no está en ningún reporte se cuenta, se lista y hace sonar una alarma; el reporte generado no cambia | UIF arts. 52 y 53 · Control interno | [[CU-41 Detectar umbral y registrar formulario PCC-01]] |
| R-UIF-28 | El control de personas deja de solo contar cuando lo proponen y aprueban dos personas distintas; después no vuelve atrás. Solo el arranque del servicio lo enciende o lo apaga | Segregación de funciones | [[CU-06 Revisión periódica de conocimiento del cliente]] |
| R-UIF-26 | Nadie ve, resuelve ni libera una coincidencia, un caso o una alerta propia ni de alguien con quien comparte grupo o negocio | Segregación de funciones · Conflicto de interés | [[CU-06 Revisión periódica de conocimiento del cliente]] |
| R-UIF-21 | Lo que debía generar formulario se compara con lo generado, sin usar el código del motor | Control interno | [[CU-41 Detectar umbral y registrar formulario PCC-01]] |
| R-UIF-22 | Una operación medida en otra moneda dice qué cotización usó, de qué día y de dónde salió | Control interno; UIF art. 52 | [[CU-41 Detectar umbral y registrar formulario PCC-01]] |
| R-UIF-23 | Si se corrige una cotización, o la del día llega después de medir, se vuelve a medir lo que se midió con otra: quedan las dos medidas, lo ya informado no se pisa y repetir no duplica | Control interno; regla 91.1.3 | [[CU-41 Detectar umbral y registrar formulario PCC-01]] |

```sql
-- R-UIF-01 · umbrales versionados con su cita normativa
ALTER TABLE umbral_reporte_uif
  ADD CONSTRAINT ck_umbral_base_normativa CHECK (length(trim(base_normativa)) > 0),
  ADD CONSTRAINT ck_umbral_ventana CHECK (
      (es_acumulado AND ventana_dias_calendario IS NOT NULL)
   OR (NOT es_acumulado AND ventana_dias_calendario IS NULL)
  );

ALTER TABLE umbral_reporte_uif
  ADD CONSTRAINT ex_umbral_vigencia
  EXCLUDE USING gist (
    formulario WITH =, concepto_operacion WITH =, es_acumulado WITH =,
    daterange(vigente_desde, vigente_hasta, '[]') WITH &&
  ) WHERE (activo);

-- R-UIF-03 y R-UIF-04 · coherencia del registro por umbral
ALTER TABLE registro_operacion_relevante
  ADD CONSTRAINT ck_operelev_ventana CHECK (
      (es_acumulada AND ventana_desde IS NOT NULL AND ventana_hasta IS NOT NULL)
   OR (NOT es_acumulada AND ventana_desde IS NULL)
  ),
  ADD CONSTRAINT ck_operelev_tipo_cambio CHECK (
      moneda = 'USD' OR tipo_cambio_aplicado > 0
  ),
  ADD CONSTRAINT ck_operelev_declaracion CHECK (
      exento
   OR formulario <> 'PCC-01'
   OR (origen_declarado IS NOT NULL AND destino_declarado IS NOT NULL)
   OR motivo_exencion IS NOT NULL
  ),
  ADD CONSTRAINT ck_operelev_periodo CHECK (periodo_remision ~ '^\d{4}-\d{2}$');

-- R-UIF-04 · la conversión a dólares se hace en un solo lugar, en el servicio `cumplimiento` (`CotizacionDelDolar`): divide por
-- la oficial del catálogo y guarda en cada medición con cuál lo hizo. Se retira la que vivía en la base.
DROP FUNCTION IF EXISTS fn_fx_a_usd(NUMERIC, CHAR, DATE);

-- R-UIF-04 · desde que fecha sirve una cotizacion para el dia de una operacion (decision del dueno, 2026-12-30, provisoria): un dia
-- habil, solo la suya; en fin de semana o feriado nacional, la ultima publicada, que es la del ultimo dia habil. `p_dias` es el tope
-- de antiguedad y sale de la configuracion del servicio.
CREATE OR REPLACE FUNCTION cumplimiento.fn_uif_cotizacion_desde(p_dia DATE, p_dias INTEGER) RETURNS DATE AS $$
  SELECT COALESCE(max(p_dia - i), p_dia - p_dias)
    FROM generate_series(0, p_dias) AS i
   WHERE extract(isodow FROM p_dia - i) < 6
     AND NOT EXISTS (SELECT 1 FROM catalogo.dia_no_habil n WHERE n.fecha = p_dia - i AND n.alcance = 'NACIONAL')
$$ LANGUAGE sql STABLE SET search_path = pg_catalog, pg_temp;

-- Mapeo del tipo de transacción al concepto de operación del instructivo
CREATE OR REPLACE FUNCTION fn_uif_concepto(p_tipo TEXT) RETURNS TEXT AS $$
BEGIN
  RETURN CASE p_tipo
    WHEN 'RECARGA'           THEN 'CARGA_BILLETERA'
    WHEN 'RETIRO'            THEN 'RETIRO_BILLETERA'
    WHEN 'TRANSFERENCIA_P2P' THEN 'TRANSFERENCIA_BILLETERA'
    WHEN 'APORTE_A_GRUPO'    THEN 'TRANSFERENCIA_BILLETERA'
    ELSE 'ELECTRONICA'
  END;
END $$ LANGUAGE plpgsql IMMUTABLE;

-- R-UIF-13 · un registro por transacción y umbral (hace idempotente el motor)
ALTER TABLE registro_operacion_relevante
  ADD CONSTRAINT uq_operelev_tx_umbral UNIQUE (transaccion_id, umbral_reporte_id);

-- R-UIF-02 · R-UIF-03: el motor de umbrales vive en el servicio `cumplimiento` (CU-41, CU-42), que evalúa cada
-- transacción confirmada a partir del evento del libro (regla 98.1: un servicio no escribe en el esquema de otro).
-- Una operación de dinero nunca depende de esa evaluación. Se retiran las piezas que lo hacían desde la base.
DROP TRIGGER IF EXISTS tg_movimiento_umbrales_uif ON movimiento_billetera;
DROP FUNCTION IF EXISTS fn_uif_disparar_registro();
DROP FUNCTION IF EXISTS fn_uif_registrar_operacion(UUID);
DROP FUNCTION IF EXISTS fn_uif_reevaluar_pendientes();
DROP FUNCTION IF EXISTS fn_uif_pendientes();
DROP FUNCTION IF EXISTS fn_uif_anotar_pendiente(UUID, TEXT, TEXT);
DROP FUNCTION IF EXISTS fn_uif_acumulado(UUID, UUID, DATE);
DROP FUNCTION IF EXISTS fn_uif_acumulado(UUID, UUID, DATE, BIGINT);
DROP FUNCTION IF EXISTS fn_uif_titular(UUID);

-- R-UIF-20 · una operación evaluada tiene con qué se midió, y cada estado dice lo que falta
ALTER TABLE operacion_evaluada_uif
  ADD CONSTRAINT ck_opevaluif_estado_coherente CHECK (
      CASE estado
        WHEN 'EVALUADA' THEN usuario_id IS NOT NULL AND evaluada_en IS NOT NULL
             AND COALESCE(tipo_cambio_aplicado, 0) > 0 AND monto_equivalente_usd IS NOT NULL
        ELSE evaluada_en IS NULL AND tipo_cambio_aplicado IS NULL AND monto_equivalente_usd IS NULL
             AND (usuario_id IS NULL) = (estado = 'SIN_TITULAR')
      END);

-- R-UIF-26 · si una persona tiene parte con otra: es ella misma, está o estuvo en un grupo con ella, o representa o representó al
-- mismo negocio. Una postulación o una invitación no cuentan: cualquiera podría crearlas para apartar a alguien.
-- EXCEPCIÓN a 98.1.1 (invariante 11), enumerada también en `scripts/modelo.py`: los grupos y los negocios son de otros
-- servicios. SECURITY DEFINER de alcance mínimo: contesta solo sí o no sobre un par; no devuelve filas, identificadores ni cuál
-- es el vínculo, y solo `svc_cumplimiento` puede llamarla.
CREATE OR REPLACE FUNCTION cumplimiento.fn_uif_con_parte(p_quien UUID, p_persona UUID) RETURNS BOOLEAN AS $$
  SELECT COALESCE(p_quien = p_persona
    OR EXISTS (SELECT 1 FROM grupos.participante yo JOIN grupos.participante otro ON otro.grupo_id = yo.grupo_id
                WHERE yo.usuario_id = p_quien AND otro.usuario_id = p_persona
                  AND yo.estado NOT IN ('POSTULANTE', 'INVITADO') AND otro.estado NOT IN ('POSTULANTE', 'INVITADO'))
    OR EXISTS (SELECT 1 FROM publicidad.representante_socio_comercial yo
                 JOIN publicidad.representante_socio_comercial otro ON otro.socio_comercial_id = yo.socio_comercial_id
                WHERE yo.usuario_id = p_quien AND otro.usuario_id = p_persona), FALSE);
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp;
REVOKE ALL ON FUNCTION cumplimiento.fn_uif_con_parte(UUID, UUID) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION cumplimiento.fn_uif_con_parte(UUID, UUID) TO svc_cumplimiento;

-- R-UIF-29 · quién libera un freno de salidas. El de alta lo libera el sistema; el de una coincidencia exige que esté
-- descartada y que libere otra persona. La base lo comprueba aunque el código no lo haga.
CREATE OR REPLACE FUNCTION cumplimiento.fn_uif_liberar_freno() RETURNS trigger AS $$
DECLARE
  v_resultado TEXT;
  v_resuelto_por UUID;
BEGIN
  IF OLD.liberado_en IS NOT NULL THEN
    RAISE EXCEPTION 'R-UIF-29: el freno % ya esta liberado; no cambia mas', OLD.id;
  END IF;
  IF NEW.liberado_en IS NULL
     OR (NEW.id, NEW.usuario_id, NEW.causa, NEW.origen_id, NEW.puesto_en)
        IS DISTINCT FROM (OLD.id, OLD.usuario_id, OLD.causa, OLD.origen_id, OLD.puesto_en) THEN
    RAISE EXCEPTION 'R-UIF-29: del freno % solo cambia quien y cuando lo libero', OLD.id;
  END IF;
  IF OLD.causa = 'COINCIDENCIA' THEN
    SELECT c.resultado, c.resuelto_por INTO v_resultado, v_resuelto_por
      FROM cumplimiento.cribado_contraparte c WHERE c.id = OLD.origen_id;
    IF NEW.liberado_por IS DISTINCT FROM aportes.fn_seg_usuario_actual() THEN
      RAISE EXCEPTION 'R-UIF-29: el freno % lo libera quien esta en sesion; nadie firma por otro', OLD.id;
    END IF;
    IF v_resultado IS DISTINCT FROM 'DESCARTADA' OR NEW.liberado_por IS NULL OR NEW.liberado_por = v_resuelto_por
       OR cumplimiento.fn_uif_con_parte(NEW.liberado_por, OLD.usuario_id) THEN
      RAISE EXCEPTION 'R-UIF-29: el freno % lo libera otra persona, despues de descartar la coincidencia', OLD.id;
    END IF;
  ELSIF NOT EXISTS (SELECT 1 FROM cumplimiento.persona_por_cribar p WHERE p.id = OLD.origen_id AND p.cribada_en IS NOT NULL) THEN
    RAISE EXCEPTION 'R-UIF-29: el control de alta % termina cuando se criba a la persona', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_freno_de_salidas_liberar
  BEFORE UPDATE ON cumplimiento.freno_de_salidas
  FOR EACH ROW EXECUTE FUNCTION cumplimiento.fn_uif_liberar_freno();

-- R-UIF-28 · con qué efecto se criba a las personas: una sola fila, y pasar de contar a aplicar exige dos personas.
CREATE UNIQUE INDEX IF NOT EXISTS uq_control_de_personas_unica ON cumplimiento.control_de_personas ((true));
ALTER TABLE cumplimiento.control_de_personas DROP CONSTRAINT IF EXISTS ck_control_de_personas_dos;
ALTER TABLE cumplimiento.control_de_personas
  ADD CONSTRAINT ck_control_de_personas_dos CHECK (
        modo = 'SOLO_CUENTA' AND aprobado_por IS NULL AND aprobado_en IS NULL
     OR modo = 'APLICA' AND propuesto_por IS NOT NULL AND aprobado_por IS NOT NULL AND aprobado_en IS NOT NULL
        AND propuesto_por <> aprobado_por);
CREATE OR REPLACE FUNCTION cumplimiento.fn_uif_modo_del_control() RETURNS trigger AS $$
BEGIN
  -- Nace solo contando y sin firmas: la decisión se toma después, de a una persona por vez.
  IF TG_OP = 'INSERT' THEN
    IF NEW.modo <> 'SOLO_CUENTA' OR NEW.propuesto_por IS NOT NULL OR NEW.aprobado_por IS NOT NULL THEN
      RAISE EXCEPTION 'R-UIF-28: el control de personas nace solo contando y sin firmas';
    END IF;
  END IF;
  -- Encenderlo, apagarlo o dejar de exigirlo es configuración: lo escribe el arranque del servicio y nadie más. Si no, se podría
  -- apagar a mano sin que suene ALR-42.
  IF TG_OP = 'INSERT' OR TG_OP = 'UPDATE' AND (NEW.encendido, NEW.exigido, NEW.encendido_desde)
     IS DISTINCT FROM (OLD.encendido, OLD.exigido, OLD.encendido_desde) THEN
    IF NOT aportes.fn_seg_es_sistema()
       OR aportes.fn_seg_usuario_actual() IS DISTINCT FROM '00000000-0000-0000-0000-000000000126'::uuid THEN
      RAISE EXCEPTION 'R-UIF-28: el control de personas solo lo enciende o lo apaga el arranque del servicio';
    END IF;
  END IF;
  IF TG_OP = 'INSERT' THEN
    RETURN NEW;
  END IF;
  IF TG_OP = 'DELETE' OR OLD.modo = 'APLICA' AND (NEW.modo, NEW.propuesto_por, NEW.aprobado_por)
     IS DISTINCT FROM (OLD.modo, OLD.propuesto_por, OLD.aprobado_por) THEN
    RAISE EXCEPTION 'R-UIF-28: el control de personas ya se aplica; no vuelve a solo contar';
  END IF;
  IF NEW.propuesto_por IS DISTINCT FROM OLD.propuesto_por AND NEW.propuesto_por IS DISTINCT FROM aportes.fn_seg_usuario_actual()
     OR NEW.aprobado_por IS DISTINCT FROM OLD.aprobado_por AND NEW.aprobado_por IS DISTINCT FROM aportes.fn_seg_usuario_actual() THEN
    RAISE EXCEPTION 'R-UIF-28: lo propone y lo aprueba quien esta en sesion; nadie firma por otro';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_control_de_personas_modo
  BEFORE INSERT OR UPDATE OR DELETE ON cumplimiento.control_de_personas
  FOR EACH ROW EXECUTE FUNCTION cumplimiento.fn_uif_modo_del_control();

-- R-UIF-24 · los registros que nacieron después de generarse el reporte de su mes y no están en ninguno. Un reporte de antes de
-- este control no tiene anotado qué incluyó: ahí decide la fecha. Corre con los permisos de quien pregunta.
CREATE OR REPLACE FUNCTION cumplimiento.fn_uif_registros_fuera_de_reporte()
RETURNS TABLE (registro_id UUID, formulario VARCHAR, periodo TEXT, registrada_en TIMESTAMPTZ, reporte_generado_en TIMESTAMPTZ) AS $$
  SELECT r.id, r.formulario, trim(r.periodo_remision), r.registrada_en, max(p.generado_en)
    FROM cumplimiento.registro_operacion_relevante r
    JOIN cumplimiento.reporte_regulatorio p ON p.periodo = trim(r.periodo_remision)
    JOIN cumplimiento.catalogo_reporte_regulatorio c ON c.id = p.catalogo_reporte_id
   WHERE r.formulario LIKE COALESCE(p.formulario, c.codigo)
     AND NOT EXISTS (SELECT 1 FROM cumplimiento.registro_en_reporte e WHERE e.registro_operacion_id = r.id)
     AND NOT EXISTS (SELECT 1 FROM cumplimiento.reporte_regulatorio v
                       JOIN cumplimiento.catalogo_reporte_regulatorio k ON k.id = v.catalogo_reporte_id
                      WHERE v.formulario IS NULL AND v.periodo = p.periodo AND r.formulario LIKE k.codigo
                        AND r.registrada_en <= v.generado_en)
   GROUP BY r.id, r.formulario, r.periodo_remision, r.registrada_en
$$ LANGUAGE sql STABLE SET search_path = pg_catalog, pg_temp;

-- R-UIF-22 · una medición en otra moneda dice qué cotización usó: de qué día (nunca posterior a la operación) y de dónde salió.
-- La forma del dato la exige el CHECK; la obligación de traerla, el disparador, y solo al insertar o al pasar a EVALUADA: lo
-- medido antes de esta regla queda como está y sigue admitiendo sus escrituras (el cotejo de la puesta al día).
ALTER TABLE operacion_evaluada_uif
  ADD CONSTRAINT ck_opevaluif_con_cotizacion CHECK (
      CASE WHEN cotizacion_id IS NULL
           THEN cotizacion_fecha IS NULL AND cotizacion_fuente IS NULL
           ELSE estado = 'EVALUADA' AND moneda <> 'USD' AND cotizacion_fecha IS NOT NULL AND cotizacion_fecha <= fecha_operacion
                AND cotizacion_fuente IS NOT NULL AND cotizacion_fuente IN ('BCB', 'MANUAL')
      END);

CREATE OR REPLACE FUNCTION fn_uif_exige_cotizacion() RETURNS trigger AS $$
BEGIN
  IF NEW.estado = 'EVALUADA' AND NEW.moneda <> 'USD' AND NEW.cotizacion_id IS NULL THEN
    IF TG_OP = 'INSERT' THEN
      RAISE EXCEPTION 'R-UIF-22: una operacion en otra moneda no se da por medida sin su cotizacion';
    ELSIF OLD.estado <> 'EVALUADA' OR OLD.moneda = 'USD' OR OLD.cotizacion_id IS NOT NULL THEN
      RAISE EXCEPTION 'R-UIF-22: una operacion en otra moneda no se da por medida sin su cotizacion';
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_opevaluif_exige_cotizacion
  BEFORE INSERT OR UPDATE ON operacion_evaluada_uif
  FOR EACH ROW EXECUTE FUNCTION fn_uif_exige_cotizacion();

-- R-UIF-23 · si para el día de una operación hoy rige otra cotización (se corrigió, o llegó después), se vuelve a medir: se guardan las dos medidas, una vez por operación y
-- cotización, y el formulario ya generado no se toca. En `registro_operacion_relevante`, `cotizacion_id` dice además cómo leer
-- `tipo_cambio_aplicado`: con ella son bolivianos por dólar; sin ella y en bolivianos, el registro es anterior a esta regla y son
-- dólares por boliviano; en dólares vale 1.
ALTER TABLE medicion_corregida_uif
  ADD CONSTRAINT ck_medcorr_otra_cotizacion CHECK (cotizacion_nueva_id <> cotizacion_anterior_id);
CREATE INDEX IF NOT EXISTS ix_formnuevo_ultima ON formulario_medido_de_nuevo_uif (registro_operacion_id, medido_en DESC);

-- R-UIF-21 · lo que debía generar formulario y no lo tiene. Es la comparación independiente del motor: no usa su código,
-- mide de nuevo cada operación evaluada contra el umbral que regía ese día (art. 52 y 53: ventana en días calendario que
-- empieza en la operación posterior a la última registrada; suman juntos los conceptos del mismo inciso; en los ROG no
-- acumula la que alcanza sola el umbral individual). Vacía = no falta ninguno. La usan la pantalla de cumplimiento y la
-- alarma ALR-07. Corre con los permisos de quien pregunta, así que la política de fila rige igual.
CREATE OR REPLACE FUNCTION cumplimiento.fn_uif_formularios_faltantes(p_desde DATE, p_hasta DATE)
RETURNS TABLE (transaccion_id UUID, usuario_id UUID, formulario VARCHAR, umbral_reporte_id UUID, es_acumulado BOOLEAN,
               fecha_operacion DATE, monto_medido_usd NUMERIC) AS $$
  -- Se recorre una vez y se junta por persona: el costo crece con las operaciones, no con su cuadrado.
  WITH medibles AS (
    SELECT o.transaccion_id, o.usuario_id, o.concepto_operacion, o.fecha_operacion, o.ocurrida_en, o.secuencia,
           o.monto_equivalente_usd AS usd,
           EXISTS (SELECT 1 FROM catalogo.umbral_reporte_uif i
                    WHERE i.activo AND NOT i.es_acumulado AND i.formulario LIKE 'ROG-%'
                      AND i.concepto_operacion = o.concepto_operacion
                      AND i.vigente_desde <= o.fecha_operacion
                      AND (i.vigente_hasta IS NULL OR i.vigente_hasta >= o.fecha_operacion)
                      AND o.monto_equivalente_usd >= i.umbral_usd) AS alcanza_sola
      FROM cumplimiento.operacion_evaluada_uif o
     WHERE o.estado = 'EVALUADA' AND o.fecha_operacion <= p_hasta
       AND o.fecha_operacion > p_desde - (SELECT COALESCE(max(v.ventana_dias_calendario), 1)::int
                                            FROM catalogo.umbral_reporte_uif v WHERE v.activo)
  ), incisos AS (
    SELECT DISTINCT g.formulario, g.inciso, g.concepto_operacion
      FROM catalogo.umbral_reporte_uif g WHERE g.activo AND g.es_acumulado
  ), marcadas AS (
    SELECT m.*, g.formulario, g.inciso,
           EXISTS (SELECT 1 FROM cumplimiento.registro_operacion_relevante r
                     JOIN catalogo.umbral_reporte_uif k ON k.id = r.umbral_reporte_id
                    WHERE r.transaccion_id = m.transaccion_id AND k.es_acumulado
                      AND k.formulario = g.formulario AND k.inciso = g.inciso) AS registrada,
           -- El que con la medida corregida ya no alcanza (R-UIF-23) no cierra ventana: vale su última medición.
           EXISTS (SELECT 1 FROM cumplimiento.registro_operacion_relevante r
                     JOIN catalogo.umbral_reporte_uif k ON k.id = r.umbral_reporte_id
                    WHERE r.transaccion_id = m.transaccion_id AND k.es_acumulado
                      AND k.formulario = g.formulario AND k.inciso = g.inciso
                      AND COALESCE((SELECT v.alcanza FROM cumplimiento.formulario_medido_de_nuevo_uif v
                                     WHERE v.registro_operacion_id = r.id ORDER BY v.medido_en DESC LIMIT 1), true)) AS cierra
      FROM medibles m JOIN incisos g ON g.concepto_operacion = m.concepto_operacion
     WHERE NOT (g.formulario LIKE 'ROG-%' AND m.alcanza_sola)
  ), tramos AS (
    -- Cada registro cierra un tramo: la acumulación empieza de nuevo en la operación siguiente.
    SELECT q.*, count(*) FILTER (WHERE q.cierra) OVER (
             PARTITION BY q.usuario_id, q.formulario, q.inciso ORDER BY q.ocurrida_en, q.secuencia
             ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING) AS tramo
      FROM marcadas q
  ), acumuladas AS (
    SELECT m.transaccion_id, m.usuario_id, m.fecha_operacion, u.id AS umbral_id, u.formulario, u.umbral_usd,
           sum(x.usd) AS medido
      FROM tramos m
      JOIN catalogo.umbral_reporte_uif u
        ON u.activo AND u.es_acumulado AND u.formulario = m.formulario AND u.inciso = m.inciso
       AND u.concepto_operacion = m.concepto_operacion AND u.vigente_desde <= m.fecha_operacion
       AND (u.vigente_hasta IS NULL OR u.vigente_hasta >= m.fecha_operacion)
      JOIN tramos x
        ON x.usuario_id = m.usuario_id AND x.formulario = m.formulario AND x.inciso = m.inciso AND x.tramo = m.tramo
       AND x.fecha_operacion > m.fecha_operacion - u.ventana_dias_calendario
       AND (x.ocurrida_en, x.secuencia) <= (m.ocurrida_en, m.secuencia)
     WHERE m.fecha_operacion >= p_desde AND NOT m.registrada
     GROUP BY m.transaccion_id, m.usuario_id, m.fecha_operacion, u.id, u.formulario, u.umbral_usd
    HAVING sum(x.usd) >= u.umbral_usd
  )
  SELECT a.transaccion_id, a.usuario_id, a.formulario, a.umbral_id, true, a.fecha_operacion, a.medido
    FROM acumuladas a
  UNION ALL
  SELECT m.transaccion_id, m.usuario_id, u.formulario, u.id, false, m.fecha_operacion, m.usd
    FROM medibles m
    JOIN catalogo.umbral_reporte_uif u
      ON u.activo AND NOT u.es_acumulado AND u.concepto_operacion = m.concepto_operacion
     AND u.vigente_desde <= m.fecha_operacion AND (u.vigente_hasta IS NULL OR u.vigente_hasta >= m.fecha_operacion)
   WHERE m.fecha_operacion >= p_desde AND m.usd >= u.umbral_usd
     AND NOT EXISTS (SELECT 1 FROM cumplimiento.registro_operacion_relevante r
                      WHERE r.transaccion_id = m.transaccion_id AND r.umbral_reporte_id = u.id)
-- enable_nestloop: sin estadísticas de las partes intermedias, el planificador puede elegir comparar todas contra todas.
$$ LANGUAGE sql STABLE SET search_path = pg_catalog, pg_temp SET enable_nestloop = off;

-- R-UIF-06 · reporte en cero coherente
ALTER TABLE reporte_regulatorio
  ADD CONSTRAINT ck_reporte_en_cero CHECK (
      reporte_en_cero = (cantidad_registros = 0)
  ),
  ADD CONSTRAINT uq_reporte_catalogo_periodo UNIQUE (catalogo_reporte_id, periodo);

-- R-UIF-07 · no se cierra una alerta sin conclusión
ALTER TABLE alerta_monitoreo_lft
  ADD CONSTRAINT ck_alerta_conclusion CHECK (
      estado NOT IN ('DESCARTADA','ESCALADA')
   OR (conclusion IS NOT NULL AND length(trim(conclusion)) >= 20)
  );

-- R-UIF-08 · el caso tiene plazo y revisor distinto del analista
ALTER TABLE caso_investigacion_lft
  ADD CONSTRAINT ck_caso_plazo CHECK (plazo_limite > abierto_en),
  ADD CONSTRAINT ck_caso_revision CHECK (
      revisado_por IS NULL OR revisado_por <> analista_id
  ),
  ADD CONSTRAINT ck_caso_reporte CHECK (
      decision <> 'REPORTAR' OR reporte_operacion_sospechosa_id IS NOT NULL
  );

-- R-UIF-09 · no operar sin diligencia vigente
CREATE OR REPLACE FUNCTION fn_uif_exigir_ddd(p_usuario UUID) RETURNS VOID AS $$
DECLARE v_ok BOOLEAN;
BEGIN
  SELECT EXISTS (
    SELECT 1 FROM debida_diligencia
     WHERE usuario_id = p_usuario AND estado = 'COMPLETA'
       AND (vence_en IS NULL OR vence_en > now())
  ) INTO v_ok;
  IF NOT v_ok THEN
    RAISE EXCEPTION 'R-UIF-09: el cliente no tiene debida diligencia vigente';
  END IF;
END $$ LANGUAGE plpgsql;

-- R-UIF-10 · PEP con diligencia reforzada y cuatro ojos
CREATE OR REPLACE FUNCTION fn_uif_validar_pep() RETURNS trigger AS $$
DECLARE v_pep BOOLEAN;
BEGIN
  SELECT COALESCE(bool_or(es_pep), FALSE) INTO v_pep
    FROM declaracion_pep
   WHERE usuario_id = NEW.usuario_id AND (hasta IS NULL OR hasta >= current_date);
  IF v_pep THEN
    IF NEW.tipo <> 'REFORZADA' THEN
      RAISE EXCEPTION 'R-UIF-10: un PEP exige debida diligencia REFORZADA';
    END IF;
    IF NEW.estado = 'COMPLETA'
       AND (NEW.segunda_revision_por IS NULL
            OR NEW.segunda_revision_por = NEW.aprobada_por) THEN
      RAISE EXCEPTION 'R-UIF-10: falta segunda revisión independiente';
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_ddd_pep
  BEFORE INSERT OR UPDATE ON debida_diligencia
  FOR EACH ROW EXECUTE FUNCTION fn_uif_validar_pep();

-- R-UIF-15 · la respuesta a una autoridad lleva informacion reservada de un cliente: una persona la prepara y OTRA la aprueba, en dos
-- escrituras. Cada una firma con la identidad de su sesion. Un oficio anterior a la regla, sin quien lo registro, tambien pasa por las dos.
CREATE OR REPLACE FUNCTION fn_uif_respuesta_con_dos_personas() RETURNS trigger AS $$
DECLARE
  v_actor UUID := fn_seg_usuario_actual();
BEGIN
  IF TG_OP = 'INSERT' THEN
    IF NEW.registrado_por IS NULL OR (v_actor IS NOT NULL AND NEW.registrado_por <> v_actor) THEN
      RAISE EXCEPTION 'R-UIF-15: un requerimiento guarda quien lo registro';
    END IF;
    IF NEW.estado IN ('RESPONDIDO', 'ARCHIVADO') OR NEW.preparada_por IS NOT NULL OR NEW.respondido_por IS NOT NULL THEN
      RAISE EXCEPTION 'R-UIF-15: un requerimiento no nace respondido ni archivado';
    END IF;
    RETURN NEW;
  END IF;

  IF NEW.registrado_por IS DISTINCT FROM OLD.registrado_por THEN
    RAISE EXCEPTION 'R-UIF-15: quien registro el requerimiento no cambia';
  END IF;
  -- Correr el plazo o archivar sin responder apagaria la alarma ALR-20 y nadie veria el oficio vencido.
  IF NEW.plazo_respuesta IS DISTINCT FROM OLD.plazo_respuesta THEN
    RAISE EXCEPTION 'R-UIF-15: el plazo que fijo la autoridad no cambia';
  END IF;
  IF NEW.estado = 'ARCHIVADO' AND OLD.estado NOT IN ('RESPONDIDO', 'ARCHIVADO') THEN
    RAISE EXCEPTION 'R-UIF-15: un requerimiento sin responder no se archiva';
  END IF;
  IF OLD.estado = 'RESPONDIDO' THEN
    IF (NEW.estado, NEW.respuesta_url, NEW.hash_respuesta, NEW.preparada_por, NEW.preparada_en, NEW.respondido_por,
        NEW.respondido_en)
       IS DISTINCT FROM
       (OLD.estado, OLD.respuesta_url, OLD.hash_respuesta, OLD.preparada_por, OLD.preparada_en, OLD.respondido_por,
        OLD.respondido_en) THEN
      RAISE EXCEPTION 'R-UIF-15: una respuesta aprobada no cambia';
    END IF;
    RETURN NEW;
  END IF;

  IF NEW.estado = 'RESPONDIDO' THEN
    IF OLD.preparada_por IS NULL OR OLD.respuesta_url IS NULL THEN
      RAISE EXCEPTION 'R-UIF-15: no hay una respuesta preparada que aprobar';
    END IF;
    -- Se aprueba el contenido, no solo la direccion: el mismo enlace con otro archivo tiene otra huella.
    IF OLD.hash_respuesta IS NULL THEN
      RAISE EXCEPTION 'R-UIF-15: la respuesta se preparo sin su huella: se vuelve a preparar';
    END IF;
    IF (NEW.respuesta_url, NEW.hash_respuesta, NEW.preparada_por, NEW.preparada_en)
       IS DISTINCT FROM (OLD.respuesta_url, OLD.hash_respuesta, OLD.preparada_por, OLD.preparada_en) THEN
      RAISE EXCEPTION 'R-UIF-15: se aprueba la respuesta que se preparo, no otra';
    END IF;
    IF NEW.respondido_por IS NULL OR NEW.respondido_en IS NULL
       OR NEW.respondido_por = OLD.preparada_por
       OR (v_actor IS NOT NULL AND NEW.respondido_por <> v_actor) THEN
      RAISE EXCEPTION 'R-UIF-15: la respuesta la aprueba una persona distinta de quien la preparo';
    END IF;
    RETURN NEW;
  END IF;

  IF NEW.respondido_por IS NOT NULL OR NEW.respondido_en IS NOT NULL THEN
    RAISE EXCEPTION 'R-UIF-15: solo una respuesta aprobada tiene quien respondio';
  END IF;
  IF (NEW.respuesta_url, NEW.hash_respuesta, NEW.preparada_por, NEW.preparada_en)
     IS DISTINCT FROM (OLD.respuesta_url, OLD.hash_respuesta, OLD.preparada_por, OLD.preparada_en)
     AND (NEW.respuesta_url IS NULL OR NEW.hash_respuesta IS NULL OR NEW.hash_respuesta !~ '^[0-9a-f]{64}$'
          OR NEW.preparada_por IS NULL OR NEW.preparada_en IS NULL
          OR (v_actor IS NOT NULL AND NEW.preparada_por <> v_actor)) THEN
    RAISE EXCEPTION 'R-UIF-15: una respuesta preparada dice quien la preparo y cuando';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_requerimiento_dos_personas
  BEFORE INSERT OR UPDATE ON requerimiento_autoridad
  FOR EACH ROW EXECUTE FUNCTION fn_uif_respuesta_con_dos_personas();

-- ALR-20 · cuantos requerimientos sin responder vencen pronto o ya vencieron, y que firma falta. Las alarmas ven el conteo; el
-- contenido es reservado y no sale de aca.
CREATE OR REPLACE FUNCTION fn_ops_requerimientos_por_vencer(p_horas INTEGER)
RETURNS TABLE (cuantos BIGINT, falta_preparar BIGINT, falta_aprobar BIGINT, vence TIMESTAMPTZ) AS $$
  SELECT count(*), count(*) FILTER (WHERE r.preparada_por IS NULL), count(*) FILTER (WHERE r.preparada_por IS NOT NULL),
         min(r.plazo_respuesta)
    FROM cumplimiento.requerimiento_autoridad r
   WHERE r.estado NOT IN ('RESPONDIDO', 'ARCHIVADO')
     AND r.plazo_respuesta < now() + make_interval(hours => p_horas)
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;
REVOKE ALL ON FUNCTION fn_ops_requerimientos_por_vencer(INTEGER) FROM PUBLIC;
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'rol_alarmas') THEN
    GRANT EXECUTE ON FUNCTION fn_ops_requerimientos_por_vencer(INTEGER) TO rol_alarmas;
  END IF;
END $$;

-- R-UIF-10 (cuatro ojos reales, dec6): quien da la segunda revision es OTRA persona que quien
-- aprobo primero, para cualquier diligencia (no solo la de un PEP), y una diligencia que espera la
-- segunda revision ya tiene la primera firma y todavia no la segunda.
ALTER TABLE debida_diligencia
  ADD CONSTRAINT ck_ddd_cuatro_ojos CHECK (
      segunda_revision_por IS NULL OR segunda_revision_por <> aprobada_por
  ),
  ADD CONSTRAINT ck_ddd_pendiente_2da CHECK (
      estado <> 'PENDIENTE_2DA'
      OR (aprobada_por IS NOT NULL AND segunda_revision_por IS NULL AND completada_en IS NULL)
  );

-- R-UIF-11 · una calificación vigente por cliente
ALTER TABLE calificacion_riesgo_cliente
  ADD CONSTRAINT ex_calificacion_vigente
  EXCLUDE USING gist (
    usuario_id WITH =,
    tstzrange(vigente_desde, vigente_hasta, '[)') WITH &&
  );
-- R-UIF-12 · un titular activo por vez, y la baja exige fecha
CREATE UNIQUE INDEX uq_oficial_titular_activo
  ON oficial_cumplimiento ((tipo))
  WHERE (activo AND tipo = 'TITULAR');

ALTER TABLE oficial_cumplimiento
  ADD CONSTRAINT ck_oficial_baja_coherente CHECK (
        (activo AND fecha_baja IS NULL) OR (NOT activo AND fecha_baja IS NOT NULL)),
  ADD CONSTRAINT ck_oficial_baja_posterior CHECK (
        fecha_baja IS NULL OR fecha_baja >= fecha_designacion);

-- R-UIF-14 · cribado de contraparte (MKT Ola 2, CU-143): lo resuelto tiene autor y fecha (una
-- coincidencia potencial la resuelve una persona, nunca una regla) y la persona natural dice quien es.
ALTER TABLE cumplimiento.cribado_contraparte
  ADD CONSTRAINT ck_cribado_contraparte_resuelto CHECK (
        resultado NOT IN ('CONFIRMADA', 'DESCARTADA')
     OR (resuelto_por IS NOT NULL AND resuelto_en IS NOT NULL)),
  ADD CONSTRAINT ck_cribado_contraparte_persona CHECK (
        tipo_contraparte NOT IN ('PERSONA_NATURAL', 'BENEFICIARIO_FINAL') OR usuario_id IS NOT NULL),
  -- sin coincidencias <=> SIN_COINCIDENCIA: un resultado limpio con coincidencias es un resultado mentido (H6 de R0 #620)
  ADD CONSTRAINT ck_cribado_contraparte_coincidencias_resultado CHECK (
        (resultado = 'SIN_COINCIDENCIA') = (coincidencias = 0)),
  ADD CONSTRAINT ck_cribado_contraparte_liberado CHECK (
        (liberado_en IS NULL AND liberado_por IS NULL AND motivo_liberacion IS NULL)
     OR (liberado_en IS NOT NULL AND liberado_por IS NOT NULL AND length(trim(motivo_liberacion)) >= 10
         AND resultado = 'CONFIRMADA' AND liberado_por <> resuelto_por)),
  -- la fuerza dice cuánto coincide: un cribado limpio no la tiene
  ADD CONSTRAINT ck_cribado_contraparte_fuerza_coincidencia CHECK (fuerza IS NULL OR coincidencias > 0),
  -- de una persona siempre se dice si su documento se pudo comparar: «sin comparar» no es «limpia»
  ADD CONSTRAINT ck_cribado_contraparte_documento CHECK (
        tipo_contraparte <> 'PERSONA_NATURAL' OR documento_comparado IS NOT NULL);

-- R-UIF-14 · la decision de cumplimiento no se reescribe (H6 de R0 #620; regla 90.2.7): la unica
-- transicion es COINCIDENCIA_POTENCIAL -> CONFIRMADA | DESCARTADA, con quien y cuando (el CHECK de
-- arriba), y nada mas de la fila cambia. Un cribado resuelto o limpio no cambia nunca: un error se
-- corrige con un cribado nuevo, que deja rastro.
CREATE OR REPLACE FUNCTION cumplimiento.fn_uif_cribado_transicion() RETURNS trigger AS $$
BEGIN
  -- E7: liberar no cambia el resultado. La coincidencia sigue confirmada; se levanta el freno, una vez y con motivo.
  IF OLD.resultado = 'CONFIRMADA' AND OLD.liberado_en IS NULL AND NEW.liberado_en IS NOT NULL
     AND (to_jsonb(NEW) - 'liberado_por' - 'liberado_en' - 'motivo_liberacion')
       = (to_jsonb(OLD) - 'liberado_por' - 'liberado_en' - 'motivo_liberacion') THEN
    RETURN NEW;
  END IF;
  IF OLD.resultado <> 'COINCIDENCIA_POTENCIAL' THEN
    RAISE EXCEPTION 'R-UIF-14: el cribado % ya esta %; no cambia mas', OLD.id, OLD.resultado;
  END IF;
  IF NEW.resuelto_por IS DISTINCT FROM aportes.fn_seg_usuario_actual() THEN
    RAISE EXCEPTION 'R-UIF-14: el cribado % lo resuelve quien esta en sesion; nadie firma por otro', OLD.id;
  END IF;
  IF cumplimiento.fn_uif_con_parte(NEW.resuelto_por, OLD.usuario_id) THEN
    RAISE EXCEPTION 'R-UIF-26: nadie resuelve su propia coincidencia ni la de alguien con quien tiene parte (cribado %)', OLD.id;
  END IF;
  IF NEW.resultado NOT IN ('CONFIRMADA', 'DESCARTADA') THEN
    RAISE EXCEPTION 'R-UIF-14: una coincidencia potencial solo se resuelve como CONFIRMADA o DESCARTADA (cribado %)', OLD.id;
  END IF;
  IF (NEW.id, NEW.tipo_contraparte, NEW.referencia_id, NEW.usuario_id, NEW.coincidencias, NEW.fuerza, NEW.documento_comparado,
      NEW.versiones_listas, NEW.listas_simuladas, NEW.solicitado_por, NEW.clave_idempotencia, NEW.creado_en, NEW.huella_coincidencias, NEW.decision_previa_id)
     IS DISTINCT FROM
     (OLD.id, OLD.tipo_contraparte, OLD.referencia_id, OLD.usuario_id, OLD.coincidencias, OLD.fuerza, OLD.documento_comparado,
      OLD.versiones_listas, OLD.listas_simuladas, OLD.solicitado_por, OLD.clave_idempotencia, OLD.creado_en, OLD.huella_coincidencias, OLD.decision_previa_id) THEN
    RAISE EXCEPTION 'R-UIF-14: al resolver el cribado % solo cambian resultado, resuelto_por y resuelto_en', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_cribado_contraparte_transicion
  BEFORE UPDATE ON cumplimiento.cribado_contraparte
  FOR EACH ROW EXECUTE FUNCTION cumplimiento.fn_uif_cribado_transicion();

-- R-UIF-27 · el descarte anterior que todavía rige para esa persona y esas coincidencias, o NULL si hay que revisar de nuevo.
-- Los parámetros los define Cumplimiento.
CREATE OR REPLACE FUNCTION cumplimiento.fn_uif_descarte_vigente(p_usuario UUID, p_huella TEXT, p_ahora TIMESTAMPTZ)
RETURNS UUID AS $$
  SELECT c.id
    FROM cumplimiento.cribado_contraparte c
   WHERE c.usuario_id = p_usuario AND c.tipo_contraparte = 'PERSONA_NATURAL'
     AND c.resultado = 'DESCARTADA' AND c.huella_coincidencias = p_huella
     AND c.resuelto_en <= p_ahora
     -- cuanto dura lo dice la configuracion reservada de cumplimiento, por transaccion; sin ella no rige ninguno
     AND c.resuelto_en > p_ahora
         - make_interval(days => NULLIF(current_setting('app.uif_vigencia_descarte_dias', true), '')::int)
     -- la segunda persona ya devolvió las salidas de ese cribado, si las tenía frenadas
     AND NOT EXISTS (SELECT 1 FROM cumplimiento.freno_de_salidas f WHERE f.origen_id = c.id AND f.liberado_en IS NULL)
     AND NOT EXISTS (SELECT 1 FROM cumplimiento.cribado_contraparte x
                      WHERE x.usuario_id = p_usuario AND x.resultado = 'CONFIRMADA')
     AND NOT EXISTS (SELECT 1 FROM cumplimiento.persona_por_cribar p
                      WHERE p.usuario_id = p_usuario AND p.pedido_en > c.creado_en)
     AND NOT EXISTS (
           SELECT 1 FROM cumplimiento.calificacion_riesgo_cliente q
            WHERE q.usuario_id = p_usuario AND q.vigente_desde > c.resuelto_en
              AND array_position(ARRAY['BAJO','MEDIO','ALTO'], q.nivel::text) > COALESCE((
                    SELECT array_position(ARRAY['BAJO','MEDIO','ALTO'], a.nivel::text)
                      FROM cumplimiento.calificacion_riesgo_cliente a
                     WHERE a.usuario_id = p_usuario AND a.vigente_desde <= c.resuelto_en
                     ORDER BY a.vigente_desde DESC LIMIT 1), 0))
   ORDER BY c.resuelto_en DESC, c.id LIMIT 1
$$ LANGUAGE sql STABLE SET search_path = pg_catalog, pg_temp;

-- R-UIF-27 · aplicar un descarte anterior lo comprueba la base, aunque el código no lo haga.
CREATE OR REPLACE FUNCTION cumplimiento.fn_uif_aplicar_descarte() RETURNS trigger AS $$
BEGIN
  IF (NEW.resultado = 'DESCARTE_VIGENTE') <> (NEW.decision_previa_id IS NOT NULL) THEN
    RAISE EXCEPTION 'R-UIF-27: la decision anterior acompana a DESCARTE_VIGENTE y solo a ese resultado';
  END IF;
  IF NEW.resultado = 'DESCARTE_VIGENTE' AND NEW.decision_previa_id IS DISTINCT FROM
     cumplimiento.fn_uif_descarte_vigente(NEW.usuario_id, NEW.huella_coincidencias, NEW.creado_en) THEN
    RAISE EXCEPTION 'R-UIF-27: ese descarte anterior ya no rige; la coincidencia la revisa una persona';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_cribado_contraparte_descarte
  BEFORE INSERT ON cumplimiento.cribado_contraparte
  FOR EACH ROW EXECUTE FUNCTION cumplimiento.fn_uif_aplicar_descarte();
```

---

## R-CON — Consumidor financiero

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-CON-01 | El plazo de respuesta se calcula al ingresar y se guarda | ASFI Libro 4 Título I | [[CU-52 Atender un reclamo en plazo]] |
| R-CON-02 | La prórroga no excede el máximo y se comunica al cliente | ASFI | [[CU-52 Atender un reclamo en plazo]] |
| R-CON-03 | Superar el máximo exige comunicación escrita al organismo | ASFI | [[CU-52 Atender un reclamo en plazo]] |
| R-CON-04 | Reclamo favorable con monto exige reparación asociada | ASFI | [[CU-33 Devolver comisión y emitir nota de crédito]] |
| R-CON-05 | Los reclamos se conservan diez años | ASFI · Ley 393 | [[CU-52 Atender un reclamo en plazo]] |
| R-CON-06 | No se opera sin contrato de adhesión aceptado | ASFI | [[CU-05 Aceptar contrato de adhesión y tarifario]] |
| R-CON-07 | Debe existir tarifario publicado vigente | ASFI | [[CU-34 Publicar un tarifario nuevo con preaviso]] |
| R-CON-08 | Los extractos se archivan con hash | ASFI | [[CU-15 Emitir extracto y certificado de saldo]] |
| R-CON-09 | Una devolución rechazada deja una sola tarea en su reclamo: dice quién la toma y cómo se cierra, quien reclama no la ve, y quien rechazó no la cierra | Que lo prometido a la persona no se pierda (condición 160) | [[CU-52 Atender un reclamo en plazo]] |
| R-CON-10 | Un reclamo se cierra a favor solo con una devolución de ese reclamo y esa persona, por el mismo monto y moneda, ya autorizada, y una devolución repara un solo reclamo | No contestarle «te lo devolvemos» a nadie sin que sea cierto (condición 184) | [[CU-52 Atender un reclamo en plazo]] |

```sql
-- R-CON-01 · plazo guardado, nunca recalculado
ALTER TABLE reclamo_cliente
  ADD CONSTRAINT ck_reclamo_plazo CHECK (plazo_respuesta > fecha_ingreso),
  ADD CONSTRAINT ck_reclamo_dias CHECK (dias_habiles_plazo BETWEEN 1 AND 5),
  ADD CONSTRAINT uq_reclamo_codigo UNIQUE (codigo);

-- R-CON-02 y R-CON-03 · prórroga acotada y comunicada
ALTER TABLE reclamo_cliente
  ADD CONSTRAINT ck_reclamo_prorroga CHECK (
      plazo_prorrogado_hasta IS NULL
   OR (plazo_prorrogado_hasta > plazo_respuesta
       AND prorroga_comunicada_al_cliente_en IS NOT NULL
       AND prorroga_comunicada_al_cliente_en <= plazo_respuesta)
  ),
  ADD CONSTRAINT ck_reclamo_prorroga_extendida CHECK (
      plazo_prorrogado_hasta IS NULL
   OR plazo_prorrogado_hasta <= fecha_ingreso + interval '10 days'
   OR (prorroga_comunicada_al_organismo_en IS NOT NULL
       AND justificacion_prorroga IS NOT NULL)
  );

-- R-CON-04 · un reclamo favorable con monto exige reparación
ALTER TABLE reclamo_cliente
  ADD CONSTRAINT ck_reclamo_reparacion CHECK (
      estado <> 'CERRADO'
   OR resultado <> 'FAVORABLE'
   OR monto_reclamado IS NULL
   OR devolucion_comision_id IS NOT NULL
  );

-- R-CON-05 · conservación
ALTER TABLE reclamo_cliente
  ADD CONSTRAINT ck_reclamo_conservacion CHECK (
      conservar_hasta >= (fecha_ingreso + interval '10 years')::date
  );

-- R-CON-06 · no operar sin contrato aceptado
CREATE OR REPLACE FUNCTION fn_con_exigir_contrato(p_usuario UUID, p_tipo TEXT)
RETURNS VOID AS $$
DECLARE v_ok BOOLEAN;
BEGIN
  SELECT EXISTS (
    SELECT 1 FROM aceptacion_contrato a
      JOIN contrato_adhesion c ON c.id = a.contrato_adhesion_id
     WHERE a.usuario_id = p_usuario AND c.tipo = p_tipo
       AND a.version_aceptada = c.version AND c.estado = 'VIGENTE'
  ) INTO v_ok;
  IF NOT v_ok THEN
    RAISE EXCEPTION 'R-CON-06: falta aceptación vigente del contrato %', p_tipo;
  END IF;
END $$ LANGUAGE plpgsql;

-- R-CON-07 · tarifario publicado
ALTER TABLE tarifario
  ADD CONSTRAINT ck_tarifario_publicado CHECK (
      estado <> 'VIGENTE'
   OR (publicado_en IS NOT NULL AND url_publicacion IS NOT NULL
       AND hash_documento IS NOT NULL)
  );

-- R-CON-08 · extractos con integridad verificable
ALTER TABLE estado_cuenta_billetera
  ADD CONSTRAINT ck_extracto_hash CHECK (length(hash_archivo) = 64),
  ADD CONSTRAINT ck_extracto_cuadra CHECK (
      saldo_final = saldo_inicial + total_creditos - total_debitos
  );

-- R-CON-09 · la tarea que deja en un reclamo su devolución rechazada (condición 160). Una por devolución. Quien reclama no la ve ni
-- la toma aunque sea del cargo: su propio reclamo lo atienden otros. Una tarea resuelta no cambia.
CREATE UNIQUE INDEX uq_tarea_de_reclamo_origen ON tarea_de_reclamo (origen_clase, origen_id);
CREATE INDEX ix_tarea_de_reclamo_abiertas ON tarea_de_reclamo (vence_en, id) WHERE estado <> 'RESUELTA';
ALTER TABLE tarea_de_reclamo
  ADD CONSTRAINT ck_tarea_de_reclamo_tomada CHECK (
      (estado = 'PENDIENTE') = (tomada_por IS NULL) AND (tomada_por IS NULL) = (tomada_en IS NULL)
  ),
  ADD CONSTRAINT ck_tarea_de_reclamo_resuelta CHECK (
      (estado = 'RESUELTA') = (resuelta_por IS NOT NULL)
      AND (estado <> 'RESUELTA' OR (resuelta_en IS NOT NULL AND decision IS NOT NULL
                                    AND length(btrim(nota)) >= 20 AND resuelta_por <> rechazada_por))
  );

-- R-CON-10 · una devolución repara un solo reclamo. El resto (de quién es, por cuánto y si está autorizada) lo sabe tarifas y lo
-- comprueba CU-52 antes de cerrar: esta base no lee la ajena.
CREATE UNIQUE INDEX IF NOT EXISTS uq_reclamo_cliente_devolucion
  ON reclamo_cliente (devolucion_comision_id) WHERE devolucion_comision_id IS NOT NULL;

CREATE OR REPLACE FUNCTION cumplimiento.fn_con_tarea_resuelta_final() RETURNS trigger AS $$
BEGIN
  RAISE EXCEPTION 'R-CON-09: la tarea % ya se resolvio y no cambia', OLD.id;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_tarea_de_reclamo_resuelta_final
  BEFORE UPDATE ON tarea_de_reclamo
  FOR EACH ROW WHEN (OLD.estado = 'RESUELTA')
  EXECUTE FUNCTION cumplimiento.fn_con_tarea_resuelta_final();
```

---

## R-SEG — Seguridad y datos personales

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-SEG-01 | Nunca se persiste el número completo de tarjeta o cuenta en claro, y el hash de búsqueda lleva pimienta | PCI DSS · ISO 27001 | [[CU-01 Registro y apertura de billetera]] |
| R-SEG-01b | Toda columna cifrada declara su versión de llave | PCI DSS · rotación de claves | [[CU-01 Registro y apertura de billetera]] |
| R-SEG-02 | Todo acceso a datos sensibles queda registrado con justificación | ASFI · ISO 27001 A.8.15 | [[CU-45 Atender un requerimiento de autoridad]] |
| R-SEG-03 | Un usuario solo ve sus propios datos (RLS) | Protección de datos | todos |
| R-SEG-04 | Segregación de funciones: quien autoriza no ejecuta | Control interno | [[CU-22 Liquidar y entregar el fondo]] |
| R-SEG-05 | Los incidentes guardan su plazo de reporte | ASFI Seguridad de la Información | [[CU-55 Gestionar un incidente de seguridad]] |
| R-SEG-06 | La anonimización respeta la retención legal | Ley 393 vs. derecho de supresión | [[CU-07 Ejercer derechos sobre datos personales]] |
| R-SEG-07 | Nadie se otorga a sí mismo un rol | Segregación de funciones | [[CU-08 Asignar y revocar roles de operador]] |
| R-SEG-08 | Una sola asignación vigente por usuario, rol y ámbito | Control de accesos | [[CU-08 Asignar y revocar roles de operador]] |
| R-SEG-09 | El refresco se rota, y reusarlo revoca la familia y sus sesiones | ASFI Seguridad · toma de cuenta | [[CU-04 Autenticar con MFA y registrar dispositivo]] |
| R-SEG-10 | Un operador no abre sesión sin segundo factor confirmado, y su factor nunca es SMS ni WhatsApp | ASFI Seguridad · ISO 27001 A.5.17, A.8.2, A.8.5 | [[CU-04 Autenticar con MFA y registrar dispositivo]] |
| R-SEG-11 | Cambiar la credencial de un operador no deja sesión viva, dispositivo confiable ni refresco emitido | ASFI Seguridad · toma de cuenta privilegiada | [[CU-09 Cambiar credenciales y solicitar la baja]] |
| R-SEG-12 | Toda acción de decisión irreversible o de lectura de terceros exige segundo factor | ISO 27001 A.8.2 · segregación de funciones | [[CU-08 Asignar y revocar roles de operador]] |
| R-SEG-13 | Una medida sobre la cuenta la proponen, la deciden y resuelven su apelación tres personas distintas, y ninguna es el afectado | Debido proceso · segregación de funciones (regla 91.4) | [[CU-134 Directorio y ficha del participante, y suspensión o bloqueo de su cuenta por seguridad con debido proceso]] |
| R-SEG-14 | Un solo expediente abierto por cuenta y causal | Debido proceso · no acumular medidas por el mismo hecho | [[CU-134 Directorio y ficha del participante, y suspensión o bloqueo de su cuenta por seguridad con debido proceso]] |
| R-SEG-15 | Una medida no queda firme sin decisión confirmada, ni se decide sin fundamento | Debido proceso (regla 91.4) | [[CU-134 Directorio y ficha del participante, y suspensión o bloqueo de su cuenta por seguridad con debido proceso]] |
| R-SEG-16 | Nadie aprueba su propia recuperación de acceso, y una recuperación aprobada tiene aprobador, fecha y enfriamiento | ISO 27001 A.5.17, A.8.2 · ADR-038 §4 | [[CU-09 Cambiar credenciales y solicitar la baja]] |
| R-SEG-18 | Solo el personal interno puede no tener fecha de nacimiento («sin dato»); todo otro usuario la tiene | GU-17 (decisión de Pablo 2026-11-26) · ISO 27001 A.5.34 | [[CU-08 Asignar y revocar roles de operador]] |
| R-SEG-21 | Nadie reúne dos permisos incompatibles: ni sumándole un rol, ni sumándole un permiso a un rol que ya tiene, ni con dos asignaciones a la vez | Segregación de funciones · NIST SP 800-53 AC-5 · ADR-095 | [[CU-08 Asignar y revocar roles de operador]] |
| R-SEG-35 | Lo que se le dice a la persona sobre su medida lo revisa alguien distinto de quien lo escribió, y una vez revisado no se edita | Debido proceso (regla 91.4) | [[CU-134 Directorio y ficha del participante, y suspensión o bloqueo de su cuenta por seguridad con debido proceso]] |
| R-SEG-36 | Lo que pasó con cada aviso de una medida se anota una sola vez por mensaje y no se edita | Debido proceso (regla 91.4) · prueba del aviso | [[CU-134 Directorio y ficha del participante, y suspensión o bloqueo de su cuenta por seguridad con debido proceso]] |
| R-SEG-37 | La constancia de una revisión de accesos la firma quien la hace, y no se edita ni se borra | Revisión periódica de accesos (NIST SP 800-53 AC-6(7)) | [[CU-08 Asignar y revocar roles de operador]] |
| R-SEG-38 | Cargar la ficha de una cuenta interna la pide una persona y la aprueba otra, ninguna sobre sí misma; lo resuelto no cambia | Segregación de funciones · NIST SP 800-53 AC-5 | [[CU-08 Asignar y revocar roles de operador]] |
| R-SEG-31 | Nadie entra con un nombre vacío, una fecha de nacimiento imposible o sin la mayoría de edad | Código Civil, art. 4 (mayoría de edad a los 18) | [[CU-01 Registro y apertura de billetera]] |
| R-SEG-23 | Un derecho sobre datos personales no lo atiende quien lo pide; borrar exige dos personas y se da por cumplido solo con constancia de su ejecución; lo pedido y una confirmación no cambian, y a la persona se le contesta con un texto fijo; cerrada, la solicitud no cambia | Protección de datos · ISO/IEC 27701 | [[CU-07 Ejercer derechos sobre datos personales]] |
| R-SEG-32 | Una tarea quitada a un cargo por decisión del dueño no vuelve con la siembra ni a mano | Segregación de funciones · decisión 2026-12-27 | [[CU-08 Asignar y revocar roles de operador]] |
| R-SEG-33 | Aplicada D-1, ni quien restablece accesos (Seguridad) ni quien los da bajan de dos personas activas sin nombrar antes a otra; contener una cuenta comprometida no se bloquea | Nadie queda sin salida · decisión 2026-12-27 | [[CU-08 Asignar y revocar roles de operador]] |
| R-SEG-34 | A quiénes afectó un incidente lo carga una persona y lo confirma otra; nadie figura dos veces; la lista dice qué tipos de datos se alcanzaron, nunca el valor; solo el sistema escribe que a alguien le llegó el aviso, y el que se da por otro medio dice quién, cuándo y cómo: ninguno se borra ni se mueve; un afectado confirmado no se saca de la cuenta; un incidente con datos personales se marca notificado solo cuando a todos les llegó el aviso del sistema y son los declarados: si no, lo pide una persona con motivo y lo confirma otra, que no registró avisos por otro medio, sobre los mismos números; la cantidad declarada no se pisa: vale la última estimación, y bajarla pide dos personas | ASFI Seguridad de la Información · decisión provisoria del 2026-12-25 | [[CU-55 Gestionar un incidente de seguridad]] |

```sql
-- R-SEG-01 · solo hash, token y enmascarado
--
-- El largo 64 fija SHA-256 hexadecimal, pero el algoritmo no es lo que protege
-- aquí: lo que protege es que la entrada NO sea adivinable. Un CI boliviano son
-- ~10⁷ valores; un PAN con BIN conocido, ~10⁶; un número de cuenta, menos. La
-- tabla completa de digests se precalcula en segundos. Un `digest()` desnudo
-- sobre esos campos anula el cifrado de la columna de al lado, porque el hash
-- de búsqueda revela exactamente el dato que el cifrado protegía.
--
-- Por eso el hash de búsqueda es SIEMPRE un HMAC con una pimienta que vive
-- fuera de la base (KMS o variable de entorno del proceso), nunca un digest
-- directo. `fn_seg_hash_busqueda` es el único camino permitido, y falla si la
-- pimienta no está configurada: denegar por omisión también aquí.
CREATE OR REPLACE FUNCTION fn_seg_hash_busqueda(p_valor TEXT) RETURNS TEXT AS $$
DECLARE v_pimienta TEXT;
BEGIN
  v_pimienta := current_setting('app.pimienta_busqueda', true);
  IF v_pimienta IS NULL OR length(v_pimienta) < 32 THEN
    RAISE EXCEPTION
      'R-SEG-01: falta app.pimienta_busqueda; el hash de búsqueda sin pimienta es reversible';
  END IF;
  RETURN encode(hmac(p_valor, v_pimienta, 'sha256'), 'hex');
END $$ LANGUAGE plpgsql;

ALTER TABLE instrumento_fondeo
  ADD CONSTRAINT ck_instrumento_sin_pan CHECK (
      enmascarado !~ '[0-9]{9,}' AND length(hash_identificador) = 64
  );
ALTER TABLE cuenta_bancaria_beneficiario
  ADD CONSTRAINT ck_cuenta_bancaria_sin_claro CHECK (
      numero_enmascarado !~ '[0-9]{9,}' AND length(hash_numero_cuenta) = 64
  );
-- H4.S3.M3 · `documento_identidad` va CALIFICADA: se mudó de `identidad` a `kyc` y, hasta el contract,
-- conviven las dos copias; el search_path pone `identidad` primero.
ALTER TABLE kyc.documento_identidad
  ADD CONSTRAINT ck_documento_hash_completo CHECK (length(hash_numero) = 64);

-- R-SEG-01b · todo texto cifrado dice con qué llave se cifró
--
-- Sin versión de llave, rotar exige descifrar y recifrar el universo entero en
-- una sola ventana atómica. En la práctica eso significa no rotar nunca, que es
-- el hallazgo estándar de toda auditoría. Con la versión al lado, conviven dos
-- generaciones y la rotación es incremental.
ALTER TABLE kyc.documento_identidad
  ADD CONSTRAINT ck_documento_version_llave CHECK (version_llave >= 1);
ALTER TABLE cuenta_bancaria_beneficiario
  ADD CONSTRAINT ck_cuenta_bancaria_version_llave CHECK (version_llave >= 1);
ALTER TABLE factor_mfa
  ADD CONSTRAINT ck_factor_mfa_version_llave CHECK (version_llave >= 1);
ALTER TABLE cuenta_custodia
  ADD CONSTRAINT ck_cuenta_custodia_version_llave CHECK (version_llave >= 1);
ALTER TABLE exportacion_reporte
  ADD CONSTRAINT ck_exportacion_version_llave CHECK (version_llave >= 1);

-- R-SEG-02 · el acceso a datos sensibles exige justificación
--
-- La columna es NOT NULL a propósito: un CHECK que sólo compara longitudes se
-- satisface con NULL, porque `length(trim(NULL)) >= 10` evalúa a NULL y un
-- CHECK que evalúa a NULL se acepta. La restricción se saltaba dejando el campo
-- vacío. El `IS NOT NULL` explícito es el que hace el trabajo.
ALTER TABLE registro_acceso_datos
  ADD CONSTRAINT ck_acceso_justificacion
  CHECK (justificacion IS NOT NULL AND length(btrim(justificacion)) >= 10);

-- R-SEG-02 · el rastro nombra a un afectado y solo a uno: una persona, o un negocio cuando lo leido es su cuenta
ALTER TABLE registro_acceso_datos
  ADD CONSTRAINT ck_acceso_un_afectado
  CHECK (num_nonnulls(usuario_afectado_id, socio_afectado_id) = 1);

-- R-SEG-03 · seguridad a nivel de fila
--
-- Tres condiciones tienen que cumplirse a la vez para que la RLS sirva de algo,
-- y las tres se olvidan seguido:
--
--   1) FORCE, no sólo ENABLE. El dueño de la tabla omite las políticas siempre.
--      Si la API se conecta como dueña del esquema, ENABLE no protege nada.
--   2) El juego completo de comandos. Una política sólo de SELECT deja la
--      escritura sobre filas ajenas exactamente igual de abierta que antes.
--   3) La app NO es dueña del esquema: se conecta como rol_aplicacion, que
--      recibe privilegios explícitos más abajo.
--
-- `app.usuario_id` y `app.rol` los fija la aplicación con SET LOCAL dentro de la
-- transacción. SET LOCAL y no SET: con pooling, un SET a secas sobrevive a la
-- devolución de la conexión y el siguiente request hereda la identidad del
-- anterior. Ver [[ADR-021 Sesión, RLS y pooling]].
CREATE OR REPLACE FUNCTION fn_seg_usuario_actual() RETURNS UUID AS $$
  SELECT NULLIF(current_setting('app.usuario_id', true), '')::uuid;
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION fn_seg_rol_privilegiado() RETURNS BOOLEAN AS $$
  SELECT COALESCE(current_setting('app.rol', true), '')
         IN ('BACKOFFICE','CUMPLIMIENTO','AUDITOR');
$$ LANGUAGE sql STABLE;

-- El contexto del propio backend, el que usan el ingreso, el alta, los trabajos
-- programados y los consumidores de Kafka (`ContextoSesion.deSistema`).
--
-- Sin esto, las dos operaciones por las que se entra al sistema eran imposibles: el
-- ingreso corre SIN sesion previa —no hay usuario todavia que pueda ser titular de
-- nada— y lo primero que hace es escribir su propia fila en `intento_autenticacion`,
-- que caia en el regimen de denegar por omision. La peticion moria con «new row
-- violates row-level security policy» y devolvia 500.
--
-- `app.rol` solo lo fija el backend con SET LOCAL dentro de su transaccion
-- (`Datos.conContexto`); no llega nunca de una peticion, asi que un cliente no puede
-- pedir este contexto. Es el mismo mecanismo que ya usan los otros tres roles.
CREATE OR REPLACE FUNCTION fn_seg_es_sistema() RETURNS BOOLEAN AS $$
  SELECT COALESCE(current_setting('app.rol', true), '') = 'sistema';
$$ LANGUAGE sql STABLE;

-- R-TAR-34 / R-INV-11 / R-GRP-27 · la firma es de quien tiene la sesión: un servicio no escribe el nombre de otra persona
-- (ni firma sin sesion). Van aca porque el WHEN necesita que fn_seg_usuario_actual ya exista.
CREATE OR REPLACE FUNCTION fn_seg_firma_de_la_sesion() RETURNS trigger AS $$
BEGIN
  RAISE EXCEPTION '%: la firma la pone quien tiene la sesión', TG_ARGV[0];
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_proveedor_pago_firma_alta ON proveedor_pago;
CREATE TRIGGER tg_proveedor_pago_firma_alta
  BEFORE INSERT ON proveedor_pago
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND NEW.creado_por IS NOT NULL
                     AND NEW.creado_por IS DISTINCT FROM fn_seg_usuario_actual())
  EXECUTE FUNCTION fn_seg_firma_de_la_sesion('R-TAR-34');
DROP TRIGGER IF EXISTS tg_proveedor_pago_firma_activa ON proveedor_pago;
CREATE TRIGGER tg_proveedor_pago_firma_activa
  BEFORE UPDATE OF activado_por ON proveedor_pago
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND NEW.activado_por IS NOT NULL AND NEW.activado_por IS DISTINCT FROM OLD.activado_por
                     AND NEW.activado_por IS DISTINCT FROM fn_seg_usuario_actual())
  EXECUTE FUNCTION fn_seg_firma_de_la_sesion('R-TAR-34');
DROP TRIGGER IF EXISTS tg_proveedor_pago_firma_rechaza ON proveedor_pago;
CREATE TRIGGER tg_proveedor_pago_firma_rechaza
  BEFORE UPDATE OF rechazado_por ON proveedor_pago
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND NEW.rechazado_por IS NOT NULL AND NEW.rechazado_por IS DISTINCT FROM OLD.rechazado_por
                     AND NEW.rechazado_por IS DISTINCT FROM fn_seg_usuario_actual())
  EXECUTE FUNCTION fn_seg_firma_de_la_sesion('R-TAR-34');
-- R-DES-12 · en un reenvio, quien escribe la constancia, el pedido o la aprobacion es quien tiene la sesion: si cambia un
-- dato, su firma pasa a ser la de la sesion (un pedido sin aprobar se reemplaza entero, no se reescribe a nombre de otro).
DROP TRIGGER IF EXISTS tg_orden_desembolso_firma_alta ON entregas.orden_desembolso;
CREATE TRIGGER tg_orden_desembolso_firma_alta
  BEFORE INSERT ON entregas.orden_desembolso
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND (
       NEW.constancia_cargada_por IS NOT NULL AND NEW.constancia_cargada_por IS DISTINCT FROM fn_seg_usuario_actual()
    OR NEW.reenvio_pedido_por IS NOT NULL AND NEW.reenvio_pedido_por IS DISTINCT FROM fn_seg_usuario_actual()
    OR NEW.reenvio_aprobado_por IS NOT NULL AND NEW.reenvio_aprobado_por IS DISTINCT FROM fn_seg_usuario_actual()))
  EXECUTE FUNCTION fn_seg_firma_de_la_sesion('R-DES-12');
DROP TRIGGER IF EXISTS tg_orden_desembolso_firma_constancia ON entregas.orden_desembolso;
CREATE TRIGGER tg_orden_desembolso_firma_constancia
  BEFORE UPDATE ON entregas.orden_desembolso
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND (NEW.constancia_referencia, NEW.constancia_fecha, NEW.constancia_cargada_por, NEW.constancia_cargada_en)
     IS DISTINCT FROM (OLD.constancia_referencia, OLD.constancia_fecha, OLD.constancia_cargada_por, OLD.constancia_cargada_en)
     AND NEW.constancia_cargada_por IS DISTINCT FROM fn_seg_usuario_actual())
  EXECUTE FUNCTION fn_seg_firma_de_la_sesion('R-DES-12');
DROP TRIGGER IF EXISTS tg_orden_desembolso_firma_pide ON entregas.orden_desembolso;
CREATE TRIGGER tg_orden_desembolso_firma_pide
  BEFORE UPDATE ON entregas.orden_desembolso
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND (NEW.reenvio_pedido, NEW.reenvio_pedido_por, NEW.reenvio_pedido_en)
     IS DISTINCT FROM (OLD.reenvio_pedido, OLD.reenvio_pedido_por, OLD.reenvio_pedido_en)
     AND NEW.reenvio_pedido_por IS DISTINCT FROM fn_seg_usuario_actual())
  EXECUTE FUNCTION fn_seg_firma_de_la_sesion('R-DES-12');
DROP TRIGGER IF EXISTS tg_orden_desembolso_firma_aprueba ON entregas.orden_desembolso;
CREATE TRIGGER tg_orden_desembolso_firma_aprueba
  BEFORE UPDATE ON entregas.orden_desembolso
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND (NEW.reenvio_aprobado_por, NEW.reenvio_aprobado_en, NEW.reenvio_orden)
     IS DISTINCT FROM (OLD.reenvio_aprobado_por, OLD.reenvio_aprobado_en, OLD.reenvio_orden)
     AND NEW.reenvio_aprobado_por IS DISTINCT FROM fn_seg_usuario_actual())
  EXECUTE FUNCTION fn_seg_firma_de_la_sesion('R-DES-12');
DROP TRIGGER IF EXISTS tg_solicitud_sustitucion_firma_pide ON grupos.solicitud_sustitucion;
CREATE TRIGGER tg_solicitud_sustitucion_firma_pide
  BEFORE INSERT ON grupos.solicitud_sustitucion
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND NEW.solicitada_por IS NOT NULL
                     AND NEW.solicitada_por IS DISTINCT FROM fn_seg_usuario_actual())
  EXECUTE FUNCTION fn_seg_firma_de_la_sesion('R-GRP-27');
DROP TRIGGER IF EXISTS tg_solicitud_sustitucion_firma_rechaza ON grupos.solicitud_sustitucion;
CREATE TRIGGER tg_solicitud_sustitucion_firma_rechaza
  BEFORE UPDATE OF rechazada_por ON grupos.solicitud_sustitucion
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND NEW.rechazada_por IS NOT NULL AND NEW.rechazada_por IS DISTINCT FROM OLD.rechazada_por
                     AND NEW.rechazada_por IS DISTINCT FROM fn_seg_usuario_actual())
  EXECUTE FUNCTION fn_seg_firma_de_la_sesion('R-GRP-27');
DROP TRIGGER IF EXISTS tg_sustitucion_administrador_firma ON grupos.sustitucion_administrador;
CREATE TRIGGER tg_sustitucion_administrador_firma
  BEFORE INSERT ON grupos.sustitucion_administrador
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND NEW.actor_id IS NOT NULL
                     AND NEW.actor_id IS DISTINCT FROM fn_seg_usuario_actual() AND NOT fn_seg_es_sistema())
  EXECUTE FUNCTION fn_seg_firma_de_la_sesion('R-GRP-27');
DROP TRIGGER IF EXISTS tg_corrida_trabajo_firma_pide ON corrida_trabajo;
CREATE TRIGGER tg_corrida_trabajo_firma_pide
  BEFORE INSERT ON corrida_trabajo
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND NEW.pedida_por IS NOT NULL
                     AND NEW.pedida_por IS DISTINCT FROM fn_seg_usuario_actual())
  EXECUTE FUNCTION fn_seg_firma_de_la_sesion('R-INV-11');
DROP TRIGGER IF EXISTS tg_corrida_trabajo_firma_aprueba ON corrida_trabajo;
CREATE TRIGGER tg_corrida_trabajo_firma_aprueba
  BEFORE UPDATE OF aprobada_por ON corrida_trabajo
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND NEW.aprobada_por IS NOT NULL AND NEW.aprobada_por IS DISTINCT FROM OLD.aprobada_por
                     AND NEW.aprobada_por IS DISTINCT FROM fn_seg_usuario_actual())
  EXECUTE FUNCTION fn_seg_firma_de_la_sesion('R-INV-11');
DROP TRIGGER IF EXISTS tg_corrida_trabajo_firma_rechaza ON corrida_trabajo;
CREATE TRIGGER tg_corrida_trabajo_firma_rechaza
  BEFORE UPDATE OF rechazada_por ON corrida_trabajo
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND NEW.rechazada_por IS NOT NULL AND NEW.rechazada_por IS DISTINCT FROM OLD.rechazada_por
                     AND NEW.rechazada_por IS DISTINCT FROM fn_seg_usuario_actual())
  EXECUTE FUNCTION fn_seg_firma_de_la_sesion('R-INV-11');

-- La cobertura NO se escribe a mano. Una lista de tablas escrita a mano se
-- desactualiza en el primer módulo nuevo, y una tabla olvidada no falla: queda
-- abierta en silencio, que es la peor forma de fallar. El recorrido va sobre el
-- catálogo: toda tabla que tenga `usuario_id` o `cuenta_billetera_id` recibe
-- política, hoy y cuando se agregue la próxima.
--
-- Hay dos regímenes, y la diferencia importa. El usuario ve sus datos de
-- identidad, su billetera y sus operaciones. Lo que NO puede ver jamás es lo que
-- el área de cumplimiento escribió sobre él: una alerta de monitoreo, un caso de
-- investigación, una coincidencia con lista restrictiva, su calificación de
-- riesgo. Darle acceso a su propia fila ahí no es una fuga de privacidad, es un
-- delito: se llama soplo, y la Ley 393 y la UIF lo prohíben expresamente. Por
-- eso el reparto es por lista blanca y todo lo demás cae en privilegiado.
CREATE OR REPLACE FUNCTION fn_seg_aplicar_rls() RETURNS VOID AS $$
DECLARE
  r RECORD;
  visibles_por_titular TEXT[] := ARRAY[
      'documento_identidad','direccion_usuario','perfil_financiero',
      'credencial_acceso','historial_credencial','factor_mfa','dispositivo',
      -- Los roles propios son dato propio. Sin esto, emitir un token leia las
      -- asignaciones del titular BAJO EL CONTEXTO DEL TITULAR y no veia ninguna:
      -- todo token salia con `permisos: []`, asi que ningun operador podia hacer
      -- nada en el backoffice. Se leen, no se escriben: asignar un rol sigue
      -- siendo cosa de CU-08, con su permiso.
      'asignacion_rol',
      'sesion','token_verificacion','consentimiento','preferencia_notificacion','progreso_tutorial',
      'referencia_personal','solicitud_baja','verificacion_kyc',
      'reputacion_usuario','cuenta_billetera','cuenta_bancaria_beneficiario',
      'instrumento_fondeo','respuesta_idempotente','reclamo_cliente',
      'notificacion','aceptacion_contrato',
      'datos_facturacion','canal_vinculado','bandeja_entrada',
      'certificado_reputacion','insignia_otorgada','declaracion_origen_fondos',
      -- H4.S2.M5 (carril PR2, nucleo-financiero) · hallazgo critico verificado
      -- contra PostgreSQL real con el rol de produccion (svc_nucleo_financiero,
      -- NO el rol dueño que usan las pruebas — ese bypasea RLS siempre y por
      -- eso esto quedo invisible hasta ahora): sin estas dos, CU-10 y CU-11
      -- (recargar y retirar saldo, las dos operaciones centrales del servicio)
      -- no podian ni CREAR su propia orden bajo una sesion PARTICIPANTE real —
      -- "denegar por omision" les aplicaba TAMBIEN al titular, no solo a un
      -- tercero. `AutorizacionNegativaTest` (SET ROLE svc_nucleo_financiero +
      -- app.usuario_id real) lo confirma: sin este cambio, ni el ATACANTE ni
      -- el DUEÑO ven la orden. Con el cambio, el dueño si, el atacante no.
      'orden_retiro','orden_recarga',
      -- CU-90: quien postula crea y ve SU solicitud. Sin esto, postular a organizador
      -- violaba la politica de fila con un 500 para el propio titular.
      'solicitud_organizador',
      -- E3 (CU-169): los guardados de la tienda son de quien los guarda y de nadie mas.
      'publicacion_guardada'];
  -- Solo LECTURA para el titular. El titular ve su fila de `organizador` (para saber si
  -- esta habilitado), su fila de `participante` y los movimientos de su billetera, pero
  -- NO puede escribirlas: editar su propio `organizador` seria subirse los limites, y
  -- escribir `movimiento_billetera` seria fabricarse saldo. La escritura sigue siendo del
  -- sistema y de los privilegiados (`WITH CHECK`). `solicitud_ingreso` (CU-68): el postulante ve las
  -- suyas, pero no puede aprobarse a si mismo; el servicio la crea con rol de sistema.
  -- `snapshot_reputacion` (CU-71, B-08/ATQ-7): el titular ve la foto congelada de SU puntaje; no puede
  -- fabricarse ni retocarse una (la toma soporte o el sistema). Sin esto veia 0 filas: denegar por omision.
  -- EJ1-N2 (regla 91.4, debido proceso): el imputado LEE su propio expediente de incumplimiento para presentar el
  -- descargo dentro del plazo. Sin esto caía en «denegar por omisión» y con svc_garantia `presentarDescargo`
  -- respondía «Ese expediente no existe» al propio afectado. Escribir sigue siendo de privilegiados o del sistema;
  -- quién RESUELVE el descargo no cambia (P-12, decisión de negocio).
  --
  -- F1.L4.M08 (IDCU-SEG-038): el titular LEE y no escribe sus roles, su KYC, su reputacion, su perfil financiero, su
  -- factor, sus tokens y sus aceptaciones. Con `cond_escritura := cond` (regimen anterior) un participante podia
  -- `UPDATE verificacion_kyc SET estado='APROBADA'` sobre la suya y ponerse un rol: la escritura es del sistema y de los
  -- privilegiados, como la de `organizador`.
  --
  -- ADR-093 (inversiones): la persona LEE sus ordenes, posiciones, rescates, comprobantes, intereses y el
  -- estado en el libro de cada movimiento (su reporte fiscal). Sin esto ninguna podia ver ni ordenar una inversion. No los escribe: fabricarse una posicion o darla por
  -- liquidada es cosa del servicio como sistema, despues de validar la propiedad.
  lectura_por_titular TEXT[] := ARRAY[
                                      -- CU-07: la persona LEE sus pedidos; contestarlos o firmar un borrado, no.
                                      'solicitud_datos_personales','organizador','participante','movimiento_billetera','solicitud_ingreso',
                                      'snapshot_reputacion','registro_incumplimiento',
                                      'asignacion_rol','verificacion_kyc','reputacion_usuario','perfil_financiero',
                                      'factor_mfa','token_verificacion','aceptacion_contrato',
                                      'orden_inversion','posicion_inversion','rescate_inversion',
                                      'comprobante_inversion','distribucion_interes','instruccion_libro',
                                      -- E3 (F3/F4): quien compra LEE sus compras y quien representa a un negocio LEE
                                      -- su vinculo. Caian en «denegar por omision» tambien para el titular: con
                                      -- svc_publicidad nadie podia comprar y el portal no veia ningun negocio. Escribir
                                      -- sigue siendo del sistema, despues de que el caso de uso autorizo.
                                      'compra_a_aliado','representante_socio_comercial'];
  cond TEXT;
  cond_escritura TEXT;
BEGIN
  -- Se recorren TODOS los esquemas de servicio, no `public`. Decia
  -- `n.nspname = 'public'` y se escribio antes de que ADR-017 partiera el modelo en
  -- catorce esquemas: desde entonces no encontraba ni una tabla, y las 86 que
  -- llevan usuario_id o cuenta_billetera_id quedaban SIN politica de fila. No
  -- fallaba nada: el invariante 3 simplemente no estaba en vigor.
  FOR r IN
      SELECT n.nspname AS esq,
             c.relname AS t,
             EXISTS (SELECT 1 FROM pg_attribute a
                      WHERE a.attrelid = c.oid AND a.attname = 'usuario_id'
                        AND NOT a.attisdropped) AS por_usuario
        FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
       WHERE n.nspname NOT IN ('pg_catalog','information_schema','pg_toast')
         AND n.nspname NOT LIKE 'pg_temp%'
         AND c.relkind IN ('r','p')
         AND EXISTS (SELECT 1 FROM pg_attribute a
                      WHERE a.attrelid = c.oid AND NOT a.attisdropped
                        AND a.attname IN ('usuario_id','cuenta_billetera_id'))
  LOOP
    IF r.esq = 'grupos' AND r.t = 'participante' THEN
      cond := 'usuario_id = fn_seg_usuario_actual() OR fn_seg_rol_privilegiado() OR fn_seg_es_sistema() '
           || 'OR EXISTS (SELECT 1 FROM grupos.alta_grupo ag WHERE ag.grupo_id=participante.grupo_id '
           || 'AND ag.creador_id=fn_seg_usuario_actual())';
    ELSIF r.esq = 'grupos' AND r.t = 'solicitud_ingreso' THEN
      cond := 'usuario_id = fn_seg_usuario_actual() OR fn_seg_rol_privilegiado() OR fn_seg_es_sistema() '
           || 'OR EXISTS (SELECT 1 FROM grupos.participante p WHERE p.grupo_id=solicitud_ingreso.grupo_id '
           || 'AND p.usuario_id=fn_seg_usuario_actual() AND p.es_organizador '
           || 'AND p.estado IN (''ACTIVO'',''ACEPTADO_PENDIENTE_FIRMA''))';
    ELSIF r.esq = 'identidad' AND r.t = 'token_verificacion' THEN
      cond := 'usuario_id = fn_seg_usuario_actual() OR fn_seg_rol_privilegiado() OR fn_seg_es_sistema() '
           || 'OR (proposito = ''INVITACION_GRUPO'' AND EXISTS ('
           || 'SELECT 1 FROM identidad.alcance_invitacion a JOIN identidad.usuario u '
           || 'ON u.telefono_e164=a.telefono_destino WHERE a.token_id=token_verificacion.id '
           || 'AND u.id=fn_seg_usuario_actual()))';
    ELSIF r.esq = 'publicidad' AND r.t = 'compra_a_aliado' THEN
      -- El titular es quien compro, no la billetera: el duenio de una cuenta se resolveria leyendo nucleo_financiero.
      cond := 'comprada_por = fn_seg_usuario_actual() OR fn_seg_rol_privilegiado() OR fn_seg_es_sistema()';
    ELSIF r.t IN ('salidas_de_persona', 'pagos_a_persona') THEN
      -- Condicion 125 (deber de reserva): ni la persona ni quien opera; solo el sistema, que decide sin mostrarlo.
      cond := 'fn_seg_es_sistema()';
    ELSIF r.esq = 'publicidad' AND r.t IN ('impresion_anuncio', 'clic_anuncio') THEN
      -- La misma condición que «denegar por omisión», escrita para que se evalúe una vez por consulta y no una por fila:
      -- liquidar suma todas las vistas de la cuenta, y con millones de filas eso era casi todo el tiempo.
      cond := '(SELECT fn_seg_rol_privilegiado()) OR (SELECT fn_seg_es_sistema())';
    ELSIF NOT (r.t = ANY (visibles_por_titular) OR r.t = ANY (lectura_por_titular)) THEN
      cond := 'fn_seg_rol_privilegiado() OR fn_seg_es_sistema()';  -- denegar por omisión
    ELSIF r.por_usuario THEN
      cond := 'usuario_id = fn_seg_usuario_actual() OR fn_seg_rol_privilegiado() OR fn_seg_es_sistema()';
    ELSE
      -- La billetera vive en nucleo_financiero, no en el esquema de la tabla que la
      -- referencia: la subconsulta se califica o no resuelve.
      cond := format('fn_seg_rol_privilegiado() OR fn_seg_es_sistema() OR EXISTS ('
                     'SELECT 1 FROM nucleo_financiero.cuenta_billetera c '
                     'WHERE c.id = %I.%I.cuenta_billetera_id '
                     'AND c.usuario_id = fn_seg_usuario_actual())', r.esq, r.t);
    END IF;

    IF r.t = ANY (lectura_por_titular) THEN
      cond_escritura := 'fn_seg_rol_privilegiado() OR fn_seg_es_sistema()';
    ELSE
      cond_escritura := cond;
    END IF;

    EXECUTE format('ALTER TABLE %I.%I ENABLE ROW LEVEL SECURITY', r.esq, r.t);
    EXECUTE format('ALTER TABLE %I.%I FORCE ROW LEVEL SECURITY', r.esq, r.t);
    -- F1.L4.M08: una politica por operacion. `FOR ALL USING (lectura) WITH CHECK (escritura)` dejaba el DELETE (que solo
    -- evalua USING) con la condicion de LECTURA: el titular borraba sus filas de solo lectura.
    EXECUTE format('DROP POLICY IF EXISTS pol_%s_titular ON %I.%I', r.t, r.esq, r.t);
    EXECUTE format('DROP POLICY IF EXISTS pol_%s_titular_sel ON %I.%I', r.t, r.esq, r.t);
    EXECUTE format('DROP POLICY IF EXISTS pol_%s_titular_ins ON %I.%I', r.t, r.esq, r.t);
    EXECUTE format('DROP POLICY IF EXISTS pol_%s_titular_upd ON %I.%I', r.t, r.esq, r.t);
    EXECUTE format('DROP POLICY IF EXISTS pol_%s_titular_del ON %I.%I', r.t, r.esq, r.t);
    EXECUTE format(
      'CREATE POLICY pol_%s_titular_sel ON %I.%I FOR SELECT TO rol_aplicacion USING (%s)',
      r.t, r.esq, r.t, cond);
    EXECUTE format(
      'CREATE POLICY pol_%s_titular_ins ON %I.%I FOR INSERT TO rol_aplicacion WITH CHECK (%s)',
      r.t, r.esq, r.t, cond_escritura);
    EXECUTE format(
      'CREATE POLICY pol_%s_titular_upd ON %I.%I FOR UPDATE TO rol_aplicacion USING (%s) WITH CHECK (%s)',
      r.t, r.esq, r.t, cond_escritura, cond_escritura);
    EXECUTE format(
      'CREATE POLICY pol_%s_titular_del ON %I.%I FOR DELETE TO rol_aplicacion USING (%s)',
      r.t, r.esq, r.t, cond_escritura);
  END LOOP;
END $$ LANGUAGE plpgsql;

SELECT fn_seg_aplicar_rls();

-- La propia tabla de usuarios: acá el dueño es la clave primaria, no usuario_id.
ALTER TABLE usuario ENABLE ROW LEVEL SECURITY;
ALTER TABLE usuario FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS pol_usuario_titular ON usuario;
DROP POLICY IF EXISTS pol_usuario_titular_sel ON usuario;
DROP POLICY IF EXISTS pol_usuario_titular_ins ON usuario;
DROP POLICY IF EXISTS pol_usuario_titular_upd ON usuario;
DROP POLICY IF EXISTS pol_usuario_titular_del ON usuario;
-- F1.L4.M08: una politica por operacion. El titular lee y actualiza SU fila (solo las columnas de abajo); el alta de su
-- propia fila sigue permitida (el registro corre con el id de la cuenta que nace) y la baja fisica es del sistema y de
-- los privilegiados.
CREATE POLICY pol_usuario_titular_sel ON usuario FOR SELECT TO rol_aplicacion
  USING (id = fn_seg_usuario_actual() OR fn_seg_rol_privilegiado() OR fn_seg_es_sistema());
CREATE POLICY pol_usuario_titular_ins ON usuario FOR INSERT TO rol_aplicacion
  WITH CHECK (id = fn_seg_usuario_actual() OR fn_seg_rol_privilegiado() OR fn_seg_es_sistema());
CREATE POLICY pol_usuario_titular_upd ON usuario FOR UPDATE TO rol_aplicacion
  USING (id = fn_seg_usuario_actual() OR fn_seg_rol_privilegiado() OR fn_seg_es_sistema())
  WITH CHECK (id = fn_seg_usuario_actual() OR fn_seg_rol_privilegiado() OR fn_seg_es_sistema());
CREATE POLICY pol_usuario_titular_del ON usuario FOR DELETE TO rol_aplicacion
  USING (fn_seg_rol_privilegiado() OR fn_seg_es_sistema());

-- R-SEG-20 · el titular solo edita idioma, zona horaria y avatar de su propia fila de `usuario` (F1.L4.M08)
--
-- La correccion pedida era `GRANT UPDATE (col)`, pero un GRANT es por ROL de base y no por sesion: el mismo `svc_identidad`
-- que ejecuta el `UPDATE` del titular actualiza `estado`, `nivel_kyc` y la verificacion del telefono cuando actua como
-- sistema (ingreso, KYC, baja). Un GRANT de columnas le quitaria eso al servicio. Lo que hay que distinguir es QUIEN
-- actua: una sesion de participante real (`app.usuario_id` fijado, ni privilegiada ni de sistema) solo toca preferencias.
-- El trigger lo hace en la base, donde la invariante todavia vale. Las sesiones sin `app.usuario_id` (el dueno de la
-- base, migraciones, fixtures) no se tocan.
CREATE OR REPLACE FUNCTION fn_seg_usuario_columnas_del_titular() RETURNS trigger AS $$
BEGIN
  IF fn_seg_usuario_actual() IS NOT NULL AND NOT fn_seg_rol_privilegiado() AND NOT fn_seg_es_sistema()
     AND (to_jsonb(NEW) - ARRAY['idioma','zona_horaria','url_avatar','ultimo_acceso_en','version'])
         IS DISTINCT FROM
         (to_jsonb(OLD) - ARRAY['idioma','zona_horaria','url_avatar','ultimo_acceso_en','version']) THEN
    RAISE EXCEPTION 'R-SEG-20: el titular solo edita idioma, zona horaria y avatar de su usuario (usuario %)', OLD.id
      USING ERRCODE = '42501';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_usuario_columnas_del_titular ON usuario;
CREATE TRIGGER tg_usuario_columnas_del_titular
  BEFORE UPDATE ON usuario
  FOR EACH ROW EXECUTE FUNCTION fn_seg_usuario_columnas_del_titular();

-- R-SEG-34 · «notificado» es que les llegó. La lista la carga una persona y la confirma otra; descartar la propia sí se puede.
ALTER TABLE lista_afectados_incidente
  ADD CONSTRAINT ck_lista_afectados_cantidad CHECK (cantidad > 0),
  ADD CONSTRAINT ck_lista_afectados_tipos CHECK (tipos_de_dato <> '' AND string_to_array(tipos_de_dato, ',') <@ ARRAY[
      'NOMBRE','CONTACTO','DOCUMENTO','FOTOS','CUENTA_BANCARIA','MOVIMIENTOS','CONTRASENA']),
  ADD CONSTRAINT ck_lista_afectados_resolucion CHECK (
      (estado = 'CARGADA') = (resuelta_por IS NULL) AND (resuelta_por IS NULL) = (resuelta_en IS NULL)),
  ADD CONSTRAINT ck_lista_afectados_segunda_persona CHECK (estado <> 'CONFIRMADA' OR resuelta_por <> cargada_por);
ALTER TABLE titular_afectado
  ADD CONSTRAINT ck_titular_avisado_a_mano CHECK (num_nonnulls(avisado_a_mano_en, avisado_a_mano_por, avisado_a_mano_medio) IN (0, 3));
CREATE UNIQUE INDEX IF NOT EXISTS uq_lista_afectados_por_confirmar
  ON lista_afectados_incidente (incidente_seguridad_id) WHERE estado = 'CARGADA';
CREATE UNIQUE INDEX IF NOT EXISTS uq_titular_afectado_persona
  ON titular_afectado (incidente_seguridad_id, usuario_id) WHERE NOT descartado;

ALTER TABLE cierre_aviso_incidente DROP CONSTRAINT IF EXISTS ck_cierre_aviso_motivo;
ALTER TABLE cierre_aviso_incidente DROP CONSTRAINT IF EXISTS ck_cierre_aviso_resolucion;
ALTER TABLE cierre_aviso_incidente DROP CONSTRAINT IF EXISTS ck_cierre_aviso_segunda_persona;
ALTER TABLE cierre_aviso_incidente
  ADD CONSTRAINT ck_cierre_aviso_motivo CHECK (length(btrim(motivo)) >= 10),
  ADD CONSTRAINT ck_cierre_aviso_resolucion CHECK (
      (estado = 'PEDIDO') = (resuelto_en IS NULL) AND (estado IN ('CONFIRMADO', 'DESCARTADO')) = (resuelto_por IS NOT NULL)),
  ADD CONSTRAINT ck_cierre_aviso_segunda_persona CHECK (estado <> 'CONFIRMADO' OR resuelto_por <> pedido_por);
CREATE UNIQUE INDEX IF NOT EXISTS uq_cierre_aviso_pedido
  ON cierre_aviso_incidente (incidente_seguridad_id) WHERE estado = 'PEDIDO';

ALTER TABLE estimacion_afectados_incidente DROP CONSTRAINT IF EXISTS ck_estimacion_afectados_cambio;
ALTER TABLE estimacion_afectados_incidente DROP CONSTRAINT IF EXISTS ck_estimacion_afectados_motivo;
ALTER TABLE estimacion_afectados_incidente DROP CONSTRAINT IF EXISTS ck_estimacion_afectados_resolucion;
ALTER TABLE estimacion_afectados_incidente DROP CONSTRAINT IF EXISTS ck_estimacion_afectados_segunda_persona;
ALTER TABLE estimacion_afectados_incidente
  ADD CONSTRAINT ck_estimacion_afectados_cambio CHECK (cantidad > 0 AND cantidad <> anterior),
  ADD CONSTRAINT ck_estimacion_afectados_motivo CHECK (length(btrim(motivo)) >= 10),
  ADD CONSTRAINT ck_estimacion_afectados_resolucion CHECK (
      (resuelta_por IS NULL) = (resuelta_en IS NULL) AND (estado <> 'PEDIDA' OR resuelta_por IS NULL)
      AND (estado <> 'DESCARTADA' OR resuelta_por IS NOT NULL)),
  -- Subir la cantidad la puede hacer una persona; bajarla, dos.
  ADD CONSTRAINT ck_estimacion_afectados_segunda_persona CHECK (
      estado <> 'APLICADA' OR cantidad > anterior OR (resuelta_por IS NOT NULL AND resuelta_por <> pedida_por));
CREATE UNIQUE INDEX IF NOT EXISTS uq_estimacion_afectados_numero
  ON estimacion_afectados_incidente (incidente_seguridad_id, numero);
CREATE UNIQUE INDEX IF NOT EXISTS uq_estimacion_afectados_pedida
  ON estimacion_afectados_incidente (incidente_seguridad_id) WHERE estado = 'PEDIDA';

-- Cuántos se declararon: la última estimación aplicada o, si no hubo ninguna, lo que se dijo al registrar el incidente.
CREATE OR REPLACE FUNCTION cumplimiento.fn_seg_afectados_declarados(p_incidente UUID) RETURNS INTEGER AS $$
  SELECT COALESCE(
    (SELECT e.cantidad FROM cumplimiento.estimacion_afectados_incidente e
      WHERE e.incidente_seguridad_id = p_incidente AND e.estado = 'APLICADA' ORDER BY e.numero DESC LIMIT 1),
    (SELECT i.usuarios_afectados FROM cumplimiento.incidente_seguridad i WHERE i.id = p_incidente))
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION fn_seg_estimacion_afectados() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'INSERT' AND NEW.resuelta_por IS NOT NULL THEN
    RAISE EXCEPTION 'R-SEG-34: una estimación nace sin resolver';
  END IF;
  IF TG_OP = 'UPDATE' AND (OLD.estado <> 'PEDIDA'
       OR to_jsonb(NEW) - ARRAY['estado', 'resuelta_por', 'resuelta_en']
          <> to_jsonb(OLD) - ARRAY['estado', 'resuelta_por', 'resuelta_en']) THEN
    RAISE EXCEPTION 'R-SEG-34: una estimación se resuelve una vez y su contenido no cambia';
  END IF;
  -- La que vale es siempre sobre la que valía: si cambió en el medio, hay que pedirla de nuevo.
  IF NEW.estado = 'APLICADA' AND NEW.anterior <> cumplimiento.fn_seg_afectados_declarados(NEW.incidente_seguridad_id) THEN
    RAISE EXCEPTION 'R-SEG-34: la cantidad de afectados cambió desde que se pidió esta estimación';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_estimacion_afectados ON estimacion_afectados_incidente;
CREATE TRIGGER tg_estimacion_afectados
  BEFORE INSERT OR UPDATE ON estimacion_afectados_incidente
  FOR EACH ROW EXECUTE FUNCTION fn_seg_estimacion_afectados();

-- Lo que cargó una persona y resolvió otra no se reescribe: nace sin resolver y se resuelve una vez.
CREATE OR REPLACE FUNCTION fn_seg_lista_o_cierre_inmutable() RETURNS trigger AS $$
DECLARE
  inicial TEXT := CASE TG_TABLE_NAME WHEN 'lista_afectados_incidente' THEN 'CARGADA' ELSE 'PEDIDO' END;
  de_resolucion TEXT[] := ARRAY['estado', 'resuelta_por', 'resuelta_en', 'resuelto_por', 'resuelto_en'];
BEGIN
  IF TG_OP = 'INSERT' THEN
    IF NEW.estado <> inicial THEN
      RAISE EXCEPTION 'R-SEG-34: % nace sin resolver', TG_TABLE_NAME;
    END IF;
  ELSIF OLD.estado <> inicial OR to_jsonb(NEW) - de_resolucion <> to_jsonb(OLD) - de_resolucion THEN
    RAISE EXCEPTION 'R-SEG-34: % se resuelve una vez y su contenido no cambia', TG_TABLE_NAME;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_lista_afectados_inmutable ON lista_afectados_incidente;
CREATE TRIGGER tg_lista_afectados_inmutable
  BEFORE INSERT OR UPDATE ON lista_afectados_incidente
  FOR EACH ROW EXECUTE FUNCTION fn_seg_lista_o_cierre_inmutable();
DROP TRIGGER IF EXISTS tg_cierre_aviso_inmutable ON cierre_aviso_incidente;
CREATE TRIGGER tg_cierre_aviso_inmutable
  BEFORE INSERT OR UPDATE ON cierre_aviso_incidente
  FOR EACH ROW EXECUTE FUNCTION fn_seg_lista_o_cierre_inmutable();

CREATE OR REPLACE FUNCTION fn_seg_titular_avisado() RETURNS trigger AS $$
DECLARE
  lista cumplimiento.lista_afectados_incidente%ROWTYPE;
BEGIN
  SELECT * INTO lista FROM cumplimiento.lista_afectados_incidente l WHERE l.id = NEW.lista_afectados_incidente_id;
  IF TG_OP = 'INSERT' THEN
    IF lista.estado <> 'CARGADA' OR lista.incidente_seguridad_id <> NEW.incidente_seguridad_id OR NEW.descartado
       OR NEW.avisado_en IS NOT NULL OR NEW.avisado_a_mano_en IS NOT NULL THEN
      RAISE EXCEPTION 'R-SEG-34: un afectado entra sin aviso y en una lista de su incidente todavía sin confirmar';
    END IF;
    RETURN NEW;
  END IF;
  IF (NEW.lista_afectados_incidente_id, NEW.incidente_seguridad_id, NEW.usuario_id)
       IS DISTINCT FROM (OLD.lista_afectados_incidente_id, OLD.incidente_seguridad_id, OLD.usuario_id) THEN
    RAISE EXCEPTION 'R-SEG-34: un afectado no cambia de persona, de lista ni de incidente';
  END IF;
  -- Sacar a alguien de una lista confirmada lo haría desaparecer del conteo.
  IF NEW.descartado <> OLD.descartado AND (OLD.descartado OR lista.estado <> 'DESCARTADA') THEN
    RAISE EXCEPTION 'R-SEG-34: a un afectado se lo descarta solo con su lista';
  END IF;
  -- El aviso por otro medio lo escribe una persona, una vez: después no cambia ni se borra.
  IF (NEW.avisado_a_mano_en, NEW.avisado_a_mano_por, NEW.avisado_a_mano_medio)
       IS DISTINCT FROM (OLD.avisado_a_mano_en, OLD.avisado_a_mano_por, OLD.avisado_a_mano_medio)
     AND (OLD.avisado_a_mano_en IS NOT NULL OR lista.estado <> 'CONFIRMADA') THEN
    RAISE EXCEPTION 'R-SEG-34: el aviso por otro medio se registra una vez y con la lista confirmada';
  END IF;
  IF NEW.avisado_en IS NOT DISTINCT FROM OLD.avisado_en THEN
    RETURN NEW;
  END IF;
  IF OLD.avisado_en IS NOT NULL OR fn_seg_rol_privilegiado() OR lista.estado <> 'CONFIRMADA' THEN
    RAISE EXCEPTION 'R-SEG-34: que a la persona le llegó el aviso lo escribe el sistema, una vez y con la lista confirmada';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_titular_avisado ON titular_afectado;
CREATE TRIGGER tg_titular_avisado
  BEFORE INSERT OR UPDATE ON titular_afectado
  FOR EACH ROW EXECUTE FUNCTION fn_seg_titular_avisado();

-- Solo mira el cambio: lo marcado antes de esta regla queda y la pantalla lo muestra «sin constancia de aviso».
-- Se sostiene solo si a todos les llegó el aviso del sistema y son los declarados; si no, con un pedido que otra persona confirmó
-- sobre estos mismos números. Se marca si se sostiene y se reabre (vuelve a vacío) solo si dejó de sostenerse.
CREATE OR REPLACE FUNCTION fn_seg_notificado_con_entregas() RETURNS trigger AS $$
DECLARE
  se_declararon INTEGER := cumplimiento.fn_seg_afectados_declarados(NEW.id);
  en_listas INTEGER;
  automaticos INTEGER;
  con_aviso INTEGER;
  por_confirmar INTEGER;
  se_sostiene BOOLEAN;
BEGIN
  IF NEW.notificado_a_titulares_en IS NOT DISTINCT FROM OLD.notificado_a_titulares_en
     OR NOT NEW.datos_personales_afectados THEN
    RETURN NEW;
  END IF;
  SELECT count(*) FILTER (WHERE l.estado = 'CONFIRMADA'),
         count(t.avisado_en),
         count(*) FILTER (WHERE t.avisado_en IS NOT NULL OR t.avisado_a_mano_en IS NOT NULL),
         count(*) FILTER (WHERE l.estado = 'CARGADA')
    INTO en_listas, automaticos, con_aviso, por_confirmar
    FROM cumplimiento.titular_afectado t
    JOIN cumplimiento.lista_afectados_incidente l ON l.id = t.lista_afectados_incidente_id
   WHERE t.incidente_seguridad_id = NEW.id AND NOT t.descartado;
  se_sostiene := con_aviso > 0 AND por_confirmar = 0 AND ((automaticos = en_listas AND en_listas = se_declararon) OR EXISTS (
       SELECT 1 FROM cumplimiento.cierre_aviso_incidente c
        WHERE c.incidente_seguridad_id = NEW.id AND c.estado = 'CONFIRMADO'
          AND (c.declarados, c.afectados, c.sin_avisar) = (se_declararon, en_listas, en_listas - con_aviso)));
  IF NEW.notificado_a_titulares_en IS NOT NULL AND (OLD.notificado_a_titulares_en IS NOT NULL OR NOT se_sostiene) THEN
    RAISE EXCEPTION 'R-SEG-34: el incidente % no se marca notificado: falta avisar, hay una lista sin confirmar, o los números no cierran solos y falta el pedido confirmado por otra persona', NEW.id;
  END IF;
  IF NEW.notificado_a_titulares_en IS NULL AND se_sostiene THEN
    RAISE EXCEPTION 'R-SEG-34: el incidente % ya está notificado y no falta avisar a nadie', NEW.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

-- Quien avisó por otro medio no confirma el cierre que depende de esos avisos.
CREATE OR REPLACE FUNCTION fn_seg_cierre_de_otra_persona() RETURNS trigger AS $$
BEGIN
  IF NEW.estado = 'CONFIRMADO' AND EXISTS (
       SELECT 1 FROM cumplimiento.titular_afectado t
        WHERE t.incidente_seguridad_id = NEW.incidente_seguridad_id AND NOT t.descartado
          AND t.avisado_en IS NULL AND t.avisado_a_mano_por = NEW.resuelto_por) THEN
    RAISE EXCEPTION 'R-SEG-34: quien registró un aviso por otro medio no confirma el cierre';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_cierre_de_otra_persona ON cierre_aviso_incidente;
CREATE TRIGGER tg_cierre_de_otra_persona
  BEFORE UPDATE ON cierre_aviso_incidente
  FOR EACH ROW EXECUTE FUNCTION fn_seg_cierre_de_otra_persona();

-- La cantidad que se dijo al registrar no se pisa: cambia con una estimación, que dice quién y por qué.
CREATE OR REPLACE FUNCTION fn_seg_declarados_no_se_pisan() RETURNS trigger AS $$
BEGIN
  IF NEW.usuarios_afectados IS DISTINCT FROM OLD.usuarios_afectados THEN
    RAISE EXCEPTION 'R-SEG-34: la cantidad de afectados cambia con una estimación, no sobre el incidente';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_declarados_no_se_pisan ON incidente_seguridad;
CREATE TRIGGER tg_declarados_no_se_pisan
  BEFORE UPDATE OF usuarios_afectados ON incidente_seguridad
  FOR EACH ROW EXECUTE FUNCTION fn_seg_declarados_no_se_pisan();

DROP TRIGGER IF EXISTS tg_notificado_con_entregas ON incidente_seguridad;
CREATE TRIGGER tg_notificado_con_entregas
  BEFORE UPDATE OF notificado_a_titulares_en ON incidente_seguridad
  FOR EACH ROW EXECUTE FUNCTION fn_seg_notificado_con_entregas();

-- D1 (Pablo, 2026-12-08) · el alias de un compañero lo lee QUIEN COMPARTE GRUPO con él, y nadie más.
-- Reemplaza el rol de sistema con que `grupos` resolvía el alias para transferir (campania H6.S4.M1 / H3.S6.M1): una
-- política de FILA, no una elevación de privilegio. Va aparte de `pol_participante_titular` y solo para SELECT: las
-- políticas permisivas se combinan con OR, así que lo propio, lo del operador y lo del sistema no cambian, y la
-- escritura sigue siendo solo del titular.
-- La función es SECURITY DEFINER de alcance mínimo: contesta una sola pregunta («¿la sesión es participante ACTIVO de
-- ese grupo?») y no devuelve datos. Sin ella la política consultaría `grupos.participante` desde la propia política
-- de `grupos.participante` y PostgreSQL abortaría por recursión infinita. Como las demás SECURITY DEFINER de este
-- archivo, depende de que su dueño omita la RLS (superusuario o BYPASSRLS): FORCE aplica también al dueño.
CREATE OR REPLACE FUNCTION fn_seg_comparte_grupo(p_grupo_id UUID) RETURNS BOOLEAN AS $$
  SELECT EXISTS (SELECT 1 FROM grupos.participante yo
                  WHERE yo.grupo_id = p_grupo_id
                    AND yo.usuario_id = NULLIF(pg_catalog.current_setting('app.usuario_id', true), '')::uuid
                    AND yo.estado = 'ACTIVO');
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp;

DROP POLICY IF EXISTS pol_participante_companero ON grupos.participante;
CREATE POLICY pol_participante_companero ON grupos.participante
  FOR SELECT TO rol_aplicacion
  USING (estado = 'ACTIVO' AND fn_seg_comparte_grupo(grupo_id));

-- R-UIF-26 · lo que tiene parte no se ve: para esa sesión no existe, ni en un listado, ni en un conteo, ni al decidir. Es una
-- política RESTRICTIVA: se suma a las demás con AND. Los procesos del sistema ven todo.
DROP POLICY IF EXISTS pol_cribado_contraparte_sin_parte ON cumplimiento.cribado_contraparte;
CREATE POLICY pol_cribado_contraparte_sin_parte ON cumplimiento.cribado_contraparte
  AS RESTRICTIVE FOR SELECT TO rol_aplicacion
  USING (usuario_id IS NULL OR aportes.fn_seg_es_sistema()
         OR NOT cumplimiento.fn_uif_con_parte(aportes.fn_seg_usuario_actual(), usuario_id));
DROP POLICY IF EXISTS pol_freno_de_salidas_sin_parte ON cumplimiento.freno_de_salidas;
CREATE POLICY pol_freno_de_salidas_sin_parte ON cumplimiento.freno_de_salidas
  AS RESTRICTIVE FOR SELECT TO rol_aplicacion
  USING (usuario_id IS NULL OR aportes.fn_seg_es_sistema()
         OR NOT cumplimiento.fn_uif_con_parte(aportes.fn_seg_usuario_actual(), usuario_id));
DROP POLICY IF EXISTS pol_persona_por_cribar_sin_parte ON cumplimiento.persona_por_cribar;
CREATE POLICY pol_persona_por_cribar_sin_parte ON cumplimiento.persona_por_cribar
  AS RESTRICTIVE FOR SELECT TO rol_aplicacion
  USING (usuario_id IS NULL OR aportes.fn_seg_es_sistema()
         OR NOT cumplimiento.fn_uif_con_parte(aportes.fn_seg_usuario_actual(), usuario_id));
DROP POLICY IF EXISTS pol_caso_investigacion_lft_sin_parte ON cumplimiento.caso_investigacion_lft;
CREATE POLICY pol_caso_investigacion_lft_sin_parte ON cumplimiento.caso_investigacion_lft
  AS RESTRICTIVE FOR SELECT TO rol_aplicacion
  USING (usuario_id IS NULL OR aportes.fn_seg_es_sistema()
         OR NOT cumplimiento.fn_uif_con_parte(aportes.fn_seg_usuario_actual(), usuario_id));
DROP POLICY IF EXISTS pol_alerta_monitoreo_lft_sin_parte ON cumplimiento.alerta_monitoreo_lft;
CREATE POLICY pol_alerta_monitoreo_lft_sin_parte ON cumplimiento.alerta_monitoreo_lft
  AS RESTRICTIVE FOR SELECT TO rol_aplicacion
  USING (usuario_id IS NULL OR aportes.fn_seg_es_sistema()
         OR NOT cumplimiento.fn_uif_con_parte(aportes.fn_seg_usuario_actual(), usuario_id));

-- R-GRP-21 · la foto de la calificación con que se asignó el turno (ADR-059) la lee SOLO su titular, como el
-- puntaje en su origen (`transparencia.puntaje_reputacion`, FORCE). No tiene usuario_id: el titular se resuelve por
-- su participante. Escribe solo el proceso (sistema o privilegiado); la tabla además es append-only.
ALTER TABLE grupos.calificacion_turno ENABLE ROW LEVEL SECURITY;
ALTER TABLE grupos.calificacion_turno FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_calificacion_turno_titular ON grupos.calificacion_turno
  FOR ALL TO rol_aplicacion
  USING (fn_seg_es_sistema() OR COALESCE(current_setting('app.rol', true), '') = 'AUDITOR'
         OR EXISTS (SELECT 1 FROM grupos.participante p
                     WHERE p.id = calificacion_turno.participante_id AND p.usuario_id = fn_seg_usuario_actual()))
  WITH CHECK (fn_seg_es_sistema());

-- La foto es evidencia del orden de cobro (debido proceso, regla 91.4): la auditoría la lee, solo lectura, también
-- con su propio rol de base. Backoffice y cumplimiento NO (no la necesitan para operar). Como toda lectura del
-- auditor sobre datos personales, se registra en registro_acceso_datos con justificación (R-SEG-02).
CREATE POLICY pol_calificacion_turno_auditor ON grupos.calificacion_turno
  FOR SELECT TO rol_auditor
  USING (true);

-- Las tablas de cumplimiento que NO llevan usuario_id quedan igualmente fuera
-- del alcance de la aplicación: sólo cumplimiento y auditoría las leen.
DO $$
DECLARE
  t TEXT;
  rel REGCLASS;
  nombre TEXT;
BEGIN
  -- `reporte_operacion_sospechosa` y `registro_operacion_relevante` NO van acá:
  -- llevan usuario_id, así que el recorrido de arriba ya les puso política
  -- privilegiada. Repetirlas crearía dos políticas permisivas sobre la misma
  -- tabla, que PostgreSQL combina con OR y sólo sirven para confundir a quien
  -- audite después.
  --
  -- H4.S5.M6 · `lista_restrictiva_externa` va CALIFICADA: se mudó de `auditoria` a
  -- `cumplimiento`, y hasta el contract conviven las dos copias. Sin esquema, el
  -- search_path (auditoria antes que cumplimiento) le ponía la política a la copia
  -- vieja y dejaba la nueva sin RLS. Cada nombre se resuelve UNA vez a regclass:
  -- los que no llevan esquema resuelven igual que antes.
  FOREACH t IN ARRAY ARRAY[
      'regla_monitoreo_lft','matriz_riesgo_lft','cumplimiento.lista_restrictiva_externa',
      'registro_acceso_datos','requerimiento_autoridad'] LOOP
    rel := t::regclass;
    SELECT c.relname INTO nombre FROM pg_class c WHERE c.oid = rel;
    EXECUTE format('ALTER TABLE %s ENABLE ROW LEVEL SECURITY', rel);
    EXECUTE format('ALTER TABLE %s FORCE ROW LEVEL SECURITY', rel);
    -- Igual que el recorrido de arriba: el esquema se reaplica sobre bases que
    -- ya lo tienen, y PostgreSQL no ofrece CREATE POLICY IF NOT EXISTS. Acá la
    -- guarda se escribe a mano porque la política se arma con SQL dinámico:
    -- scripts/idempotencia.py no mira —ni debe mirar— dentro de un literal.
    EXECUTE format('DROP POLICY IF EXISTS pol_%s_reservado ON %s', nombre, rel);
    EXECUTE format(
      'CREATE POLICY pol_%s_reservado ON %s FOR ALL TO rol_aplicacion '
      'USING (fn_seg_rol_privilegiado()) WITH CHECK (fn_seg_rol_privilegiado())',
      nombre, rel);
  END LOOP;
  -- ADR-093 · el detector de operaciones inusuales corre como sistema (consumidor de Kafka) y LEE las reglas activas. Con
  -- sólo la política reservada leía cero reglas: no levantaba ninguna alerta y daba el evento por procesado. Sólo SELECT:
  -- crear o calibrar una regla sigue siendo de cumplimiento.
  DROP POLICY IF EXISTS pol_regla_monitoreo_lft_sistema ON regla_monitoreo_lft;
  CREATE POLICY pol_regla_monitoreo_lft_sistema ON regla_monitoreo_lft
    FOR SELECT TO rol_aplicacion
    USING (fn_seg_es_sistema());
  -- B-34 (EJEC10, 2026-12-02) · la regla 90.2.7 exige rastro de TODA lectura de
  -- datos financieros, también la de la propia persona (su cobro). Con sólo la
  -- política reservada, el rastro de una lectura propia no se podía escribir y la
  -- lectura tenía que fallar. Esta política suma SOLO el INSERT de una fila donde
  -- quien lee y de quien se lee son quien está en sesión: nadie puede fabricar el
  -- rastro de un acceso a datos ajenos, y leer el registro sigue reservado.
  DROP POLICY IF EXISTS pol_registro_acceso_datos_propio ON registro_acceso_datos;
  CREATE POLICY pol_registro_acceso_datos_propio ON registro_acceso_datos
    FOR INSERT TO rol_aplicacion
    WITH CHECK (usuario_consultor_id = fn_seg_usuario_actual()
            AND usuario_afectado_id = fn_seg_usuario_actual());
  -- D9 (H7.S5.M2 filas 1, 2, 16-18, dec8 lote2; supuesto a confirmar con Pablo) · una lectura que el SERVIDOR hace para
  -- una peticion de participante u organizador (contacto en el grupo, busqueda por telefono, restriccion de un tercero,
  -- solicitudes del grupo) lee datos de OTRA persona con el contexto de `sistema` (Datos.comoSistema), y su rastro no
  -- cabe en la politica de arriba (consultor y afectado distintos, sesion no privilegiada). El contexto de sistema lo
  -- fija solo el codigo del servicio, jamas una peticion; esta politica es solo INSERT: leer el registro, y editarlo o
  -- borrarlo, siguen reservados (la tabla ademas es append-only por permisos de rol).
  DROP POLICY IF EXISTS pol_registro_acceso_datos_sistema ON registro_acceso_datos;
  CREATE POLICY pol_registro_acceso_datos_sistema ON registro_acceso_datos
    FOR INSERT TO rol_aplicacion
    WITH CHECK (fn_seg_es_sistema());
END $$;

-- R-SEG-04 · cuatro ojos donde importa
ALTER TABLE entrega_fondo
  ADD CONSTRAINT ck_entrega_segregacion CHECK (
      autorizada_por IS NULL OR ejecutada_por IS NULL
   OR autorizada_por <> ejecutada_por
  );
ALTER TABLE reverso_transaccion
  ADD CONSTRAINT ck_reverso_segregacion CHECK (autorizada_por IS NOT NULL);
ALTER TABLE reporte_regulatorio
  ADD CONSTRAINT ck_reporte_segregacion CHECK (
      estado <> 'ENVIADO'
   OR (aprobado_por IS NOT NULL AND aprobado_por <> generado_por)
  );

-- F2.L4.M01 (ADR-055/P-09, D5): el retiro ya no tiene doble aprobacion humana. Se retiran la columna
-- `orden_retiro.requiere_doble_aprobacion` y `ck_retiro_doble_aprobacion` (el CONTRACT esta en
-- `sql/15_infra/contract_f2l4m01_doble_aprobacion.sql`, encendido por CONTRAER_F2L4M01 en scripts/modelo.py).
-- Un retiro que pasa los controles automaticos nace AUTORIZADA; el estado EN_REVISION sale del CHECK de estado.

-- R-SEG-09 · el refresco se rota, y reusarlo revoca la familia entera
--
-- Un token de refresco consumido que vuelve a presentarse es la firma de un
-- robo: el legítimo y el ladrón tienen el mismo token y uno lo usó después del
-- otro. No se sabe cuál es cuál, así que no alcanza con rechazar el segundo
-- intento: hay que invalidar la familia completa y cortar las sesiones que
-- colgaban de ella. Sin esto, la rotación es decorativa.
--
-- El disparador no lanza excepción a propósito: si lo hiciera, la propia
-- revocación se iría en el ROLLBACK. Marca el token como INVALIDADO y propaga;
-- la aplicación ve que no obtuvo un token vivo y responde 401.
ALTER TABLE token_verificacion
  ADD CONSTRAINT ck_token_refresco_familia CHECK (
      tipo_token <> 'REFRESCO' OR familia_id IS NOT NULL);

CREATE UNIQUE INDEX uq_token_refresco_vivo
  ON token_verificacion (familia_id)
  WHERE (tipo_token = 'REFRESCO' AND estado = 'EMITIDO');

CREATE OR REPLACE FUNCTION fn_seg_detectar_reuso_refresco() RETURNS trigger AS $$
BEGIN
  IF NEW.tipo_token <> 'REFRESCO' OR NEW.estado <> 'CONSUMIDO' THEN
    RETURN NEW;
  END IF;
  IF OLD.estado = 'EMITIDO' THEN
    RETURN NEW;                      -- rotación normal
  END IF;

  NEW.estado := 'INVALIDADO';
  NEW.invalidado_en := now();
  NEW.motivo_invalidacion := 'R-SEG-09: reuso de token de refresco';

  UPDATE token_verificacion
     SET estado = 'INVALIDADO', invalidado_en = now(),
         motivo_invalidacion = 'R-SEG-09: reuso en la familia'
   WHERE familia_id = NEW.familia_id AND id <> NEW.id AND estado = 'EMITIDO';

  UPDATE sesion
     SET revocada_en = now(),
         motivo_revocacion = 'R-SEG-09: reuso de token de refresco'
   WHERE refresco_familia_id = NEW.familia_id AND revocada_en IS NULL;

  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_token_reuso_refresco
  BEFORE UPDATE OF estado ON token_verificacion
  FOR EACH ROW EXECUTE FUNCTION fn_seg_detectar_reuso_refresco();

-- R-SEG-05 · plazo de reporte guardado
ALTER TABLE incidente_seguridad
  ADD CONSTRAINT ck_incidente_plazo CHECK (plazo_reporte > detectado_en),
  ADD CONSTRAINT ck_incidente_notificacion CHECK (
      NOT datos_personales_afectados
   OR estado <> 'CERRADO'
   OR notificado_a_titulares_en IS NOT NULL
  );

-- R-SEG-06 · no anonimizar antes de tiempo
-- SECURITY DEFINER: la retención vive en `cumplimiento.expediente_cliente` y quien dispara el trigger es `svc_auditoria`, que no lee
-- esa tabla por diseño (invariante 11). Sin esto toda supresión de datos fallaba con 42501 (ADR-093). Solo contesta si la
-- retención legal sigue vigente: no devuelve la fila.
CREATE OR REPLACE FUNCTION fn_seg_validar_anonimizacion() RETURNS trigger AS $$
DECLARE v_retencion DATE;
BEGIN
  SELECT max(retencion_hasta) INTO v_retencion
    FROM cumplimiento.expediente_cliente WHERE usuario_id = NEW.usuario_id;
  -- Decia 'BORRADO_FISICO', un valor que la tabla no admite: la regla no frenaba nada. Si 'BORRADO_PARCIAL' tambien debe
  -- frenarse es decision de cumplimiento (pendiente): borra solo lo que el catalogo de retencion ya libero.
  IF NEW.estrategia = 'BORRADO_TOTAL' AND v_retencion > current_date THEN
    RAISE EXCEPTION 'R-SEG-06: retención legal vigente hasta %; use seudonimización', v_retencion;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_anonimizacion_retencion
  BEFORE INSERT OR UPDATE ON proceso_anonimizacion
  FOR EACH ROW EXECUTE FUNCTION fn_seg_validar_anonimizacion();
-- R-SEG-23 · un derecho sobre datos personales: nadie atiende lo suyo, borrar lo confirma otra persona, uno abierto por derecho,
-- y un borrado se da por cumplido solo con la constancia de que se ejecutó. Cerrada, la solicitud no cambia.
ALTER TABLE solicitud_datos_personales DROP CONSTRAINT IF EXISTS ck_soldatos_firmas;
ALTER TABLE solicitud_datos_personales
  ADD CONSTRAINT ck_soldatos_firmas CHECK (
      atendida_por IS DISTINCT FROM usuario_id AND borrado_propuesto_por IS DISTINCT FROM usuario_id
      AND borrado_confirmado_por IS DISTINCT FROM usuario_id
      AND (borrado_confirmado_por IS NULL OR borrado_confirmado_por <> borrado_propuesto_por)
      AND (borrado_propuesto_por IS NULL) = (borrado_propuesto_en IS NULL)
      AND (borrado_propuesto_por IS NULL) = (borrado_motivo IS NULL)
      AND (borrado_confirmado_por IS NULL) = (borrado_confirmado_en IS NULL)
      AND (borrado_confirmado_por IS NULL OR borrado_propuesto_por IS NOT NULL)
      AND (borrado_propuesto_por IS NULL OR (tipo = 'CANCELACION' AND ultima_actividad IS NOT NULL))
  );
CREATE UNIQUE INDEX IF NOT EXISTS uq_soldatos_abierta
  ON solicitud_datos_personales (usuario_id, tipo) WHERE estado IN ('RECIBIDA', 'EN_PROCESO');

CREATE OR REPLACE FUNCTION fn_seg_solicitud_de_datos() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'R-SEG-23: una solicitud no se borra';
  END IF;
  IF TG_OP = 'UPDATE' THEN
    IF OLD.estado IN ('ATENDIDA', 'PARCIAL', 'RECHAZADA') THEN
      RAISE EXCEPTION 'R-SEG-23: una solicitud cerrada no cambia';
    END IF;
    IF (NEW.usuario_id, NEW.tipo, NEW.descripcion, NEW.clave_idempotencia, NEW.recibida_en, NEW.fecha_limite_legal)
       IS DISTINCT FROM
       (OLD.usuario_id, OLD.tipo, OLD.descripcion, OLD.clave_idempotencia, OLD.recibida_en, OLD.fecha_limite_legal) THEN
      RAISE EXCEPTION 'R-SEG-23: lo que se pidió, quién, cuándo y su plazo no cambian';
    END IF;
    IF OLD.borrado_confirmado_por IS NOT NULL
       AND (NEW.borrado_propuesto_por, NEW.borrado_propuesto_en, NEW.borrado_motivo, NEW.ultima_actividad,
            NEW.borrado_confirmado_por, NEW.borrado_confirmado_en)
           IS DISTINCT FROM
           (OLD.borrado_propuesto_por, OLD.borrado_propuesto_en, OLD.borrado_motivo, OLD.ultima_actividad,
            OLD.borrado_confirmado_por, OLD.borrado_confirmado_en) THEN
      RAISE EXCEPTION 'R-SEG-23: un borrado confirmado por dos personas no se quita ni se cambia';
    END IF;
    IF NEW.respuesta_fija IS NULL
       AND (NEW.estado = 'RECHAZADA' OR (NEW.estado IN ('ATENDIDA', 'PARCIAL') AND NEW.tipo <> 'CANCELACION')) THEN
      RAISE EXCEPTION 'R-SEG-23: a la persona se le contesta con un texto fijo';
    END IF;
  END IF;
  IF NEW.tipo = 'CANCELACION' AND NEW.estado IN ('ATENDIDA', 'PARCIAL') AND NOT EXISTS (
       SELECT 1 FROM auditoria.proceso_anonimizacion p
        WHERE p.solicitud_id = NEW.id AND p.estado = 'EJECUTADO' AND p.ejecutado_en IS NOT NULL) THEN
    RAISE EXCEPTION 'R-SEG-23: un borrado se da por cumplido con la constancia de su ejecución';
  END IF;
  IF NEW.estado = 'RECHAZADA' AND NEW.borrado_confirmado_por IS NOT NULL THEN
    RAISE EXCEPTION 'R-SEG-23: un borrado confirmado por dos personas no se rechaza';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

DROP TRIGGER IF EXISTS tg_solicitud_de_datos ON solicitud_datos_personales;
CREATE TRIGGER tg_solicitud_de_datos
  BEFORE INSERT OR UPDATE OR DELETE ON solicitud_datos_personales
  FOR EACH ROW EXECUTE FUNCTION fn_seg_solicitud_de_datos();

-- R-SEG-07 · nadie se amplía sus propios permisos
ALTER TABLE asignacion_rol
  ADD CONSTRAINT ck_asignacion_no_autoasignada CHECK (usuario_id <> otorgada_por),
  ADD CONSTRAINT ck_asignacion_ambito_completo CHECK (
        (ambito = 'GRUPO' AND ambito_id IS NOT NULL)
     OR (ambito <> 'GRUPO' AND ambito_id IS NULL)),
  ADD CONSTRAINT ck_asignacion_revocacion_motivada CHECK (
        revocada_en IS NULL OR motivo_revocacion IS NOT NULL);
-- GU-16 · cuatro ojos en el cambio de un rol de riesgo alto: quien propone no resuelve; resolver deja fecha y motivo
ALTER TABLE solicitud_cambio_rol
  ADD CONSTRAINT ck_solicitud_cambio_rol_cuatro_ojos CHECK (resuelta_por IS NULL OR resuelta_por <> propuesta_por),
  ADD CONSTRAINT ck_solicitud_cambio_rol_resolucion CHECK (
        (estado = 'PENDIENTE' AND resuelta_por IS NULL AND resuelta_en IS NULL)
     OR (estado IN ('APROBADA', 'RECHAZADA') AND resuelta_por IS NOT NULL AND resuelta_en IS NOT NULL AND motivo_resolucion IS NOT NULL)
     OR (estado = 'VENCIDA' AND resuelta_por IS NULL AND resuelta_en IS NOT NULL)),
  ADD CONSTRAINT ck_solicitud_cambio_rol_rol_requerido CHECK (tipo = 'CREAR' OR rol_id IS NOT NULL);
-- ADR-095 · un solo pedido en espera por persona y rol: dos iguales a la vez no quedan los dos
CREATE UNIQUE INDEX IF NOT EXISTS uq_solicitud_asignacion_pendiente
  ON solicitud_cambio_rol (rol_id, (propuesta ->> 'usuarioId'))
  WHERE (tipo = 'ASIGNAR' AND estado = 'PENDIENTE');
-- ADR-095 (H1.S2.M4) · la excepcion temporal de segregacion: la aprueba alguien que no la pidio ni la recibe y dura como
-- mucho 24 horas (valor provisorio, D-4). Solo nace pendiente, se resuelve una vez y lo pedido no cambia.
ALTER TABLE excepcion_segregacion
  ADD CONSTRAINT ck_excepcion_segregacion_personas CHECK (
        usuario_id <> pedida_por AND (resuelta_por IS NULL OR (resuelta_por <> pedida_por AND resuelta_por <> usuario_id))),
  ADD CONSTRAINT ck_excepcion_segregacion_plazo CHECK (vence_en > pedida_en AND vence_en <= pedida_en + interval '24 hours'),
  ADD CONSTRAINT ck_excepcion_segregacion_resolucion CHECK (
        (estado = 'PENDIENTE' AND resuelta_por IS NULL AND resuelta_en IS NULL)
     OR (estado IN ('APROBADA', 'RECHAZADA') AND resuelta_por IS NOT NULL AND resuelta_en IS NOT NULL AND motivo_resolucion IS NOT NULL)
     OR (estado = 'VENCIDA' AND resuelta_por IS NULL AND resuelta_en IS NOT NULL));
CREATE UNIQUE INDEX IF NOT EXISTS uq_excepcion_segregacion_pendiente
  ON excepcion_segregacion (usuario_id, rol_id) WHERE (estado = 'PENDIENTE');
CREATE OR REPLACE FUNCTION identidad.fn_seg_excepcion_solo_se_resuelve() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    IF NEW.estado <> 'PENDIENTE' THEN
      RAISE EXCEPTION 'R-SEG-21: una excepcion nace pendiente' USING ERRCODE = 'check_violation';
    END IF;
  ELSIF OLD.estado <> 'PENDIENTE'
     OR (NEW.usuario_id, NEW.rol_id, NEW.motivo, NEW.pedida_por, NEW.pedida_en, NEW.vence_en)
        IS DISTINCT FROM (OLD.usuario_id, OLD.rol_id, OLD.motivo, OLD.pedida_por, OLD.pedida_en, OLD.vence_en) THEN
    RAISE EXCEPTION 'R-SEG-21: una excepcion se resuelve una sola vez y lo pedido no cambia' USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;
DROP TRIGGER IF EXISTS tg_excepcion_segregacion_resolucion ON excepcion_segregacion;
CREATE TRIGGER tg_excepcion_segregacion_resolucion
  BEFORE INSERT OR UPDATE ON excepcion_segregacion
  FOR EACH ROW EXECUTE FUNCTION identidad.fn_seg_excepcion_solo_se_resuelve();

-- R-SEG-32 · una tarea quitada a los administradores por decision del duenio no vuelve sola
-- La siembra repone sus concesiones en cada corrida: se ignoran. Cualquier otro que lo intente recibe el rechazo.
CREATE OR REPLACE FUNCTION identidad.fn_seg_tarea_decidida() RETURNS trigger AS $$
DECLARE
  v_rol TEXT;
  v_permiso TEXT;
BEGIN
  SELECT codigo INTO v_rol FROM identidad.rol WHERE id = NEW.rol_id;
  SELECT codigo INTO v_permiso FROM identidad.permiso WHERE id = NEW.permiso_id;
  IF v_rol IN ('SUPER_ADMIN', 'ADMIN_PLATAFORMA')
     AND v_permiso IN ('SEGURIDAD_ACCESO_RESTABLECER', 'SEGURIDAD_FACTOR_REINSCRIBIR', 'FONDO_ADMINISTRAR', 'INVERSION_OPERAR',
                       'INVERSIONES_PROCESAR', 'OBLIGACIONES_GENERAR', 'PROVEEDOR_PAGO_REGISTRAR', 'PAGO_SIMULAR')
     AND EXISTS (SELECT 1 FROM identidad.decision_de_acceso WHERE codigo = 'D-1') THEN
    IF current_setting('aportaya.semilla', true) = 'si' THEN
      RETURN NULL;
    END IF;
    RAISE EXCEPTION 'R-SEG-32: el administrador general no vuelve a recibir esa tarea' USING ERRCODE = 'check_violation';
  END IF;
  -- D-2: el tarifario lo propone Finanzas y lo decide Contabilidad; Comercial solo consulta.
  IF ((v_rol IN ('SUPER_ADMIN', 'ADMIN_PLATAFORMA')
       AND v_permiso IN ('TARIFARIO_PUBLICAR', 'TARIFARIO_PROPONER', 'TARIFARIO_ADMINISTRAR', 'TARIFARIO_PARAMETRO_DECIDIR'))
      OR (v_rol = 'COMERCIAL' AND v_permiso IN ('TARIFARIO_ADMINISTRAR', 'TARIFARIO_PARAMETRO_DECIDIR')))
     AND EXISTS (SELECT 1 FROM identidad.decision_de_acceso WHERE codigo = 'D-2') THEN
    IF current_setting('aportaya.semilla', true) = 'si' THEN
      RETURN NULL;
    END IF;
    RAISE EXCEPTION 'R-SEG-32: ese cargo no vuelve a recibir esa tarea del tarifario' USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;
DROP TRIGGER IF EXISTS tg_rol_permiso_decidido ON rol_permiso;
CREATE TRIGGER tg_rol_permiso_decidido
  BEFORE INSERT OR UPDATE ON rol_permiso
  FOR EACH ROW EXECUTE FUNCTION identidad.fn_seg_tarea_decidida();

-- R-SEG-33 · con D-1 aplicada, ni Seguridad ni quienes dan accesos bajan de dos personas activas sin nombrar antes a otra
CREATE OR REPLACE FUNCTION identidad.fn_seg_personas_de_seguridad(p_sin_asignacion UUID, p_sin_usuario UUID)
RETURNS INTEGER AS $$
  SELECT count(DISTINCT a.usuario_id)::int
    FROM identidad.asignacion_rol a
    JOIN identidad.rol r ON r.id = a.rol_id
    JOIN identidad.usuario u ON u.id = a.usuario_id
   WHERE r.codigo = 'RESPONSABLE_SEGURIDAD' AND a.revocada_en IS NULL AND a.vigente_hasta IS NULL
     AND u.estado = 'ACTIVO'
     AND a.id IS DISTINCT FROM p_sin_asignacion AND u.id IS DISTINCT FROM p_sin_usuario
$$ LANGUAGE sql STABLE SET search_path = pg_catalog, pg_temp;

-- Los cargos que dan accesos van por codigo, como el de Seguridad: otro servicio que cambie usuario.estado no lee rol_permiso.
CREATE OR REPLACE FUNCTION identidad.fn_seg_personas_que_dan_accesos(p_sin_asignacion UUID, p_sin_usuario UUID)
RETURNS INTEGER AS $$
  SELECT count(DISTINCT a.usuario_id)::int
    FROM identidad.asignacion_rol a
    JOIN identidad.rol r ON r.id = a.rol_id
    JOIN identidad.usuario u ON u.id = a.usuario_id
   WHERE r.codigo IN ('SUPER_ADMIN', 'ADMIN_PLATAFORMA', 'INTERNAL_IDENTITY_ADMIN')
     AND a.revocada_en IS NULL AND a.vigente_hasta IS NULL AND u.estado = 'ACTIVO'
     AND a.id IS DISTINCT FROM p_sin_asignacion AND u.id IS DISTINCT FROM p_sin_usuario
$$ LANGUAGE sql STABLE SET search_path = pg_catalog, pg_temp;

CREATE OR REPLACE FUNCTION identidad.fn_seg_seguridad_con_relevo() RETURNS trigger AS $$
DECLARE
  v_antes INTEGER;
  v_despues INTEGER;
  v_dan_antes INTEGER;
  v_dan_despues INTEGER;
BEGIN
  IF NOT EXISTS (SELECT 1 FROM identidad.decision_de_acceso WHERE codigo = 'D-1') THEN
    RETURN COALESCE(NEW, OLD);
  END IF;
  PERFORM pg_advisory_xact_lock(hashtextextended('seguridad-con-relevo', 0));
  v_antes := identidad.fn_seg_personas_de_seguridad(NULL, NULL);
  v_dan_antes := identidad.fn_seg_personas_que_dan_accesos(NULL, NULL);
  IF TG_TABLE_NAME = 'usuario' THEN
    -- Contener una cuenta comprometida no espera un relevo: ese estado pasa y lo avisa la alarma.
    IF NEW.estado IN ('ACTIVO', 'BLOQUEADO_SEGURIDAD') OR OLD.estado <> 'ACTIVO' THEN
      RETURN NEW;
    END IF;
    v_despues := identidad.fn_seg_personas_de_seguridad(NULL, OLD.id);
    v_dan_despues := identidad.fn_seg_personas_que_dan_accesos(NULL, OLD.id);
  ELSE
    IF TG_OP = 'UPDATE' AND NEW.revocada_en IS NULL AND NEW.vigente_hasta IS NULL
       AND (NEW.usuario_id, NEW.rol_id) IS NOT DISTINCT FROM (OLD.usuario_id, OLD.rol_id) THEN
      RETURN NEW;
    END IF;
    v_despues := identidad.fn_seg_personas_de_seguridad(OLD.id, NULL);
    v_dan_despues := identidad.fn_seg_personas_que_dan_accesos(OLD.id, NULL);
  END IF;
  IF v_despues < v_antes AND v_despues < 2 THEN
    RAISE EXCEPTION 'R-SEG-33: Seguridad quedaria con menos de dos personas: antes nombra a otra' USING ERRCODE = 'check_violation';
  END IF;
  IF v_dan_despues < v_dan_antes AND v_dan_despues < 2 THEN
    RAISE EXCEPTION 'R-SEG-33: quedarian menos de dos personas que dan accesos: antes nombra a otra' USING ERRCODE = 'check_violation';
  END IF;
  RETURN COALESCE(NEW, OLD);
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;
DROP TRIGGER IF EXISTS tg_asignacion_rol_seguridad_con_relevo ON asignacion_rol;
CREATE TRIGGER tg_asignacion_rol_seguridad_con_relevo
  BEFORE UPDATE OR DELETE ON asignacion_rol
  FOR EACH ROW EXECUTE FUNCTION identidad.fn_seg_seguridad_con_relevo();
DROP TRIGGER IF EXISTS tg_usuario_seguridad_con_relevo ON usuario;
CREATE TRIGGER tg_usuario_seguridad_con_relevo
  BEFORE UPDATE OF estado ON usuario
  FOR EACH ROW EXECUTE FUNCTION identidad.fn_seg_seguridad_con_relevo();

-- GU-18 · una cuenta de servicio revocada dice quién, cuándo y por qué
ALTER TABLE cuenta_servicio
  ADD CONSTRAINT ck_cuenta_servicio_revocacion CHECK (
        (estado = 'ACTIVA' AND revocada_en IS NULL AND revocada_por IS NULL AND motivo_revocacion IS NULL)
     OR (estado = 'REVOCADA' AND revocada_en IS NOT NULL AND revocada_por IS NOT NULL AND motivo_revocacion IS NOT NULL));

-- R-SEG-08 · una sola asignación viva por usuario, rol y ámbito
CREATE UNIQUE INDEX uq_asignacion_vigente
  ON asignacion_rol (usuario_id, rol_id, ambito, COALESCE(ambito_id, '00000000-0000-0000-0000-000000000000'::uuid))
  WHERE (revocada_en IS NULL);

CREATE INDEX ix_asignacion_por_vencer
  ON asignacion_rol (vigente_hasta)
  WHERE (revocada_en IS NULL AND vigente_hasta IS NOT NULL);

-- R-SEG-10 · el operador entra con dos factores, siempre, y el segundo no es un mensaje
--
-- CU-04 exime del segundo factor al dispositivo ya confiable. Para el participante
-- es una comodidad razonable: lo que arriesga es lo suyo. Para quien tiene un rol de
-- ámbito GLOBAL —cumplimiento, tesorería, contabilidad, soporte, administración— esa
-- exención convierte el robo del equipo en el robo del rol, y el rol da acceso a la
-- plata y a los datos de terceros. Por eso acá no hay dispositivo de confianza que
-- valga: sin factor confirmado, no hay sesión ([[ADR-038 Acceso administrativo · segundo factor y recuperación asistida]]).
--
-- El criterio es el ámbito del ROL, no el de la asignación: una asignación mal
-- cargada no puede convertir a un participante en operador ni al revés.
--
-- Y el factor tiene que ser TOTP. SMS y WhatsApp son canales apagados
-- ([[ADR-035 Canales por defecto]]) y el intercambio de SIM es el ataque barato
-- contra una cuenta privilegiada; `RESPALDO` acompaña al TOTP, no lo reemplaza.
-- La condición «es operador» va copiada en los tres disparadores en vez de
-- factorizada en una función. No es descuido: una función auxiliar se crea en el
-- primer esquema del `search_path` de quien aplica el archivo, y el disparador la
-- resolvería en tiempo de ejecución contra el `search_path` del servicio que
-- escribe —que no tiene por qué incluir ese esquema—. Una restricción que depende
-- de la configuración de la conexión no es una restricción.
CREATE OR REPLACE FUNCTION fn_seg_sesion_operador_exige_mfa() RETURNS trigger AS $$
BEGIN
  IF NOT EXISTS (
        SELECT 1
          FROM asignacion_rol ar
          JOIN rol r ON r.id = ar.rol_id
         WHERE ar.usuario_id = NEW.usuario_id
           AND ar.revocada_en IS NULL
           AND (ar.vigente_hasta IS NULL OR ar.vigente_hasta > now())
           AND r.ambito = 'GLOBAL') THEN
    RETURN NEW;
  END IF;
  -- D39 (supuesto a confirmar con Pablo): SOLO en TEST el operador puede abrir sesión con el código de su correo
  -- verificado. La excepción exige las DOS cosas: que la transacción la declare (`set_config(..., true)`, que solo
  -- hace CU04Autenticar con el interruptor IDENTIDAD_FACTOR_CORREO_OPERADOR encendido y perfil de prueba) y que el
  -- correo tenga un token VERIFICACION_CORREO consumido. Sin la declaración —producción— rige el TOTP de siempre.
  IF NOT EXISTS (
        SELECT 1 FROM factor_mfa f
         WHERE f.usuario_id = NEW.usuario_id
           AND f.tipo = 'TOTP'
           AND f.activo
           AND f.confirmado_en IS NOT NULL)
     AND NOT (
        COALESCE(current_setting('aportaya.factor_correo_operador', true), '') = 'si'
        AND EXISTS (
              SELECT 1 FROM token_verificacion t
               WHERE t.usuario_id = NEW.usuario_id
                 AND t.proposito = 'VERIFICACION_CORREO'
                 AND t.estado = 'CONSUMIDO')) THEN
    RAISE EXCEPTION
      'R-SEG-10: el usuario % tiene rol operativo y no tiene segundo factor TOTP confirmado; no se abre sesión',
      NEW.usuario_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_sesion_operador_mfa
  BEFORE INSERT ON sesion
  FOR EACH ROW EXECUTE FUNCTION fn_seg_sesion_operador_exige_mfa();

CREATE OR REPLACE FUNCTION fn_seg_factor_operador_valido() RETURNS trigger AS $$
BEGIN
  IF NEW.tipo IN ('SMS', 'WHATSAPP') AND EXISTS (
        SELECT 1
          FROM asignacion_rol ar
          JOIN rol r ON r.id = ar.rol_id
         WHERE ar.usuario_id = NEW.usuario_id
           AND ar.revocada_en IS NULL
           AND (ar.vigente_hasta IS NULL OR ar.vigente_hasta > now())
           AND r.ambito = 'GLOBAL') THEN
    RAISE EXCEPTION
      'R-SEG-10: % no es un segundo factor admisible para un usuario con rol operativo; use TOTP',
      NEW.tipo;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_factor_operador_valido
  BEFORE INSERT OR UPDATE ON factor_mfa
  FOR EACH ROW EXECUTE FUNCTION fn_seg_factor_operador_valido();

-- R-SEG-11 · cambiar la clave de un operador no deja nada vivo detrás
--
-- CU-09 conserva la sesión que hizo el cambio, y para el titular de una billetera
-- eso está bien: acaba de probar que es él. Para un operador no alcanza, porque el
-- caso que importa es el contrario —el atacante cambió la clave— y ahí la sesión
-- conservada es la del atacante. Se cae todo: sesiones, confianza de los
-- dispositivos y refrescos emitidos. Volver a entrar cuesta un TOTP; no volver a
-- entrar le cuesta a la plataforma la base de clientes.
CREATE OR REPLACE FUNCTION fn_seg_credencial_operador_corta_sesiones() RETURNS trigger AS $$
BEGIN
  IF NEW.hash_contrasena = OLD.hash_contrasena THEN
    RETURN NEW;
  END IF;
  IF NOT EXISTS (
        SELECT 1
          FROM asignacion_rol ar
          JOIN rol r ON r.id = ar.rol_id
         WHERE ar.usuario_id = NEW.usuario_id
           AND ar.revocada_en IS NULL
           AND (ar.vigente_hasta IS NULL OR ar.vigente_hasta > now())
           AND r.ambito = 'GLOBAL') THEN
    RETURN NEW;
  END IF;

  UPDATE sesion
     SET revocada_en = now(),
         motivo_revocacion = 'R-SEG-11: credencial de operador cambiada'
   WHERE usuario_id = NEW.usuario_id AND revocada_en IS NULL;

  UPDATE dispositivo
     SET es_confiable = false
   WHERE usuario_id = NEW.usuario_id AND es_confiable;

  UPDATE token_verificacion
     SET estado = 'INVALIDADO', invalidado_en = now(),
         motivo_invalidacion = 'R-SEG-11: credencial de operador cambiada'
   WHERE usuario_id = NEW.usuario_id
     AND tipo_token = 'REFRESCO' AND estado = 'EMITIDO';

  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_credencial_operador_corta_sesiones
  AFTER UPDATE OF hash_contrasena ON credencial_acceso
  FOR EACH ROW EXECUTE FUNCTION fn_seg_credencial_operador_corta_sesiones();

-- R-SEG-12 · lo irreversible se confirma con el segundo factor
--
-- `permiso.requiere_mfa` existía y nadie garantizaba que estuviera puesto donde
-- corresponde: aprobar una campaña publicitaria —que compromete gasto y publica
-- contenido— estaba marcado en `false`. La regla no exige factor para todo lo que
-- escribe: exigirlo en cada acción del día produce fatiga y la fatiga produce el
-- clic automático. Lo exige donde la decisión no se deshace o donde se leen datos
-- de un tercero.
ALTER TABLE permiso
  ADD CONSTRAINT ck_permiso_decision_exige_mfa CHECK (
      requiere_mfa
   OR accion NOT IN ('AUTORIZAR', 'APROBAR', 'EJECUTAR', 'REVERSAR',
                     'PUBLICAR', 'ENVIAR', 'CERRAR', 'LEER_TERCEROS')
  );

-- R-SEG-13 · tres personas distintas, y ninguna es el afectado
--
-- Quien propone una suspensión no la decide, y quien la decide no resuelve la
-- apelación (CU-134, D-5). Que lo verifique la base y no solo la aplicación es lo que
-- hace creíble el expediente: un operador con los tres permisos no puede saltarse a
-- los otros dos, ni actuar sobre su propia cuenta de participante.
ALTER TABLE expediente_medida_cuenta
  ADD CONSTRAINT ck_expediente_medida_no_autopropuesta CHECK (propuesta_por <> usuario_id),
  ADD CONSTRAINT ck_expediente_medida_decide_otro CHECK (
        decidida_por IS NULL
     OR (decidida_por <> propuesta_por AND decidida_por <> usuario_id));

CREATE OR REPLACE FUNCTION fn_seg_apelacion_medida_resuelve_tercero() RETURNS trigger AS $$
DECLARE v_exp expediente_medida_cuenta%ROWTYPE;
BEGIN
  IF NEW.resuelta_por IS NULL THEN RETURN NEW; END IF;
  SELECT * INTO v_exp FROM expediente_medida_cuenta WHERE id = NEW.expediente_medida_cuenta_id;
  IF NEW.resuelta_por IN (v_exp.usuario_id, v_exp.propuesta_por)
     OR NEW.resuelta_por IS NOT DISTINCT FROM v_exp.decidida_por THEN
    RAISE EXCEPTION 'R-SEG-13: la apelacion la resuelve quien no propuso ni decidio la medida';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_apelacion_medida_resuelve_tercero
  BEFORE INSERT OR UPDATE OF resuelta_por ON apelacion_medida_cuenta
  FOR EACH ROW EXECUTE FUNCTION fn_seg_apelacion_medida_resuelve_tercero();

-- R-SEG-14 · un expediente abierto por cuenta y causal
CREATE UNIQUE INDEX uq_expediente_medida_abierto
  ON expediente_medida_cuenta (usuario_id, causal)
  WHERE (cerrada_en IS NULL);

-- R-SEG-15 · firme solo con decisión confirmada, y ninguna decisión sin fundamento
ALTER TABLE expediente_medida_cuenta
  ADD CONSTRAINT ck_expediente_medida_decision_fundada CHECK (
        decidida_en IS NULL
     OR (decidida_por IS NOT NULL AND resultado_decision IS NOT NULL
         AND fundamento_decision IS NOT NULL AND length(btrim(fundamento_decision)) >= 50)),
  ADD CONSTRAINT ck_expediente_medida_firme_confirmada CHECK (
        firme_en IS NULL OR resultado_decision = 'CONFIRMADA');

-- R-SEG-35 · lo que se le dice a la persona lo revisa otra, y una vez revisado no cambia
--
-- El texto se escribe solo si el caso no tiene relación con Cumplimiento. Después de revisado, una aclaración es otra fila.
ALTER TABLE texto_de_medida_cuenta
  ADD CONSTRAINT ck_texto_de_medida_solo_si_se_puede CHECK (
        (relacion_con_cumplimiento = 'NINGUNA' AND texto IS NOT NULL AND length(btrim(texto)) >= 50)
     OR (relacion_con_cumplimiento <> 'NINGUNA' AND texto IS NULL)),
  ADD CONSTRAINT ck_texto_de_medida_lo_revisa_otro CHECK (
        (revision IS NULL AND revisado_por IS NULL AND revisado_en IS NULL)
     OR (revision IS NOT NULL AND revisado_por IS NOT NULL AND revisado_en IS NOT NULL
         AND (tipo = 'RAZONES' OR revisado_por <> escrito_por)));

CREATE OR REPLACE FUNCTION fn_seg_texto_de_medida_no_se_edita() RETURNS trigger AS $$
BEGIN
  IF OLD.revision IS NOT NULL
     OR (NEW.id, NEW.expediente_medida_cuenta_id, NEW.tipo, NEW.relacion_con_cumplimiento, NEW.escrito_por, NEW.escrito_en)
        IS DISTINCT FROM
        (OLD.id, OLD.expediente_medida_cuenta_id, OLD.tipo, OLD.relacion_con_cumplimiento, OLD.escrito_por, OLD.escrito_en)
     OR NEW.texto IS DISTINCT FROM OLD.texto THEN
    RAISE EXCEPTION 'R-SEG-35: un texto para la persona no se edita; se agrega una aclaracion';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_texto_de_medida_no_se_edita
  BEFORE UPDATE ON texto_de_medida_cuenta
  FOR EACH ROW EXECUTE FUNCTION fn_seg_texto_de_medida_no_se_edita();

-- R-SEG-37 · la constancia de una revision de accesos la firma quien la hace: no se escribe a nombre de otra persona.
CREATE OR REPLACE FUNCTION fn_seg_revision_la_firma_quien_la_hace() RETURNS trigger AS $$
BEGIN
  IF fn_seg_usuario_actual() IS NOT NULL AND NEW.revisada_por <> fn_seg_usuario_actual() THEN
    RAISE EXCEPTION 'R-SEG-37: la revision de accesos la firma quien la hace';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_revision_de_acceso_firma ON revision_de_acceso;
CREATE TRIGGER tg_revision_de_acceso_firma
  BEFORE INSERT ON revision_de_acceso
  FOR EACH ROW EXECUTE FUNCTION fn_seg_revision_la_firma_quien_la_hace();

-- R-SEG-38 · cargar la ficha de una cuenta interna es de dos personas y nunca sobre uno mismo. La pide quien tiene la sesion, la
-- resuelve otra, y lo resuelto no cambia.
CREATE UNIQUE INDEX uq_solicitud_de_ficha_pendiente
  ON solicitud_de_ficha (usuario_id) WHERE (estado = 'PENDIENTE');
ALTER TABLE solicitud_de_ficha DROP CONSTRAINT IF EXISTS ck_solicitud_de_ficha_personas;
ALTER TABLE solicitud_de_ficha DROP CONSTRAINT IF EXISTS ck_solicitud_de_ficha_resolucion;
ALTER TABLE solicitud_de_ficha
  ADD CONSTRAINT ck_solicitud_de_ficha_personas CHECK (
        usuario_id <> pedida_por AND (resuelta_por IS NULL OR (resuelta_por <> pedida_por AND resuelta_por <> usuario_id))),
  ADD CONSTRAINT ck_solicitud_de_ficha_resolucion CHECK (
        (estado = 'PENDIENTE' AND resuelta_por IS NULL AND resuelta_en IS NULL AND motivo_resolucion IS NULL)
     OR (estado <> 'PENDIENTE' AND resuelta_por IS NOT NULL AND resuelta_en IS NOT NULL AND motivo_resolucion IS NOT NULL));

CREATE OR REPLACE FUNCTION fn_seg_solicitud_de_ficha() RETURNS trigger AS $$
DECLARE
  v_actor UUID := fn_seg_usuario_actual();
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'R-SEG-38: una solicitud de ficha no se borra';
  END IF;
  IF TG_OP = 'INSERT' THEN
    IF NEW.estado <> 'PENDIENTE' OR (v_actor IS NOT NULL AND NEW.pedida_por <> v_actor) THEN
      RAISE EXCEPTION 'R-SEG-38: la solicitud nace pendiente y la firma quien la pide';
    END IF;
    RETURN NEW;
  END IF;
  IF OLD.estado <> 'PENDIENTE' THEN
    RAISE EXCEPTION 'R-SEG-38: una solicitud resuelta no cambia';
  END IF;
  IF (NEW.usuario_id, NEW.departamento, NEW.cargo, NEW.motivo, NEW.pedida_por, NEW.pedida_en)
     IS DISTINCT FROM (OLD.usuario_id, OLD.departamento, OLD.cargo, OLD.motivo, OLD.pedida_por, OLD.pedida_en) THEN
    RAISE EXCEPTION 'R-SEG-38: se aprueba lo que se pidio';
  END IF;
  IF v_actor IS NOT NULL AND NEW.resuelta_por IS DISTINCT FROM v_actor THEN
    RAISE EXCEPTION 'R-SEG-38: resuelve quien firma';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_solicitud_de_ficha ON solicitud_de_ficha;
CREATE TRIGGER tg_solicitud_de_ficha
  BEFORE INSERT OR UPDATE OR DELETE ON solicitud_de_ficha
  FOR EACH ROW EXECUTE FUNCTION fn_seg_solicitud_de_ficha();

-- R-SEG-36 · el mismo hecho del mismo mensaje se anota una vez, y solo un rechazo dice de dónde salió.
CREATE UNIQUE INDEX uq_hecho_del_aviso_de_medida
  ON hecho_del_aviso_de_medida (mensaje_id, hecho);
ALTER TABLE hecho_del_aviso_de_medida
  ADD CONSTRAINT ck_hecho_del_aviso_fuente CHECK ((hecho = 'CORREO_RECHAZADO') = (fuente IS NOT NULL));

-- Un solo texto esperando revisión por expediente.
CREATE UNIQUE INDEX uq_texto_de_medida_por_revisar
  ON texto_de_medida_cuenta (expediente_medida_cuenta_id) WHERE (revision IS NULL);

-- R-SEG-17 · la entrega retenida por una medida firme se libera con quién, cuándo y por qué (CU-134, A-1)
--
-- Nada se libera solo: la liberación existe únicamente sobre una medida que llegó a firme, la
-- registra alguien distinto del afectado y lleva su fundamento.
ALTER TABLE expediente_medida_cuenta
  ADD CONSTRAINT ck_expediente_medida_liberacion_completa CHECK (
        (entrega_liberada_en IS NULL AND entrega_liberada_por IS NULL AND fundamento_liberacion_entrega IS NULL)
     OR (entrega_liberada_en IS NOT NULL AND entrega_liberada_por IS NOT NULL
         AND firme_en IS NOT NULL AND entrega_liberada_por <> usuario_id
         AND length(btrim(fundamento_liberacion_entrega)) >= 20));
-- R-SEG-16 · nadie aprueba su propia recuperación de acceso
--
-- ADR-038 §4 dejaba la aprobación a cargo de la aplicación («hueco declarado»): ninguna tabla
-- guardaba al aprobador. Ahora lo guarda `solicitud_recuperacion_acceso`, y la base rechaza la
-- autoaprobación y una aprobación sin aprobador, fecha ni enfriamiento.
ALTER TABLE solicitud_recuperacion_acceso DROP CONSTRAINT IF EXISTS ck_recuperacion_no_autoaprobada;
ALTER TABLE solicitud_recuperacion_acceso DROP CONSTRAINT IF EXISTS ck_recuperacion_decision_completa;
ALTER TABLE solicitud_recuperacion_acceso
  ADD CONSTRAINT ck_recuperacion_no_autoaprobada CHECK (decidida_por IS NULL OR decidida_por <> usuario_id),
  ADD CONSTRAINT ck_recuperacion_decision_completa CHECK (
        estado = 'PENDIENTE'
     OR estado = 'VENCIDA'
     OR (decidida_por IS NOT NULL AND decidida_en IS NOT NULL AND motivo_decision IS NOT NULL
         AND (estado = 'RECHAZADA' OR enfriamiento_hasta IS NOT NULL)));

CREATE UNIQUE INDEX IF NOT EXISTS uq_recuperacion_viva
  ON solicitud_recuperacion_acceso (usuario_id, alcance)
  WHERE (estado IN ('PENDIENTE','APROBADA','EMITIDA'));

-- R-SEG-30 · una recuperación asistida la verifica una persona y la aprueba OTRA, y ninguna es la dueña
--
-- CU-09 §4b: quien perdió el teléfono o el correo recupera con revisión de identidad. La base rechaza que la misma
-- persona haga las dos partes, que la dueña decida la suya, y que salga un código sin las dos firmas y su espera.
ALTER TABLE recuperacion_asistida DROP CONSTRAINT IF EXISTS ck_recuperacion_asistida_dos_personas;
ALTER TABLE recuperacion_asistida DROP CONSTRAINT IF EXISTS ck_recuperacion_asistida_firmas_completas;
ALTER TABLE recuperacion_asistida DROP CONSTRAINT IF EXISTS ck_recuperacion_asistida_en_vivo;
ALTER TABLE recuperacion_asistida
  ADD CONSTRAINT ck_recuperacion_asistida_dos_personas CHECK (
        (verificada_por IS NULL OR aprobada_por IS NULL OR verificada_por <> aprobada_por)
    AND (usuario_id IS NULL OR (
             usuario_id IS DISTINCT FROM verificada_por AND usuario_id IS DISTINCT FROM aprobada_por
         AND usuario_id IS DISTINCT FROM rechazada_por))),
  ADD CONSTRAINT ck_recuperacion_asistida_firmas_completas CHECK (
        (estado NOT IN ('VERIFICADA','APROBADA','EMITIDA','COMPLETADA') OR (
             usuario_id IS NOT NULL AND verificada_por IS NOT NULL AND verificada_en IS NOT NULL
         AND motivo_verificacion IS NOT NULL
         AND clave_anverso IS NOT NULL AND clave_reverso IS NOT NULL AND clave_selfie IS NOT NULL))
    AND (estado NOT IN ('APROBADA','EMITIDA','COMPLETADA') OR (
             aprobada_por IS NOT NULL AND aprobada_en IS NOT NULL AND motivo_aprobacion IS NOT NULL
         AND espera_hasta > aprobada_en))
    AND (estado NOT IN ('EMITIDA','COMPLETADA') OR (token_id IS NOT NULL AND emitida_en >= espera_hasta))
    AND (estado <> 'RECHAZADA' OR (rechazada_por IS NOT NULL AND rechazada_en IS NOT NULL AND motivo_rechazo IS NOT NULL))),
  -- Un pedido que se frenó dos veces solo avanza si cada una de las dos personas comprobó la identidad en vivo.
  ADD CONSTRAINT ck_recuperacion_asistida_en_vivo CHECK (
        en_vivo_desde IS NULL
     OR ((estado NOT IN ('VERIFICADA','APROBADA','EMITIDA','COMPLETADA') OR verificada_en_vivo)
     AND (estado NOT IN ('APROBADA','EMITIDA','COMPLETADA') OR aprobada_en_vivo)));

-- Una sola con identidad verificada a la vez por persona. En revisión puede haber varias: que alguien mande un pedido
-- ajeno no le cierra el camino a la dueña.
CREATE UNIQUE INDEX IF NOT EXISTS uq_recuperacion_asistida_viva
  ON recuperacion_asistida (usuario_id)
  WHERE (estado IN ('VERIFICADA','APROBADA','EMITIDA'));

-- R-SEG-18 · solo el personal interno puede estar «sin dato» de fecha de nacimiento
--
-- GU-17: la fecha de un operador la declara quien da el alta; los operadores dados de alta antes de
-- ese cambio quedaron con una fecha ficticia y se marcan «sin dato» (NULL). Eso relaja la columna,
-- pero la fecha de un participante sigue siendo obligatoria: lo verifica la base, al confirmar la
-- transaccion (el alta inserta `usuario` y luego `usuario_interno` en la misma).
CREATE OR REPLACE FUNCTION fn_seg_fecha_nacimiento_obligatoria() RETURNS trigger AS $$
BEGIN
  IF NEW.fecha_nacimiento IS NULL
     AND NOT EXISTS (SELECT 1 FROM usuario_interno ui WHERE ui.usuario_id = NEW.id) THEN
    RAISE EXCEPTION 'R-SEG-18: el usuario % no es personal interno y necesita fecha de nacimiento', NEW.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_fecha_nacimiento_obligatoria ON usuario;
CREATE CONSTRAINT TRIGGER tg_fecha_nacimiento_obligatoria
  AFTER INSERT OR UPDATE OF fecha_nacimiento ON usuario
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW WHEN (NEW.fecha_nacimiento IS NULL)
  EXECUTE FUNCTION fn_seg_fecha_nacimiento_obligatoria();

-- R-SEG-31 · nadie entra con un nombre vacio, una fecha imposible o sin la mayoria de edad
--
-- El alta ya lo valida (CU-01 y CU-08); esto cubre lo que no pase por la aplicacion. Mira solo lo que se
-- escribe: una cuenta anterior mal cargada se puede seguir usando y corrigiendo, y no rompe ninguna otra
-- escritura. Los anos se restan a la fecha de hoy en La Paz: con age(), a quien le falta un dia parece mayor.
CREATE OR REPLACE FUNCTION fn_seg_datos_de_la_persona() RETURNS trigger AS $$
DECLARE
  v_hoy DATE := (now() AT TIME ZONE 'America/La_Paz')::date;
  -- Un signo que no sea espacio, cifra ni puntuacion. No se usa [[:alpha:]]: la base desplegada se crea con --locale=C y ahi
  -- solo reconoce letras ASCII, asi que rechazaria «Ññ» o «Юрий».
  v_letra CONSTANT TEXT := '[^\x01-\x40\x5B-\x60\x7B-\xBF\xD7\xF7\u2000-\u206F\u3000]';
BEGIN
  IF (TG_OP = 'INSERT' OR NEW.nombres IS DISTINCT FROM OLD.nombres) AND NEW.nombres !~ v_letra
     OR (TG_OP = 'INSERT' OR NEW.apellidos IS DISTINCT FROM OLD.apellidos) AND NEW.apellidos !~ v_letra THEN
    RAISE EXCEPTION 'R-SEG-31: el usuario % necesita nombre y apellido', NEW.id;
  END IF;
  IF (TG_OP = 'INSERT' OR NEW.fecha_nacimiento IS DISTINCT FROM OLD.fecha_nacimiento)
     AND (NEW.fecha_nacimiento > v_hoy - interval '18 years' OR NEW.fecha_nacimiento < v_hoy - interval '120 years') THEN
    RAISE EXCEPTION 'R-SEG-31: la fecha de nacimiento del usuario % no es de una persona adulta', NEW.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_datos_de_la_persona ON usuario;
CREATE TRIGGER tg_datos_de_la_persona
  BEFORE INSERT OR UPDATE OF nombres, apellidos, fecha_nacimiento ON usuario
  FOR EACH ROW EXECUTE FUNCTION fn_seg_datos_de_la_persona();

-- R-SEG-19 · un par de permisos incompatibles se declara una sola vez y nunca contra sí mismo
--
-- F1.L4.M11: los pares que la segregación de funciones (R-SEG-04) hace cumplir viven en el catálogo
-- `par_incompatible`, con FK a `permiso` (un código inexistente no entra). El orden canónico
-- (a < b) impide declarar (a,b) y (b,a) como dos filas y un permiso contra sí mismo.
ALTER TABLE par_incompatible DROP CONSTRAINT IF EXISTS ck_par_incompatible_orden;
ALTER TABLE par_incompatible
  ADD CONSTRAINT ck_par_incompatible_orden CHECK (permiso_a_id < permiso_b_id);

-- R-SEG-21 · nadie reúne dos permisos incompatibles, por ningún camino ni a la vez
--
-- El servicio lo mira antes de asignar y da el mensaje claro; esto lo garantiza. Se llega al conflicto por dos caminos:
-- sumarle un rol a la persona (`asignacion_rol`) o sumarle un permiso a un rol que ya tiene (`rol_permiso`). Los dos
-- pasan por acá. Cuentan todos los roles sin revocar y sin vencer, aunque empiecen a regir más adelante.
--
-- Simultaneidad: cada asignación toma un candado propio de la persona y uno compartido del catálogo; cambiar los permisos
-- de un rol toma el del catálogo en exclusiva. Recién con el candado se lee, y cada lectura ve lo ya confirmado.
--
-- AFTER y no BEFORE: la siembra repite sus filas con ON CONFLICT DO NOTHING, y un BEFORE corre igual aunque no escriba nada.
-- Sobre una base que ya tuviera un conflicto, volver a sembrar fallaría y frenaría el despliegue.
--
-- Revocar, vencer o acortar nunca se rechaza: a quien ya está en conflicto siempre se le puede quitar el acceso.
--
-- El control tiene que ver TODAS las asignaciones, y `asignacion_rol` tiene RLS forzada. Por eso corre con SECURITY DEFINER,
-- y si a su dueño también lo alcanza la RLS se niega a decidir: un control que no ve las filas aprobaría. El dueño del
-- esquema necesita entonces BYPASSRLS. Tampoco decide fuera de READ COMMITTED: leería lo anterior al candado.
CREATE OR REPLACE FUNCTION identidad.fn_seg_puede_ver_los_accesos() RETURNS void AS $$
BEGIN
  IF row_security_active('identidad.asignacion_rol') THEN
    RAISE EXCEPTION 'R-SEG-21: % no ve todas las asignaciones; el dueño del control necesita BYPASSRLS', current_user
      USING ERRCODE = 'insufficient_privilege';
  END IF;
  IF current_setting('transaction_isolation') <> 'read committed' THEN
    RAISE EXCEPTION 'R-SEG-21: los accesos se cambian en READ COMMITTED, no en %', current_setting('transaction_isolation')
      USING ERRCODE = 'invalid_transaction_state';
  END IF;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE OR REPLACE FUNCTION identidad.fn_seg_asignacion_sin_conflicto() RETURNS trigger AS $$
DECLARE
  v_uno TEXT;
  v_otro TEXT;
  v_nunca BOOLEAN;
BEGIN
  IF NEW.revocada_en IS NOT NULL OR (NEW.vigente_hasta IS NOT NULL AND NEW.vigente_hasta <= now()) THEN
    RETURN NEW;
  END IF;
  IF TG_OP = 'UPDATE'
     AND OLD.usuario_id = NEW.usuario_id
     AND OLD.rol_id = NEW.rol_id
     AND OLD.revocada_en IS NULL
     AND (OLD.vigente_hasta IS NULL OR OLD.vigente_hasta > now())
     AND (OLD.vigente_hasta IS NULL OR NEW.vigente_hasta <= OLD.vigente_hasta) THEN
    RETURN NEW;
  END IF;

  PERFORM identidad.fn_seg_puede_ver_los_accesos();
  PERFORM pg_advisory_xact_lock_shared(hashtextextended('identidad:segregacion:catalogo', 0));
  PERFORM pg_advisory_xact_lock(hashtextextended('identidad:segregacion:' || NEW.usuario_id::text, 0));

  WITH del_rol AS (
    SELECT rp.permiso_id
      FROM identidad.rol_permiso rp
     WHERE rp.rol_id = NEW.rol_id
       AND (rp.vigente_hasta IS NULL OR rp.vigente_hasta > now())
  ), de_la_persona AS (
    SELECT rp.permiso_id
      FROM identidad.asignacion_rol ar
      JOIN identidad.rol_permiso rp ON rp.rol_id = ar.rol_id
     WHERE ar.usuario_id = NEW.usuario_id
       AND ar.id <> NEW.id
       AND ar.revocada_en IS NULL
       AND (ar.vigente_hasta IS NULL OR ar.vigente_hasta > now())
       AND (rp.vigente_hasta IS NULL OR rp.vigente_hasta > now())
    UNION
    SELECT permiso_id FROM del_rol
  )
  -- Nunca admiten excepcion el par marcado asi ni el que un solo rol reune entero: la excepcion es la del segundo rol.
  SELECT pa.codigo, pb.codigo,
         NOT pi.admite_excepcion
           OR (pi.permiso_a_id IN (SELECT permiso_id FROM del_rol) AND pi.permiso_b_id IN (SELECT permiso_id FROM del_rol))
    INTO v_uno, v_otro, v_nunca
    FROM identidad.par_incompatible pi
    JOIN identidad.permiso pa ON pa.id = pi.permiso_a_id
    JOIN identidad.permiso pb ON pb.id = pi.permiso_b_id
   WHERE (pi.permiso_a_id IN (SELECT permiso_id FROM del_rol)
          AND pi.permiso_b_id IN (SELECT permiso_id FROM de_la_persona))
      OR (pi.permiso_b_id IN (SELECT permiso_id FROM del_rol)
          AND pi.permiso_a_id IN (SELECT permiso_id FROM de_la_persona))
   ORDER BY 3 DESC, pa.codigo, pb.codigo
   LIMIT 1;
  IF FOUND AND (v_nunca OR NOT EXISTS (
       SELECT 1 FROM identidad.excepcion_segregacion e
        WHERE e.usuario_id = NEW.usuario_id AND e.rol_id = NEW.rol_id AND e.estado = 'APROBADA'
          AND e.vence_en > now() AND NEW.vigente_hasta IS NOT NULL AND NEW.vigente_hasta <= e.vence_en)) THEN
    RAISE EXCEPTION 'R-SEG-21: conflicto; el usuario % reuniría % con %, funciones de personas distintas',
      NEW.usuario_id, v_uno, v_otro
      USING ERRCODE = 'check_violation', CONSTRAINT = 'tg_asignacion_rol_sin_conflicto';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp;

REVOKE ALL ON FUNCTION identidad.fn_seg_asignacion_sin_conflicto() FROM PUBLIC;
DROP TRIGGER IF EXISTS tg_asignacion_rol_sin_conflicto ON asignacion_rol;
CREATE TRIGGER tg_asignacion_rol_sin_conflicto
  AFTER INSERT OR UPDATE ON asignacion_rol
  FOR EACH ROW EXECUTE FUNCTION identidad.fn_seg_asignacion_sin_conflicto();

CREATE OR REPLACE FUNCTION identidad.fn_seg_permiso_de_rol_sin_conflicto() RETURNS trigger AS $$
DECLARE
  v_uno TEXT;
  v_otro TEXT;
BEGIN
  IF NEW.vigente_hasta IS NOT NULL AND NEW.vigente_hasta <= now() THEN
    RETURN NEW;
  END IF;
  IF TG_OP = 'UPDATE'
     AND OLD.rol_id = NEW.rol_id
     AND OLD.permiso_id = NEW.permiso_id
     AND (OLD.vigente_hasta IS NULL OR OLD.vigente_hasta > now())
     AND (OLD.vigente_hasta IS NULL OR NEW.vigente_hasta <= OLD.vigente_hasta) THEN
    RETURN NEW;
  END IF;

  PERFORM identidad.fn_seg_puede_ver_los_accesos();
  PERFORM pg_advisory_xact_lock(hashtextextended('identidad:segregacion:catalogo', 0));

  WITH contrarios AS (
    SELECT CASE WHEN pi.permiso_a_id = NEW.permiso_id THEN pi.permiso_b_id ELSE pi.permiso_a_id END AS permiso_id
      FROM identidad.par_incompatible pi
     WHERE NEW.permiso_id IN (pi.permiso_a_id, pi.permiso_b_id)
  ), roles_que_conviven AS (
    SELECT NEW.rol_id AS rol_id
    UNION
    SELECT otra.rol_id
      FROM identidad.asignacion_rol suya
      JOIN identidad.asignacion_rol otra ON otra.usuario_id = suya.usuario_id
     WHERE suya.rol_id = NEW.rol_id
       AND suya.revocada_en IS NULL
       AND (suya.vigente_hasta IS NULL OR suya.vigente_hasta > now())
       AND otra.revocada_en IS NULL
       AND (otra.vigente_hasta IS NULL OR otra.vigente_hasta > now())
  )
  SELECT p.codigo, r.codigo INTO v_uno, v_otro
    FROM roles_que_conviven c
    JOIN identidad.rol r ON r.id = c.rol_id
    JOIN identidad.rol_permiso rp ON rp.rol_id = c.rol_id
    JOIN contrarios x ON x.permiso_id = rp.permiso_id
    JOIN identidad.permiso p ON p.id = rp.permiso_id
   WHERE rp.vigente_hasta IS NULL OR rp.vigente_hasta > now()
   ORDER BY p.codigo, r.codigo
   LIMIT 1;
  IF FOUND THEN
    RAISE EXCEPTION 'R-SEG-21: conflicto; ese permiso es incompatible con %, que llega por el rol %', v_uno, v_otro
      USING ERRCODE = 'check_violation', CONSTRAINT = 'tg_rol_permiso_sin_conflicto';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp;

REVOKE ALL ON FUNCTION identidad.fn_seg_permiso_de_rol_sin_conflicto() FROM PUBLIC;
DROP TRIGGER IF EXISTS tg_rol_permiso_sin_conflicto ON rol_permiso;
CREATE TRIGGER tg_rol_permiso_sin_conflicto
  AFTER INSERT OR UPDATE ON rol_permiso
  FOR EACH ROW EXECUTE FUNCTION identidad.fn_seg_permiso_de_rol_sin_conflicto();
```

---

## R-LIC — Licencia y gobierno

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-LIC-01 | No se habilita un servicio fuera del alcance autorizado | ASFI Res. 540/2025 | [[CU-46 Verificar el alcance de la licencia]] |
| R-LIC-02 | El sandbox opera dentro de sus límites | ASFI | [[CU-46 Verificar el alcance de la licencia]] |
| R-LIC-03 | Toda política vigente tiene acta de aprobación | ASFI riesgo operativo | [[CU-56 Ejecutar una prueba de continuidad]] |
| R-LIC-04 | Un producto que exige no objeción no entra en vigencia sin ella | ASFI Res. 540/2025 | [[CU-47 Evaluar el riesgo del producto antes de lanzarlo]] |

```sql
-- R-LIC-01 · alcance autorizado como condición de servicio
CREATE OR REPLACE FUNCTION fn_lic_servicio_habilitado(p_servicio TEXT)
RETURNS BOOLEAN AS $$
DECLARE v_ok BOOLEAN;
BEGIN
  SELECT EXISTS (
    SELECT 1 FROM licencia_regulatoria
     WHERE estado = 'OTORGADA'
       AND (vigente_hasta IS NULL OR vigente_hasta >= current_date)
       AND alcance_autorizado @> to_jsonb(ARRAY[p_servicio])
  ) OR EXISTS (
    SELECT 1 FROM entorno_prueba_regulado
     WHERE estado = 'ACTIVO' AND servicio_en_prueba = p_servicio
       AND current_date BETWEEN fecha_inicio AND fecha_fin
  ) INTO v_ok;
  RETURN v_ok;
END $$ LANGUAGE plpgsql;

-- R-LIC-02 · el sandbox tiene límites obligatorios
ALTER TABLE entorno_prueba_regulado
  ADD CONSTRAINT ck_sandbox_limites CHECK (
      estado <> 'ACTIVO'
   OR (limite_usuarios IS NOT NULL AND limite_monto_operacion IS NOT NULL
       AND fecha_fin > fecha_inicio)
  );

-- R-LIC-03 · política vigente exige acta
ALTER TABLE politica_interna
  ADD CONSTRAINT ck_politica_acta CHECK (
      estado <> 'VIGENTE'
   OR (aprobada_por_directorio AND acta_comite_id IS NOT NULL)
  ),
  ADD CONSTRAINT ck_politica_revision CHECK (proxima_revision > vigente_desde);
-- R-LIC-04 · no objeción previa cuando la norma la exige
ALTER TABLE evaluacion_riesgo_producto
  ADD CONSTRAINT uq_evaluacion_producto_version UNIQUE (producto, version),
  ADD CONSTRAINT ck_evaluacion_no_objecion CHECK (
        estado <> 'VIGENTE'
     OR NOT requiere_no_objecion
     OR (fecha_aprobacion IS NOT NULL AND aprobada_por IS NOT NULL)),
  ADD CONSTRAINT ck_evaluacion_vigente_aprobada CHECK (
        estado <> 'VIGENTE' OR fecha_aprobacion IS NOT NULL);
```

---

## R-GRP — Circuito del pasanaku

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-GRP-01 | Un turno se entrega una sola vez | Integridad del juego | [[CU-22 Liquidar y entregar el fondo]] |
| R-GRP-02 | El neto es la bolsa menos las deducciones y nunca negativo | Transparencia | [[CU-22 Liquidar y entregar el fondo]] |
| R-GRP-03 | Una obligación de aporte por período y cupo | Integridad | [[CU-21 Cobrar el aporte del período]] |
| R-GRP-04 | La cuenta del grupo no tiene titular persona | RN-18 · separación | [[CU-20 Crear grupo y congelar tarifario]] |
| R-GRP-05 | Un solo sorteo por grupo, y el compromiso no se edita | Transparencia | [[CU-60 Sortear los turnos]] |
| R-GRP-06 | Un turno por período y un orden único por grupo | Integridad del calendario | [[CU-60 Sortear los turnos]] · [[CU-137 Asignar el orden de cobro por calificación]] |
| R-GRP-07 | Un turno cobrado o en curso no se permuta | Integridad | [[CU-62 Permutar turnos entre participantes]] |
| R-GRP-08 | Un voto por participante y acuerdo, inmutable | Gobernanza | [[CU-63 Proponer y votar un acuerdo]] |
| R-GRP-09 | Un acuerdo abierto por tipo y objeto | Gobernanza | [[CU-63 Proponer y votar un acuerdo]] |
| R-GRP-10 | El traspaso exige acuerdo cuando el reglamento lo pide | Gobernanza | [[CU-64 Traspasar un cupo]] |
| R-GRP-11 | La deuda no se traspasa con el cupo | Integridad de la deuda | [[CU-64 Traspasar un cupo]] |
| R-GRP-12 | Un retiro con posición deudora exige plan de pago | Consumidor financiero | [[CU-65 Retirarse de un grupo]] |
| R-GRP-13 | Un grupo disuelto cierra con saldo cero | Contabilidad | [[CU-67 Disolver el grupo anticipadamente]] |
| R-GRP-14 | Una solicitud de ingreso pendiente por usuario y grupo | Gobernanza | [[CU-68 Postular a un grupo y ser emparejado]] |
| R-GRP-15 | La invitación vence y su token se consume una sola vez | Antifraude · datos personales | [[CU-69 Invitar a un contacto y registrar sus referencias]] |
| R-GRP-16 | Un día no hábil por fecha, alcance y grupo | ASFI plazos hábiles | [[CU-59 Mantener el calendario de días no hábiles]] |
| R-GRP-17 | Las decisiones humanas de admisión se conservan íntegras, una por revisión y con motivo | Debido proceso · Evidencia oponible | [[CU-68 Postular a un grupo y ser emparejado]] |
| R-GRP-19 | Cambiar de administrador es una decisión de backoffice conservada íntegra; el administrador saliente conserva sus cupos y obligaciones | Debido proceso · Continuidad del grupo | [[CU-68 Postular a un grupo y ser emparejado]] |
| R-GRP-18 | El plantel, el calendario y las reglas del sorteo se congelan al comprometerlo y no se reescriben | Transparencia · Evidencia oponible | [[CU-60 Sortear los turnos]] |
| R-GRP-20 | El sorteo se compromete solo con el grupo `CONFORMADO` —todos los cupos ocupados, o iniciado por el organizador con al menos el 75 % (`ceil(0,75 × cupos_totales)`) y achicado a los ocupados— y con el primer aporte **acreditado** en cada cupo ocupado. Plata prometida no habilita el sorteo. *Histórica desde ADR-059 (2026-12-02): ya no hay sorteo; el orden se fija al iniciar por la calificación (R-GRP-21) y la cuota 1 nace al iniciar* | Confianza · Decisión del dueño 2026-10-30 | [[CU-60 Sortear los turnos]] · [[CU-21 Cobrar el aporte del período]] |
| R-GRP-21 | El orden de cobro de un grupo iniciado desde 2026-12-02 sale de la calificación interna congelada al iniciar: una foto por cupo, con el puntaje usado (o sin historial) y sus factores, que no se reescribe | Transparencia · Decisión del usuario 2026-12-01/02 (ADR-059) | [[CU-137 Asignar el orden de cobro por calificación]] |
| R-GRP-22 | El recargo por mora respeta el tope legal (D34, Código Civil arts. 409, 410, 412, 413 y 534): la política porcentual no pasa de 3 % mensual, el recargo no se capitaliza (no hay `DIARIO_COMPUESTO`) y todos los recargos de una cuota suman a lo sumo la cuota | Usura · Decisión de Pablo 2026-12-10 (D34), provisional hasta el asesor jurídico | [[CU-21 Cobrar el aporte del período]] · [[CU-132 Registrar, aprobar y congelar parámetros financieros]] |
| R-GRP-24 | El tope del recargo por mora lo fija cada grupo al crearse, en la moneda del grupo, y nunca pasa de 100. Con el grupo en marcha no cambia. Quien no lo fija usa el de la política general, leído en la moneda de su grupo. Los días y la tasa de un grupo con tope propio son los de la política general cuando arrancó: si la general cambia después, ese grupo conserva los suyos | Transparencia del costo · Decisión del dueño 2026-12-27 | [[CU-20 Crear grupo y congelar tarifario]] · [[CU-21 Cobrar el aporte del período]] |
| R-GRP-25 | Una votación frenada por la plataforma deja, una sola vez y para siempre, su motivo, quién la frenó y cuándo; las personas del grupo no leen esa constancia | Gobernanza · Evidencia oponible | [[CU-63 Proponer y votar un acuerdo]] |
| R-GRP-26 | Una cuota que vence con la cuenta suspendida o bloqueada no suma recargo mientras dure; al volver, los días en que no se pudo entrar completo no cuentan como atraso. La cuota vence igual. Lo que avisa identidad lo escribe solo el sistema y no se edita ni se borra | Debido proceso (regla 91.4) · Decisión del dueño 2026-12-29 | [[CU-21 Cobrar el aporte del período]] |
| R-GRP-27 | Al administrador de un grupo lo cambian dos personas: una lo pide y otra lo aprueba o lo rechaza; ninguna queda administrando, y un cambio posterior deja el pedido sin efecto | Segregación de funciones · E13/E17 | [[CU-68 Postular a un grupo y ser emparejado]] |

```sql
-- R-GRP-01 · una entrega por turno y por período
ALTER TABLE entrega_fondo
  ADD CONSTRAINT uq_entrega_turno UNIQUE (turno_id),
  ADD CONSTRAINT uq_entrega_periodo UNIQUE (periodo_id);

-- R-GRP-02 · aritmética de la liquidación
ALTER TABLE entrega_fondo
  ADD CONSTRAINT ck_entrega_neto CHECK (
      monto_neto_a_entregar = monto_bolsa_bruto - total_deducciones
  ),
  ADD CONSTRAINT ck_entrega_neto_no_negativo CHECK (monto_neto_a_entregar >= 0);

CREATE OR REPLACE FUNCTION fn_grp_recalcular_deducciones() RETURNS trigger AS $$
DECLARE v_total NUMERIC(14,2); v_entrega UUID;
BEGIN
  v_entrega := COALESCE(NEW.entrega_id, OLD.entrega_id);
  SELECT COALESCE(SUM(monto),0) INTO v_total
    FROM deduccion_entrega
   WHERE entrega_id = v_entrega AND revertida_en IS NULL;
  UPDATE entrega_fondo
     SET total_deducciones = v_total,
         monto_neto_a_entregar = monto_bolsa_bruto - v_total
   WHERE id = v_entrega;
  RETURN NULL;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_deduccion_recalcula
  AFTER INSERT OR UPDATE OR DELETE ON deduccion_entrega
  FOR EACH ROW EXECUTE FUNCTION fn_grp_recalcular_deducciones();

-- R-GRP-03 · una obligación periódica por cupo
CREATE UNIQUE INDEX uq_obligacion_periodo_cupo
  ON obligacion_aporte (periodo_id, cupo_id)
  WHERE tipo = 'APORTE_PERIODICO' AND estado <> 'ANULADO';

-- R-GRP-22 · tope legal del recargo por mora (D34): la política porcentual es a lo sumo 3 % mensual y todos los recargos
-- de una cuota suman a lo sumo la cuota (art. 534). `DIARIO_COMPUESTO` ya no existe (art. 412): CK_ESTRECHADOS.
ALTER TABLE politica_mora DROP CONSTRAINT IF EXISTS ck_politica_mora_tasa_legal;
ALTER TABLE politica_mora
  ADD CONSTRAINT ck_politica_mora_tasa_legal CHECK (
      tipo_recargo <> 'PORCENTUAL' OR valor_recargo <= 3
  );

CREATE OR REPLACE FUNCTION fn_grp_recargo_no_supera_la_cuota() RETURNS trigger AS $$
DECLARE v_cuota NUMERIC(14,2); v_recargos NUMERIC(14,2);
BEGIN
  IF NEW.tipo <> 'RECARGO_MORA' OR NEW.obligacion_origen_id IS NULL THEN
    RETURN NEW;
  END IF;
  SELECT monto_esperado INTO v_cuota FROM obligacion_aporte WHERE id = NEW.obligacion_origen_id;
  SELECT COALESCE(SUM(monto_esperado), 0) INTO v_recargos
    FROM obligacion_aporte
   WHERE obligacion_origen_id = NEW.obligacion_origen_id AND tipo = 'RECARGO_MORA'
     AND estado <> 'ANULADO' AND id <> NEW.id;
  IF v_cuota IS NOT NULL AND v_recargos + NEW.monto_esperado > v_cuota THEN
    RAISE EXCEPTION 'R-GRP-22: los recargos de una cuota no pueden superar la cuota (art. 534 del Codigo Civil)';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_recargo_no_supera_la_cuota ON obligacion_aporte;
CREATE TRIGGER tg_recargo_no_supera_la_cuota
  BEFORE INSERT OR UPDATE OF monto_esperado, estado ON obligacion_aporte
  FOR EACH ROW EXECUTE FUNCTION fn_grp_recargo_no_supera_la_cuota();

-- R-GRP-26 · los cambios de acceso que avisa identidad y que el recargo por mora descuenta: los escribe solo el sistema.
CREATE UNIQUE INDEX IF NOT EXISTS uq_acceso_para_recargo_cambio
  ON acceso_para_recargo (usuario_id, desde, acceso);
ALTER TABLE acceso_para_recargo DROP CONSTRAINT IF EXISTS ck_acceso_para_recargo_no_futuro;
ALTER TABLE acceso_para_recargo
  ADD CONSTRAINT ck_acceso_para_recargo_no_futuro CHECK (desde <= registrada_en + interval '1 minute');
ALTER TABLE acceso_para_recargo ENABLE ROW LEVEL SECURITY;
ALTER TABLE acceso_para_recargo FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS pol_acceso_para_recargo_lectura ON acceso_para_recargo;
CREATE POLICY pol_acceso_para_recargo_lectura ON acceso_para_recargo
  FOR SELECT TO rol_aplicacion
  USING (fn_seg_rol_privilegiado() OR fn_seg_es_sistema() OR usuario_id = fn_seg_usuario_actual());
DROP POLICY IF EXISTS pol_acceso_para_recargo_alta ON acceso_para_recargo;
CREATE POLICY pol_acceso_para_recargo_alta ON acceso_para_recargo
  FOR INSERT TO rol_aplicacion WITH CHECK (fn_seg_es_sistema());

-- R-GRP-24 · el tope del recargo por mora: lo fija cada grupo, en la moneda del grupo, y nunca pasa de 100. R-GRP-22 sigue
-- mandando: ni la tasa ni la cuota cambian. Con el grupo en marcha el tope no cambia.
ALTER TABLE grupo DROP CONSTRAINT IF EXISTS ck_grupo_tope_recargo_mora;
ALTER TABLE grupo
  ADD CONSTRAINT ck_grupo_tope_recargo_mora CHECK (
      tope_recargo_mora IS NULL OR (tope_recargo_mora > 0 AND tope_recargo_mora <= 100)
  );
ALTER TABLE politica_mora DROP CONSTRAINT IF EXISTS ck_politica_mora_tope_maximo;
ALTER TABLE politica_mora
  ADD CONSTRAINT ck_politica_mora_tope_maximo CHECK (tope_recargo > 0 AND tope_recargo <= 100);
-- Un grupo tiene una sola política propia.
CREATE UNIQUE INDEX IF NOT EXISTS uq_politica_mora_grupo
  ON politica_mora (grupo_id) WHERE grupo_id IS NOT NULL;

CREATE OR REPLACE FUNCTION fn_grp_tope_recargo_no_cambia() RETURNS trigger AS $$
BEGIN
  IF NEW.tope_recargo_mora IS DISTINCT FROM OLD.tope_recargo_mora
     AND OLD.estado NOT IN ('BORRADOR', 'ABIERTO_A_INSCRIPCION') THEN
    RAISE EXCEPTION 'R-GRP-24: el tope del recargo por mora no cambia con el grupo en marcha';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_grupo_tope_recargo_no_cambia ON grupo;
CREATE TRIGGER tg_grupo_tope_recargo_no_cambia
  BEFORE UPDATE OF tope_recargo_mora ON grupo
  FOR EACH ROW EXECUTE FUNCTION fn_grp_tope_recargo_no_cambia();

-- La política de un grupo nace cuando el grupo arranca: desde ahí su tope tampoco cambia.
CREATE OR REPLACE FUNCTION fn_grp_tope_de_politica_no_cambia() RETURNS trigger AS $$
BEGIN
  IF OLD.grupo_id IS NOT NULL
     AND (NEW.tope_recargo IS DISTINCT FROM OLD.tope_recargo OR NEW.grupo_id IS DISTINCT FROM OLD.grupo_id) THEN
    RAISE EXCEPTION 'R-GRP-24: el tope del recargo por mora no cambia con el grupo en marcha';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_politica_mora_tope_no_cambia ON politica_mora;
CREATE TRIGGER tg_politica_mora_tope_no_cambia
  BEFORE UPDATE OF tope_recargo, grupo_id ON politica_mora
  FOR EACH ROW EXECUTE FUNCTION fn_grp_tope_de_politica_no_cambia();

-- R-GRP-25 · la constancia del freno de una votación: con motivo escrito, una por acuerdo y solo para la plataforma. El motivo
-- puede contar lo que alguien denunció, y por eso ninguna persona del grupo la lee.
ALTER TABLE freno_acuerdo DROP CONSTRAINT IF EXISTS ck_freno_acuerdo_motivo;
ALTER TABLE freno_acuerdo ADD CONSTRAINT ck_freno_acuerdo_motivo CHECK (length(btrim(motivo)) >= 10);
ALTER TABLE freno_acuerdo ENABLE ROW LEVEL SECURITY;
ALTER TABLE freno_acuerdo FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS pol_freno_acuerdo_sistema ON freno_acuerdo;
CREATE POLICY pol_freno_acuerdo_sistema ON freno_acuerdo FOR ALL TO rol_aplicacion
  USING (fn_seg_es_sistema()) WITH CHECK (fn_seg_es_sistema());

-- R-GRP-05 · un solo sorteo por grupo; el compromiso es inmutable
ALTER TABLE sorteo_turnos
  ADD CONSTRAINT uq_sorteo_grupo UNIQUE (grupo_id),
  ADD CONSTRAINT ck_sorteo_revelado CHECK (
      estado <> 'REVELADO'
   OR (semilla_servidor IS NOT NULL AND fecha_ejecucion IS NOT NULL)
  ),
  ADD CONSTRAINT ck_sorteo_compromiso CHECK (
      length(hash_semilla_previo) = 64 AND fecha_compromiso IS NOT NULL
  );

-- El compromiso no se reescribe: cambiarlo después de publicarlo destruye toda
-- la garantía del esquema commit-reveal.
CREATE OR REPLACE FUNCTION fn_grp_compromiso_inmutable() RETURNS trigger AS $$
BEGIN
  IF NEW.hash_semilla_previo IS DISTINCT FROM OLD.hash_semilla_previo
     OR NEW.fecha_compromiso IS DISTINCT FROM OLD.fecha_compromiso THEN
    RAISE EXCEPTION 'R-GRP-05: el compromiso del sorteo es inmutable';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_sorteo_compromiso_inmutable
  BEFORE UPDATE ON sorteo_turnos
  FOR EACH ROW EXECUTE FUNCTION fn_grp_compromiso_inmutable();

-- R-GRP-06 · un turno por período y un orden único por grupo
ALTER TABLE turno
  ADD CONSTRAINT uq_turno_periodo UNIQUE (periodo_id),
  ADD CONSTRAINT uq_turno_orden UNIQUE (grupo_id, orden_asignado);

-- R-GRP-08 · un voto por participante y acuerdo, sin cambios
ALTER TABLE voto_participante
  ADD CONSTRAINT uq_voto_acuerdo_participante UNIQUE (acuerdo_id, participante_id);

CREATE OR REPLACE FUNCTION fn_grp_voto_inmutable() RETURNS trigger AS $$
BEGIN
  RAISE EXCEPTION 'R-GRP-08: el voto emitido no se modifica ni se borra';
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_voto_inmutable
  BEFORE UPDATE OR DELETE ON voto_participante
  FOR EACH ROW EXECUTE FUNCTION fn_grp_voto_inmutable();

-- R-GRP-09 · un acuerdo abierto por tipo y objeto
-- Si la base ya trae dos abiertos sobre lo mismo, el esquema se aplica igual y avisa: cual de los dos sigue lo decide una
-- persona. El indice queda puesto la proxima vez que se aplique sin repetidos.
DROP INDEX IF EXISTS uq_acuerdo_abierto;
DO $$
BEGIN
  CREATE UNIQUE INDEX uq_acuerdo_abierto
    ON acuerdo (grupo_id, tipo, COALESCE(referencia_afectada_id, grupo_id))
    WHERE estado = 'ABIERTO';
EXCEPTION WHEN unique_violation THEN
  RAISE WARNING 'R-GRP-09: hay votaciones abiertas repetidas y uq_acuerdo_abierto no se creo. Ver docs/operacion/votaciones-repetidas.sql';
END $$;

-- R-GRP-12 · retiro deudor exige plan
ALTER TABLE solicitud_retiro
  ADD CONSTRAINT ck_retiro_deudor_con_plan CHECK (
      estado <> 'APROBADO'
   OR posicion <> 'DEUDORA'
   OR plan_regularizacion_id IS NOT NULL
  );

-- R-GRP-13 · un grupo disuelto cierra en cero
CREATE OR REPLACE FUNCTION fn_grp_validar_disolucion() RETURNS trigger AS $$
DECLARE v_saldo NUMERIC(16,2);
BEGIN
  IF NEW.estado <> 'CERRADA' THEN RETURN NEW; END IF;
  SELECT COALESCE(saldo_disponible + saldo_retenido, 0) INTO v_saldo
    FROM cuenta_billetera WHERE grupo_id = NEW.grupo_id AND tipo = 'GRUPO';
  IF v_saldo <> 0 THEN
    RAISE EXCEPTION 'R-GRP-13: la cuenta del grupo cierra con % y debe cerrar en cero', v_saldo;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_disolucion_cuadra
  BEFORE UPDATE OF estado ON disolucion_anticipada
  FOR EACH ROW EXECUTE FUNCTION fn_grp_validar_disolucion();

-- R-GRP-04 · el grupo es el titular, nunca una persona
--   (cubierto por ck_cuenta_titularidad de R-BIL-05; se refuerza el egreso)
CREATE OR REPLACE FUNCTION fn_grp_validar_retiro_grupo() RETURNS trigger AS $$
DECLARE v_tipo TEXT;
BEGIN
  SELECT tipo INTO v_tipo FROM cuenta_billetera WHERE id = NEW.cuenta_billetera_id;
  IF v_tipo IN ('GRUPO','FONDO_GRUPO') THEN
    RAISE EXCEPTION 'R-GRP-04: la cuenta de un grupo no admite retiros directos; use entrega_fondo';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_retiro_no_grupo
  BEFORE INSERT ON orden_retiro
  FOR EACH ROW EXECUTE FUNCTION fn_grp_validar_retiro_grupo();

-- Condicion 133 · liberar un retiro acumulado son dos firmas de dos personas, ninguna la que lo pidio, y la segunda despues de la primera
ALTER TABLE orden_retiro
  ADD CONSTRAINT ck_orden_retiro_liberacion CHECK (
        (liberacion_propuesta_por IS NULL) = (liberacion_propuesta_en IS NULL)
    AND (liberada_por IS NULL) = (liberada_en IS NULL)
    AND (liberada_por IS NULL
         OR (liberacion_propuesta_por IS NOT NULL AND liberada_por <> liberacion_propuesta_por))
    AND (liberacion_propuesta_por IS NULL OR liberacion_propuesta_por <> solicitada_por)
    AND (liberada_por IS NULL OR liberada_por <> solicitada_por));
-- R-GRP-14 · una postulación pendiente por usuario y grupo
CREATE UNIQUE INDEX uq_solicitud_ingreso_pendiente
  ON solicitud_ingreso (grupo_id, usuario_id)
  WHERE (estado = 'PENDIENTE');

ALTER TABLE solicitud_ingreso
  ADD CONSTRAINT ck_solicitud_ingreso_resuelta CHECK (
        estado = 'PENDIENTE'
     OR (fecha_resolucion IS NOT NULL AND revisada_por IS NOT NULL));

-- R-GRP-15 · invitación con vencimiento y token de un solo uso
ALTER TABLE invitacion
  ADD CONSTRAINT uq_invitacion_token UNIQUE (token_id),
  ADD CONSTRAINT ck_invitacion_expira CHECK (fecha_expiracion > fecha_envio),
  ADD CONSTRAINT ck_invitacion_respuesta CHECK (
        estado IN ('ENVIADA', 'EXPIRADA') OR fecha_respuesta IS NOT NULL);

CREATE UNIQUE INDEX uq_invitacion_activa
  ON invitacion (grupo_id, telefono_invitado)
  WHERE (estado = 'ENVIADA');

-- Dos rutas de ingreso simultáneas no pueden crear dos membresías vigentes.
CREATE UNIQUE INDEX uq_participante_vigente_grupo_usuario
  ON participante (grupo_id, usuario_id)
  WHERE estado NOT IN ('RETIRADO', 'EXPULSADO', 'REEMPLAZADO');

-- R-GRP-17 · decisiones humanas de admisión íntegramente conservadas
ALTER TABLE grupos.decision_ingreso
  ADD CONSTRAINT ck_decision_ingreso_fase CHECK (fase IN ('PROPUESTA','RESOLUCION')),
  ADD CONSTRAINT ck_decision_ingreso_resultado CHECK (decision IN ('ACEPTAR','RECHAZAR')),
  ADD CONSTRAINT ck_decision_ingreso_revision CHECK (revision > 0),
  ADD CONSTRAINT ck_decision_ingreso_motivo CHECK (length(btrim(motivo)) > 0),
  ADD CONSTRAINT ck_decision_ingreso_recomendacion CHECK (recomendacion_algoritmo IN ('ACEPTAR','REVISION_HUMANA')),
  ADD CONSTRAINT ck_decision_ingreso_propuesta CHECK (
    (fase='PROPUESTA' AND propuesta_id IS NULL AND participante_id IS NULL)
    OR (fase='RESOLUCION' AND propuesta_id IS NOT NULL)),
  ADD CONSTRAINT fk_decision_ingreso_solicitud FOREIGN KEY (solicitud_id) REFERENCES grupos.solicitud_ingreso(id),
  ADD CONSTRAINT fk_decision_ingreso_propuesta FOREIGN KEY (propuesta_id) REFERENCES grupos.decision_ingreso(id);
CREATE UNIQUE INDEX uq_decision_ingreso_resolucion ON grupos.decision_ingreso(solicitud_id)
  WHERE fase='RESOLUCION';

-- R-GRP-19 · la sustitución del administrador se conserva íntegra y no deja al grupo sin administrador
ALTER TABLE grupos.sustitucion_administrador
  ADD CONSTRAINT ck_sustitucion_administrador_distintos CHECK (saliente_participante_id <> entrante_participante_id),
  ADD CONSTRAINT ck_sustitucion_administrador_motivo CHECK (length(btrim(motivo)) > 0),
  ADD CONSTRAINT fk_sustitucion_administrador_grupo FOREIGN KEY (grupo_id) REFERENCES grupos.grupo(id),
  ADD CONSTRAINT fk_sustitucion_administrador_saliente FOREIGN KEY (saliente_participante_id) REFERENCES grupos.participante(id),
  ADD CONSTRAINT fk_sustitucion_administrador_entrante FOREIGN KEY (entrante_participante_id) REFERENCES grupos.participante(id);

-- R-GRP-18 · plantel, calendario y reglas congelados al comprometer el sorteo
ALTER TABLE grupos.snapshot_sorteo
  ADD CONSTRAINT ck_snapshot_sorteo_hash CHECK (length(hash_snapshot) = 64),
  ADD CONSTRAINT ck_snapshot_sorteo_roster CHECK (length(btrim(roster)) > 0),
  ADD CONSTRAINT fk_snapshot_sorteo_sorteo FOREIGN KEY (sorteo_id) REFERENCES grupos.sorteo_turnos(id);

-- R-GRP-21 · la foto de la calificación con la que se asignó el orden de cobro (ADR-059)
ALTER TABLE grupos.calificacion_turno
  ADD CONSTRAINT ck_calificacion_turno_orden CHECK (orden_asignado >= 1),
  ADD CONSTRAINT ck_calificacion_turno_historial CHECK (
        (tiene_historial AND puntaje IS NOT NULL AND modelo_version IS NOT NULL AND calculado_en IS NOT NULL)
     OR (NOT tiene_historial AND puntaje IS NULL)),
  ADD CONSTRAINT ck_calificacion_turno_puntaje CHECK (puntaje IS NULL OR puntaje >= 0),
  ADD CONSTRAINT ck_calificacion_turno_factores CHECK (jsonb_typeof(factores) = 'array');

CREATE UNIQUE INDEX uq_calificacion_turno_grupo_cupo ON grupos.calificacion_turno (grupo_id, cupo_id);
CREATE UNIQUE INDEX uq_calificacion_turno_grupo_orden ON grupos.calificacion_turno (grupo_id, orden_asignado);

-- R-GRP-16 · calendario de días no hábiles sin duplicados ni ámbitos incompletos
ALTER TABLE dia_no_habil
  ADD CONSTRAINT ck_dia_no_habil_ambito CHECK (
        (alcance = 'GRUPO' AND grupo_id IS NOT NULL)
     OR (alcance <> 'GRUPO' AND grupo_id IS NULL));

CREATE UNIQUE INDEX uq_dia_no_habil
  ON dia_no_habil (fecha, alcance, COALESCE(grupo_id, '00000000-0000-0000-0000-000000000000'::uuid));

-- tanda2-l3l5 H1.S1.M8 (F1.L3.M08, regla 91.1.2) · moneda al lado de cada importe de `grupos`. La columna llega a las
-- bases existentes por 15_infra/columnas_agregadas.sql (NULL solo en las filas de antes). Toda fila NUEVA la lleva: la
-- completa un disparador desde `grupo.moneda` (la unica fuente) cuando el escritor la omite, y un CHECK NOT VALID
-- rechaza el INSERT que no la tenga ni se pueda derivar (expandir, regla 97.3.5; se valida despues del backfill).
-- La funcion es SECURITY DEFINER de alcance minimo porque quien inserta puede no ver el grupo por RLS.
ALTER TABLE grupos.periodo
  ADD CONSTRAINT ck_periodo_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));
ALTER TABLE grupos.turno
  ADD CONSTRAINT ck_turno_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));
ALTER TABLE grupos.solicitud_retiro
  ADD CONSTRAINT ck_solicitud_retiro_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));
ALTER TABLE grupos.traspaso_cupo
  ADD CONSTRAINT ck_traspaso_cupo_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));

CREATE OR REPLACE FUNCTION fn_grp_moneda_del_grupo() RETURNS trigger AS $$
BEGIN
  IF NEW.moneda IS NULL THEN
    -- Un IF por tabla y no un solo CASE: PL/pgSQL resuelve TODOS los campos de una expresion al planearla y
    -- `NEW.participante_id` no existe en `periodo`.
    IF TG_TABLE_NAME IN ('periodo', 'turno') THEN
      SELECT g.moneda INTO NEW.moneda FROM grupos.grupo g WHERE g.id = NEW.grupo_id;
    ELSIF TG_TABLE_NAME = 'solicitud_retiro' THEN
      SELECT g.moneda INTO NEW.moneda FROM grupos.participante p
        JOIN grupos.grupo g ON g.id = p.grupo_id WHERE p.id = NEW.participante_id;
    ELSIF TG_TABLE_NAME = 'traspaso_cupo' THEN
      SELECT g.moneda INTO NEW.moneda FROM grupos.cupo c
        JOIN grupos.grupo g ON g.id = c.grupo_id WHERE c.id = NEW.cupo_id;
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp;

DROP TRIGGER IF EXISTS tg_periodo_moneda ON grupos.periodo;
CREATE TRIGGER tg_periodo_moneda BEFORE INSERT ON grupos.periodo
  FOR EACH ROW EXECUTE FUNCTION fn_grp_moneda_del_grupo();
DROP TRIGGER IF EXISTS tg_turno_moneda ON grupos.turno;
CREATE TRIGGER tg_turno_moneda BEFORE INSERT ON grupos.turno
  FOR EACH ROW EXECUTE FUNCTION fn_grp_moneda_del_grupo();
DROP TRIGGER IF EXISTS tg_solicitud_retiro_moneda ON grupos.solicitud_retiro;
CREATE TRIGGER tg_solicitud_retiro_moneda BEFORE INSERT ON grupos.solicitud_retiro
  FOR EACH ROW EXECUTE FUNCTION fn_grp_moneda_del_grupo();
DROP TRIGGER IF EXISTS tg_traspaso_cupo_moneda ON grupos.traspaso_cupo;
CREATE TRIGGER tg_traspaso_cupo_moneda BEFORE INSERT ON grupos.traspaso_cupo
  FOR EACH ROW EXECUTE FUNCTION fn_grp_moneda_del_grupo();

DO $$
DECLARE v_tabla TEXT;
BEGIN
  FOREACH v_tabla IN ARRAY ARRAY['periodo', 'turno', 'solicitud_retiro', 'traspaso_cupo'] LOOP
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_' || v_tabla || '_moneda_obligatoria') THEN
      EXECUTE format('ALTER TABLE grupos.%I ADD CONSTRAINT %I CHECK (moneda IS NOT NULL) NOT VALID',
                     v_tabla, 'ck_' || v_tabla || '_moneda_obligatoria');
    END IF;
  END LOOP;
END $$;

-- R-GRP-27 · dos personas: quien pide cambiar al administrador no lo aprueba, y ninguna de las dos queda administrando.
-- La sustitución que hace una persona lleva por clave el id de lo que se pidió. Lo que solo se le exige a un servicio va
-- en el WHEN: la función corre como su dueño y adentro no se ve quién escribe.
ALTER TABLE grupos.solicitud_sustitucion
  ADD CONSTRAINT ck_solicitud_sustitucion_distintos CHECK (saliente_participante_id <> entrante_participante_id),
  ADD CONSTRAINT ck_solicitud_sustitucion_motivo CHECK (length(btrim(motivo)) > 0),
  ADD CONSTRAINT fk_solicitud_sustitucion_grupo FOREIGN KEY (grupo_id) REFERENCES grupos.grupo(id),
  ADD CONSTRAINT fk_solicitud_sustitucion_saliente FOREIGN KEY (saliente_participante_id) REFERENCES grupos.participante(id),
  ADD CONSTRAINT fk_solicitud_sustitucion_entrante FOREIGN KEY (entrante_participante_id) REFERENCES grupos.participante(id);

CREATE OR REPLACE FUNCTION fn_grp_sustitucion_de_dos_personas() RETURNS trigger AS $$
DECLARE
  v_pidio UUID;
  v_queda UUID;
BEGIN
  IF fn_seg_es_sistema() THEN
    RETURN NEW;
  END IF;
  SELECT s.solicitada_por INTO v_pidio
    FROM grupos.solicitud_sustitucion s
   WHERE s.id = NEW.clave_idempotencia
     AND s.grupo_id = NEW.grupo_id
     AND s.saliente_participante_id = NEW.saliente_participante_id
     AND s.entrante_participante_id = NEW.entrante_participante_id
     AND s.rechazada_por IS NULL
     -- Un cambio posterior lo deja sin efecto, aunque después haya vuelto el administrador de antes.
     AND NOT EXISTS (SELECT 1 FROM grupos.sustitucion_administrador a
                      WHERE a.grupo_id = s.grupo_id AND a.ocurrida_en >= s.solicitada_en);
  IF v_pidio IS NULL THEN
    RAISE EXCEPTION 'R-GRP-27: cambiar al administrador se pide primero, y se aplica lo que se pidió si nada cambió después';
  END IF;
  SELECT p.usuario_id INTO v_queda FROM grupos.participante p WHERE p.id = NEW.entrante_participante_id;
  IF v_queda IS NULL OR NEW.actor_id = v_pidio OR v_queda IN (NEW.actor_id, v_pidio) THEN
    RAISE EXCEPTION 'R-GRP-27: lo aprueba otra persona que quien lo pidió, y ninguna de las dos queda administrando';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_sustitucion_administrador_dos_personas
  BEFORE INSERT ON grupos.sustitucion_administrador
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%')
  EXECUTE FUNCTION fn_grp_sustitucion_de_dos_personas();

-- Lo pedido no se edita ni se borra. Lo único que se escribe después es el rechazo, una vez y con motivo. Si lo firma quien
-- lo pidió, es un retiro: sin eso un pedido que nadie decide queda trabado.
CREATE OR REPLACE FUNCTION fn_grp_pedido_de_sustitucion_fijo() RETURNS trigger AS $$
BEGIN
  IF TG_NARGS > 0 THEN RAISE EXCEPTION 'R-GRP-27: %', TG_ARGV[0]; END IF;
  IF TG_OP = 'UPDATE' AND OLD.rechazada_por IS NULL AND NEW.rechazada_por IS NOT NULL
     AND NEW.rechazada_en IS NOT NULL
     AND length(btrim(coalesce(NEW.motivo_rechazo, ''))) > 0
     AND to_jsonb(NEW) - 'rechazada_por' - 'rechazada_en' - 'motivo_rechazo'
         = to_jsonb(OLD) - 'rechazada_por' - 'rechazada_en' - 'motivo_rechazo'
     AND NOT EXISTS (SELECT 1 FROM grupos.sustitucion_administrador a WHERE a.clave_idempotencia = OLD.id) THEN
    RETURN NEW;
  END IF;
  RAISE EXCEPTION 'R-GRP-27: lo pedido no se cambia ni se borra; se rechaza o se retira una vez y con motivo';
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_solicitud_sustitucion_fija
  BEFORE UPDATE OR DELETE ON grupos.solicitud_sustitucion
  FOR EACH ROW EXECUTE FUNCTION fn_grp_pedido_de_sustitucion_fijo();

CREATE TRIGGER tg_solicitud_sustitucion_nace_sin_decidir
  BEFORE INSERT ON grupos.solicitud_sustitucion
  FOR EACH ROW WHEN (NEW.rechazada_por IS NOT NULL)
  EXECUTE FUNCTION fn_grp_pedido_de_sustitucion_fijo();


-- Quién administra un grupo no se cambia suelto. Un servicio solo pone la marca al crear el grupo (quien lo crea, sobre sí,
-- y si el grupo no tiene administrador) o la mueve junto con la sustitución que queda escrita en la misma transacción.
CREATE OR REPLACE FUNCTION fn_grp_administrador_solo_por_su_camino() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    IF NOT fn_seg_es_sistema() AND (NEW.usuario_id IS DISTINCT FROM fn_seg_usuario_actual()
       OR EXISTS (SELECT 1 FROM grupos.participante p WHERE p.grupo_id = NEW.grupo_id AND p.es_organizador)) THEN
      RAISE EXCEPTION 'R-GRP-27: administrador nace solo quien crea su propio grupo';
    END IF;
    RETURN NEW;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM grupos.sustitucion_administrador a
                  WHERE a.grupo_id = NEW.grupo_id AND a.xmin = pg_current_xact_id()::xid
                    AND NEW.id = CASE WHEN NEW.es_organizador THEN a.entrante_participante_id
                                      ELSE a.saliente_participante_id END) THEN
    RAISE EXCEPTION 'R-GRP-27: el administrador se cambia con su sustitución escrita en la misma transacción';
  END IF;
  RETURN NULL;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_participante_administrador_nace ON grupos.participante;
CREATE TRIGGER tg_participante_administrador_nace
  BEFORE INSERT ON grupos.participante
  FOR EACH ROW WHEN (NEW.es_organizador AND current_user LIKE 'svc\_%')
  EXECUTE FUNCTION fn_grp_administrador_solo_por_su_camino();

DROP TRIGGER IF EXISTS tg_participante_administrador_fijo ON grupos.participante;
CREATE TRIGGER tg_participante_administrador_fijo
  BEFORE UPDATE OF usuario_id, grupo_id ON grupos.participante
  FOR EACH ROW WHEN (OLD.es_organizador AND current_user LIKE 'svc\_%'
                     AND (NEW.usuario_id, NEW.grupo_id) IS DISTINCT FROM (OLD.usuario_id, OLD.grupo_id))
  EXECUTE FUNCTION fn_grp_pedido_de_sustitucion_fijo('la fila del administrador no se le pasa a otra persona ni a otro grupo');

DROP TRIGGER IF EXISTS tg_participante_administrador_cambia ON grupos.participante;
CREATE CONSTRAINT TRIGGER tg_participante_administrador_cambia
  AFTER UPDATE OF es_organizador ON grupos.participante
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW WHEN (OLD.es_organizador IS DISTINCT FROM NEW.es_organizador AND current_user LIKE 'svc\_%')
  EXECUTE FUNCTION fn_grp_administrador_solo_por_su_camino();

-- R-GRP-18 · plantel, calendario y reglas congelados al comprometer el sorteo
ALTER TABLE grupos.snapshot_sorteo
  ADD CONSTRAINT ck_snapshot_sorteo_hash CHECK (length(hash_snapshot) = 64),
  ADD CONSTRAINT ck_snapshot_sorteo_roster CHECK (length(btrim(roster)) > 0),
  ADD CONSTRAINT fk_snapshot_sorteo_sorteo FOREIGN KEY (sorteo_id) REFERENCES grupos.sorteo_turnos(id);

-- R-GRP-21 · la foto de la calificación con la que se asignó el orden de cobro (ADR-059)
ALTER TABLE grupos.calificacion_turno
  ADD CONSTRAINT ck_calificacion_turno_orden CHECK (orden_asignado >= 1),
  ADD CONSTRAINT ck_calificacion_turno_historial CHECK (
        (tiene_historial AND puntaje IS NOT NULL AND modelo_version IS NOT NULL AND calculado_en IS NOT NULL)
     OR (NOT tiene_historial AND puntaje IS NULL)),
  ADD CONSTRAINT ck_calificacion_turno_puntaje CHECK (puntaje IS NULL OR puntaje >= 0),
  ADD CONSTRAINT ck_calificacion_turno_factores CHECK (jsonb_typeof(factores) = 'array');

CREATE UNIQUE INDEX uq_calificacion_turno_grupo_cupo ON grupos.calificacion_turno (grupo_id, cupo_id);
CREATE UNIQUE INDEX uq_calificacion_turno_grupo_orden ON grupos.calificacion_turno (grupo_id, orden_asignado);

-- R-GRP-16 · calendario de días no hábiles sin duplicados ni ámbitos incompletos
ALTER TABLE dia_no_habil
  ADD CONSTRAINT ck_dia_no_habil_ambito CHECK (
        (alcance = 'GRUPO' AND grupo_id IS NOT NULL)
     OR (alcance <> 'GRUPO' AND grupo_id IS NULL));

CREATE UNIQUE INDEX uq_dia_no_habil
  ON dia_no_habil (fecha, alcance, COALESCE(grupo_id, '00000000-0000-0000-0000-000000000000'::uuid));

-- tanda2-l3l5 H1.S1.M8 (F1.L3.M08, regla 91.1.2) · moneda al lado de cada importe de `grupos`. La columna llega a las
-- bases existentes por 15_infra/columnas_agregadas.sql (NULL solo en las filas de antes). Toda fila NUEVA la lleva: la
-- completa un disparador desde `grupo.moneda` (la unica fuente) cuando el escritor la omite, y un CHECK NOT VALID
-- rechaza el INSERT que no la tenga ni se pueda derivar (expandir, regla 97.3.5; se valida despues del backfill).
-- La funcion es SECURITY DEFINER de alcance minimo porque quien inserta puede no ver el grupo por RLS.
ALTER TABLE grupos.periodo
  ADD CONSTRAINT ck_periodo_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));
ALTER TABLE grupos.turno
  ADD CONSTRAINT ck_turno_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));
ALTER TABLE grupos.solicitud_retiro
  ADD CONSTRAINT ck_solicitud_retiro_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));
ALTER TABLE grupos.traspaso_cupo
  ADD CONSTRAINT ck_traspaso_cupo_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));

CREATE OR REPLACE FUNCTION fn_grp_moneda_del_grupo() RETURNS trigger AS $$
BEGIN
  IF NEW.moneda IS NULL THEN
    -- Un IF por tabla y no un solo CASE: PL/pgSQL resuelve TODOS los campos de una expresion al planearla y
    -- `NEW.participante_id` no existe en `periodo`.
    IF TG_TABLE_NAME IN ('periodo', 'turno') THEN
      SELECT g.moneda INTO NEW.moneda FROM grupos.grupo g WHERE g.id = NEW.grupo_id;
    ELSIF TG_TABLE_NAME = 'solicitud_retiro' THEN
      SELECT g.moneda INTO NEW.moneda FROM grupos.participante p
        JOIN grupos.grupo g ON g.id = p.grupo_id WHERE p.id = NEW.participante_id;
    ELSIF TG_TABLE_NAME = 'traspaso_cupo' THEN
      SELECT g.moneda INTO NEW.moneda FROM grupos.cupo c
        JOIN grupos.grupo g ON g.id = c.grupo_id WHERE c.id = NEW.cupo_id;
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp;

DROP TRIGGER IF EXISTS tg_periodo_moneda ON grupos.periodo;
CREATE TRIGGER tg_periodo_moneda BEFORE INSERT ON grupos.periodo
  FOR EACH ROW EXECUTE FUNCTION fn_grp_moneda_del_grupo();
DROP TRIGGER IF EXISTS tg_turno_moneda ON grupos.turno;
CREATE TRIGGER tg_turno_moneda BEFORE INSERT ON grupos.turno
  FOR EACH ROW EXECUTE FUNCTION fn_grp_moneda_del_grupo();
DROP TRIGGER IF EXISTS tg_solicitud_retiro_moneda ON grupos.solicitud_retiro;
CREATE TRIGGER tg_solicitud_retiro_moneda BEFORE INSERT ON grupos.solicitud_retiro
  FOR EACH ROW EXECUTE FUNCTION fn_grp_moneda_del_grupo();
DROP TRIGGER IF EXISTS tg_traspaso_cupo_moneda ON grupos.traspaso_cupo;
CREATE TRIGGER tg_traspaso_cupo_moneda BEFORE INSERT ON grupos.traspaso_cupo
  FOR EACH ROW EXECUTE FUNCTION fn_grp_moneda_del_grupo();

DO $$
DECLARE v_tabla TEXT;
BEGIN
  FOREACH v_tabla IN ARRAY ARRAY['periodo', 'turno', 'solicitud_retiro', 'traspaso_cupo'] LOOP
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_' || v_tabla || '_moneda_obligatoria') THEN
      EXECUTE format('ALTER TABLE grupos.%I ADD CONSTRAINT %I CHECK (moneda IS NOT NULL) NOT VALID',
                     v_tabla, 'ck_' || v_tabla || '_moneda_obligatoria');
    END IF;
  END LOOP;
END $$;
```

---

## R-RIS — Riesgo operativo y continuidad

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-RIS-01 | Todo evento de riesgo lleva categoría y factor de la taxonomía | ASFI Libro 3 Título V | [[CU-54 Registrar un evento de riesgo operativo]] |
| R-RIS-02 | La pérdida neta se deriva y las recuperaciones no la editan | ASFI | [[CU-54 Registrar un evento de riesgo operativo]] |
| R-RIS-03 | Todo proceso crítico tiene plan con RTO/RPO y prueba vigente | ASFI · ISO 22301 | [[CU-56 Ejecutar una prueba de continuidad]] |

```sql
-- R-RIS-01 · taxonomía cerrada
ALTER TABLE evento_riesgo_operativo
  ADD CONSTRAINT ck_evento_categoria CHECK (categoria_evento IN (
      'FRAUDE_INTERNO','FRAUDE_EXTERNO','RELACIONES_LABORALES',
      'CLIENTES_PRODUCTOS_PRACTICAS','DANOS_ACTIVOS','FALLAS_SISTEMAS')),
  ADD CONSTRAINT ck_evento_factor CHECK (factor_riesgo IN (
      'PROCESOS_INTERNOS','PERSONAS','TECNOLOGIA_INFORMACION',
      'EVENTOS_EXTERNOS','INFRAESTRUCTURA')),
  ADD CONSTRAINT ck_evento_fechas CHECK (fecha_deteccion >= fecha_ocurrencia);

-- R-RIS-02 · pérdida neta derivada
--   perdida_neta GENERATED ALWAYS AS (perdida_bruta - recuperacion) STORED
ALTER TABLE evento_riesgo_operativo
  ADD CONSTRAINT ck_evento_recuperacion CHECK (recuperacion <= perdida_bruta);

-- R-RIS-03 · continuidad con objetivos y prueba
ALTER TABLE plan_continuidad
  ADD CONSTRAINT ck_plan_objetivos CHECK (rto_minutos > 0 AND rpo_minutos >= 0),
  ADD CONSTRAINT ck_plan_prueba CHECK (proxima_prueba > vigente_desde);

ALTER TABLE prueba_continuidad
  ADD CONSTRAINT ck_prueba_resultado CHECK (
      resultado <> 'EXITOSA'
   OR (rto_obtenido_minutos IS NOT NULL AND acta_comite_id IS NOT NULL)
  );
```

---

## R-REP — Reputación y transparencia

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-REP-01 | Un evento de reputación por hecho: no se puntúa dos veces | Trazabilidad | [[CU-70 Registrar un evento de reputación]] |
| R-REP-02 | Un solo puntaje vigente por usuario | Consistencia | [[CU-71 Recalcular el puntaje de reputación]] |
| R-REP-03 | El total es la suma de sus componentes | Explicabilidad | [[CU-71 Recalcular el puntaje de reputación]] |
| R-REP-04 | La cadena de bloques es única y encadenada por grupo | Integridad de la evidencia | [[CU-72 Sellar el bloque de transparencia]] |
| R-REP-05 | Una insignia por usuario, y la revocación no la borra | Transparencia | [[CU-74 Otorgar y revocar una insignia]] |
| R-REP-06 | Una reseña por autor, evaluado, grupo y dimensión; nadie se reseña | No discriminación arbitraria | [[CU-76 Reseñar a un participante y moderar la reseña]] |
| R-REP-07 | Las etapas son tramos del puntaje sin solape dentro de su modelo | Transparencia · una sola etapa por puntaje | [[CU-71 Recalcular el puntaje de reputación]] |

```sql
-- R-REP-01 · un hecho puntúa una sola vez
ALTER TABLE evento_reputacion
  ADD CONSTRAINT uq_evento_reputacion_hecho
  UNIQUE (usuario_id, referencia_tipo, referencia_origen_id, tipo);

-- R-REP-02 · un solo puntaje vigente por usuario
-- El recálculo (CU-71) CIERRA la vigencia del anterior y escribe uno nuevo: los anteriores se conservan con su
-- modelo_id y sus componentes, porque son la explicación del orden de cobro de su momento. Un único total sobre
-- usuario_id lo impedía (obligaba a borrar): se reemplaza por un único PARCIAL sobre el vigente.
DROP INDEX IF EXISTS uq_puntaje_reputacion_usuario_id;
CREATE UNIQUE INDEX uq_puntaje_reputacion_vigente
  ON puntaje_reputacion (usuario_id)
  WHERE vigente_hasta IS NULL;
ALTER TABLE puntaje_reputacion
  ADD CONSTRAINT ex_puntaje_vigente
  EXCLUDE USING gist (
    usuario_id WITH =,
    tstzrange(vigente_desde, vigente_hasta, '[)') WITH &&
  );

-- La historia del puntaje no se reescribe (R9-08). Un puntaje cerrado queda como se calculó; del vigente solo se
-- puede fijar vigente_hasta, una vez (es lo único que hace el recálculo). Ningún rol de la app lo esquiva: lo
-- rechaza la base, también con contexto de sistema o de soporte. El desglose (componente_score) es append-only.
-- R9-12: las FK del esquema son ON UPDATE CASCADE; cambiar el id de un usuario o de un modelo_scoring con puntajes
-- arrastraría su historia y el disparador lo rechaza, igual que cualquier tabla append-only. Es deliberado: los id
-- son UUID inmutables y ningún código los cambia; reasignarlos sería una migración consciente, no un UPDATE.
CREATE OR REPLACE FUNCTION fn_rep_historia_inmutable() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'R-REP-02: un puntaje no se borra; el recálculo cierra su vigencia (puntaje %)', OLD.id;
  END IF;
  IF OLD.vigente_hasta IS NOT NULL THEN
    RAISE EXCEPTION 'R-REP-02: el puntaje % ya cerró su vigencia; la historia no se reescribe', OLD.id;
  END IF;
  IF NEW.vigente_hasta IS NULL
     OR (to_jsonb(NEW) - 'vigente_hasta') IS DISTINCT FROM (to_jsonb(OLD) - 'vigente_hasta') THEN
    RAISE EXCEPTION 'R-REP-02: del puntaje vigente % solo se puede cerrar la vigencia', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_puntaje_historia_inmutable
  BEFORE UPDATE OR DELETE ON puntaje_reputacion
  FOR EACH ROW EXECUTE FUNCTION fn_rep_historia_inmutable();

-- R-REP-03 · el total cuadra con sus componentes
CREATE OR REPLACE FUNCTION fn_rep_validar_componentes() RETURNS trigger AS $$
DECLARE v_suma NUMERIC(12,4);
BEGIN
  SELECT COALESCE(SUM(contribucion), 0) INTO v_suma
    FROM componente_score WHERE puntaje_id = NEW.id;
  IF round(v_suma, 2) <> round(NEW.puntaje, 2) THEN
    RAISE EXCEPTION 'R-REP-03: el puntaje % no cuadra con sus componentes (% vs %)',
                    NEW.id, NEW.puntaje, v_suma;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE CONSTRAINT TRIGGER tg_puntaje_cuadra
  AFTER INSERT OR UPDATE ON puntaje_reputacion
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW EXECUTE FUNCTION fn_rep_validar_componentes();

-- R-REP-04 · cadena de transparencia única y encadenada
ALTER TABLE bloque_transparencia
  ADD CONSTRAINT uq_bloque_grupo_numero UNIQUE (grupo_id, numero_bloque),
  ADD CONSTRAINT ck_bloque_genesis CHECK (
      (numero_bloque = 1 AND hash_bloque_anterior IS NULL)
   OR (numero_bloque > 1 AND hash_bloque_anterior IS NOT NULL)
  );

CREATE OR REPLACE FUNCTION fn_rep_encadenar_bloque() RETURNS trigger AS $$
DECLARE v_hash VARCHAR(64); v_numero INTEGER;
BEGIN
  SELECT hash_bloque, numero_bloque INTO v_hash, v_numero
    FROM bloque_transparencia
   WHERE grupo_id = NEW.grupo_id
   ORDER BY numero_bloque DESC LIMIT 1;
  IF v_numero IS NOT NULL AND NEW.numero_bloque <> v_numero + 1 THEN
    RAISE EXCEPTION 'R-REP-04: salto de numeración en la cadena (% tras %)',
                    NEW.numero_bloque, v_numero;
  END IF;
  IF v_hash IS NOT NULL AND NEW.hash_bloque_anterior IS DISTINCT FROM v_hash THEN
    RAISE EXCEPTION 'R-REP-04: hash_bloque_anterior no coincide con el bloque previo';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_bloque_encadenado
  BEFORE INSERT ON bloque_transparencia
  FOR EACH ROW EXECUTE FUNCTION fn_rep_encadenar_bloque();
-- R-REP-05 · una insignia por usuario; revocar no borra
ALTER TABLE insignia_otorgada
  ADD CONSTRAINT uq_insignia_usuario UNIQUE (usuario_id, insignia_id),
  ADD CONSTRAINT ck_insignia_revocacion_motivada CHECK (
        revocada_en IS NULL OR motivo_revocacion IS NOT NULL);

-- R-REP-06 · una reseña por autor, evaluado, grupo y dimensión
ALTER TABLE resena_participante
  ADD CONSTRAINT uq_resena_autor_evaluado
    UNIQUE (grupo_id, autor_participante_id, evaluado_usuario_id, dimension),
  ADD CONSTRAINT ck_resena_moderada CHECK (
        estado_moderacion = 'PENDIENTE' OR moderada_por IS NOT NULL);

CREATE OR REPLACE FUNCTION fn_rep_validar_resena() RETURNS trigger AS $$
DECLARE v_usuario_autor UUID;
BEGIN
  SELECT usuario_id INTO v_usuario_autor
    FROM participante WHERE id = NEW.autor_participante_id;
  IF v_usuario_autor = NEW.evaluado_usuario_id THEN
    RAISE EXCEPTION 'R-REP-06: nadie puede reseñarse a sí mismo';
  END IF;
  IF NOT EXISTS (
      SELECT 1 FROM participante p
       WHERE p.grupo_id = NEW.grupo_id AND p.usuario_id = NEW.evaluado_usuario_id) THEN
    RAISE EXCEPTION 'R-REP-06: el evaluado no participó del grupo %', NEW.grupo_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_resena_convivencia
  BEFORE INSERT ON resena_participante
  FOR EACH ROW EXECUTE FUNCTION fn_rep_validar_resena();

-- R-REP-07 · etapas: tramos del puntaje sin solape dentro de su modelo
-- Cada etapa es [desde, hasta). Dos etapas del mismo modelo que se pisan le darian
-- dos etapas a un mismo puntaje, y la etapa minima de un grupo dejaria de ser una
-- frontera. El hueco entre etapas no lo impide una fila sola: lo delata la consulta
-- de verificacion R-REP-07 (abajo).
-- Se verifica AL CONFIRMAR: mover la frontera entre dos etapas son dos filas, y la
-- semilla las corrige en una sola sentencia (ON CONFLICT DO UPDATE). Chequeada fila
-- por fila, subir una frontera chocaba con la etapa de arriba todavia sin mover y la
-- correccion del catalogo no se podia aplicar. Al confirmar, el solape sigue sin entrar.
ALTER TABLE etapa
  ADD CONSTRAINT ck_etapa_tramo CHECK (desde < hasta),
  ADD CONSTRAINT ex_etapa_sin_solape
  EXCLUDE USING gist (
    modelo_id WITH =,
    numrange(desde, hasta, '[)') WITH &&
  ) DEFERRABLE INITIALLY DEFERRED;
```

---

## R-NOT — Notificaciones

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-NOT-01 | Un envío por evento, destinatario y canal | Evitar el doble aviso | [[CU-80 Despachar una notificación]] |
| R-NOT-02 | Tope de mensajes por destinatario y día | Buenas prácticas · protección del canal | [[CU-81 Programar recordatorios de aporte]] |
| R-NOT-03 | Una supresión vigente corta los envíos comerciales | Consumidor financiero | [[CU-82 Procesar una respuesta entrante]] |
| R-NOT-04 | Un aviso interno por clave de idempotencia: reintentar la emisión no crea otro aviso | Idempotencia (regla 91.1.4, 91.2.4) · dec7 H1.S1.M4 | [[CU-80 Despachar una notificación]] |
| R-NOT-10 | El horario de descanso y el tope de avisos comerciales se cambian entre dos personas: quien propone no aprueba, y rige exactamente lo aprobado | Control interno · cuatro ojos | [[CU-181 Enviar un aviso comercial a quienes lo aceptaron]] |
| R-NOT-05 | Un cambio de proveedor lo propone una persona y lo resuelve otra, de a uno por proveedor | Doble autorización (NIST SP 800-53 r5, AC-3(2)) · E6 | [[CU-83 Enrutar el envío por proveedor de mensajería]] |

```sql
-- R-NOT-01 · idempotencia del envío, amparada en la notificación (R-BIL-06)
CREATE UNIQUE INDEX uq_envio_idempotencia
  ON envio_notificacion (notificacion_id, clave_idempotencia);
CREATE UNIQUE INDEX uq_evento_entrega_idempotencia
  ON evento_entrega_mensaje (envio_id, clave_idempotencia);

-- R-NOT-04 · un aviso interno por clave (dec7 H1.S1.M4, regla 91.1.4). Parcial porque las filas de antes y quien no
-- manda la cabecera no tienen clave. Un SELECT previo no alcanza: entre el SELECT y el INSERT entra el duplicado.
CREATE UNIQUE INDEX uq_aviso_interno_clave
  ON aviso_interno (clave_idempotencia)
  WHERE clave_idempotencia IS NOT NULL;

-- R-NOT-05 · cuatro ojos sobre los proveedores de mensajería: quien propone no resuelve; resolver deja quién y cuándo.
ALTER TABLE cambio_proveedor
  ADD CONSTRAINT ck_cambio_proveedor_cuatro_ojos CHECK (revisado_por IS NULL OR revisado_por <> propuesto_por),
  ADD CONSTRAINT ck_cambio_proveedor_resolucion CHECK (
        (estado = 'PENDIENTE' AND revisado_por IS NULL AND revisado_en IS NULL)
     OR (estado <> 'PENDIENTE' AND revisado_por IS NOT NULL AND revisado_en IS NOT NULL)),
  ADD CONSTRAINT ck_cambio_proveedor_rechazo_motivado CHECK (estado <> 'RECHAZADO' OR motivo_rechazo IS NOT NULL),
  ADD CONSTRAINT ck_cambio_proveedor_prioridad CHECK (
        (accion = 'PRIORIDAD' AND prioridad_nueva BETWEEN 1 AND 100 AND prioridad_anterior IS NOT NULL)
     OR (accion <> 'PRIORIDAD' AND prioridad_nueva IS NULL));
CREATE UNIQUE INDEX uq_cambio_proveedor_pendiente
  ON cambio_proveedor (proveedor_id)
  WHERE estado = 'PENDIENTE';
-- El registro es la prueba de quién pidió qué: nace pendiente, de él solo se escribe la resolución, una vez, y no se borra.
-- Sin esto, cambiar propuesto_por esquivaría el CHECK de cuatro ojos.
CREATE OR REPLACE FUNCTION fn_not_sellar_cambio_proveedor() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'R-NOT-05: un cambio de proveedor no se borra';
  ELSIF TG_OP = 'INSERT' THEN
    IF NEW.estado <> 'PENDIENTE' THEN
      RAISE EXCEPTION 'R-NOT-05: un cambio de proveedor nace PENDIENTE';
    END IF;
  ELSIF OLD.estado <> 'PENDIENTE' THEN
    RAISE EXCEPTION 'R-NOT-05: un cambio de proveedor resuelto esta sellado';
  ELSIF to_jsonb(NEW) - ARRAY['estado', 'revisado_por', 'revisado_en', 'motivo_rechazo']
        IS DISTINCT FROM to_jsonb(OLD) - ARRAY['estado', 'revisado_por', 'revisado_en', 'motivo_rechazo'] THEN
    RAISE EXCEPTION 'R-NOT-05: de un cambio de proveedor solo se escribe su resolucion';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;
DROP TRIGGER IF EXISTS tg_cambio_proveedor_sellado ON notificaciones.cambio_proveedor;
CREATE TRIGGER tg_cambio_proveedor_sellado
  BEFORE INSERT OR UPDATE OR DELETE ON notificaciones.cambio_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_not_sellar_cambio_proveedor();

-- R-NOT-02 · tope diario configurable, denegando por omisión
CREATE OR REPLACE FUNCTION fn_not_puede_enviar(
    p_destinatario UUID, p_es_obligatorio BOOLEAN) RETURNS VOID AS $$
DECLARE v_tope INTEGER; v_hoy INTEGER;
BEGIN
  IF p_es_obligatorio THEN RETURN; END IF;      -- los regulatorios no topean
  -- El tope se lee de la preferencia del usuario; sin preferencia, uno conservador.
  SELECT tope_diario_mensajes INTO v_tope
    FROM preferencia_notificacion WHERE usuario_id = p_destinatario;
  v_tope := COALESCE(v_tope, 3);                -- por omisión, conservador
  SELECT count(*) INTO v_hoy
    FROM envio_notificacion e
    JOIN notificacion n ON n.id = e.notificacion_id
   WHERE n.usuario_id = p_destinatario
     AND e.encolado_en >= date_trunc('day', now());
  IF v_hoy >= v_tope THEN
    RAISE EXCEPTION 'R-NOT-02: tope diario de % mensajes alcanzado', v_tope;
  END IF;
END $$ LANGUAGE plpgsql;

-- R-NOT-03 · la supresión vigente gana sobre cualquier campaña
-- La categoría y la obligatoriedad son del tipo de evento, no de cada aviso:
-- se resuelven por join contra el catálogo, sin duplicar el dato.
CREATE OR REPLACE FUNCTION fn_not_validar_supresion() RETURNS trigger AS $$
DECLARE v_suprimido BOOLEAN; v_categoria TEXT; v_obligatorio BOOLEAN;
BEGIN
  SELECT e.categoria, e.es_obligatorio INTO v_categoria, v_obligatorio
    FROM evento_notificable e WHERE e.id = NEW.evento_id;
  IF COALESCE(v_obligatorio, FALSE) THEN
    RETURN NEW;                       -- los avisos obligatorios no se suprimen
  END IF;
  SELECT EXISTS (
    SELECT 1 FROM lista_supresion s
      JOIN canal_vinculado c ON c.identificador = s.identificador
     WHERE c.usuario_id = NEW.usuario_id
       AND s.activa
       AND (s.categoria = v_categoria OR s.categoria = 'TODAS')
  ) INTO v_suprimido;
  IF v_suprimido THEN
    RAISE EXCEPTION 'R-NOT-03: destinatario suprimido para la categoría %', v_categoria;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_notificacion_supresion
  BEFORE INSERT ON notificacion
  FOR EACH ROW EXECUTE FUNCTION fn_not_validar_supresion();

-- R-NOT-10 · cuatro ojos para el descanso y el tope de los avisos comerciales
ALTER TABLE propuesta_politica_marketing
  ADD CONSTRAINT ck_propuesta_politica_revision CHECK (
        (estado = 'PENDIENTE') = (revisada_por IS NULL)
        AND (revisada_por IS NULL) = (revisada_en IS NULL)),
  ADD CONSTRAINT ck_propuesta_politica_cuatro_ojos CHECK (
        estado <> 'APROBADA' OR revisada_por <> propuesta_por),
  ADD CONSTRAINT ck_propuesta_politica_descanso CHECK (descanso_desde <> descanso_hasta);

-- Una por vez: con dos abiertas, quien aprueba la segunda pisa la primera sin verla.
CREATE UNIQUE INDEX uq_propuesta_politica_pendiente
  ON propuesta_politica_marketing (estado)
  WHERE estado = 'PENDIENTE';

-- Lo propuesto no se edita y lo decidido no vuelve: se aprueba lo que se leyó.
CREATE OR REPLACE FUNCTION fn_not_propuesta_inmutable() RETURNS trigger AS $$
BEGIN
  IF OLD.estado <> 'PENDIENTE'
     OR (NEW.id, NEW.descanso_desde, NEW.descanso_hasta, NEW.maximo_envios, NEW.ventana_dias, NEW.propuesta_por,
         NEW.propuesta_en, NEW.clave_idempotencia)
        IS DISTINCT FROM
        (OLD.id, OLD.descanso_desde, OLD.descanso_hasta, OLD.maximo_envios, OLD.ventana_dias, OLD.propuesta_por,
         OLD.propuesta_en, OLD.clave_idempotencia) THEN
    RAISE EXCEPTION 'R-NOT-10: la propuesta % no se edita ni se vuelve a decidir', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_propuesta_politica_inmutable
  BEFORE UPDATE ON propuesta_politica_marketing
  FOR EACH ROW EXECUTE FUNCTION fn_not_propuesta_inmutable();

-- La política que rige sale de una propuesta aprobada, con los mismos valores. La única sin propuesta es la
-- primera (la semilla): con una ya vigente, nadie agrega otra sin pasar por dos personas.
ALTER TABLE politica_marketing
  ADD CONSTRAINT ck_politica_marketing_cuatro_ojos CHECK (
        (definida_por IS NULL AND aprobada_por IS NULL AND propuesta_id IS NULL)
     OR (definida_por IS NOT NULL AND aprobada_por IS NOT NULL AND propuesta_id IS NOT NULL
         AND definida_por <> aprobada_por));

CREATE OR REPLACE FUNCTION fn_not_politica_aprobada() RETURNS trigger AS $$
BEGIN
  IF NEW.propuesta_id IS NULL
     AND (NOT EXISTS (SELECT 1 FROM notificaciones.politica_marketing)
          -- Volver a sembrar: esa fila ya está y la unicidad de vigente_desde la descarta.
          OR EXISTS (SELECT 1 FROM notificaciones.politica_marketing p WHERE p.vigente_desde = NEW.vigente_desde)) THEN
    RETURN NEW;
  END IF;
  IF NOT EXISTS (
       SELECT 1 FROM notificaciones.propuesta_politica_marketing p
        WHERE p.id = NEW.propuesta_id AND p.estado = 'APROBADA'
          AND p.propuesta_por = NEW.definida_por AND p.revisada_por = NEW.aprobada_por
          AND (p.descanso_desde, p.descanso_hasta, p.maximo_envios, p.ventana_dias)
            = (NEW.descanso_desde, NEW.descanso_hasta, NEW.maximo_envios, NEW.ventana_dias)) THEN
    RAISE EXCEPTION 'R-NOT-10: la política de avisos comerciales sale de una propuesta aprobada por otra persona';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_politica_marketing_aprobada
  BEFORE INSERT ON politica_marketing
  FOR EACH ROW EXECUTE FUNCTION fn_not_politica_aprobada();
```

---

## R-GAR — Garantía, incumplimiento y cobranza

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-GAR-01 | El plazo de descargo se calcula al notificar y se guarda | Debido proceso | [[CU-25 Declarar el incumplimiento con descargo y evidencia]] |
| R-GAR-02 | La evidencia de incumplimiento es inmutable | Debido proceso · auditoría | [[CU-25 Declarar el incumplimiento con descargo y evidencia]] |
| R-GAR-05 | Una restricción vigente por usuario y tipo, y su levantamiento se motiva | Consumidor financiero | [[CU-27 Restringir al deudor e incluirlo en la lista interna]] |
| R-GAR-06 | La devolución del fondo no supera lo aportado (salvo la parte de recargos sobrantes, `monto_por_recargos`) ni es negativa | Contabilidad | [[CU-29 Devolver los aportes del fondo de garantía]] |
| R-GAR-07 | Una alerta temprana abierta por usuario, grupo y código, y no se cierra sin desenlace | Gestión de riesgo | [[CU-97 Anticipar el riesgo con alertas tempranas]] |
| R-GAR-14 | Un movimiento del fondo por fondo y clave de idempotencia: el mismo hecho (evento reentregado, reintento) no mueve el fondo dos veces | Idempotencia de dinero (regla 91.1.4, 91.2.4) | [[CU-29 Devolver los aportes del fondo de garantía]] |
| R-GAR-15 | Un abono de recuperación por deuda y clave de idempotencia | Idempotencia de dinero (regla 91.1.4, 91.2.4) | [[CU-29 Devolver los aportes del fondo de garantía]] (sin escritor todavía: F2 garantía) |
| R-GAR-16 | El descargo, su historial y su evidencia los lee solo el titular del expediente o quien lo gestiona; el imputado presenta su descargo pero no lo resuelve: el estado lo cambia un rol privilegiado o el sistema, y nunca queda el imputado como quien resolvió | Debido proceso (regla 91.4, 91.2.5) | [[CU-25 Declarar el incumplimiento con descargo y evidencia]] |
| R-GAR-17 | La apelación de un descargo rechazado no la resuelve el imputado ni quien resolvió ese descargo (cuatro ojos reales) | Debido proceso (regla 91.4, 91.2.5; F1.S2.M1) | [[CU-25 Declarar el incumplimiento con descargo y evidencia]] |
| R-GAR-18 | Todo importe de las tablas de garantía que sobreviven al modelo A (deuda, subrogación, abono de recuperación, movimiento del fondo, castigo y quita) es mayor o igual que cero: el signo lo da el tipo o la cuenta, no el número | Dinero (regla 91.2.2; F1.L2.M11) | [[CU-29 Devolver los aportes del fondo de garantía]] |
| R-GAR-19 | El reverso que llega antes que su recargo queda registrado una sola vez por transacción original, y solo lo ve el sistema | Exactitud del dinero (regla 91.1.4, 98.3.4) | [[CU-29 Devolver los aportes del fondo de garantía]] |
| R-GAR-21 | El plazo de descargo y el de apelación corren desde que consta que el aviso a la persona se guardó (vale la fecha más tardía entre la del aviso y la de su registro; una anterior al hecho o futura se rechaza): hay una sola constancia por expediente, tipo y origen (aviso guardado o caso abierto en la app), si constan los dos vale el límite más tardío, la escribe solo el sistema, no se edita ni se borra, y la lee también el titular. Nadie se restringe por un expediente sin el plazo cumplido o con un descargo o una apelación sin resolver | Debido proceso (regla 91.4, 91.2.5) | [[CU-25 Declarar el incumplimiento con descargo y evidencia]] |
| R-GAR-22 | Mientras la persona no puede entrar a su cuenta, sus expedientes no quedan firmes ni la restringen: la constancia cuyo plazo corría deja de valer y el plazo empieza entero con una posterior al regreso. Lo mismo, provisoriamente, con la cuenta suspendida, que no puede pagar: si la cuota venció estando suspendida el plazo empieza entero al volver; si venció antes, sigue con los días hábiles que le quedaban. Una apelación rechazada durante el freno rige recién cuando consta que la persona se enteró, ya de vuelta. Lo que ya estaba firme antes del freno no cambia. Los cambios de acceso los escribe solo el sistema y no se editan ni se borran | Debido proceso (regla 91.4, 91.2.5) | [[CU-25 Declarar el incumplimiento con descargo y evidencia]] |
| R-GAR-34 | Una partida a aclarar se devuelve a quien la pagó solo con dos personas distintas y con motivo: una propone y otra autoriza, cada paso una sola vez, y los pasos no se editan ni se borran | Dinero (regla 91.4) · cuatro ojos | [[CU-29 Devolver los aportes del fondo de garantía]] |
| R-GAR-20 | Una devolución que el fondo no puede descontar queda registrada una sola vez, con su importe, y solo la escribe el sistema | Exactitud del dinero (regla 91.1.4) | [[CU-29 Devolver los aportes del fondo de garantía]] |
| R-GAR-30 | Una cuota tiene un solo expediente vivo: el primero es único por obligación, y otro solo entra si reemplaza a uno de la misma cuota y persona que quedó anulado —por error nuestro, con motivo de lista cerrada, o a mano entre dos personas (R-GAR-32)— y que nadie reemplazó. El sistema solo no reabre lo anulado a mano: lo retoma una persona | Debido proceso (regla 91.4): nadie responde dos veces por lo mismo | [[CU-25 Declarar el incumplimiento con descargo y evidencia]] |
| R-GAR-31 | Una cuota tiene un solo aviso de mora, y un expediente que nació de él no se muestra ni se comunica hasta que `aportes` confirme otra vez que se debe | Debido proceso (regla 91.4): a nadie se le dice que debe sin haberlo confirmado | [[CU-25 Declarar el incumplimiento con descargo y evidencia]] |
| R-GAR-32 | Un expediente se anula a mano con dos personas: una propone con motivo y **otra** confirma; rechazar la propuesta lo hace una sola. Ninguna es la persona del expediente, hay a lo sumo una propuesta sin decidir por expediente, no se anula si ya se movió dinero por él (cobertura o deuda), y sin confirmación no existe un «anulado por error» hecho por una persona. Propuestas y decisiones no se editan ni se borran | Debido proceso (regla 91.4) · cuatro ojos | [[CU-25 Declarar el incumplimiento con descargo y evidencia]] |
| R-GAR-33 | Los recargos sobrantes de un fondo no se reparten sin dos firmas de personas distintas: una prepara y otra autoriza, y lo repartido no supera lo autorizado | Dinero (regla 91.4) · cuatro ojos | [[CU-29 Devolver los aportes del fondo de garantía]] |

```sql
-- R-GAR-01 · notificar es lo que hace correr el plazo, y el plazo se persiste
ALTER TABLE registro_incumplimiento
  ADD CONSTRAINT ck_incumplimiento_plazo_guardado CHECK (
        notificado_en IS NULL OR fecha_limite_subsanacion IS NOT NULL),
  ADD CONSTRAINT ck_incumplimiento_plazo_posterior CHECK (
        fecha_limite_subsanacion IS NULL
     OR fecha_limite_subsanacion > detectado_en),
  ADD CONSTRAINT ck_incumplimiento_cierre_motivado CHECK (
        cerrado_en IS NULL OR motivo_cierre IS NOT NULL);

-- R-GAR-02 · la evidencia no se toca
ALTER TABLE evidencia_incumplimiento
  ADD CONSTRAINT ck_evidencia_con_respaldo CHECK (
        url_archivo IS NULL OR hash_archivo IS NOT NULL);

CREATE OR REPLACE FUNCTION fn_gar_evidencia_inmutable() RETURNS trigger AS $$
BEGIN
  RAISE EXCEPTION 'R-GAR-02: la evidencia de incumplimiento no admite % ', TG_OP;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_evidencia_inmutable
  BEFORE UPDATE OR DELETE ON evidencia_incumplimiento
  FOR EACH ROW EXECUTE FUNCTION fn_gar_evidencia_inmutable();

-- R-GAR-05 · una restricción viva por usuario y tipo; levantarla exige motivo
ALTER TABLE restriccion_usuario
  ADD CONSTRAINT ck_restriccion_levantamiento CHECK (
        (vigente_hasta IS NULL AND levantada_por IS NULL AND motivo_levantamiento IS NULL)
     OR (vigente_hasta IS NOT NULL)),
  ADD CONSTRAINT ck_restriccion_vigencia CHECK (
        vigente_hasta IS NULL OR vigente_hasta > vigente_desde);

CREATE UNIQUE INDEX uq_restriccion_usuario_vigente
  ON restriccion_usuario (usuario_id, tipo)
  WHERE (vigente_hasta IS NULL);

ALTER TABLE lista_restriccion_interna
  ADD CONSTRAINT ck_lista_retiro_motivado CHECK (
        retirado_en IS NULL OR (motivo_retiro IS NOT NULL
        -- Sin persona solo lo que levanta el sistema (plazo abierto o deuda pagada): atribuírselo a alguien sería falso.
        AND (retirado_por IS NOT NULL OR motivo_retiro LIKE 'R-GAR-21: %' OR motivo_retiro LIKE 'R-GAR-22: %' OR motivo_retiro LIKE 'CU-27: %')));

-- R-GAR-06 · la devolución del fondo no inventa dinero
ALTER TABLE devolucion_fondo
  ADD CONSTRAINT ck_devolucion_no_negativa CHECK (monto_a_devolver >= 0),
  -- Lo unico que puede superar lo aportado al fondo es la parte de los recargos por atraso que sobraron.
  ADD CONSTRAINT ck_devolucion_hasta_lo_aportado CHECK (
        monto_a_devolver - COALESCE(monto_por_recargos, 0) <= monto_aportado),
  ADD CONSTRAINT ck_devolucion_cuadra CHECK (
        COALESCE(monto_por_recargos, 0) >= 0
        AND monto_a_devolver - COALESCE(monto_por_recargos, 0) = GREATEST(monto_aportado - monto_consumido, 0)),
  ADD CONSTRAINT ck_devolucion_retencion_motivada CHECK (
        estado <> 'RETENIDA' OR motivo_retencion IS NOT NULL);

CREATE UNIQUE INDEX uq_devolucion_fondo_participante
  ON devolucion_fondo (fondo_id, participante_id);

-- R-GAR-33 · repartir los recargos que sobraron pide dos personas: una prepara y otra autoriza.
ALTER TABLE reparto_de_recargos
  ADD CONSTRAINT ck_reparto_recargos_monto CHECK (monto > 0),
  ADD CONSTRAINT ck_reparto_recargos_firmas CHECK (
        (preparado_por IS NULL) = (preparado_en IS NULL)
    AND (autorizado_por IS NULL) = (autorizado_en IS NULL)
    AND (autorizado_por IS NULL OR (preparado_por IS NOT NULL AND autorizado_por <> preparado_por)));

CREATE OR REPLACE FUNCTION garantia.fn_gar_reparto_autorizado() RETURNS trigger AS $$
BEGIN
  IF COALESCE(NEW.monto_por_recargos, 0) > 0 AND NOT EXISTS (
       SELECT 1 FROM garantia.reparto_de_recargos r
        WHERE r.fondo_id = NEW.fondo_id AND r.autorizado_por IS NOT NULL
          AND r.monto >= NEW.monto_por_recargos + COALESCE((SELECT sum(d.monto_por_recargos) FROM garantia.devolucion_fondo d
                                                             WHERE d.fondo_id = NEW.fondo_id AND d.id <> NEW.id), 0)) THEN
    RAISE EXCEPTION 'R-GAR-33: el reparto de recargos del fondo % no esta autorizado por ese importe', NEW.fondo_id
      USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END
$$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_devolucion_reparto_autorizado
  BEFORE INSERT OR UPDATE ON devolucion_fondo
  FOR EACH ROW EXECUTE FUNCTION garantia.fn_gar_reparto_autorizado();

-- R-GAR-07 · una alerta abierta por causa, y el cierre lleva desenlace
CREATE UNIQUE INDEX uq_alerta_temprana_abierta
  ON alerta_temprana (usuario_id, COALESCE(grupo_id, '00000000-0000-0000-0000-000000000000'::uuid), codigo)
  WHERE (estado = 'ABIERTA');

ALTER TABLE alerta_riesgo
  ADD CONSTRAINT ck_alerta_riesgo_cierre CHECK (
        estado <> 'CERRADA' OR cerrada_en IS NOT NULL);

-- R-GAR-14 · un movimiento por fondo y clave. La clave se deriva del hecho disparador (tipo, referencia),
-- no del id del evento: el mismo hecho publicado dos veces con ids distintos sigue siendo uno.
-- Parcial porque las filas de antes (y las semillas de dev/volumen) no tienen clave; todo escritor
-- nuevo la escribe. Un SELECT previo no alcanza: entre el SELECT y el INSERT entra el duplicado
-- (regla 91.2.4). B-02 · EJEC1 2026-12-01.
CREATE UNIQUE INDEX IF NOT EXISTS uq_movimiento_fondo_clave
  ON movimiento_fondo (fondo_id, clave_idempotencia)
  WHERE clave_idempotencia IS NOT NULL;
-- R1-02 (REV-1): el UNIQUE parcial no frena a un escritor que omite la clave. El CHECK obliga a toda fila
-- NUEVA; NOT VALID deja sin validar las anteriores a la columna (regla 97.3.5: expandir, migrar, contraer).
-- R2-03: se agrega SOLO si no existe. Antes se reescribía (DROP + ADD NOT VALID) en cada aplicación y deshacía
-- un VALIDATE hecho después del backfill. Plan de contracción: REPORTE de EJEC1 § R2-03.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_movimiento_fondo_clave') THEN
    ALTER TABLE movimiento_fondo
      ADD CONSTRAINT ck_movimiento_fondo_clave CHECK (clave_idempotencia IS NOT NULL) NOT VALID;
  END IF;
END $$;

-- R-GAR-15 · un abono por deuda y clave. Hoy ningún caso de uso escribe abono_recuperacion: el índice
-- deja el lugar para la clave del escritor futuro.
-- Parcial porque las filas de antes (y las semillas de dev/volumen) no tienen clave; todo escritor
-- nuevo la escribe. Un SELECT previo no alcanza: entre el SELECT y el INSERT entra el duplicado
-- (regla 91.2.4). B-02 · EJEC1 2026-12-01.
CREATE UNIQUE INDEX IF NOT EXISTS uq_abono_recuperacion_clave
  ON abono_recuperacion (deuda_id, clave_idempotencia)
  WHERE clave_idempotencia IS NOT NULL;
-- R1-02 (REV-1): el UNIQUE parcial no frena a un escritor que omite la clave. El CHECK obliga a toda fila
-- NUEVA; NOT VALID deja sin validar las anteriores a la columna (regla 97.3.5: expandir, migrar, contraer).
-- R2-03: se agrega SOLO si no existe. Antes se reescribía (DROP + ADD NOT VALID) en cada aplicación y deshacía
-- un VALIDATE hecho después del backfill. Plan de contracción: REPORTE de EJEC1 § R2-03.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_abono_recuperacion_clave') THEN
    ALTER TABLE abono_recuperacion
      ADD CONSTRAINT ck_abono_recuperacion_clave CHECK (clave_idempotencia IS NOT NULL) NOT VALID;
  END IF;
END $$;

-- R-CON-09 · quién ve la tarea de un reclamo: el sistema y el cargo, salvo que sea quien reclama.
ALTER TABLE tarea_de_reclamo ENABLE ROW LEVEL SECURITY;
ALTER TABLE tarea_de_reclamo FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_tarea_de_reclamo_reservada ON tarea_de_reclamo
  FOR ALL TO rol_aplicacion
  USING (fn_seg_es_sistema() OR (fn_seg_rol_privilegiado() AND EXISTS (
           SELECT 1 FROM cumplimiento.reclamo_cliente r
            WHERE r.id = tarea_de_reclamo.reclamo_id AND r.usuario_id <> fn_seg_usuario_actual())))
  WITH CHECK (fn_seg_es_sistema() OR (fn_seg_rol_privilegiado() AND EXISTS (
           SELECT 1 FROM cumplimiento.reclamo_cliente r
            WHERE r.id = tarea_de_reclamo.reclamo_id AND r.usuario_id <> fn_seg_usuario_actual())));

-- R-GAR-19 · el reverso que llegó antes que su recargo. Solo lo escribe y lo lee el sistema (el consumidor de eventos): ni
-- una persona ni el backoffice tienen nada que hacer acá. Append-only: ver scripts/modelo.py.
CREATE UNIQUE INDEX IF NOT EXISTS uq_reverso_sin_recargo_original
  ON reverso_sin_recargo (transaccion_original_id);
ALTER TABLE reverso_sin_recargo ENABLE ROW LEVEL SECURITY;
ALTER TABLE reverso_sin_recargo FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_reverso_sin_recargo_lectura ON reverso_sin_recargo
  FOR SELECT TO rol_aplicacion USING (fn_seg_es_sistema());
CREATE POLICY pol_reverso_sin_recargo_alta ON reverso_sin_recargo
  FOR INSERT TO rol_aplicacion WITH CHECK (fn_seg_es_sistema());

-- R-BIL-50 · el reparto al terminar el grupo (CU-215)
CREATE UNIQUE INDEX IF NOT EXISTS uq_reparto_del_cierre_referencia
  ON reparto_del_cierre (tipo, referencia_id);
-- La tabla existe desde antes de ANULADO: CREATE TABLE no la toca y la lista vieja no lo admite.
ALTER TABLE reparto_del_cierre
  ADD CONSTRAINT ck_reparto_del_cierre_estado CHECK (estado IN ('PENDIENTE', 'PAGADO', 'ANULADO'));
ALTER TABLE reparto_del_cierre
  ADD CONSTRAINT ck_reparto_del_cierre_pagado CHECK (
    (estado = 'PAGADO') = (transaccion_id IS NOT NULL AND pagado_en IS NOT NULL)
    AND (estado = 'PENDIENTE' OR motivo_espera IS NULL)
  );
ALTER TABLE reparto_del_cierre ENABLE ROW LEVEL SECURITY;
ALTER TABLE reparto_del_cierre FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_reparto_del_cierre_lectura ON reparto_del_cierre
  FOR SELECT TO rol_aplicacion USING (fn_seg_es_sistema() OR usuario_id = fn_seg_usuario_actual());
CREATE POLICY pol_reparto_del_cierre_alta ON reparto_del_cierre
  FOR INSERT TO rol_aplicacion WITH CHECK (fn_seg_es_sistema());
CREATE POLICY pol_reparto_del_cierre_pago ON reparto_del_cierre
  FOR UPDATE TO rol_aplicacion USING (fn_seg_es_sistema()) WITH CHECK (fn_seg_es_sistema());

-- R-BIL-60 · una clave cerrada no se usa: «no se hizo y ya no se va a hacer» es definitivo
--
-- Quien no recibio respuesta pregunta por su clave. Si la operacion no esta, se cierra, y el pedido demorado que llegue despues no
-- entra. Al reves tambien: no se cierra la clave de algo que ya existe.
--
-- La carrera la decide la base: los dos disparadores toman el mismo candado antes de mirar, asi el segundo espera al primero y ve lo
-- que dejo. Sin eso, dos transacciones a la vez no se ven y quedaria cerrada y hecha. No depende de que el servicio tome el suyo.
--
-- Las funciones corren con los permisos de quien escribe, a proposito: la marca la ve cualquiera, y se cierra como sistema, que ve
-- las operaciones. Con los del dueno de la tabla, uno que no fuera superusuario no veria nada y dejaria pasar.
CREATE UNIQUE INDEX IF NOT EXISTS uq_clave_cerrada ON clave_cerrada (recurso, alcance, clave_idempotencia);
ALTER TABLE clave_cerrada ENABLE ROW LEVEL SECURITY;
ALTER TABLE clave_cerrada FORCE ROW LEVEL SECURITY;
-- Se ve siempre: una marca que la sesion no viera seria una clave que se puede usar. No dice nada de nadie: dos identificadores.
CREATE POLICY pol_clave_cerrada_lectura ON clave_cerrada
  FOR SELECT TO rol_aplicacion USING (true);
CREATE POLICY pol_clave_cerrada_alta ON clave_cerrada
  FOR INSERT TO rol_aplicacion WITH CHECK (fn_seg_es_sistema());

CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_clave_abierta() RETURNS trigger AS $$
DECLARE v_alcance TEXT;
BEGIN
  IF TG_TABLE_NAME = 'orden_retiro' THEN
    v_alcance := NEW.cuenta_billetera_id::text;
  ELSE
    v_alcance := COALESCE(NEW.iniciada_por, '00000000-0000-0000-0000-000000000000'::uuid)::text || '|' || NEW.origen_tipo;
  END IF;
  PERFORM pg_advisory_xact_lock(hashtextextended(concat_ws('|', 'R-BIL-60', TG_TABLE_NAME, v_alcance, NEW.clave_idempotencia), 0));
  IF EXISTS (SELECT 1 FROM nucleo_financiero.clave_cerrada c
              WHERE c.recurso = TG_TABLE_NAME AND c.alcance = v_alcance AND c.clave_idempotencia = NEW.clave_idempotencia) THEN
    RAISE EXCEPTION 'R-BIL-60: esa clave se cerro, la operacion ya no se hace' USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;
CREATE TRIGGER tg_orden_retiro_clave_abierta
  BEFORE INSERT ON orden_retiro
  FOR EACH ROW EXECUTE FUNCTION nucleo_financiero.fn_bil_clave_abierta();
CREATE TRIGGER tg_transaccion_clave_abierta
  BEFORE INSERT ON transaccion_billetera
  FOR EACH ROW EXECUTE FUNCTION nucleo_financiero.fn_bil_clave_abierta();

CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_clave_sin_usar() RETURNS trigger AS $$
DECLARE v_hecha BOOLEAN;
BEGIN
  PERFORM pg_advisory_xact_lock(hashtextextended(concat_ws('|', 'R-BIL-60', NEW.recurso, NEW.alcance, NEW.clave_idempotencia), 0));
  IF NEW.recurso = 'orden_retiro' THEN
    v_hecha := EXISTS (SELECT 1 FROM nucleo_financiero.orden_retiro o
                        WHERE o.cuenta_billetera_id = NEW.alcance::uuid AND o.clave_idempotencia = NEW.clave_idempotencia);
  ELSE
    v_hecha := EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera t
                        WHERE COALESCE(t.iniciada_por, '00000000-0000-0000-0000-000000000000'::uuid)
                                = split_part(NEW.alcance, '|', 1)::uuid
                          AND t.origen_tipo = split_part(NEW.alcance, '|', 2) AND t.clave_idempotencia = NEW.clave_idempotencia);
  END IF;
  IF v_hecha THEN
    RAISE EXCEPTION 'R-BIL-60: esa operacion ya se hizo, su clave no se cierra' USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;
CREATE TRIGGER tg_clave_cerrada_sin_usar
  BEFORE INSERT ON clave_cerrada
  FOR EACH ROW EXECUTE FUNCTION nucleo_financiero.fn_bil_clave_sin_usar();

-- R-BIL-61 · lo mismo que R-BIL-60, para el pago de una cuota, con el mismo candado en los dos disparadores.
CREATE UNIQUE INDEX IF NOT EXISTS uq_clave_de_pago_cerrada ON clave_de_pago_cerrada (obligacion_id, clave_idempotencia);
ALTER TABLE clave_de_pago_cerrada ENABLE ROW LEVEL SECURITY;
ALTER TABLE clave_de_pago_cerrada FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_clave_de_pago_cerrada_lectura ON clave_de_pago_cerrada
  FOR SELECT TO rol_aplicacion USING (true);
CREATE POLICY pol_clave_de_pago_cerrada_alta ON clave_de_pago_cerrada
  FOR INSERT TO rol_aplicacion WITH CHECK (fn_seg_es_sistema());

CREATE OR REPLACE FUNCTION aportes.fn_apo_clave_abierta() RETURNS trigger AS $$
BEGIN
  PERFORM pg_advisory_xact_lock(hashtextextended(concat_ws('|', 'R-BIL-61', NEW.obligacion_id, NEW.clave_idempotencia), 0));
  IF EXISTS (SELECT 1 FROM aportes.clave_de_pago_cerrada c
              WHERE c.obligacion_id = NEW.obligacion_id AND c.clave_idempotencia = NEW.clave_idempotencia) THEN
    RAISE EXCEPTION 'R-BIL-61: esa clave se cerro, el pago ya no se hace' USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;
CREATE TRIGGER tg_pago_clave_abierta
  BEFORE INSERT ON pago
  FOR EACH ROW EXECUTE FUNCTION aportes.fn_apo_clave_abierta();

CREATE OR REPLACE FUNCTION aportes.fn_apo_clave_sin_usar() RETURNS trigger AS $$
BEGIN
  PERFORM pg_advisory_xact_lock(hashtextextended(concat_ws('|', 'R-BIL-61', NEW.obligacion_id, NEW.clave_idempotencia), 0));
  IF EXISTS (SELECT 1 FROM aportes.pago p
              WHERE p.obligacion_id = NEW.obligacion_id AND p.clave_idempotencia = NEW.clave_idempotencia) THEN
    RAISE EXCEPTION 'R-BIL-61: ese pago ya existe, su clave no se cierra' USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;
CREATE TRIGGER tg_clave_de_pago_cerrada_sin_usar
  BEFORE INSERT ON clave_de_pago_cerrada
  FOR EACH ROW EXECUTE FUNCTION aportes.fn_apo_clave_sin_usar();

-- R-BIL-51 · lo devuelto de un movimiento, por todas las vias juntas, nunca supera su importe
--
-- `devolucion_de_movimiento` es el unico lugar donde se anota que un movimiento volvio: por un reembolso (CU-19), por un reverso
-- del operador (CU-14) o al terminar el grupo (CU-215). Vale para cualquier original: un aporte, una compra, un cobro por QR o
-- una transferencia. Una via nueva no necesita su propia regla: su transaccion (DEVOLUCION o REVERSO) no se confirma sin su fila,
-- y la fila no entra si no queda tanto por devolver.
--
-- Deshacer una devolucion la descuenta: lo que se habia devuelto se puede devolver otra vez, una sola.
-- La fila CIERRE cierra el movimiento: despues de ella no entra ninguna otra, tampoco si quedo en cero.
--
-- El candado consultivo es por el movimiento del que sale toda la cadena: dos vias a la vez se turnan, y la segunda ve la primera.
-- Lo que dejaron las puntas anteriores de esta regla, que nunca llegaron a dev: su disparador rechazaria todo reembolso.
DROP TRIGGER IF EXISTS tg_reembolso_con_su_aporte ON transaccion_billetera;
DROP TRIGGER IF EXISTS tg_reverso_de_aporte_abierto ON reverso_transaccion;
DROP TRIGGER IF EXISTS tg_devolucion_de_aporte_una_vez ON nucleo_financiero.devolucion_de_aporte;
DROP FUNCTION IF EXISTS nucleo_financiero.fn_bil_reembolso_con_su_aporte();
DROP FUNCTION IF EXISTS nucleo_financiero.fn_bil_reverso_de_aporte_abierto();
DROP FUNCTION IF EXISTS nucleo_financiero.fn_bil_devolver_una_vez();
DROP FUNCTION IF EXISTS nucleo_financiero.fn_bil_es_de_un_aporte_cerrado(UUID);
DROP FUNCTION IF EXISTS nucleo_financiero.fn_bil_aporte_vigente(UUID);
CREATE UNIQUE INDEX IF NOT EXISTS uq_devolucion_de_movimiento_cierre
  ON devolucion_de_movimiento (transaccion_original_id) WHERE via = 'CIERRE';
CREATE UNIQUE INDEX IF NOT EXISTS uq_devolucion_de_movimiento_transaccion
  ON devolucion_de_movimiento (transaccion_id) WHERE transaccion_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS ix_devolucion_de_movimiento_original
  ON devolucion_de_movimiento (transaccion_original_id);
ALTER TABLE devolucion_de_movimiento
  ADD CONSTRAINT ck_devolucion_de_movimiento_por_via CHECK (
    (via <> 'CIERRE' AND transaccion_id IS NOT NULL AND transaccion_id <> transaccion_original_id
      AND solicitud_retiro_id IS NULL AND monto > 0)
    OR (via = 'CIERRE' AND transaccion_id IS NULL AND solicitud_retiro_id IS NOT NULL)
  );
ALTER TABLE devolucion_de_movimiento ENABLE ROW LEVEL SECURITY;
ALTER TABLE devolucion_de_movimiento FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_devolucion_de_movimiento_lectura ON devolucion_de_movimiento
  FOR SELECT TO rol_aplicacion USING (fn_seg_es_sistema() OR fn_seg_rol_privilegiado());
CREATE POLICY pol_devolucion_de_movimiento_alta ON devolucion_de_movimiento
  FOR INSERT TO rol_aplicacion WITH CHECK (fn_seg_es_sistema() OR (via = 'REVERSO' AND fn_seg_rol_privilegiado()));

-- Lo devuelto antes de esta regla. Se anota como fue, tambien si se devolvio de mas: el disparador se crea despues.
DO $$ BEGIN
  INSERT INTO nucleo_financiero.devolucion_de_movimiento (transaccion_original_id, via, monto, moneda, transaccion_id, creado_en)
  SELECT DISTINCT a.id, 'REEMBOLSO', r.monto_total, r.moneda, r.id, r.registrada_en
    FROM nucleo_financiero.transaccion_billetera r
    JOIN nucleo_financiero.movimiento_billetera m ON m.transaccion_id = r.id
    JOIN nucleo_financiero.transaccion_billetera a
      ON a.origen_tipo = 'OBLIGACION_APORTE'
     AND a.clave_idempotencia = 'aporte-cobrado:' || substring(m.glosa FROM ' del pago ([0-9a-f-]{36})$')
   WHERE r.tipo = 'DEVOLUCION' AND r.clave_idempotencia LIKE 'reembolso-ejecutado:%'
     AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.devolucion_de_movimiento d WHERE d.transaccion_id = r.id);
  INSERT INTO nucleo_financiero.devolucion_de_movimiento (transaccion_original_id, via, monto, moneda, transaccion_id, creado_en)
  SELECT r.transaccion_original_id, 'REVERSO', t.monto_total, t.moneda, t.id, t.registrada_en
    FROM nucleo_financiero.reverso_transaccion r
    JOIN nucleo_financiero.transaccion_billetera t ON t.id = r.transaccion_reverso_id
   WHERE r.estado <> 'RECHAZADO'
     AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.devolucion_de_movimiento d WHERE d.transaccion_id = t.id);
END $$;

-- De donde sale una transaccion: ella misma, lo que devolvio, lo que esa habia devuelto, y asi hasta el original.
CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_cadena_del_movimiento(p_transaccion UUID)
RETURNS TABLE (id UUID, distancia INT) AS $$
  WITH RECURSIVE cadena AS (
    SELECT p_transaccion AS id, 0 AS distancia
    UNION ALL
    SELECT d.transaccion_original_id, c.distancia + 1
      FROM cadena c JOIN nucleo_financiero.devolucion_de_movimiento d ON d.transaccion_id = c.id
  )
  SELECT c.id, c.distancia FROM cadena c
$$ LANGUAGE sql SET search_path = pg_catalog, pg_temp;

-- Lo que queda de un movimiento despues de sus devoluciones (y de las que se deshicieron).
CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_vigente(p_transaccion UUID) RETURNS NUMERIC AS $$
  WITH RECURSIVE efecto AS (
    SELECT t.id, t.monto_total::numeric AS monto, 1 AS signo
      FROM nucleo_financiero.transaccion_billetera t WHERE t.id = p_transaccion AND t.estado = 'APLICADA'
    UNION ALL
    SELECT d.transaccion_id, d.monto, -e.signo
      FROM efecto e JOIN nucleo_financiero.devolucion_de_movimiento d ON d.transaccion_original_id = e.id
  )
  SELECT COALESCE(SUM(signo * monto), 0) FROM efecto
$$ LANGUAGE sql SET search_path = pg_catalog, pg_temp;

-- Lo que un reverso sin saldo dejo como restitucion (CU-14, CU-245): no movio plata, pero ya se anoto que se debe. Cuenta este
-- pendiente o cerrada; solo un reverso RECHAZADO deja de contar.
CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_restituido(p_transaccion UUID) RETURNS NUMERIC AS $$
  SELECT COALESCE(SUM(r.monto_reversado), 0) FROM nucleo_financiero.reverso_transaccion r
   WHERE r.transaccion_original_id = p_transaccion AND r.transaccion_reverso_id IS NULL AND r.estado <> 'RECHAZADO'
$$ LANGUAGE sql SET search_path = pg_catalog, pg_temp;

-- Si el movimiento ya se devolvio al terminar un grupo, o es el pago de ese reparto.
CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_devuelto_al_cierre(p_transaccion UUID) RETURNS BOOLEAN AS $$
  SELECT EXISTS (
    SELECT 1 FROM nucleo_financiero.fn_bil_cadena_del_movimiento(p_transaccion) c
     WHERE EXISTS (SELECT 1 FROM nucleo_financiero.devolucion_de_movimiento d
                    WHERE d.transaccion_original_id = c.id AND d.via = 'CIERRE')
        OR EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera t
                    WHERE t.id = c.id AND t.clave_idempotencia LIKE 'reparto-del-cierre:%'))
$$ LANGUAGE sql SET search_path = pg_catalog, pg_temp;

-- Cuanto se puede devolver todavia. Deshacer un reverso vuelve a poner lo que ese reverso habia sacado de su origen, dos
-- pasos atras: ahi tambien tiene que quedar.
CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_devolvible(p_transaccion UUID) RETURNS NUMERIC AS $$
  SELECT CASE WHEN nucleo_financiero.fn_bil_devuelto_al_cierre(p_transaccion) THEN 0
              ELSE GREATEST(MIN(nucleo_financiero.fn_bil_vigente(c.id) - nucleo_financiero.fn_bil_restituido(c.id)), 0) END
    FROM nucleo_financiero.fn_bil_cadena_del_movimiento(p_transaccion) c
   WHERE c.distancia % 2 = 0
$$ LANGUAGE sql SET search_path = pg_catalog, pg_temp;

CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_devolver_sin_pasarse() RETURNS trigger AS $$
DECLARE
  v_origen UUID;
BEGIN
  SELECT c.id INTO v_origen FROM nucleo_financiero.fn_bil_cadena_del_movimiento(NEW.transaccion_original_id) c
   ORDER BY c.distancia DESC LIMIT 1;
  PERFORM pg_advisory_xact_lock(hashtextextended('movimiento:' || v_origen::text, 0));
  IF NOT EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera t
                  WHERE t.id = NEW.transaccion_original_id AND t.moneda = NEW.moneda) THEN
    RAISE EXCEPTION 'R-BIL-51: la devolucion no va en la moneda del movimiento %', NEW.transaccion_original_id;
  END IF;
  IF EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera t
              WHERE t.id = NEW.transaccion_original_id AND t.clave_idempotencia LIKE 'reverso-de-cuota-por-qr:%') THEN
    RAISE EXCEPTION 'R-BIL-51: lo que entro a la persona por el reverso de una cuota no se vuelve a devolver';
  END IF;
  IF nucleo_financiero.fn_bil_devuelto_al_cierre(NEW.transaccion_original_id) THEN
    RAISE EXCEPTION 'R-BIL-51: el movimiento % ya se devolvio al terminar su grupo', NEW.transaccion_original_id;
  END IF;
  IF NEW.monto > nucleo_financiero.fn_bil_devolvible(NEW.transaccion_original_id) THEN
    RAISE EXCEPTION 'R-BIL-51: se devolveria mas de lo que queda del movimiento %', NEW.transaccion_original_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_devolucion_de_movimiento_sin_pasarse
  BEFORE INSERT ON devolucion_de_movimiento
  FOR EACH ROW EXECUTE FUNCTION nucleo_financiero.fn_bil_devolver_sin_pasarse();

-- Una restitucion tambien compromete la plata del movimiento: toma el mismo candado que una devolucion, asi un reembolso y un
-- reverso sin saldo a la vez no la comprometen dos veces.
CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_restituir_sin_pasarse() RETURNS trigger AS $$
DECLARE
  v_origen UUID;
BEGIN
  SELECT c.id INTO v_origen FROM nucleo_financiero.fn_bil_cadena_del_movimiento(NEW.transaccion_original_id) c
   ORDER BY c.distancia DESC LIMIT 1;
  PERFORM pg_advisory_xact_lock(hashtextextended('movimiento:' || v_origen::text, 0));
  IF NEW.monto_reversado > nucleo_financiero.fn_bil_devolvible(NEW.transaccion_original_id) THEN
    RAISE EXCEPTION 'R-BIL-51: se deberia mas de lo que queda del movimiento %', NEW.transaccion_original_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

DROP TRIGGER IF EXISTS tg_restitucion_sin_pasarse ON reverso_transaccion;
CREATE TRIGGER tg_restitucion_sin_pasarse
  BEFORE INSERT ON reverso_transaccion
  FOR EACH ROW WHEN (NEW.transaccion_reverso_id IS NULL AND NEW.estado <> 'RECHAZADO')
  EXECUTE FUNCTION nucleo_financiero.fn_bil_restituir_sin_pasarse();

-- Una devolucion que no dice de que movimiento sale no se descontaria: al confirmar tiene que estar su fila, por su importe.
-- Quedan afuera la devolucion del fondo de garantia y el pago del reparto, que no devuelven un movimiento sino un saldo: cada
-- una tiene su propia unicidad (por beneficiario, y R-BIL-50).
CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_devolucion_con_su_origen() RETURNS trigger AS $$
BEGIN
  -- La segunda transaccion del reverso de una cuota por QR: no devuelve otra vez el movimiento, pasa al saldo de la persona lo
  -- que ese reverso dejo en la custodia. Solo vale con el reverso de ESE cobro, por ese importe, y la clave es unica.
  IF NEW.tipo = 'DEVOLUCION' AND NEW.clave_idempotencia LIKE 'reverso-de-cuota-por-qr:%'
     AND EXISTS (SELECT 1 FROM nucleo_financiero.devolucion_de_movimiento d
                  WHERE d.transaccion_original_id = substring(NEW.clave_idempotencia FROM 25)::uuid AND d.via = 'REVERSO'
                    AND d.monto = NEW.monto_total AND d.moneda = NEW.moneda) THEN
    RETURN NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM nucleo_financiero.devolucion_de_movimiento d
                  WHERE d.transaccion_id = NEW.id AND d.monto = NEW.monto_total AND d.moneda = NEW.moneda) THEN
    RAISE EXCEPTION 'R-BIL-51: la devolucion % no dice de que movimiento sale', NEW.id;
  END IF;
  RETURN NULL;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE CONSTRAINT TRIGGER tg_devolucion_con_su_origen
  AFTER INSERT ON transaccion_billetera
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW WHEN (NEW.tipo IN ('DEVOLUCION', 'REVERSO')
                     AND NEW.clave_idempotencia NOT LIKE 'fondo-devuelto:%'
                     AND NEW.clave_idempotencia NOT LIKE 'reparto-del-cierre:%'
                     -- R-GAR-34: la partida a aclarar devuelve un saldo sin imputar; su unicidad es por partida.
                     AND NEW.clave_idempotencia NOT LIKE 'partida-devuelta:%')
  EXECUTE FUNCTION nucleo_financiero.fn_bil_devolucion_con_su_origen();

-- ALR-35 · cuantos movimientos ya volvieron de mas, y cuantas devoluciones no dicen de que movimiento salen. Tiene que dar cero. Se
-- calcula en el momento: no depende de un trabajo que pueda dejar de correr. No dice cuales ni cuanto; la lista la saca una persona
-- de Tesoreria con la consulta de la guia, y nada se corrige solo.
CREATE OR REPLACE FUNCTION fn_ops_devoluciones_de_mas() RETURNS INTEGER AS $$
  SELECT ((SELECT count(*) FROM (SELECT DISTINCT d.transaccion_original_id AS id FROM nucleo_financiero.devolucion_de_movimiento d) o
            WHERE nucleo_financiero.fn_bil_vigente(o.id) - nucleo_financiero.fn_bil_restituido(o.id) < 0)
        + (SELECT count(*) FROM nucleo_financiero.transaccion_billetera t
            WHERE t.tipo IN ('DEVOLUCION', 'REVERSO') AND t.clave_idempotencia NOT LIKE 'fondo-devuelto:%'
              AND t.clave_idempotencia NOT LIKE 'reparto-del-cierre:%'
              AND t.clave_idempotencia NOT LIKE 'partida-devuelta:%'
              AND NOT (t.tipo = 'DEVOLUCION' AND t.clave_idempotencia LIKE 'reverso-de-cuota-por-qr:%')
              AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.devolucion_de_movimiento d WHERE d.transaccion_id = t.id)))::integer
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;
REVOKE ALL ON FUNCTION fn_ops_devoluciones_de_mas() FROM PUBLIC;
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'rol_alarmas') THEN
    GRANT EXECUTE ON FUNCTION fn_ops_devoluciones_de_mas() TO rol_alarmas;
  END IF;
END $$;

-- R-BIL-53 · un reverso no se deshace. Los que ya existan quedan como estan. Un tipo entra a la lista de permitidos recien cuando
-- una prueba muestra que billetera, libro y servicio dueño vuelven atras juntos; hoy ninguno la tiene y la lista esta vacia.
CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_reverso_queda() RETURNS trigger AS $$
BEGIN
  IF EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera t
              WHERE t.id = NEW.transaccion_original_id AND t.tipo = 'REVERSO') THEN
    RAISE EXCEPTION 'R-BIL-53: un reverso no se deshace; se registra la operacion de nuevo';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

DROP TRIGGER IF EXISTS tg_reverso_de_cuota_queda ON reverso_transaccion;
DROP FUNCTION IF EXISTS nucleo_financiero.fn_bil_reverso_de_cuota_queda();
DROP FUNCTION IF EXISTS nucleo_financiero.fn_bil_cuota_de_un_reverso(UUID);
CREATE TRIGGER tg_reverso_queda
  BEFORE INSERT OR UPDATE OF transaccion_original_id ON reverso_transaccion
  FOR EACH ROW EXECUTE FUNCTION nucleo_financiero.fn_bil_reverso_queda();

-- R-BIL-65 · el permiso de una sola devolución de un negocio frenado: dos personas, lo pedido no se edita, se usa una
-- vez y no se borra. La unicidad por solicitud la pone el indice de la tabla.
ALTER TABLE liberacion_de_devolucion DROP CONSTRAINT IF EXISTS ck_liberacion_devolucion_dos_personas;
ALTER TABLE liberacion_de_devolucion DROP CONSTRAINT IF EXISTS ck_liberacion_devolucion_aprobada;
ALTER TABLE liberacion_de_devolucion
  ADD CONSTRAINT ck_liberacion_devolucion_dos_personas CHECK (aprobada_por IS NULL OR aprobada_por <> pedida_por),
  ADD CONSTRAINT ck_liberacion_devolucion_aprobada CHECK (
      (aprobada_por IS NULL) = (aprobada_en IS NULL) AND (usada_en IS NULL OR aprobada_por IS NOT NULL));

CREATE OR REPLACE FUNCTION nucleo_financiero.tg_liberacion_de_devolucion() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'R-BIL-65: un permiso de devolucion no se borra';
  END IF;
  IF TG_OP = 'INSERT' THEN
    IF NEW.aprobada_por IS NOT NULL OR NEW.usada_en IS NOT NULL THEN
      RAISE EXCEPTION 'R-BIL-65: un permiso nace pedido: lo aprueba otra persona';
    END IF;
    RETURN NEW;
  END IF;
  IF OLD.usada_en IS NOT NULL THEN
    RAISE EXCEPTION 'R-BIL-65: un permiso usado no cambia';
  END IF;
  IF ROW(NEW.solicitud_reverso_id, NEW.socio_comercial_id, NEW.motivo, NEW.pedida_por, NEW.pedida_en)
       IS DISTINCT FROM ROW(OLD.solicitud_reverso_id, OLD.socio_comercial_id, OLD.motivo, OLD.pedida_por, OLD.pedida_en)
     OR (OLD.aprobada_por IS NOT NULL
         AND ROW(NEW.aprobada_por, NEW.aprobada_en) IS DISTINCT FROM ROW(OLD.aprobada_por, OLD.aprobada_en)) THEN
    RAISE EXCEPTION 'R-BIL-65: lo pedido y lo aprobado no se editan';
  END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS tg_liberacion_de_devolucion ON liberacion_de_devolucion;
CREATE TRIGGER tg_liberacion_de_devolucion BEFORE INSERT OR UPDATE OR DELETE ON liberacion_de_devolucion
  FOR EACH ROW EXECUTE FUNCTION nucleo_financiero.tg_liberacion_de_devolucion();

-- R-BIL-65 · lo firmado es una devolución concreta: con permiso pedido, la solicitud no cambia de transacción.
CREATE OR REPLACE FUNCTION nucleo_financiero.tg_solicitud_con_permiso() RETURNS trigger LANGUAGE plpgsql
  SECURITY DEFINER SET search_path = pg_catalog, pg_temp AS $$
BEGIN
  IF NEW.transaccion_original_id IS DISTINCT FROM OLD.transaccion_original_id
     AND EXISTS (SELECT 1 FROM nucleo_financiero.liberacion_de_devolucion l WHERE l.solicitud_reverso_id = OLD.id) THEN
    RAISE EXCEPTION 'R-BIL-65: la transaccion de una solicitud con permiso no se cambia';
  END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS tg_solicitud_con_permiso ON solicitud_reverso;
CREATE TRIGGER tg_solicitud_con_permiso BEFORE UPDATE ON solicitud_reverso
  FOR EACH ROW EXECUTE FUNCTION nucleo_financiero.tg_solicitud_con_permiso();

-- R-BIL-62 y R-BIL-63 · cerrar una restitución: un reverso autorizado que no movió plata porque ya se había gastado (CU-245)
--
-- Lo que falta sale de los actos AUTORIZADOS y de nada más: lo recuperado y lo asumido lo bajan, una corrección de eso lo vuelve a subir.
-- Un acuerdo no lo mueve, y corregirlo tampoco.
-- Cero si el reverso sí movió plata. Es la única definición: la usan el servicio, los listados y la alarma.
CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_restitucion_pendiente(p_reverso UUID) RETURNS NUMERIC AS $$
  SELECT CASE WHEN r.estado = 'EJECUTADO' AND r.transaccion_reverso_id IS NULL
              THEN r.monto_reversado - COALESCE((
                SELECT sum(CASE WHEN COALESCE(c.tipo, a.tipo) = 'ACUERDO' THEN 0 WHEN a.tipo = 'CORRECCION' THEN -a.monto ELSE a.monto END)
                  FROM nucleo_financiero.acto_de_restitucion a
                  LEFT JOIN nucleo_financiero.acto_de_restitucion c ON c.id = a.corrige_id
                 WHERE a.reverso_transaccion_id = r.id AND a.estado = 'AUTORIZADO'), 0)
              ELSE 0 END
    FROM nucleo_financiero.reverso_transaccion r WHERE r.id = p_reverso
$$ LANGUAGE sql STABLE SET search_path = pg_catalog, pg_temp;

-- El acuerdo vigente va al día si lo pagado desde que se autorizó cubre las cuotas vencidas, con su tolerancia. Sin acuerdo: falso.
CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_acuerdo_al_dia(p_reverso UUID, p_hoy DATE) RETURNS BOOLEAN AS $$
  SELECT COALESCE((
    SELECT COALESCE((SELECT sum(c.monto) FROM nucleo_financiero.cuota_de_restitucion c
                      WHERE c.acto_id = ac.id AND c.vence_en + ac.tolerancia_dias < p_hoy), 0)
           <= ac.monto - nucleo_financiero.fn_bil_restitucion_pendiente(p_reverso)
      FROM nucleo_financiero.acto_de_restitucion ac
     WHERE ac.reverso_transaccion_id = p_reverso AND ac.tipo = 'ACUERDO' AND ac.estado = 'AUTORIZADO'
       AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.acto_de_restitucion x
                        WHERE x.corrige_id = ac.id AND x.estado = 'AUTORIZADO')
     ORDER BY ac.resuelto_en DESC LIMIT 1), FALSE)
$$ LANGUAGE sql STABLE SET search_path = pg_catalog, pg_temp;

ALTER TABLE acto_de_restitucion
  ADD CONSTRAINT ck_acto_restitucion_monto CHECK (monto > 0),
  ADD CONSTRAINT ck_acto_restitucion_cuatro_ojos CHECK (
        estado <> 'AUTORIZADO' OR (resuelto_por IS NOT NULL AND resuelto_por <> solicitado_por)),
  ADD CONSTRAINT ck_acto_restitucion_fin CHECK (
        (estado = 'SOLICITADO') = (resuelto_en IS NULL)
    AND (estado = 'RECHAZADO') = (motivo_rechazo IS NOT NULL)),
  ADD CONSTRAINT ck_acto_restitucion_asiento CHECK (
        (asiento_id IS NOT NULL) = (estado = 'AUTORIZADO' AND tipo IN ('RECUPERADA', 'PAGO', 'ASUMIDA'))
     OR (tipo = 'CORRECCION' AND (estado = 'AUTORIZADO' OR asiento_id IS NULL))),
  ADD CONSTRAINT ck_acto_restitucion_forma CHECK (
        (tipo IN ('RECUPERADA', 'PAGO')) = (recibido_en IS NOT NULL)
    AND (tipo = 'ACUERDO') = (tolerancia_dias IS NOT NULL)
    AND (tipo = 'CORRECCION') = (corrige_id IS NOT NULL)
    AND (tolerancia_dias IS NULL OR tolerancia_dias BETWEEN 0 AND 30));

ALTER TABLE cuota_de_restitucion
  ADD CONSTRAINT ck_cuota_restitucion_monto CHECK (monto > 0 AND numero > 0);

CREATE UNIQUE INDEX IF NOT EXISTS uq_acto_restitucion_vivo
  ON acto_de_restitucion (reverso_transaccion_id) WHERE estado = 'SOLICITADO';

-- El candado va por el reverso: dos actos a la vez sobre la misma deuda se ven. SECURITY DEFINER de alcance mínimo, como R-BIL-46:
-- compara personas y sumas sin depender de las políticas de fila de la sesión.
CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_acto_de_restitucion() RETURNS trigger AS $$
DECLARE
  v_reverso nucleo_financiero.reverso_transaccion%ROWTYPE;
  v_corregido nucleo_financiero.acto_de_restitucion%ROWTYPE;
  v_moneda TEXT;
  v_falta NUMERIC;
  v_persona UUID;
BEGIN
  PERFORM pg_advisory_xact_lock(hashtextextended('restitucion|' || NEW.reverso_transaccion_id, 0::bigint));
  IF TG_OP = 'UPDATE' THEN
    IF OLD.estado <> 'SOLICITADO' THEN
      RAISE EXCEPTION 'R-BIL-62: un acto resuelto no se edita: se corrige con otro';
    END IF;
    IF (to_jsonb(NEW) - ARRAY['estado', 'resuelto_por', 'resuelto_en', 'motivo_rechazo', 'asiento_id'])
       IS DISTINCT FROM (to_jsonb(OLD) - ARRAY['estado', 'resuelto_por', 'resuelto_en', 'motivo_rechazo', 'asiento_id']) THEN
      RAISE EXCEPTION 'R-BIL-62: lo pedido no se edita: se rechaza y se pide de nuevo';
    END IF;
    IF NEW.estado = 'RECHAZADO' THEN
      RETURN NEW;
    END IF;
  ELSIF NEW.estado <> 'SOLICITADO' THEN
    RAISE EXCEPTION 'R-BIL-62: un acto nace pedido: lo autoriza otra persona';
  END IF;

  SELECT * INTO v_reverso FROM nucleo_financiero.reverso_transaccion WHERE id = NEW.reverso_transaccion_id;
  FOREACH v_persona IN ARRAY array_remove(ARRAY[NEW.solicitado_por, NEW.resuelto_por], NULL) LOOP
    IF v_persona = v_reverso.autorizada_por
       OR EXISTS (SELECT 1 FROM nucleo_financiero.solicitud_reverso s
                   WHERE s.reverso_transaccion_id = v_reverso.id AND s.solicitada_por = v_persona)
       OR nucleo_financiero.fn_bil_tiene_billetera_en(v_reverso.transaccion_original_id, v_persona) THEN
      RAISE EXCEPTION 'R-BIL-62: quien participo en el reverso % no cierra su restitucion', v_reverso.id;
    END IF;
  END LOOP;

  SELECT trim(t.moneda) INTO v_moneda FROM nucleo_financiero.transaccion_billetera t WHERE t.id = v_reverso.transaccion_original_id;
  IF trim(NEW.moneda) <> v_moneda THEN
    RAISE EXCEPTION 'R-BIL-63: la restitucion no va en la moneda del reverso';
  END IF;
  v_falta := nucleo_financiero.fn_bil_restitucion_pendiente(v_reverso.id);
  IF NEW.tipo = 'CORRECCION' THEN
    SELECT * INTO v_corregido FROM nucleo_financiero.acto_de_restitucion WHERE id = NEW.corrige_id;
    IF v_corregido.reverso_transaccion_id <> v_reverso.id OR v_corregido.estado <> 'AUTORIZADO'
       OR v_corregido.tipo = 'CORRECCION' OR v_corregido.monto <> NEW.monto
       OR EXISTS (SELECT 1 FROM nucleo_financiero.acto_de_restitucion x
                   WHERE x.corrige_id = NEW.corrige_id AND x.id <> NEW.id AND x.estado <> 'RECHAZADO') THEN
      RAISE EXCEPTION 'R-BIL-63: se corrige entero, una vez, un acto autorizado de la misma restitucion';
    END IF;
    IF NEW.estado = 'AUTORIZADO' AND (NEW.asiento_id IS NULL) <> (v_corregido.asiento_id IS NULL) THEN
      RAISE EXCEPTION 'R-BIL-62: corregir lo que movio el libro lleva su contra-asiento';
    END IF;
  ELSIF NEW.monto > v_falta OR (NEW.tipo <> 'PAGO' AND NEW.monto <> v_falta) THEN
    RAISE EXCEPTION 'R-BIL-63: el importe no coincide con lo que falta de la restitucion %', v_reverso.id;
  END IF;
  IF NEW.tipo IN ('RECUPERADA', 'PAGO') THEN
    PERFORM pg_advisory_xact_lock(hashtextextended('restitucion-constancia|' || lower(btrim(NEW.comprobante)), 0::bigint));
    IF EXISTS (SELECT 1 FROM nucleo_financiero.acto_de_restitucion a
                WHERE a.id <> NEW.id AND a.tipo IN ('RECUPERADA', 'PAGO') AND a.estado <> 'RECHAZADO'
                  AND lower(btrim(a.comprobante)) = lower(btrim(NEW.comprobante))
                  AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.acto_de_restitucion x
                                   WHERE x.corrige_id = a.id AND x.estado = 'AUTORIZADO')) THEN
      RAISE EXCEPTION 'R-BIL-63: esa constancia ya respalda otro pago';
    END IF;
  END IF;
  IF NEW.tipo = 'ACUERDO' AND TG_OP = 'UPDATE' AND NEW.monto <> COALESCE((
       SELECT sum(c.monto) FROM nucleo_financiero.cuota_de_restitucion c WHERE c.acto_id = NEW.id), 0) THEN
    RAISE EXCEPTION 'R-BIL-63: las cuotas del acuerdo no suman lo que falta';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

CREATE TRIGGER tg_acto_de_restitucion
  BEFORE INSERT OR UPDATE ON acto_de_restitucion
  FOR EACH ROW EXECUTE FUNCTION nucleo_financiero.fn_bil_acto_de_restitucion();

-- Las cuotas se escriben con su acuerdo, antes de que alguien lo resuelva.
CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_cuota_de_restitucion() RETURNS trigger AS $$
BEGIN
  IF TG_OP <> 'INSERT' OR NOT EXISTS (
       SELECT 1 FROM nucleo_financiero.acto_de_restitucion a
        WHERE a.id = NEW.acto_id AND a.tipo = 'ACUERDO' AND a.estado = 'SOLICITADO') THEN
    RAISE EXCEPTION 'R-BIL-62: las cuotas de un acuerdo no se cambian: se pide otro';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_cuota_de_restitucion
  BEFORE INSERT OR UPDATE OR DELETE ON cuota_de_restitucion
  FOR EACH ROW EXECUTE FUNCTION nucleo_financiero.fn_bil_cuota_de_restitucion();

CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_acto_no_se_borra() RETURNS trigger AS $$
BEGIN
  RAISE EXCEPTION 'R-BIL-62: un acto de restitucion no se borra';
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_acto_de_restitucion_sin_borrado
  BEFORE DELETE ON acto_de_restitucion
  FOR EACH ROW EXECUTE FUNCTION nucleo_financiero.fn_bil_acto_no_se_borra();

-- R-BIL-52 · un solo cierre por grupo (CU-215)
CREATE UNIQUE INDEX IF NOT EXISTS uq_cierre_de_grupo_grupo
  ON cierre_de_grupo (grupo_id);
CREATE INDEX IF NOT EXISTS ix_cierre_de_grupo_por_mirar
  ON cierre_de_grupo (recibido_en, id) WHERE estado = 'ESPERA_ENTREGAS' OR queda_sin_dueno > 0;
ALTER TABLE cierre_de_grupo ENABLE ROW LEVEL SECURITY;
ALTER TABLE cierre_de_grupo FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_cierre_de_grupo_lectura ON cierre_de_grupo
  FOR SELECT TO rol_aplicacion USING (fn_seg_es_sistema());
CREATE POLICY pol_cierre_de_grupo_alta ON cierre_de_grupo
  FOR INSERT TO rol_aplicacion WITH CHECK (fn_seg_es_sistema());
CREATE POLICY pol_cierre_de_grupo_cambio ON cierre_de_grupo
  FOR UPDATE TO rol_aplicacion USING (fn_seg_es_sistema()) WITH CHECK (fn_seg_es_sistema());
-- R-GAR-21 · sin constancia del aviso el plazo no corre (regla 91.4). La escribe solo el sistema, al recibir de
-- notificaciones que el aviso quedó guardado; la lee el titular del expediente o quien lo gestiona. Una que valga por
-- origen (lo exige tg_constancia_con_fecha_posible) y la tabla es append-only (scripts/modelo.py). Con dos, vale el
-- límite más tardío.
DROP INDEX IF EXISTS garantia.uq_constancia_aviso_expediente_tipo;
CREATE UNIQUE INDEX IF NOT EXISTS uq_constancia_aviso_expediente_guardado
  ON constancia_aviso_expediente (registro_id, tipo, origen, guardado_en);
-- La tabla ya existe en las bases de antes, con dos tipos: APELACION_RESUELTA es la constancia de que supo del rechazo.
ALTER TABLE constancia_aviso_expediente
  ADD CONSTRAINT ck_constancia_aviso_expediente_tipo
  CHECK (tipo IN ('APELACION_RESUELTA', 'DESCARGO_HABILITADO', 'DESCARGO_RESUELTO'));
ALTER TABLE constancia_aviso_expediente
  ADD CONSTRAINT ck_constancia_aviso_limite_posterior CHECK (limite > guardado_en AND limite > registrada_en);
ALTER TABLE constancia_aviso_expediente ENABLE ROW LEVEL SECURITY;
ALTER TABLE constancia_aviso_expediente FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_constancia_aviso_expediente_lectura ON constancia_aviso_expediente
  FOR SELECT TO rol_aplicacion
  USING (fn_seg_rol_privilegiado() OR fn_seg_es_sistema() OR EXISTS (
           SELECT 1 FROM garantia.registro_incumplimiento r
            WHERE r.id = constancia_aviso_expediente.registro_id AND r.usuario_id = fn_seg_usuario_actual()));
CREATE POLICY pol_constancia_aviso_expediente_alta ON constancia_aviso_expediente
  FOR INSERT TO rol_aplicacion WITH CHECK (fn_seg_es_sistema());

-- R-GAR-22 · quien no puede entrar a su cuenta no puede defenderse, y a quien no puede pagar no se lo castiga por no pagar: el
-- plazo se frena. Lo avisa identidad
-- y lo escribe solo el sistema; vale el cambio más nuevo por `desde`, aunque los mensajes lleguen desordenados.
CREATE UNIQUE INDEX IF NOT EXISTS uq_acceso_de_persona_cambio
  ON acceso_de_persona (usuario_id, desde, acceso);
ALTER TABLE acceso_de_persona
  ADD CONSTRAINT ck_acceso_de_persona_no_futuro CHECK (desde <= registrada_en + interval '1 minute');
ALTER TABLE acceso_de_persona ENABLE ROW LEVEL SECURITY;
ALTER TABLE acceso_de_persona FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_acceso_de_persona_lectura ON acceso_de_persona
  FOR SELECT TO rol_aplicacion
  USING (fn_seg_rol_privilegiado() OR fn_seg_es_sistema() OR usuario_id = fn_seg_usuario_actual());
CREATE POLICY pol_acceso_de_persona_alta ON acceso_de_persona
  FOR INSERT TO rol_aplicacion WITH CHECK (fn_seg_es_sistema());

-- R-GAR-31 · lo que `aportes` avisó de una cuota y todavía no se resolvió. Lo escribe y lo lee solo el sistema.
CREATE UNIQUE INDEX IF NOT EXISTS uq_aviso_de_mora_obligacion
  ON aviso_de_mora (obligacion_id);
CREATE INDEX IF NOT EXISTS ix_aviso_de_mora_por_retomar
  ON aviso_de_mora (proximo_intento_en, id) WHERE estado IN ('PENDIENTE', 'POR_CONFIRMAR');
ALTER TABLE aviso_de_mora
  ADD CONSTRAINT ck_aviso_de_mora_por_confirmar CHECK (estado <> 'POR_CONFIRMAR' OR registro_id IS NOT NULL),
  ADD CONSTRAINT ck_aviso_de_mora_espera_con_fecha CHECK ((espera IS NULL OR espera = 'GRACIA') = (esperando_desde IS NULL));
ALTER TABLE aviso_de_mora ENABLE ROW LEVEL SECURITY;
ALTER TABLE aviso_de_mora FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_aviso_de_mora_lectura ON aviso_de_mora
  FOR SELECT TO rol_aplicacion USING (fn_seg_es_sistema());
CREATE POLICY pol_aviso_de_mora_alta ON aviso_de_mora
  FOR INSERT TO rol_aplicacion WITH CHECK (fn_seg_es_sistema());
CREATE POLICY pol_aviso_de_mora_cambio ON aviso_de_mora
  FOR UPDATE TO rol_aplicacion USING (fn_seg_es_sistema()) WITH CHECK (fn_seg_es_sistema());

-- Ese expediente se abrió solo y falta confirmar que la cuota se debe. La usa quien lee con la sesión de la persona, que no ve
-- la tabla: por eso SECURITY DEFINER, y contesta una sola pregunta.
CREATE OR REPLACE FUNCTION garantia.fn_gar_sin_confirmar(expediente UUID) RETURNS boolean AS $$
  SELECT EXISTS (SELECT 1 FROM garantia.aviso_de_mora a WHERE a.registro_id = expediente AND a.estado = 'POR_CONFIRMAR')
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-70: cuántos avisos llevan más de un día sin poder resolverse, o sin que nadie los retome. Tiene que dar cero. Los
-- que esperan el fin de una gracia no cuentan. No dice de quién ni cuánto.
CREATE OR REPLACE FUNCTION fn_ops_avisos_de_mora_demorados() RETURNS INTEGER AS $$
  SELECT count(*)::integer FROM garantia.aviso_de_mora
   WHERE estado IN ('PENDIENTE', 'POR_CONFIRMAR')
     AND (esperando_desde < now() - interval '1 day' OR proximo_intento_en < now() - interval '1 day')
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;
REVOKE ALL ON FUNCTION fn_ops_avisos_de_mora_demorados() FROM PUBLIC;
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'rol_alarmas') THEN
    GRANT EXECUTE ON FUNCTION fn_ops_avisos_de_mora_demorados() TO rol_alarmas;
  END IF;
END $$;

-- Cuándo estuvo frenado el plazo de un expediente, y por qué. Es la única definición: la usan el servicio y los triggers.
--   · SIN_ACCESO: la persona no podía entrar a su cuenta (bloqueo de seguridad).
--   · VENCIO_SUSPENDIDA: la cuota venció con la cuenta suspendida, que no puede verla ni pagarla (403).
--   · SUSPENDIDA: venció antes, pero suspendida tampoco la puede pagar. Es una pausa: al volver le quedan los días hábiles que
--     tenía. En los otros dos casos el plazo empieza entero.
-- PROVISORIO lo de la cuenta suspendida, hasta que el dueño del producto decida si puede pagar: si puede, se quita la
-- condición `OR a.acceso = 'RESTRINGIDO'` y nada más.
-- El último día para pagar (fin de la gracia, de donde cuenta `aportes`) es `detectado_en - dias_mora_al_detectar`, en fecha de
-- Bolivia; basta con que ese día, a cualquier hora, haya estado suspendida.
-- `hasta` infinity: sigue frenado. Cambios seguidos sin poder responder son un solo período.
CREATE OR REPLACE FUNCTION garantia.fn_gar_frenos(expediente UUID)
RETURNS TABLE (desde TIMESTAMPTZ, hasta TIMESTAMPTZ, porque TEXT) AS $$
  WITH cambios AS (
    SELECT a.acceso, a.desde, (a.acceso = 'NINGUNO' OR a.acceso = 'RESTRINGIDO') AS frena,
           COALESCE(lead(a.desde) OVER w, 'infinity') AS fin, a.registrada_en, a.id,
           ((r.detectado_en AT TIME ZONE 'America/La_Paz')::date - r.dias_mora_al_detectar)::timestamp
             AT TIME ZONE 'America/La_Paz' AS ultimo_dia
      FROM garantia.registro_incumplimiento r
      JOIN garantia.acceso_de_persona a ON a.usuario_id = r.usuario_id
     WHERE r.id = expediente
    WINDOW w AS (ORDER BY a.desde, a.registrada_en, a.id)),
  periodos AS (
    SELECT c.*, count(*) FILTER (WHERE NOT c.frena) OVER (ORDER BY c.desde, c.registrada_en, c.id) AS periodo
      FROM cambios c)
  SELECT min(p.desde), max(p.fin),
         CASE WHEN bool_or(p.acceso = 'NINGUNO') THEN 'SIN_ACCESO'
              WHEN min(p.desde) < min(p.ultimo_dia) + interval '1 day' AND max(p.fin) > min(p.ultimo_dia) THEN 'VENCIO_SUSPENDIDA'
              ELSE 'SUSPENDIDA' END
    FROM periodos p WHERE p.frena GROUP BY p.periodo
$$ LANGUAGE sql STABLE;

-- ¿Vale una constancia? No, si el plazo estuvo frenado en algún momento entre que se guardó el aviso y su límite. Un plazo
-- que venció antes del freno no se toca.
CREATE OR REPLACE FUNCTION garantia.fn_gar_constancia_vale(expediente UUID, guardado TIMESTAMPTZ, limite TIMESTAMPTZ)
RETURNS boolean AS $$
  SELECT NOT EXISTS (SELECT 1 FROM garantia.fn_gar_frenos(expediente) f WHERE f.desde < limite AND f.hasta > guardado)
$$ LANGUAGE sql STABLE;

-- La apelación se rechazó con el plazo frenado: no rige hasta que conste que la persona se enteró, ya de vuelta.
CREATE OR REPLACE FUNCTION garantia.fn_gar_rechazo_por_avisar(expediente UUID) RETURNS boolean AS $$
  SELECT EXISTS (
           SELECT 1 FROM garantia.sancion s
             JOIN garantia.apelacion_sancion a ON a.sancion_id = s.id AND a.estado = 'RECHAZADA'
             JOIN garantia.fn_gar_frenos(expediente) f ON f.desde <= a.resuelta_en AND f.hasta > a.resuelta_en
            WHERE s.registro_id = expediente)
     AND NOT EXISTS (
           SELECT 1 FROM garantia.constancia_aviso_expediente c
            WHERE c.registro_id = expediente AND c.tipo = 'APELACION_RESUELTA'
              AND garantia.fn_gar_constancia_vale(expediente, c.guardado_en, c.limite))
$$ LANGUAGE sql STABLE;

-- Una fecha imposible no se podría corregir después (append-only) y dejaría firme en el acto: anterior a la apertura (o al
-- rechazo del descargo), o futura. Un minuto es lo que pueden diferir los relojes de dos servicios.
CREATE OR REPLACE FUNCTION fn_gar_constancia_con_fecha_posible() RETURNS trigger AS $$
DECLARE
  hecho TIMESTAMPTZ;
BEGIN
  PERFORM pg_advisory_xact_lock(hashtextextended(
    'garantia.registro_incumplimiento|expediente|' || NEW.registro_id, 0::bigint));
  IF (SELECT count(*) FROM garantia.constancia_aviso_expediente c
       WHERE c.registro_id = NEW.registro_id AND c.tipo = NEW.tipo AND c.origen = NEW.origen
         AND garantia.fn_gar_constancia_vale(c.registro_id, c.guardado_en, c.limite)) > 1 THEN
    RAISE EXCEPTION 'R-GAR-21: el expediente % ya tiene una constancia que vale', NEW.registro_id;
  END IF;
  IF NEW.tipo = 'DESCARGO_HABILITADO' THEN
    SELECT r.detectado_en INTO hecho FROM garantia.registro_incumplimiento r WHERE r.id = NEW.registro_id;
  ELSIF NEW.tipo = 'APELACION_RESUELTA' THEN
    SELECT max(a.resuelta_en) INTO hecho FROM garantia.apelacion_sancion a
      JOIN garantia.sancion s ON s.id = a.sancion_id
     WHERE s.registro_id = NEW.registro_id AND a.estado = 'RECHAZADA';
  ELSE
    SELECT d.resuelto_en INTO hecho FROM garantia.descargo_participante d
     WHERE d.registro_id = NEW.registro_id AND d.estado = 'RECHAZADO';
  END IF;
  IF hecho IS NULL OR NEW.guardado_en < hecho - interval '1 minute'
     OR NEW.guardado_en > NEW.registrada_en + interval '1 minute' THEN
    RAISE EXCEPTION 'R-GAR-21: la fecha del aviso guardado es imposible para el expediente %', NEW.registro_id;
  END IF;
  RETURN NULL;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_constancia_con_fecha_posible
  AFTER INSERT ON constancia_aviso_expediente
  FOR EACH ROW EXECUTE FUNCTION fn_gar_constancia_con_fecha_posible();

-- R-GAR-30 · un solo expediente vivo por cuota. El índice de antes no dejaba abrir otro ni con el primero anulado por error
-- nuestro. Los reemplazos forman una cadena: cada uno apunta a uno distinto, y ese tiene que estar anulado.
ALTER TABLE registro_incumplimiento DROP CONSTRAINT IF EXISTS ck_registro_incumplimiento_moneda;
ALTER TABLE registro_incumplimiento
  ADD CONSTRAINT ck_registro_incumplimiento_moneda CHECK (moneda IS NULL OR moneda IN ('BOB', 'USD'));
DROP INDEX IF EXISTS garantia.uq_registro_incumplimiento_obligacion_id;
CREATE UNIQUE INDEX IF NOT EXISTS uq_registro_incumplimiento_primero
  ON registro_incumplimiento (obligacion_id) WHERE reemplaza_a_id IS NULL;
ALTER TABLE historial_estado_incumplimiento DROP CONSTRAINT IF EXISTS ck_historial_incumplimiento_motivo_anulacion;
ALTER TABLE historial_estado_incumplimiento
  ADD CONSTRAINT ck_historial_incumplimiento_motivo_anulacion CHECK (
        motivo_anulacion IS NULL OR estado_nuevo = 'ANULADO_POR_ERROR');

CREATE OR REPLACE FUNCTION fn_gar_reemplaza_a_un_anulado() RETURNS trigger AS $$
BEGIN
  IF NEW.reemplaza_a_id IS NULL THEN
    RETURN NEW;
  END IF;
  PERFORM pg_advisory_xact_lock(hashtextextended(
    'garantia.registro_incumplimiento|expediente|' || NEW.reemplaza_a_id, 0::bigint));
  -- Lo último del historial, y no cualquier fila: uno que se anuló y siguió no está anulado.
  IF NOT EXISTS (
    SELECT 1 FROM garantia.registro_incumplimiento r
      JOIN LATERAL (SELECT h.estado_nuevo, h.motivo_anulacion FROM garantia.historial_estado_incumplimiento h
                     WHERE h.registro_id = r.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1) h ON true
     WHERE r.id = NEW.reemplaza_a_id AND r.obligacion_id = NEW.obligacion_id AND r.usuario_id = NEW.usuario_id
       AND h.estado_nuevo = 'ANULADO_POR_ERROR'
       AND (h.motivo_anulacion IS NOT NULL OR EXISTS (
            SELECT 1 FROM garantia.propuesta_de_anulacion p
              JOIN garantia.decision_de_anulacion d ON d.propuesta_de_anulacion_id = p.id
             WHERE p.registro_id = r.id AND d.decision = 'CONFIRMADA'))) THEN
    RAISE EXCEPTION 'R-GAR-30: el expediente % no se puede reemplazar', NEW.reemplaza_a_id USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_registro_reemplaza_a_un_anulado ON registro_incumplimiento;
CREATE TRIGGER tg_registro_reemplaza_a_un_anulado
  BEFORE INSERT ON registro_incumplimiento
  FOR EACH ROW EXECUTE FUNCTION fn_gar_reemplaza_a_un_anulado();

-- La precondición de la restricción va en la escritura (reglas 91.4 y 96.3.2). Toma el MISMO candado que presentar el
-- descargo y apelar (ExpedienteRepositorio.bloquear): el que entró en plazo y todavía no confirmó se espera y se ve.
CREATE OR REPLACE FUNCTION fn_gar_restriccion_exige_firmeza() RETURNS trigger AS $$
DECLARE
  descargo TEXT;
  apelacion TEXT;
  limite_cumplido BOOLEAN;
BEGIN
  IF NEW.registro_origen_id IS NULL THEN
    RETURN NULL;
  END IF;
  PERFORM pg_advisory_xact_lock(hashtextextended(
    'garantia.registro_incumplimiento|expediente|' || NEW.registro_origen_id, 0::bigint));
  SELECT d.estado INTO descargo FROM garantia.descargo_participante d WHERE d.registro_id = NEW.registro_origen_id;
  SELECT a.estado INTO apelacion FROM garantia.apelacion_sancion a
    JOIN garantia.sancion s ON s.id = a.sancion_id
   WHERE s.registro_id = NEW.registro_origen_id ORDER BY a.presentada_en DESC LIMIT 1;
  SELECT COALESCE(max(c.limite) < NEW.incluido_en, false) INTO limite_cumplido
    FROM garantia.constancia_aviso_expediente c
   WHERE c.registro_id = NEW.registro_origen_id
     AND garantia.fn_gar_constancia_vale(c.registro_id, c.guardado_en, c.limite)
     AND c.tipo = CASE WHEN descargo IS NULL THEN 'DESCARGO_HABILITADO' ELSE 'DESCARGO_RESUELTO' END;
  IF COALESCE(descargo, 'RECHAZADO') <> 'RECHAZADO'
     OR COALESCE(apelacion, 'DESISTIDA') NOT IN ('RECHAZADA', 'DESISTIDA')
     OR (apelacion IS DISTINCT FROM 'RECHAZADA' AND NOT limite_cumplido) THEN
    RAISE EXCEPTION 'R-GAR-21: el expediente % todavía no está firme', NEW.registro_origen_id;
  END IF;
  IF garantia.fn_gar_rechazo_por_avisar(NEW.registro_origen_id) THEN
    RAISE EXCEPTION 'R-GAR-22: del expediente % falta avisar que se rechazó la apelación', NEW.registro_origen_id;
  END IF;
  RETURN NULL;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_restriccion_exige_firmeza
  AFTER INSERT ON lista_restriccion_interna
  FOR EACH ROW EXECUTE FUNCTION fn_gar_restriccion_exige_firmeza();

-- R-GAR-32 · anular a mano un expediente pide dos personas. Las dos tablas son append-only (scripts/modelo.py): el pedido y
-- la decisión quedan como prueba. Todas las reglas toman el candado del expediente, el mismo de ExpedienteRepositorio.
CREATE UNIQUE INDEX IF NOT EXISTS uq_propuesta_de_anulacion_numero
  ON propuesta_de_anulacion (registro_id, numero);
ALTER TABLE propuesta_de_anulacion DROP CONSTRAINT IF EXISTS ck_propuesta_de_anulacion_motivo;
ALTER TABLE propuesta_de_anulacion
  ADD CONSTRAINT ck_propuesta_de_anulacion_motivo CHECK (btrim(motivo) <> '');
ALTER TABLE decision_de_anulacion DROP CONSTRAINT IF EXISTS ck_decision_de_anulacion_dos_personas;
ALTER TABLE decision_de_anulacion
  ADD CONSTRAINT ck_decision_de_anulacion_dos_personas CHECK (decision <> 'CONFIRMADA' OR decidida_por <> propuesta_por);
ALTER TABLE propuesta_de_anulacion ENABLE ROW LEVEL SECURITY;
ALTER TABLE propuesta_de_anulacion FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS pol_propuesta_de_anulacion_lectura ON propuesta_de_anulacion;
CREATE POLICY pol_propuesta_de_anulacion_lectura ON propuesta_de_anulacion
  FOR SELECT TO rol_aplicacion USING (fn_seg_rol_privilegiado() OR fn_seg_es_sistema());
DROP POLICY IF EXISTS pol_propuesta_de_anulacion_alta ON propuesta_de_anulacion;
CREATE POLICY pol_propuesta_de_anulacion_alta ON propuesta_de_anulacion
  FOR INSERT TO rol_aplicacion WITH CHECK (fn_seg_rol_privilegiado() OR fn_seg_es_sistema());
ALTER TABLE decision_de_anulacion ENABLE ROW LEVEL SECURITY;
ALTER TABLE decision_de_anulacion FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS pol_decision_de_anulacion_lectura ON decision_de_anulacion;
CREATE POLICY pol_decision_de_anulacion_lectura ON decision_de_anulacion
  FOR SELECT TO rol_aplicacion USING (fn_seg_rol_privilegiado() OR fn_seg_es_sistema());
DROP POLICY IF EXISTS pol_decision_de_anulacion_alta ON decision_de_anulacion;
CREATE POLICY pol_decision_de_anulacion_alta ON decision_de_anulacion
  FOR INSERT TO rol_aplicacion WITH CHECK (fn_seg_rol_privilegiado() OR fn_seg_es_sistema());

CREATE OR REPLACE FUNCTION fn_gar_propuesta_de_anulacion_posible() RETURNS trigger AS $$
BEGIN
  PERFORM pg_advisory_xact_lock(hashtextextended(
    'garantia.registro_incumplimiento|expediente|' || NEW.registro_id, 0::bigint));
  IF EXISTS (SELECT 1 FROM garantia.registro_incumplimiento r
              WHERE r.id = NEW.registro_id AND r.usuario_id = NEW.propuesta_por) THEN
    RAISE EXCEPTION 'R-GAR-32: la persona del expediente % no puede pedir que se anule', NEW.registro_id;
  END IF;
  IF EXISTS (SELECT 1 FROM garantia.propuesta_de_anulacion p
              WHERE p.registro_id = NEW.registro_id
                AND NOT EXISTS (SELECT 1 FROM garantia.decision_de_anulacion d WHERE d.propuesta_de_anulacion_id = p.id)) THEN
    RAISE EXCEPTION 'R-GAR-32: el expediente % ya tiene una propuesta sin decidir', NEW.registro_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_propuesta_de_anulacion_posible ON propuesta_de_anulacion;
CREATE TRIGGER tg_propuesta_de_anulacion_posible
  BEFORE INSERT ON propuesta_de_anulacion
  FOR EACH ROW EXECUTE FUNCTION fn_gar_propuesta_de_anulacion_posible();

CREATE OR REPLACE FUNCTION fn_gar_decision_de_anulacion_posible() RETURNS trigger AS $$
DECLARE
  expediente UUID;
  quien UUID;
BEGIN
  SELECT p.registro_id, p.propuesta_por INTO expediente, quien
    FROM garantia.propuesta_de_anulacion p WHERE p.id = NEW.propuesta_de_anulacion_id;
  IF quien IS DISTINCT FROM NEW.propuesta_por THEN
    RAISE EXCEPTION 'R-GAR-32: la decisión no dice quién propuso (%)', NEW.propuesta_de_anulacion_id;
  END IF;
  PERFORM pg_advisory_xact_lock(hashtextextended(
    'garantia.registro_incumplimiento|expediente|' || expediente, 0::bigint));
  IF EXISTS (SELECT 1 FROM garantia.registro_incumplimiento r
              WHERE r.id = expediente AND r.usuario_id = NEW.decidida_por) THEN
    RAISE EXCEPTION 'R-GAR-32: la persona del expediente % no decide sobre su anulación', expediente;
  END IF;
  IF NEW.decision = 'CONFIRMADA' AND (
       EXISTS (SELECT 1 FROM garantia.cobertura_incumplimiento c WHERE c.registro_id = expediente AND c.estado <> 'RECHAZADA')
       OR EXISTS (SELECT 1 FROM garantia.deuda_participante d WHERE d.registro_id = expediente)) THEN
    RAISE EXCEPTION 'R-GAR-32: ya se movió dinero por el expediente %', expediente;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_decision_de_anulacion_posible ON decision_de_anulacion;
CREATE TRIGGER tg_decision_de_anulacion_posible
  BEFORE INSERT ON decision_de_anulacion
  FOR EACH ROW EXECUTE FUNCTION fn_gar_decision_de_anulacion_posible();

-- Un «anulado por error» hecho por una persona (no por el sistema) exige su confirmación.
CREATE OR REPLACE FUNCTION fn_gar_anulacion_a_mano_confirmada() RETURNS trigger AS $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM garantia.propuesta_de_anulacion p
                   JOIN garantia.decision_de_anulacion d ON d.propuesta_de_anulacion_id = p.id
                  WHERE p.registro_id = NEW.registro_id AND d.decision = 'CONFIRMADA'
                    AND d.decidida_por = NEW.ejecutado_por) THEN
    RAISE EXCEPTION 'R-GAR-32: anular el expediente % pide dos personas', NEW.registro_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_anulacion_a_mano_confirmada ON historial_estado_incumplimiento;
CREATE TRIGGER tg_anulacion_a_mano_confirmada
  BEFORE INSERT ON historial_estado_incumplimiento
  FOR EACH ROW WHEN (NEW.estado_nuevo = 'ANULADO_POR_ERROR' AND NOT NEW.es_automatico)
  EXECUTE FUNCTION fn_gar_anulacion_a_mano_confirmada();

-- R-GAR-34 · partidas a aclarar: cada paso una sola vez, motivo en las dos firmas y dos personas distintas.
CREATE UNIQUE INDEX IF NOT EXISTS uq_paso_de_partida
  ON paso_de_partida (movimiento_fondo_id, paso);
ALTER TABLE paso_de_partida
  ADD CONSTRAINT ck_paso_de_partida_firma CHECK (
        (paso = 'ANOTADA' AND origen IS NOT NULL AND actor_id IS NULL)
     OR (paso <> 'ANOTADA' AND actor_id IS NOT NULL AND length(btrim(coalesce(motivo, ''))) > 0));
CREATE OR REPLACE FUNCTION garantia.fn_gar_partida_dos_personas() RETURNS trigger AS $$
BEGIN
  IF NEW.paso = 'AUTORIZADA' AND NOT EXISTS (
       SELECT 1 FROM garantia.paso_de_partida p
        WHERE p.movimiento_fondo_id = NEW.movimiento_fondo_id AND p.paso = 'PROPUESTA' AND p.actor_id <> NEW.actor_id) THEN
    RAISE EXCEPTION 'R-GAR-34: la partida % la autoriza una persona distinta de la que la propuso', NEW.movimiento_fondo_id
      USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END
$$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;
CREATE TRIGGER tg_paso_de_partida_dos_personas
  BEFORE INSERT ON paso_de_partida
  FOR EACH ROW EXECUTE FUNCTION garantia.fn_gar_partida_dos_personas();
ALTER TABLE paso_de_partida ENABLE ROW LEVEL SECURITY;
ALTER TABLE paso_de_partida FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_paso_de_partida_lectura ON paso_de_partida
  FOR SELECT TO rol_aplicacion USING (fn_seg_es_sistema() OR fn_seg_rol_privilegiado());
CREATE POLICY pol_paso_de_partida_alta ON paso_de_partida
  FOR INSERT TO rol_aplicacion WITH CHECK (fn_seg_es_sistema());

-- R-GAR-20 · la devolución que el fondo no pudo descontar porque ya había gastado esa plata. La escribe el sistema; la leen
-- el sistema y los roles privilegiados (Tesorería decide quién cubre la diferencia). Append-only: ver scripts/modelo.py.
CREATE UNIQUE INDEX IF NOT EXISTS uq_devolucion_sin_saldo_hecho
  ON devolucion_sin_saldo (camino, transaccion_devolucion_id);
ALTER TABLE devolucion_sin_saldo
  ADD CONSTRAINT ck_devolucion_sin_saldo_falta CHECK (monto > 0 AND saldo_del_fondo < monto);
ALTER TABLE devolucion_sin_saldo ENABLE ROW LEVEL SECURITY;
ALTER TABLE devolucion_sin_saldo FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_devolucion_sin_saldo_lectura ON devolucion_sin_saldo
  FOR SELECT TO rol_aplicacion USING (fn_seg_es_sistema() OR fn_seg_rol_privilegiado());
CREATE POLICY pol_devolucion_sin_saldo_alta ON devolucion_sin_saldo
  FOR INSERT TO rol_aplicacion WITH CHECK (fn_seg_es_sistema());

-- R-GAR-16 · el descargo y su expediente (REV1-R3-03, regla 91.4). Las tres tablas hijas del expediente no tenían RLS:
-- con svc_garantia y el contexto del imputado se podía `UPDATE descargo_participante SET estado = 'ACEPTADO'` (se
-- auto-absolvía) y leer los descargos de todos los expedientes. Que «no se resuelve a sí mismo» viviera en un `if` del
-- caso de uso no es un control (regla 91.2.5). Ahora:
--   · leer: el titular de SU expediente (registro_incumplimiento.usuario_id) o un rol privilegiado / el sistema;
--   · insertar: el titular solo su descargo, y solo PRESENTADO y sin resolver; lo demás, privilegiado o sistema;
--   · cambiar o borrar: privilegiado o sistema;
--   · y el trigger impide que el imputado figure como quien resolvió, sea quien sea el que escribe.
-- Las políticas se declaran a mano (no por fn_seg_aplicar_rls) porque estas tablas no llevan usuario_id: el titular se
-- resuelve por el expediente. La subconsulta corre con el contexto de la sesión: el titular ve su expediente por la
-- política de lectura de registro_incumplimiento (lectura_por_titular).
ALTER TABLE descargo_participante ENABLE ROW LEVEL SECURITY;
ALTER TABLE descargo_participante FORCE ROW LEVEL SECURITY;
ALTER TABLE historial_estado_incumplimiento ENABLE ROW LEVEL SECURITY;
ALTER TABLE historial_estado_incumplimiento FORCE ROW LEVEL SECURITY;
ALTER TABLE evidencia_incumplimiento ENABLE ROW LEVEL SECURITY;
ALTER TABLE evidencia_incumplimiento FORCE ROW LEVEL SECURITY;

CREATE POLICY pol_descargo_participante_lectura ON descargo_participante
  FOR SELECT TO rol_aplicacion
  USING (fn_seg_rol_privilegiado() OR fn_seg_es_sistema() OR EXISTS (
           SELECT 1 FROM garantia.registro_incumplimiento r
            WHERE r.id = descargo_participante.registro_id AND r.usuario_id = fn_seg_usuario_actual()));
CREATE POLICY pol_descargo_participante_presentacion ON descargo_participante
  FOR INSERT TO rol_aplicacion
  WITH CHECK (fn_seg_rol_privilegiado() OR fn_seg_es_sistema() OR (
           estado = 'PRESENTADO' AND resuelto_por IS NULL AND resuelto_en IS NULL AND EXISTS (
             SELECT 1 FROM garantia.registro_incumplimiento r
              WHERE r.id = descargo_participante.registro_id AND r.usuario_id = fn_seg_usuario_actual())));
CREATE POLICY pol_descargo_participante_resolucion ON descargo_participante
  FOR UPDATE TO rol_aplicacion
  USING (fn_seg_rol_privilegiado() OR fn_seg_es_sistema())
  WITH CHECK (fn_seg_rol_privilegiado() OR fn_seg_es_sistema());
CREATE POLICY pol_descargo_participante_baja ON descargo_participante
  FOR DELETE TO rol_aplicacion
  USING (fn_seg_rol_privilegiado() OR fn_seg_es_sistema());

CREATE POLICY pol_historial_estado_incumplimiento_lectura ON historial_estado_incumplimiento
  FOR SELECT TO rol_aplicacion
  USING (fn_seg_rol_privilegiado() OR fn_seg_es_sistema() OR EXISTS (
           SELECT 1 FROM garantia.registro_incumplimiento r
            WHERE r.id = historial_estado_incumplimiento.registro_id AND r.usuario_id = fn_seg_usuario_actual()));
CREATE POLICY pol_historial_estado_incumplimiento_escritura ON historial_estado_incumplimiento
  FOR ALL TO rol_aplicacion
  USING (fn_seg_rol_privilegiado() OR fn_seg_es_sistema())
  WITH CHECK (fn_seg_rol_privilegiado() OR fn_seg_es_sistema());

CREATE POLICY pol_evidencia_incumplimiento_lectura ON evidencia_incumplimiento
  FOR SELECT TO rol_aplicacion
  USING (fn_seg_rol_privilegiado() OR fn_seg_es_sistema() OR EXISTS (
           SELECT 1 FROM garantia.registro_incumplimiento r
            WHERE r.id = evidencia_incumplimiento.registro_id AND r.usuario_id = fn_seg_usuario_actual()));
CREATE POLICY pol_evidencia_incumplimiento_escritura ON evidencia_incumplimiento
  FOR ALL TO rol_aplicacion
  USING (fn_seg_rol_privilegiado() OR fn_seg_es_sistema())
  WITH CHECK (fn_seg_rol_privilegiado() OR fn_seg_es_sistema());

-- El imputado nunca figura como quien resolvió su descargo. SECURITY DEFINER: lee el expediente sin depender del
-- contexto de quien escribe (con RLS, un contexto sin lectura vería «sin imputado» y dejaría pasar).
CREATE OR REPLACE FUNCTION fn_gar_descargo_no_autoresuelto() RETURNS trigger AS $$
DECLARE v_imputado UUID;
BEGIN
  SELECT r.usuario_id INTO v_imputado FROM garantia.registro_incumplimiento r WHERE r.id = NEW.registro_id;
  IF NEW.resuelto_por IS NOT NULL AND NEW.resuelto_por = v_imputado THEN
    RAISE EXCEPTION 'R-GAR-16: el imputado no puede resolver su propio descargo (expediente %)', NEW.registro_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_descargo_no_autoresuelto
  BEFORE INSERT OR UPDATE ON descargo_participante
  FOR EACH ROW EXECUTE FUNCTION fn_gar_descargo_no_autoresuelto();

-- R-GAR-17 · cuatro ojos reales en la apelación (H3.S6.M2, F1.S2.M1, regla 91.4): la apelación de un descargo rechazado
-- no la resuelve el imputado ni quien resolvió ese descargo. SECURITY DEFINER por la misma razón que arriba: con RLS un
-- contexto sin lectura vería «sin descargo» y dejaría pasar. Que viva en la base y no solo en el caso de uso es lo que
-- impide el atajo por un script o un despliegue mal hecho (regla 91.2.5).
CREATE OR REPLACE FUNCTION fn_gar_apelacion_cuatro_ojos() RETURNS trigger AS $$
DECLARE v_imputado UUID; v_resolvio_descargo UUID;
BEGIN
  IF NEW.resuelta_por IS NULL THEN RETURN NEW; END IF;
  SELECT r.usuario_id, d.resuelto_por INTO v_imputado, v_resolvio_descargo
    FROM garantia.sancion s
    JOIN garantia.registro_incumplimiento r ON r.id = s.registro_id
    LEFT JOIN garantia.descargo_participante d ON d.registro_id = r.id
   WHERE s.id = NEW.sancion_id;
  IF NEW.resuelta_por = v_imputado OR NEW.resuelta_por = v_resolvio_descargo THEN
    RAISE EXCEPTION 'R-GAR-17: la apelación la resuelve otra persona: ni el imputado ni quien resolvió el descargo (sanción %)', NEW.sancion_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp;

DROP TRIGGER IF EXISTS tg_apelacion_sancion_cuatro_ojos ON apelacion_sancion;
CREATE TRIGGER tg_apelacion_sancion_cuatro_ojos
  BEFORE INSERT OR UPDATE ON apelacion_sancion
  FOR EACH ROW EXECUTE FUNCTION fn_gar_apelacion_cuatro_ojos();

-- R-GAR-18 · importes de garantía >= 0 (F1.L2.M11, regla 91.2.2). El signo lo da el tipo de movimiento o la cuenta, nunca el
-- número. Solo las tablas que sobreviven al modelo A (el aval y el respaldo se retiran: no se endurecen). Con chequeo previo
-- (como R-BIL-29): sobre una base con filas negativas `aplicar` corta con el conteo y la consulta que las lista, en vez de
-- un error genérico. Se agrega SOLO si no existe (no se reescribe en cada aplicación).
DO $r_gar_18$
DECLARE
  v_par TEXT[];
  v_negativas BIGINT;
  v_pares TEXT[][] := ARRAY[
    ['deuda_participante', 'capital_original'], ['deuda_participante', 'recargos_acumulados'],
    ['deuda_participante', 'total_abonado'],
    ['subrogacion', 'monto_subrogado'],
    ['abono_recuperacion', 'monto'], ['abono_recuperacion', 'aplicado_a_capital'],
    ['abono_recuperacion', 'aplicado_a_recargos'], ['abono_recuperacion', 'saldo_resultante'],
    ['movimiento_fondo', 'monto'], ['movimiento_fondo', 'saldo_resultante'],
    ['castigo_deuda', 'monto_castigado'],
    ['acuerdo_quita', 'monto_original'], ['acuerdo_quita', 'monto_a_pagar'], ['acuerdo_quita', 'monto_condonado']];
  v_i INT;
  v_tabla TEXT;
  v_col TEXT;
  v_nombre TEXT;
BEGIN
  FOR v_i IN 1 .. array_length(v_pares, 1) LOOP
    v_tabla := v_pares[v_i][1];
    v_col := v_pares[v_i][2];
    v_nombre := 'ck_' || v_tabla || '_' || v_col || '_no_negativo';
    CONTINUE WHEN EXISTS (SELECT 1 FROM pg_constraint WHERE conname = v_nombre AND connamespace = 'garantia'::regnamespace);
    EXECUTE format('SELECT count(*) FROM garantia.%I WHERE %I < 0', v_tabla, v_col) INTO v_negativas;
    IF v_negativas > 0 THEN
      RAISE EXCEPTION 'R-GAR-18: % fila(s) de garantia.% con % negativo; no se crea %. Listarlas: SELECT * FROM garantia.% WHERE % < 0',
        v_negativas, v_tabla, v_col, v_nombre, v_tabla, v_col;
    END IF;
    EXECUTE format('ALTER TABLE garantia.%I ADD CONSTRAINT %I CHECK (%I >= 0)', v_tabla, v_nombre, v_col);
  END LOOP;
END $r_gar_18$;

-- R-BIL-64 · aviso y reclamo antes de cobrar (CU-245)
ALTER TABLE aviso_de_restitucion DROP CONSTRAINT IF EXISTS ck_aviso_restitucion_forma;
ALTER TABLE aviso_de_restitucion
  ADD CONSTRAINT ck_aviso_restitucion_forma CHECK (
        (guardado_en IS NULL) = (fecha_limite IS NULL)
    AND (fecha_limite IS NULL OR fecha_limite > guardado_en)
    AND (estado_del_reclamo IS NULL) = (reclamado_en IS NULL)
    AND (estado_del_reclamo IS NULL) = (reclamo_motivo IS NULL)
    AND (estado_del_reclamo IS NULL OR guardado_en IS NOT NULL)
    AND COALESCE(estado_del_reclamo IN ('ACEPTADO', 'RECHAZADO'), FALSE) = (resuelto_por IS NOT NULL)
    AND (resuelto_por IS NULL) = (resuelto_en IS NULL)
    AND (resuelto_por IS NULL) = (motivo_de_la_resolucion IS NULL)
    AND (resuelto_por IS NULL OR resuelto_por <> usuario_id));

CREATE OR REPLACE FUNCTION nucleo_financiero.fn_bil_aviso_de_restitucion() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'R-BIL-64: un aviso de restitucion no se borra';
  END IF;
  IF (OLD.estado_del_reclamo IN ('ACEPTADO', 'RECHAZADO')
         AND (to_jsonb(NEW) - 'socios_representados') IS DISTINCT FROM (to_jsonb(OLD) - 'socios_representados'))
     OR NOT COALESCE(NEW.socios_representados, '{}') @> COALESCE(OLD.socios_representados, '{}')
     OR NEW.reverso_transaccion_id <> OLD.reverso_transaccion_id OR NEW.usuario_id <> OLD.usuario_id
     OR (OLD.guardado_en IS NOT NULL AND (NEW.guardado_en IS DISTINCT FROM OLD.guardado_en
                                          OR NEW.fecha_limite IS DISTINCT FROM OLD.fecha_limite)) THEN
    RAISE EXCEPTION 'R-BIL-64: el aviso guardado y el reclamo resuelto no se editan';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

DROP TRIGGER IF EXISTS tg_aviso_de_restitucion ON aviso_de_restitucion;
CREATE TRIGGER tg_aviso_de_restitucion
  BEFORE UPDATE OR DELETE ON aviso_de_restitucion
  FOR EACH ROW EXECUTE FUNCTION nucleo_financiero.fn_bil_aviso_de_restitucion();
```

---

## R-DES — Desembolsos y entregas

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-DES-01 | Una orden de desembolso viva por entrega, con clave de idempotencia única | BCB pagos · integridad | [[CU-28 Emitir la orden de desembolso y ejecutar el intento]] |
| R-DES-02 | No se ordena un desembolso a cuenta sin verificar | UIF titularidad · antifraude | [[CU-28 Emitir la orden de desembolso y ejecutar el intento]] |
| R-DES-03 | El fondeo del pozo cuadra: confirmado + mutual + faltante = pozo, y el pendiente es lo no cubierto | Integridad del pozo | [[CU-22 Liquidar y entregar el fondo]] |
| R-DES-04 | Una oferta viva por turno | Integridad del mercado | [[CU-22 Liquidar y entregar el fondo]] |
| R-DES-05 | Una cesión viva por turno, entre partes distintas, con retención antes del título | Integridad del mercado | [[CU-22 Liquidar y entregar el fondo]] |
| R-DES-06 | Una incidencia de entrega sin autor solo si la abrió el sistema; la de una persona siempre lo lleva | Trazabilidad · debido proceso | [[CU-22 Liquidar y entregar el fondo]] |
| R-DES-07 | Una orden en vuelo cuya cuenta destino dejó de estar apta no se acredita ni se reintenta: queda RETENIDA; solo una RETENIDA se anula, y no la anula ni quien la emitió (R10-18) ni quien cobra la entrega (condición 105); si llegó al proveedor, solo con su cancelación confirmada (R10-23); y con un intento de desenlace desconocido no pasa a RECHAZADA aunque se agoten los intentos: queda RETENIDA hasta conciliar (R10-33) | Antifraude · R-SEG-04 | [[CU-28 Emitir la orden de desembolso y ejecutar el intento]] |
| R-DES-08 | La titularidad de una cuenta destino la decide un operador que no es su titular, una vez de primera mano y solo sobre una PENDIENTE (P-25); una RECHAZADA con revision pedida (EN_REVISION) la vuelve a decidir un segundo operador distinto del que rechazo, en otra fila append-only (P-25b) | Antifraude · R-SEG-04 · UIF titularidad | [[CU-18 Registrar y verificar una cuenta bancaria de destino]] |
| R-DES-10 | Una orden devuelta por el banco guarda cuándo, con qué referencia y por qué, y es final: la entrega se paga con otra orden. Se libera solo cuando cada pago hecho o posible tiene su devolución | Integridad del pago · regla 91.1.3 | [[CU-28 Emitir la orden de desembolso y ejecutar el intento]] |
| R-DES-11 | Volver a enviar una orden rechazada exige la constancia del banco y dos personas: no aprueba quien pidió ni quien cargó la constancia | Antifraude · R-SEG-04 | [[CU-28 Emitir la orden de desembolso y ejecutar el intento]] |
| R-DES-12 | La constancia, el pedido y la aprobación de un reenvío los firma quien los escribe; cambiar la constancia anula el pedido sin aprobar y cada pedido tiene número nuevo; aprobados no se cambian ni se borran | Antifraude · regla 91.1.3 | [[CU-28 Emitir la orden de desembolso y ejecutar el intento]] |
| R-DES-09 | Una deducción por entrega y clave de idempotencia | Idempotencia de dinero (regla 91.1.4, 91.2.4) | [[CU-22 Liquidar y entregar el fondo]] |

```sql
-- R-DES-01 · una orden viva por entrega; la clave corta el doble pago
-- La clave se ampara en la entrega, no es global (R-BIL-06).
CREATE UNIQUE INDEX uq_orden_desembolso_clave
  ON orden_desembolso (entrega_id, clave_idempotencia);

ALTER TABLE orden_desembolso
  ADD CONSTRAINT ck_orden_desembolso_monto CHECK (monto > 0),
  ADD CONSTRAINT ck_orden_desembolso_acreditada CHECK (
        estado <> 'ACREDITADA'
     OR (acreditada_en IS NOT NULL AND referencia_proveedor IS NOT NULL));

-- R10-18 (EJEC10, 2026-12-02): una orden CANCELADA (anulada con cuatro ojos) tampoco es viva: la anulacion libera
-- la entrega. Cambia el predicado, asi que el indice va con nombre nuevo y el anterior se retira (un
-- CREATE ... IF NOT EXISTS no le cambia el predicado a uno que ya existe). RETENIDA sigue viva: una orden con la
-- cuenta en duda no deja emitir otra hasta que alguien la resuelva.
-- Una orden DEVUELTA_POR_BANCO tampoco es viva: la plata volvio y la entrega se paga con otra. Mismo cuidado con el nombre.
DROP INDEX IF EXISTS uq_orden_desembolso_entrega_viva;
DROP INDEX IF EXISTS uq_orden_desembolso_viva_por_entrega;
CREATE UNIQUE INDEX uq_orden_desembolso_viva_de_entrega
  ON orden_desembolso (entrega_id)
  WHERE (estado NOT IN ('RECHAZADA', 'FALLIDA', 'REVERSADA', 'CANCELADA', 'DEVUELTA_POR_BANCO'));

-- R-DES-10 · los datos de la devolucion van con ella y solo con ella; y es final: una orden devuelta no vuelve a pagar.
-- NOT VALID: el estado existia desde antes sin estos datos y hay bases con filas asi (las semillas de dev y volumen); obliga
-- a toda fila nueva y no rompe la actualizacion. Se agrega solo si no existe, para no deshacer un VALIDATE posterior.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_orden_desembolso_devuelta') THEN
    ALTER TABLE orden_desembolso
      ADD CONSTRAINT ck_orden_desembolso_devuelta CHECK (
            (estado = 'DEVUELTA_POR_BANCO'
             AND devuelta_en IS NOT NULL AND devolucion_ref IS NOT NULL AND motivo_devolucion IS NOT NULL)
         OR (estado <> 'DEVUELTA_POR_BANCO'
             AND devuelta_en IS NULL AND devolucion_ref IS NULL AND motivo_devolucion IS NULL)) NOT VALID;
  END IF;
END $$;

-- R10-18 · quien anulo, cuando y por que van con la anulacion (pedida o hecha, R10-23), y solo con ella.
ALTER TABLE orden_desembolso
  ADD CONSTRAINT ck_orden_desembolso_anulada CHECK (
        (estado IN ('CANCELADA', 'ANULACION_PENDIENTE')
         AND anulada_por IS NOT NULL AND anulada_en IS NOT NULL AND motivo_anulacion IS NOT NULL)
     OR (estado NOT IN ('CANCELADA', 'ANULACION_PENDIENTE')
         AND anulada_por IS NULL AND anulada_en IS NULL AND motivo_anulacion IS NULL));

-- R-DES-11 · volver a enviar una orden que el banco rechazo: la constancia del banco va entera; el pedido solo sobre una
-- RECHAZADA con su constancia; y aprueba alguien distinto de quien pidio y de quien cargo la constancia.
ALTER TABLE orden_desembolso
  ADD CONSTRAINT ck_orden_desembolso_constancia CHECK (
        (constancia_referencia IS NULL AND constancia_fecha IS NULL
         AND constancia_cargada_por IS NULL AND constancia_cargada_en IS NULL)
     OR (constancia_referencia IS NOT NULL AND constancia_fecha IS NOT NULL
         AND constancia_cargada_por IS NOT NULL AND constancia_cargada_en IS NOT NULL)),
  ADD CONSTRAINT ck_orden_desembolso_reenvio CHECK (
        (reenvio_pedido IS NULL AND reenvio_pedido_por IS NULL AND reenvio_pedido_en IS NULL
         AND reenvio_aprobado_por IS NULL AND reenvio_aprobado_en IS NULL AND reenvio_orden IS NULL)
     OR (reenvio_pedido IS NOT NULL AND reenvio_pedido_por IS NOT NULL AND reenvio_pedido_en IS NOT NULL
         AND estado = 'RECHAZADA' AND constancia_referencia IS NOT NULL
         AND ((reenvio_aprobado_por IS NULL AND reenvio_aprobado_en IS NULL AND reenvio_orden IS NULL)
           OR (reenvio_aprobado_por IS NOT NULL AND reenvio_aprobado_en IS NOT NULL AND reenvio_orden IS NOT NULL
               AND reenvio_aprobado_por <> reenvio_pedido_por
               AND reenvio_aprobado_por <> constancia_cargada_por))));

-- R-DES-12 · lo aprobado de un reenvio no cambia ni se borra, tampoco para el dueño de la base: la constancia, el pedido
-- y la aprobacion quedan como se aprobaron. El mensaje no repite la referencia del banco. Quien puede firmar cada dato
-- antes de aprobar esta junto a las demas firmas de la sesion (tg_orden_desembolso_firma_*).
CREATE OR REPLACE FUNCTION fn_orden_desembolso_reenvio_aprobado() RETURNS trigger AS $$
BEGIN
  RAISE EXCEPTION 'R-DES-12: el reenvio de la orden % ya esta aprobado; no cambia mas', NEW.id;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_orden_desembolso_reenvio_aprobado ON orden_desembolso;
CREATE TRIGGER tg_orden_desembolso_reenvio_aprobado
  BEFORE UPDATE ON orden_desembolso
  FOR EACH ROW WHEN (OLD.reenvio_aprobado_por IS NOT NULL AND
       (NEW.constancia_referencia, NEW.constancia_fecha, NEW.constancia_cargada_por, NEW.constancia_cargada_en,
        NEW.reenvio_pedido, NEW.reenvio_pedido_por, NEW.reenvio_pedido_en,
        NEW.reenvio_aprobado_por, NEW.reenvio_aprobado_en, NEW.reenvio_orden)
       IS DISTINCT FROM
       (OLD.constancia_referencia, OLD.constancia_fecha, OLD.constancia_cargada_por, OLD.constancia_cargada_en,
        OLD.reenvio_pedido, OLD.reenvio_pedido_por, OLD.reenvio_pedido_en,
        OLD.reenvio_aprobado_por, OLD.reenvio_aprobado_en, OLD.reenvio_orden))
  EXECUTE FUNCTION fn_orden_desembolso_reenvio_aprobado();

-- R-DES-12 · se aprueba lo que se vio. El numero del pedido lo pone la base (no se puede volver a poner uno anterior), y
-- cambiar cualquier constancia anula los pedidos sin aprobar de esa entrega: hay que pedir de nuevo.
CREATE OR REPLACE FUNCTION fn_orden_desembolso_pedido_nuevo() RETURNS trigger AS $$
BEGIN
  NEW.reenvio_pedido := gen_random_uuid();
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_orden_desembolso_pedido_alta ON orden_desembolso;
CREATE TRIGGER tg_orden_desembolso_pedido_alta
  BEFORE INSERT ON orden_desembolso
  FOR EACH ROW WHEN (NEW.reenvio_pedido IS NOT NULL)
  EXECUTE FUNCTION fn_orden_desembolso_pedido_nuevo();
DROP TRIGGER IF EXISTS tg_orden_desembolso_pedido_nuevo ON orden_desembolso;
CREATE TRIGGER tg_orden_desembolso_pedido_nuevo
  BEFORE UPDATE ON orden_desembolso
  FOR EACH ROW WHEN (NEW.reenvio_pedido IS NOT NULL AND NEW.reenvio_pedido IS DISTINCT FROM OLD.reenvio_pedido)
  EXECUTE FUNCTION fn_orden_desembolso_pedido_nuevo();

CREATE OR REPLACE FUNCTION fn_orden_desembolso_anula_pedido() RETURNS trigger AS $$
BEGIN
  UPDATE entregas.orden_desembolso
     SET reenvio_pedido = NULL, reenvio_pedido_por = NULL, reenvio_pedido_en = NULL
   WHERE entrega_id = NEW.entrega_id AND reenvio_pedido IS NOT NULL AND reenvio_aprobado_por IS NULL;
  RETURN NULL;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_orden_desembolso_anula_pedido ON orden_desembolso;
CREATE TRIGGER tg_orden_desembolso_anula_pedido
  AFTER UPDATE ON orden_desembolso
  FOR EACH ROW WHEN ((NEW.constancia_referencia, NEW.constancia_fecha, NEW.constancia_cargada_por, NEW.constancia_cargada_en)
       IS DISTINCT FROM
       (OLD.constancia_referencia, OLD.constancia_fecha, OLD.constancia_cargada_por, OLD.constancia_cargada_en))
  EXECUTE FUNCTION fn_orden_desembolso_anula_pedido();

ALTER TABLE intento_desembolso
  ADD CONSTRAINT uq_intento_desembolso_numero UNIQUE (orden_desembolso_id, numero_intento),
  ADD CONSTRAINT ck_intento_desembolso_fallo CHECK (
        resultado <> 'FALLO' OR codigo_error IS NOT NULL);

-- R-DES-02 · la cuenta destino tiene que estar verificada, fuera de enfriamiento y ser
-- DEL BENEFICIARIO de la entrega (R10-01, EJEC10, 2026-12-02). Sin la última condición, quien
-- emite elegía libremente a dónde iba el pozo: la firma de quien autorizó («corresponde pagarle
-- a X») no cubría el dato que importa. El usuario beneficiario lo dicen los datos de entregas:
-- el titular del turno que publicó grupos (réplica turno_del_grupo), y solo si ese titular ES el beneficiario
-- de la entrega. La cesión del derecho (el comprador del título cobraba) se retiró con la subasta (D27).
-- Si no se puede saber, NULL: la orden se rechaza (falla cerrado).
-- R10-17: vive en el esquema de ENTREGAS (no en el de reglas): solo lee tablas de entregas y entregas la
-- ejecuta para decidir lo mismo que el trigger; un servicio no ejecuta nada del esquema de otro (98.1).
CREATE OR REPLACE FUNCTION entregas.fn_ent_usuario_beneficiario(p_entrega_id UUID) RETURNS UUID AS $$
  SELECT (SELECT t.titular_usuario_id
            FROM entregas.turno_del_grupo t
           WHERE t.turno_id = e.turno_id
             AND t.titular_participante_id = e.beneficiario_participante_id)
    FROM entregas.entrega_fondo e
   WHERE e.id = p_entrega_id;
$$ LANGUAGE sql STABLE SET search_path = entregas;

-- R10-18 (EJEC10, 2026-12-02) · ¿la cuenta destino sigue apta para recibir ESTA entrega? NULL si lo esta; si no, el
-- motivo (sin ningun dato de la cuenta). La misma pregunta vale al crear la orden y en cada paso que la acerca a la
-- plata: antes solo se hacia en el INSERT, y una cuenta que dejaba de estar verificada con la orden en vuelo se
-- acreditaba igual. CU-28 la consulta antes de acreditar o reintentar; el trigger es la barrera de la base.
CREATE OR REPLACE FUNCTION entregas.fn_des_cuenta_no_apta(p_cuenta_id UUID, p_entrega_id UUID) RETURNS TEXT AS $$
DECLARE v_estado VARCHAR(15); v_bloqueada TIMESTAMPTZ; v_titular UUID; v_ref VARCHAR(120); v_beneficiario UUID;
BEGIN
  SELECT estado_verificacion, bloqueada_hasta, usuario_id, verificacion_ref
    INTO v_estado, v_bloqueada, v_titular, v_ref
    FROM entregas.cuenta_bancaria_beneficiario WHERE id = p_cuenta_id;
  IF v_estado IS DISTINCT FROM 'VERIFICADA' THEN
    RETURN 'NO_VERIFICADA';
  END IF;
  -- R10-14: verificada por un verificador, no por su titular.
  IF v_ref IS NULL THEN
    RETURN 'SIN_REFERENCIA_DEL_VERIFICADOR';
  END IF;
  IF v_bloqueada IS NOT NULL AND v_bloqueada > now() THEN
    RETURN 'EN_ENFRIAMIENTO';
  END IF;
  v_beneficiario := entregas.fn_ent_usuario_beneficiario(p_entrega_id);
  IF v_beneficiario IS NULL OR v_titular IS DISTINCT FROM v_beneficiario THEN
    RETURN 'NO_ES_DEL_BENEFICIARIO';
  END IF;
  RETURN NULL;
END $$ LANGUAGE plpgsql STABLE SET search_path = entregas;

-- R-DES-02 en la base: al crear la orden y en cada paso hacia la plata (enviar, reintentar, acreditar). Y R-SEG-04
-- en la anulacion (R10-18): solo se anula una orden RETENIDA, y no la anula quien la emitio ni quien cobra la entrega. R10-23: una orden que
-- llego al proveedor (intento PENDIENTE o TIMEOUT) no pasa a CANCELADA sin la referencia de la cancelacion que el
-- proveedor confirmo, ni con un pago informado: nunca dos pagos. R10-33: tampoco pasa a RECHAZADA (que libera la
-- entrega y deja emitir otra orden): con un intento PENDIENTE o TIMEOUT la orden queda RETENIDA hasta conciliar.
-- R-DES-10 · una orden devuelta se libera solo cuando cada pago hecho o posible tiene su devolucion. Es la unica definicion: la usan
-- el servicio y el disparador. Pagos hechos: los intentos EXITOSO o las referencias de pago informadas (la de la orden y las que
-- quedaron en incidencias), lo que sea mas. Pagos posibles: los intentos PENDIENTE y TIMEOUT. Devoluciones: referencias distintas,
-- de esta orden y por su importe; la repetida no suma. Un pago informado por otro importe frena por su lado: ninguna devolucion, ni de
-- mas, lo compensa, hasta que una persona cierre su incidencia. La cuenta es greatest(hechos + posibles - devoluciones, 0) + los de
-- otro importe abiertos.
CREATE OR REPLACE FUNCTION entregas.fn_des_pagos_sin_devolver(p_orden UUID, p_devolucion TEXT) RETURNS INTEGER AS $$
  WITH orden AS (
    SELECT o.id, o.entrega_id, o.referencia_proveedor, o.devolucion_ref FROM entregas.orden_desembolso o WHERE o.id = p_orden
  ), avisos AS (
    SELECT e.valor ->> 'referenciaProveedor' AS referencia, coalesce(e.valor ->> 'hecho', 'PAGO') AS hecho, i.tipo,
           i.estado NOT IN ('RESUELTA', 'CERRADA') AS abierta
      FROM orden o
      JOIN entregas.incidencia_entrega i ON i.entrega_id = o.entrega_id
      CROSS JOIN LATERAL jsonb_array_elements(
             CASE WHEN jsonb_typeof(i.evidencias) = 'array' THEN i.evidencias ELSE '[]'::jsonb END) AS e(valor)
     WHERE e.valor ->> 'ordenId' = p_orden::text AND e.valor ->> 'referenciaProveedor' IS NOT NULL
  ), pagos AS (
    SELECT o.referencia_proveedor AS referencia FROM orden o WHERE o.referencia_proveedor IS NOT NULL
    UNION
    SELECT a.referencia FROM avisos a
     WHERE a.hecho = 'PAGO_DE_OTRO_IMPORTE'
        OR (a.hecho = 'PAGO' AND a.tipo IN ('CUENTA_DESTINO_NO_VERIFICADA', 'MONTO_NO_COINCIDE', 'ENTREGA_DUPLICADA'))
  ), informadas AS (
    SELECT p_devolucion AS referencia WHERE p_devolucion IS NOT NULL
    UNION
    SELECT a.referencia FROM avisos a WHERE a.hecho = 'DEVOLUCION'
  ), devoluciones AS (
    SELECT o.devolucion_ref AS referencia FROM orden o WHERE o.devolucion_ref IS NOT NULL
    UNION
    -- Cuenta la de esta orden y por su importe: no la que tambien vino por otro importe, ni la que el banco ya uso en otra orden.
    SELECT d.referencia FROM informadas d
     WHERE NOT EXISTS (SELECT 1 FROM avisos a WHERE a.referencia = d.referencia AND a.hecho = 'DEVOLUCION_DE_OTRO_IMPORTE')
       AND NOT EXISTS (SELECT 1 FROM entregas.orden_desembolso x WHERE x.devolucion_ref = d.referencia AND x.id <> p_orden)
       AND NOT EXISTS (SELECT 1 FROM entregas.incidencia_entrega x
                         CROSS JOIN LATERAL jsonb_array_elements(
                                CASE WHEN jsonb_typeof(x.evidencias) = 'array' THEN x.evidencias ELSE '[]'::jsonb END) AS e(valor)
                        WHERE e.valor ->> 'referenciaProveedor' = d.referencia AND e.valor ->> 'ordenId' <> p_orden::text
                          AND e.valor ->> 'hecho' LIKE 'DEVOLUCION%')
  ), intentos AS (
    SELECT count(*) FILTER (WHERE i.resultado = 'EXITOSO') AS hechos,
           count(*) FILTER (WHERE i.resultado IN ('PENDIENTE', 'TIMEOUT')) AS posibles
      FROM entregas.intento_desembolso i WHERE i.orden_desembolso_id = p_orden
  )
  SELECT (greatest(greatest(i.hechos, (SELECT count(*) FROM pagos)) + i.posibles - (SELECT count(*) FROM devoluciones), 0)
          -- Un pago de otro importe frena por su lado: una devolucion de mas no lo compensa. Lo cierra una persona.
          + (SELECT count(*) FROM avisos a
              WHERE a.abierta AND (a.hecho = 'PAGO_DE_OTRO_IMPORTE' OR (a.hecho = 'PAGO' AND a.tipo = 'MONTO_NO_COINCIDE'))))::integer
    FROM intentos i
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION fn_des_validar_cuenta_destino() RETURNS trigger AS $$
DECLARE v_motivo TEXT; v_ejecutor UUID;
BEGIN
  IF TG_OP = 'UPDATE' AND NEW.estado IS NOT DISTINCT FROM OLD.estado THEN
    RETURN NEW;
  END IF;
  IF TG_OP = 'UPDATE' AND OLD.estado = 'DEVUELTA_POR_BANCO' THEN
    RAISE EXCEPTION 'R-DES-10: el banco devolvio la orden %: se paga con otra orden', NEW.id;
  END IF;
  IF TG_OP = 'UPDATE' AND NEW.estado = 'DEVUELTA_POR_BANCO'
     AND entregas.fn_des_pagos_sin_devolver(NEW.id, NEW.devolucion_ref) > 0 THEN
    RAISE EXCEPTION 'R-DES-10: la orden % tiene pagos hechos o posibles sin su devolucion: no se libera sin conciliar', NEW.id;
  END IF;
  IF TG_OP = 'UPDATE' AND NEW.estado = 'RECHAZADA'
     AND EXISTS (SELECT 1 FROM intento_desembolso i
                  WHERE i.orden_desembolso_id = NEW.id AND i.resultado IN ('PENDIENTE', 'TIMEOUT')) THEN
    RAISE EXCEPTION 'R-DES-07: la orden % tiene un intento con desenlace desconocido: no se rechaza sin conciliar', NEW.id;
  END IF;
  IF TG_OP = 'UPDATE' AND NEW.estado IN ('CANCELADA', 'ANULACION_PENDIENTE') THEN
    IF NOT (OLD.estado = 'RETENIDA'
            OR (OLD.estado = 'ANULACION_PENDIENTE' AND NEW.estado = 'CANCELADA')) THEN
      RAISE EXCEPTION 'R-DES-07: solo se anula una orden RETENIDA (esta en %)', OLD.estado;
    END IF;
    SELECT ejecutada_por INTO v_ejecutor FROM entrega_fondo WHERE id = NEW.entrega_id;
    IF NEW.anulada_por IS NOT DISTINCT FROM v_ejecutor THEN
      RAISE EXCEPTION 'R-SEG-04: quien emitio la orden % no la anula', NEW.id;
    END IF;
    -- Condicion 105: tampoco quien cobra la entrega.
    IF NEW.anulada_por = entregas.fn_ent_usuario_beneficiario(NEW.entrega_id) THEN
      RAISE EXCEPTION 'R-DES-07: quien cobra la entrega no anula su orden %', NEW.id;
    END IF;
    IF NEW.estado = 'CANCELADA' AND NEW.referencia_proveedor IS NOT NULL THEN
      RAISE EXCEPTION 'R-DES-07: el proveedor informo el pago de la orden %: no se anula', NEW.id;
    END IF;
    IF NEW.estado = 'CANCELADA' AND NEW.cancelacion_proveedor_ref IS NULL
       AND EXISTS (SELECT 1 FROM intento_desembolso i
                    WHERE i.orden_desembolso_id = NEW.id AND i.resultado IN ('PENDIENTE', 'TIMEOUT')) THEN
      RAISE EXCEPTION 'R-DES-07: la orden % llego al proveedor: se anula solo con su cancelacion confirmada', NEW.id;
    END IF;
    RETURN NEW;
  END IF;
  IF TG_OP = 'INSERT' OR NEW.estado IN ('CREADA', 'ENVIADA_A_PROVEEDOR', 'EN_PROCESO', 'ACREDITADA') THEN
    v_motivo := entregas.fn_des_cuenta_no_apta(NEW.cuenta_destino_id, NEW.entrega_id);
    IF v_motivo IS NOT NULL THEN
      -- El motivo dicho en palabras, igual que antes de R10-18, y su codigo al final para quien lo filtre.
      RAISE EXCEPTION 'R-DES-02: la cuenta destino % %, entrega % (%)',
                      NEW.cuenta_destino_id,
                      CASE v_motivo
                        WHEN 'NO_VERIFICADA' THEN 'no está verificada'
                        WHEN 'SIN_REFERENCIA_DEL_VERIFICADOR' THEN 'no tiene referencia del verificador'
                        WHEN 'EN_ENFRIAMIENTO' THEN 'está en enfriamiento'
                        ELSE 'no es del beneficiario' END,
                      NEW.entrega_id, v_motivo;
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

-- R10-17: la version anterior vivia en el esquema de reglas; se retira una vez que el trigger usa la de entregas.
DROP FUNCTION IF EXISTS aportes.fn_ent_usuario_beneficiario(UUID);

-- R10-18: tambien en UPDATE OF estado (antes solo BEFORE INSERT).
CREATE TRIGGER tg_orden_desembolso_cuenta_verificada
  BEFORE INSERT OR UPDATE OF estado ON orden_desembolso
  FOR EACH ROW EXECUTE FUNCTION fn_des_validar_cuenta_destino();

-- R-DES-08 · P-25 (decision de Pablo 2026-12-02): la titularidad de una cuenta destino la decide un OPERADOR que no
-- es su titular (cuatro ojos sobre la plata propia), una sola vez de primera mano (uq parcial por cuenta) y solo sobre
-- una cuenta PENDIENTE. P-25b (decision de Pablo 2026-12-02, R10-27): una RECHAZADA cuyo titular pidio revision queda
-- EN_REVISION, y la decide de nuevo un SEGUNDO operador distinto del que tomo la decision revisada; la revision es otra
-- fila (append-only) con revisa_a_id = la decision RECHAZADA, una sola por decision (uq de revisa_a_id).
-- El servicio lo comprueba antes (AP-CU18-10 / AP-CU18-15 / 409); esto lo repite para cualquier rol y cualquier camino.
CREATE OR REPLACE FUNCTION fn_des_verificacion_por_operador() RETURNS trigger AS $$
DECLARE v_titular UUID; v_estado TEXT; v_ref TEXT; v_rev_cuenta UUID; v_rev_por UUID; v_rev_decision TEXT;
BEGIN
  SELECT usuario_id, estado_verificacion, verificacion_ref INTO v_titular, v_estado, v_ref
    FROM cuenta_bancaria_beneficiario WHERE id = NEW.cuenta_destino_id;
  IF NEW.verificada_por IS NOT DISTINCT FROM v_titular THEN
    RAISE EXCEPTION 'R-DES-08: el titular no decide la verificacion de su propia cuenta %', NEW.cuenta_destino_id;
  END IF;
  IF NEW.revisa_a_id IS NULL THEN
    IF v_estado IS DISTINCT FROM 'PENDIENTE' THEN
      RAISE EXCEPTION 'R-DES-08: la cuenta % ya esta % (solo se decide una PENDIENTE)', NEW.cuenta_destino_id, v_estado;
    END IF;
    RETURN NEW;
  END IF;
  IF v_estado IS DISTINCT FROM 'EN_REVISION' THEN
    RAISE EXCEPTION 'R-DES-08: la cuenta % esta % (solo se revisa una EN_REVISION)', NEW.cuenta_destino_id, v_estado;
  END IF;
  SELECT cuenta_destino_id, verificada_por, decision INTO v_rev_cuenta, v_rev_por, v_rev_decision
    FROM verificacion_cuenta_destino WHERE id = NEW.revisa_a_id;
  IF v_rev_cuenta IS DISTINCT FROM NEW.cuenta_destino_id OR v_rev_decision IS DISTINCT FROM 'RECHAZADA'
     OR v_ref IS DISTINCT FROM NEW.revisa_a_id::text THEN
    RAISE EXCEPTION 'R-DES-08: la revision % no es de la ultima decision RECHAZADA de la cuenta %',
                    NEW.revisa_a_id, NEW.cuenta_destino_id;
  END IF;
  IF NEW.verificada_por IS NOT DISTINCT FROM v_rev_por THEN
    RAISE EXCEPTION 'R-DES-08: quien rechazo la cuenta % no revisa su propia decision', NEW.cuenta_destino_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SET search_path = entregas;

CREATE TRIGGER tg_verificacion_cuenta_destino_operador
  BEFORE INSERT ON verificacion_cuenta_destino
  FOR EACH ROW EXECUTE FUNCTION fn_des_verificacion_por_operador();

-- R-DES-08 · P-25b: una decision de primera mano por cuenta (las revisiones no cuentan). Cambia el predicado, asi que
-- el indice va con nombre nuevo y el anterior (unico por cuenta, sin predicado) se retira, como en R10-18.
DROP INDEX IF EXISTS uq_verificacion_cuenta_destino_cuenta_destino_id;
CREATE UNIQUE INDEX IF NOT EXISTS uq_verificacion_cuenta_destino_inicial
  ON verificacion_cuenta_destino (cuenta_destino_id)
  WHERE (revisa_a_id IS NULL);

-- R-DES-03 · el fondeo del pozo cuadra y el pendiente es la deuda conservada
ALTER TABLE fondeo_entrega
  ADD CONSTRAINT ck_fondeo_entrega_cuadra CHECK (monto_pozo = monto_confirmado + monto_cubierto_mutual + monto_faltante),
  ADD CONSTRAINT ck_fondeo_entrega_pendiente CHECK (monto_pendiente = monto_faltante),
  ADD CONSTRAINT ck_fondeo_entrega_estado CHECK (
        (estado = 'FONDEADO') = (monto_pendiente = 0)
    AND (estado <> 'FONDEADO' OR fondeada_en IS NOT NULL));

-- R-DES-04 y R-DES-05 (oferta viva por turno; una cesion viva por turno) se retiraron con las tablas
-- `oferta_turno` y `cesion_derecho` (D-L2-1 y D27: la subasta y el mercado de turnos ya no existen).

-- R-DES-06 · sin autor solo si la abrió el sistema (F3.L2.M01: la entrega automática con faltante).
-- origen NULL es una fila anterior a la columna: cuenta como PERSONA (todas tienen autor). COALESCE porque
-- un CHECK que da NULL se acepta.
ALTER TABLE incidencia_entrega
  ADD CONSTRAINT ck_incidencia_entrega_autor CHECK (
        (COALESCE(origen, 'PERSONA') = 'SISTEMA' AND reportada_por IS NULL)
     OR (COALESCE(origen, 'PERSONA') = 'PERSONA' AND reportada_por IS NOT NULL));

-- R-DES-09 · una deducción por entrega y clave. Hoy ningún caso de uso escribe deduccion_entrega
-- (ambigüedad A6: la entrega sale sin deducciones sobre el principal).
-- Parcial porque las filas de antes (y las semillas de dev/volumen) no tienen clave; todo escritor
-- nuevo la escribe. Un SELECT previo no alcanza: entre el SELECT y el INSERT entra el duplicado
-- (regla 91.2.4). B-02 · EJEC1 2026-12-01.
CREATE UNIQUE INDEX IF NOT EXISTS uq_deduccion_entrega_clave
  ON deduccion_entrega (entrega_id, clave_idempotencia)
  WHERE clave_idempotencia IS NOT NULL;
-- R1-02 (REV-1): el UNIQUE parcial no frena a un escritor que omite la clave. El CHECK obliga a toda fila
-- NUEVA; NOT VALID deja sin validar las anteriores a la columna (regla 97.3.5: expandir, migrar, contraer).
-- R2-03: se agrega SOLO si no existe. Antes se reescribía (DROP + ADD NOT VALID) en cada aplicación y deshacía
-- un VALIDATE hecho después del backfill. Plan de contracción: REPORTE de EJEC1 § R2-03.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_deduccion_entrega_clave') THEN
    ALTER TABLE deduccion_entrega
      ADD CONSTRAINT ck_deduccion_entrega_clave CHECK (clave_idempotencia IS NOT NULL) NOT VALID;
  END IF;
END $$;
```

---

## R-ORG — Organizador y automatización

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-ORG-01 | **RETIRADA (D25, H5.S1.M3):** Una solicitud de organizador pendiente por usuario | Gobernanza | [[CU-90 Postular a organizador y habilitarse]] |
| R-ORG-02 | **RETIRADA (D25, H5.S1.M3):** Un solo contrato de organizador vigente, y sin él no se crean grupos | ASFI Consumidor Financiero | [[CU-91 Firmar y rescindir el contrato de organizador]] |
| R-ORG-03 | **RETIRADA (D25, H5.S1.M3):** Un contrato firmado no se modifica: se emite versión nueva | Evidencia oponible | [[CU-91 Firmar y rescindir el contrato de organizador]] |
| R-ORG-04 | Una evaluación de desempeño por organizador y período | Trazabilidad | [[CU-92 Evaluar el desempeño del organizador]] |
| R-ORG-05 | Una apelación por sanción, resuelta por quien no la aplicó | Debido proceso | [[CU-93 Sancionar al organizador y resolver su apelación]] |
| R-ORG-06 | Solo escalar a cobranza (el paso hacia la sanción) exige confirmación humana; entrega, cobro, mora y liquidación corren solas con las barreras de la operación (F2.M8) | Control interno | [[CU-95 Definir una regla de automatización]] |
| R-ORG-07 | Una tarea automatizada por clave de idempotencia | Integridad | [[CU-96 Programar y ejecutar una tarea automatizada]] |
| R-ORG-08 | **RETIRADA (D25, H5.S1.M3):** Cada resolución de una habilitación se conserva íntegra, con motivo y revisión, y la revisión es un registro nuevo | Debido proceso · Evidencia oponible | [[CU-90 Postular a organizador y habilitarse]] |
| R-ORG-09 | Una regla automática la enciende otra persona que quien la definió; queda escrito quién fue, y quién la definió no se cambia después | Segregación de funciones · control interno | [[CU-95 Definir una regla de automatización]] |

```sql
-- R-ORG-01, R-ORG-02, R-ORG-03 y R-ORG-08 · RETIRADAS (D25, H5.S1.M3, Pablo 2026-12-09/2026-12-10): la postulacion,
-- la habilitacion, el contrato y la capacitacion del organizador profesional ya no existen. Sus tablas
-- (solicitud_organizador, diligencia_reforzada_comprobada, decision_habilitacion, requisito_habilitacion,
-- capacitacion_organizador y contrato_organizador), el trigger grupos.tg_grupo_contrato_organizador y su funcion
-- grupos.fn_org_validar_contrato_grupo() los quita el CONTRACT 15_infra/contract_h5s1m3_organizador_profesional.sql
-- (CONTRAER_H5S1M3, scripts/modelo.py) sobre una base que los tenia.

-- R-ORG-04 · una evaluación por organizador y período
ALTER TABLE evaluacion_desempeno
  ADD CONSTRAINT uq_evaluacion_org_periodo UNIQUE (organizador_id, periodo_evaluado);

ALTER TABLE metrica_organizador
  ADD CONSTRAINT uq_metrica_org_codigo UNIQUE (evaluacion_id, codigo),
  ADD CONSTRAINT ck_metrica_org_peso CHECK (peso >= 0 AND peso <= 1);

-- R-ORG-05 · una apelación por sanción, y no la resuelve quien la aplicó
ALTER TABLE apelacion_sancion_org
  ADD CONSTRAINT uq_apelacion_por_sancion UNIQUE (sancion_organizador_id),
  ADD CONSTRAINT ck_apelacion_org_resuelta CHECK (
        estado = 'PENDIENTE'
     OR (resuelta_en IS NOT NULL AND resuelta_por IS NOT NULL AND resolucion IS NOT NULL));

CREATE OR REPLACE FUNCTION fn_org_validar_resolutor() RETURNS trigger AS $$
DECLARE v_aplicada_por UUID;
BEGIN
  IF NEW.resuelta_por IS NULL THEN RETURN NEW; END IF;
  SELECT aplicada_por INTO v_aplicada_por
    FROM sancion_organizador WHERE id = NEW.sancion_organizador_id;
  IF v_aplicada_por = NEW.resuelta_por THEN
    RAISE EXCEPTION 'R-ORG-05: quien aplicó la sanción no puede resolver su apelación';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_apelacion_org_resolutor
  BEFORE INSERT OR UPDATE ON apelacion_sancion_org
  FOR EACH ROW EXECUTE FUNCTION fn_org_validar_resolutor();

ALTER TABLE sancion_organizador
  ADD CONSTRAINT ck_sancion_org_vigencia CHECK (
        vigente_hasta IS NULL OR vigente_hasta > vigente_desde);

-- R-ORG-06 · lo que desemboca en una sancion no se automatiza solo (F2.M8: entrega, cobro, mora y liquidacion ya no se confirman a mano)
ALTER TABLE regla_automatizacion
  ADD CONSTRAINT ck_regla_confirmacion_humana CHECK (
        accion <> 'ESCALAR_COBRANZA'
     OR requiere_confirmacion_humana),
  ADD CONSTRAINT ck_regla_prioridad CHECK (prioridad BETWEEN 1 AND 99);

CREATE UNIQUE INDEX uq_regla_automatizacion_prioridad
  ON regla_automatizacion (disparador, prioridad)
  WHERE (activa);

-- R-ORG-09 · dos personas: quien define una regla automatica no la enciende. Las de la semilla nacen encendidas y sin
-- autor; un servicio no puede insertar una encendida. Una regla apagada sin autor (de antes de esta columna) no se
-- enciende: se vuelve a definir.
CREATE OR REPLACE FUNCTION fn_org_segunda_persona_de_regla() RETURNS trigger AS $$
BEGIN
  IF TG_NARGS > 0 THEN RAISE EXCEPTION 'R-ORG-09: %', TG_ARGV[0]; END IF;
  IF NEW.definida_por IS DISTINCT FROM OLD.definida_por AND NEW.definida_por IS NOT NULL THEN
    RAISE EXCEPTION 'R-ORG-09: quien definió la regla no se cambia';
  END IF;
  IF NEW.activa AND NOT OLD.activa THEN
    IF NEW.definida_por IS NULL OR NEW.activada_por IS NULL OR NEW.activada_por = NEW.definida_por THEN
      RAISE EXCEPTION 'R-ORG-09: la regla la enciende otra persona que quien la definió';
    END IF;
  ELSIF NEW.activada_por IS DISTINCT FROM OLD.activada_por AND NEW.activada_por IS NOT NULL THEN
    RAISE EXCEPTION 'R-ORG-09: quién encendió la regla se escribe al encenderla, y no se cambia';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_regla_automatizacion_segunda_persona
  BEFORE UPDATE OF activa, definida_por, activada_por ON regla_automatizacion
  FOR EACH ROW EXECUTE FUNCTION fn_org_segunda_persona_de_regla();

CREATE TRIGGER tg_regla_automatizacion_no_nace_encendida
  BEFORE INSERT ON regla_automatizacion
  FOR EACH ROW WHEN (NEW.activa AND current_user LIKE 'svc\_%')
  EXECUTE FUNCTION fn_org_segunda_persona_de_regla('una regla no nace encendida, la enciende otra persona');

CREATE TRIGGER tg_regla_automatizacion_personas_no_se_borran
  BEFORE UPDATE OF definida_por, activada_por ON regla_automatizacion
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND (
        (OLD.definida_por IS NOT NULL AND NEW.definida_por IS NULL)
     OR (OLD.activada_por IS NOT NULL AND NEW.activada_por IS NULL)))
  EXECUTE FUNCTION fn_org_segunda_persona_de_regla('quién definió y quién encendió la regla no se borran');

-- Lo que la regla hace queda fijo desde que se define: si pudiera cambiar despues, quien la enciende aprobaria otra cosa.
-- Para cambiarla se define otra.
CREATE TRIGGER tg_regla_automatizacion_contenido_fijo
  BEFORE UPDATE OF codigo, disparador, expresion_disparo, condicion, accion, requiere_confirmacion_humana, prioridad
  ON regla_automatizacion
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND
        (NEW.codigo, NEW.disparador, NEW.expresion_disparo, NEW.condicion, NEW.accion,
         NEW.requiere_confirmacion_humana, NEW.prioridad)
        IS DISTINCT FROM
        (OLD.codigo, OLD.disparador, OLD.expresion_disparo, OLD.condicion, OLD.accion,
         OLD.requiere_confirmacion_humana, OLD.prioridad))
  EXECUTE FUNCTION fn_org_segunda_persona_de_regla('lo que hace una regla no se cambia después de definirla; se define otra');

-- Lo que la regla hace queda fijo desde que se define: si pudiera cambiar despues, quien la enciende aprobaria otra cosa.
-- Para cambiarla se define otra.
CREATE TRIGGER tg_regla_automatizacion_contenido_fijo
  BEFORE UPDATE OF codigo, disparador, expresion_disparo, condicion, accion, requiere_confirmacion_humana, prioridad
  ON regla_automatizacion
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND
        (NEW.codigo, NEW.disparador, NEW.expresion_disparo, NEW.condicion, NEW.accion,
         NEW.requiere_confirmacion_humana, NEW.prioridad)
        IS DISTINCT FROM
        (OLD.codigo, OLD.disparador, OLD.expresion_disparo, OLD.condicion, OLD.accion,
         OLD.requiere_confirmacion_humana, OLD.prioridad))
  EXECUTE FUNCTION fn_org_segunda_persona_de_regla('lo que hace una regla no se cambia después de definirla; se define otra');

-- R-ORG-07 · una tarea por hecho disparador
-- La clave se ampara en la regla y el grupo, no es global (R-BIL-06).
CREATE UNIQUE INDEX uq_tarea_automatizada_clave
  ON tarea_automatizada (regla_id, grupo_id, clave_idempotencia);

ALTER TABLE tarea_automatizada
  ADD CONSTRAINT ck_tarea_intentos CHECK (intentos >= 0);

ALTER TABLE ejecucion_tarea
  ADD CONSTRAINT ck_ejecucion_tarea_error CHECK (
        resultado <> 'FALLO' OR mensaje_error IS NOT NULL),
  ADD CONSTRAINT ck_ejecucion_tarea_fin CHECK (
        finalizada_en IS NULL OR finalizada_en >= iniciada_en);
```

---

## R-CTB — Contabilidad financiera y ERP

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-CTB-01 | Un período contable por ejercicio y mes; no se asienta en uno cerrado, y el asiento sin período recibe el abierto que le toca por su fecha | Ley 393 · Código de Comercio | [[CU-100 Abrir y cerrar el período contable]] |
| R-CTB-02 | Solo las cuentas de movimiento reciben asientos; una sumarizadora no | NIIF · plan de cuentas | [[CU-106 Generar el estado financiero del período]] |
| R-CTB-03 | Un presupuesto por centro de costo y ejercicio | Control interno | [[CU-101 Presupuestar por centro de costo]] |
| R-CTB-04 | Una factura por proveedor y número, y un tercero por documento, aunque se escriban con otros espacios o signos; el saldo nunca queda negativo | Código de Comercio | [[CU-103 Registrar y pagar una factura de proveedor]] |
| R-CTB-05 | Quien carga o aprueba una factura de proveedor, o dio de alta al proveedor, no autoriza su pago; si no consta quién fue, no se paga | Control interno · segregación | [[CU-103 Registrar y pagar una factura de proveedor]] |
| R-CTB-06 | Una cuenta por cobrar no se cobra por encima de su saldo, y se cobra en su moneda | NIIF | [[CU-104 Cobrar una cuenta por cobrar]] |
| R-CTB-07 | Una depreciación por activo y período | NIIF | [[CU-105 Depreciar un activo fijo]] |
| R-CTB-08 | Un solo estado financiero definitivo por período y tipo, posterior al cierre; antes, a lo sumo un provisorio | NIIF · Ley 393 | [[CU-106 Generar el estado financiero del período]] |
| R-CTB-09 | El saldo de una cuenta contable se deriva del libro, no lo escribe la aplicación | NIIF · partida doble | [[CU-24 Registrar el asiento contable de una operación]] |
| R-CTB-10 | Un movimiento contable es de la misma moneda que su cuenta, y la cuenta no cambia de moneda con movimientos | NIIF · partida doble | [[CU-24 Registrar el asiento contable de una operación]] |
| R-CTB-11 | Un pago a proveedor por factura y clave de idempotencia: reintentar el mismo pago no lo duplica | Control interno · idempotencia de dinero (regla 91.1.4) | [[CU-103 Registrar y pagar una factura de proveedor]] |
| R-CTB-12 | Un pago a proveedor va en la moneda de su factura, y una factura, en la de su orden; hasta tener tipo de cambio, las compras nuevas van en bolivianos | Regla 91.1.2 (importe con moneda) · NIIF | [[CU-103 Registrar y pagar una factura de proveedor]] |
| R-CTB-13 | Las facturas de una orden de compra son de su proveedor y juntas no superan lo aprobado | Control interno | [[CU-103 Registrar y pagar una factura de proveedor]] |
| R-CTB-14 | Quien crea una orden de compra no la aprueba, su autor no se cambia y, una vez aprobada, tampoco su monto, su moneda ni su proveedor | Control interno · segregación | [[CU-102 Dar de alta un tercero comercial y su orden de compra]] |
| R-CTB-15 | Una factura de proveedor la aprueba otra persona que quien la cargó, pidió su orden o dio de alta al proveedor; una sola vez. Si no consta quién fue, espera a que otra persona lo reconfirme | Control interno · segregación | [[CU-103 Registrar y pagar una factura de proveedor]] |
| R-CTB-16 | Todo pago a proveedor lleva el número de su comprobante, que no se repite, y no se hace en efectivo | Control interno | [[CU-103 Registrar y pagar una factura de proveedor]] |
| R-CTB-17 | Un período pasa de abierto a en cierre y de ahí a cerrado, después de su último día; cerrado, no cambia más | Ley 393 · Código de Comercio | [[CU-100 Abrir y cerrar el período contable]] |
| R-CTB-18 | Una factura, un pago, una cuenta por cobrar o un cobro se anula entero, con motivo y entre dos personas; nunca se borra | Código de Comercio · control interno | [[CU-210 Anular un documento de compra o de cobro]] |
| R-CTB-50 | Un presupuesto lo aprueba otra persona que quien lo creó o le agregó partidas; aprobado, no cambia más que lo ejecutado | Control interno · segregación | [[CU-101 Presupuestar por centro de costo]] |
| R-CTB-51 | Una factura gasta sólo del presupuesto de su centro de costo; sin centro, su gasto queda sin asignar | Control interno | [[CU-103 Registrar y pagar una factura de proveedor]] |
| R-CTB-52 | El cobro de una cuenta por cobrar lo registra otra persona que quien la abrió. Si no consta quién fue, espera a que alguien lo reconfirme | Control interno · segregación | [[CU-104 Cobrar una cuenta por cobrar]] |
| R-CTB-53 | Cada hecho de un documento, y su anulación, se informa al libro una sola vez | Regla 91.1.4 (idempotencia) · integridad del libro | [[CU-104 Cobrar una cuenta por cobrar]] |
| R-CTB-54 | Un cobro por cuenta y clave de idempotencia: reintentar el mismo cobro no lo duplica | Control interno · idempotencia de dinero (regla 91.1.4) | [[CU-104 Cobrar una cuenta por cobrar]] |
| R-CTB-55 | Desde el importe del tope, sola o sumada a las del mismo proveedor en siete días corridos, una factura de compra lleva una segunda aprobación, de una persona que no la cargó, pidió, aprobó ni dio de alta al proveedor; sin ella no se paga, y quien la da no paga | Control interno · segregación | [[CU-103 Registrar y pagar una factura de proveedor]] |
| R-CTB-56 | El tope de compra se cambia entre dos personas y rige desde su fecha, nunca hacia atrás. La última decisión confirmada cancela la que estaba programada y no había empezado | Control interno | [[CU-211 Fijar el tope de la segunda aprobación]] |
| R-CTB-57 | Un pago cargado con un dato equivocado se vuelve a cargar una sola vez, en la misma factura; el nuevo dice a cuál reemplaza y es el único que puede repetir su comprobante. Lo pide otra persona que quien lo registró, salvo que deje dicho que no hay otra | Control interno · segregación | [[CU-210 Anular un documento de compra o de cobro]] |
| R-CTB-58 | El archivo de una factura no se cambia ni se borra: guarda su huella, quién lo subió y cuándo, y sólo en la carpeta de esa factura. Hasta cinco por factura, y ninguno más si está anulada | Código de Comercio · respaldo de la compra | [[CU-212 Guardar el archivo de una factura]] |
| R-CTB-59 | Una nota de crédito baja el saldo de una cuenta por cobrar una sola vez, en su moneda y sin pasarse de lo que falta cobrar; si dejaría un saldo a favor, no entra hasta que Contabilidad decida. Mientras una corrección recibida no tenga su nota, esa cuenta no se cobra | Código de Comercio · idempotencia de dinero (regla 91.1.4) | [[CU-104 Cobrar una cuenta por cobrar]] |
| R-CTB-60 | La cuenta bancaria de un proveedor la propone una persona y la confirma otra; después hay una espera antes de pagarle, y ninguna de las dos autoriza esos pagos. El número se guarda cifrado y sólo se ven sus últimos cuatro dígitos | Control interno (fraude por cambio de cuenta) | [[CU-102 Dar de alta un tercero comercial y su orden de compra]] |
| R-CTB-61 | Un mes no se cierra mientras le quede una nota de crédito de publicidad sin asentar: la corrección recibida sin su nota, o la nota que el libro todavía no tiene. Frena su mes y no otro | Código de Comercio (asientos completos del período) | [[CU-104 Cobrar una cuenta por cobrar]] |
| R-CTB-62 | Un archivo de extracto de la empresa entra una sola vez, con sus líneas; el cruce propone y no asienta | Control interno · conciliación | [[CU-106 Generar el estado financiero del período]] |
| R-CTB-63 | Quien rinde un gasto no lo aprueba ni lo rechaza, se resuelve una sola vez y resuelta no admite más gastos | Control interno · segregación | [[CU-103 Registrar y pagar una factura de proveedor]] |
| R-CTB-64 | Un contrato por proveedor y número, que termina el día en que empieza o después; se reemplaza una sola vez y por el mismo proveedor | Control interno | [[CU-102 Dar de alta un tercero comercial y su orden de compra]] |
| R-CTB-65 | Un comprobante (quién lo emitió, número y fecha) se rinde una sola vez; vuelve a entrar si su rendición se rechazó | Control interno · doble rendición | [[CU-103 Registrar y pagar una factura de proveedor]] |
| R-CTB-20 | Todo asiento pertenece a un período; el que nació sin él se ubica por su fecha, y no se cierra un mes con asientos sin ubicar | NIIF · integridad del cierre | [[CU-100 Abrir y cerrar el período contable]] |
| R-CTB-30 | Una factura de publicidad tiene una sola cuenta por cobrar, la abra el evento o una persona | Idempotencia de dinero (regla 91.1.4) | [[CU-104 Cobrar una cuenta por cobrar]] · [[CU-114 Liquidar y facturar el gasto publicitario]] |
| R-CTB-21 | Cada extracto emitido dice quién lo pidió, en qué moneda y formato, y guarda la huella de su código de comprobación; no se edita | ASFI Consumidor Financiero · Control interno | [[CU-15 Emitir extracto y certificado de saldo]] |
| R-CTB-23 | Cada hecho del ERP entra una vez, completo, y tiene un solo asiento | NIIF · partida doble | [[CU-24 Registrar el asiento contable de una operación]] |
| R-CTB-24 | La plata de la empresa y la de la gente no se mezclan en un asiento | Ley 393 · custodia separada | [[CU-24 Registrar el asiento contable de una operación]] |
| R-CTB-22 | El saldo contable avanza con cada movimiento y nadie más lo escribe; todos los días se compara con el mayor, y una diferencia frena el cierre | NIIF · integridad del cierre | [[CU-24 Registrar el asiento contable de una operación]] |
| R-CTB-19 | Una transferencia de billetera nace con su asiento contable; las anteriores a la regla quedan como estaban | NIIF · partida doble | [[CU-12 Transferir saldo entre billeteras]] |
| R-CTB-25 | Todos los días el libro se compara con las billeteras y con el banco; lo que falta para comparar se dice, nunca se da por igual | NIIF · integridad del libro | [[CU-230 Controlar el libro contable todos los días]] |
| R-CTB-26 | Una diferencia confirmada abre un caso; lo cierra otra persona distinta de quien lo explica, y solo cuando el control ya da igual | Separación de funciones | [[CU-230 Controlar el libro contable todos los días]] |

```sql
-- R-CTB-01 · un período por ejercicio y mes, y nada se asienta en uno cerrado
ALTER TABLE ejercicio_fiscal
  ADD CONSTRAINT ck_ejercicio_fiscal_rango CHECK (fecha_fin > fecha_inicio),
  ADD CONSTRAINT ck_ejercicio_fiscal_cierre CHECK (
        estado <> 'CERRADO' OR (cerrado_en IS NOT NULL AND cerrado_por IS NOT NULL));

ALTER TABLE periodo_contable
  ADD CONSTRAINT uq_periodo_contable_ejercicio_mes
    UNIQUE (ejercicio_fiscal_id, mes),
  ADD CONSTRAINT ck_periodo_contable_rango CHECK (fecha_fin > fecha_inicio);

-- El cierre guarda el cuadre del momento: si no cuadra, no es un cierre.
ALTER TABLE cierre_periodo_contable
  ADD CONSTRAINT ck_cierre_periodo_cuadrado CHECK (total_debe = total_haber);

CREATE OR REPLACE FUNCTION fn_ctb_periodo_abierto() RETURNS trigger AS $$
DECLARE
  v_estado TEXT;
  v_dia DATE := (NEW.fecha AT TIME ZONE 'America/La_Paz')::date;
BEGIN
  IF NEW.periodo_contable_id IS NULL
     AND EXISTS (SELECT 1 FROM periodo_contable WHERE v_dia BETWEEN fecha_inicio AND fecha_fin) THEN
    -- El asiento automático no conoce el período (es del ERP): lo pone la base por su fecha de Bolivia. Sin esto
    -- nacía sin período, entraba en un mes cerrado y ningún cierre ni balance lo sumaba. Si el de su fecha ya
    -- cerró, va al primero abierto que le sigue: lo sellado no cambia y la operación de la persona no se frena.
    -- Sin ninguno abierto queda sin período, que nunca es uno cerrado, y lo informa el control contable.
    -- FOR SHARE: el cierre espera a los asientos en curso. Si el período elegido se cierra mientras este
    -- asiento espera, la fila deja de cumplir y se elige de nuevo.
    LOOP
      SELECT p.id INTO NEW.periodo_contable_id
        FROM periodo_contable p
       WHERE p.estado = 'ABIERTO' AND p.fecha_fin >= v_dia
       ORDER BY p.fecha_inicio, p.id
       LIMIT 1
         FOR SHARE OF p;
      EXIT WHEN FOUND OR NOT EXISTS (
        SELECT 1 FROM periodo_contable p WHERE p.estado = 'ABIERTO' AND p.fecha_fin >= v_dia);
    END LOOP;
    RETURN NEW;
  END IF;
  IF NEW.periodo_contable_id IS NULL THEN
    -- Ningún período contiene esa fecha: Contabilidad todavía no lo abrió.
    RETURN NEW;
  END IF;
  -- FOR SHARE: el cierre espera a los asientos en curso antes de leer sus totales (R-CTB-17).
  SELECT estado INTO v_estado
    FROM periodo_contable WHERE id = NEW.periodo_contable_id FOR SHARE;
  IF v_estado IS NULL THEN
    RAISE EXCEPTION 'R-CTB-01: el período contable % no existe',
                    NEW.periodo_contable_id;
  END IF;
  IF v_estado <> 'ABIERTO' THEN
    RAISE EXCEPTION 'R-CTB-01: el período contable % está %; no admite asientos',
                    NEW.periodo_contable_id, v_estado;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_asiento_periodo_abierto
  BEFORE INSERT ON asiento_contable
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_periodo_abierto();

-- R-CTB-23 · cada hecho del ERP entra una vez, completo, y tiene un solo asiento
--
-- Kafka entrega al menos una vez y el ERP puede volver a avisar lo que faltó, con otro evento. Lo que identifica al hecho es
-- su documento. El contra-asiento no compite con el original: uno por asiento ya lo sostiene R-AUD-15.
ALTER TABLE hecho_contable_recibido DROP CONSTRAINT IF EXISTS ck_hecho_contable_origen;
ALTER TABLE hecho_contable_recibido DROP CONSTRAINT IF EXISTS ck_hecho_contable_completo;
ALTER TABLE hecho_contable_recibido
  ADD CONSTRAINT ck_hecho_contable_origen CHECK (
       (hecho = 'FACTURA_APROBADA' AND origen_tipo = 'FACTURA_PROVEEDOR')
    OR (hecho = 'PAGO_REGISTRADO'  AND origen_tipo = 'PAGO_PROVEEDOR')
    OR (hecho = 'CUENTA_ABIERTA'   AND origen_tipo = 'CUENTA_POR_COBRAR')
    OR (hecho = 'COBRO_REGISTRADO' AND origen_tipo = 'COBRO_ERP')
    OR (hecho = 'NOTA_DE_CREDITO_EMITIDA' AND origen_tipo = 'NOTA_DE_CREDITO')),
  ADD CONSTRAINT ck_hecho_contable_completo CHECK (
       (anulacion_id IS NOT NULL AND moneda IS NULL AND conceptos IS NULL)
    OR (anulacion_id IS NULL AND moneda IS NOT NULL AND conceptos IS NOT NULL
        AND jsonb_typeof(conceptos) = 'object' AND conceptos ? 'TOTAL'));
CREATE UNIQUE INDEX IF NOT EXISTS uq_hecho_contable_original
  ON hecho_contable_recibido (origen_tipo, origen_id) WHERE anulacion_id IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_hecho_contable_anulado
  ON hecho_contable_recibido (origen_tipo, origen_id) WHERE anulacion_id IS NOT NULL;
-- Se rehace una vez: el de antes no miraba las notas de crédito.
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'uq_asiento_contable_documento_erp' AND indexdef NOT LIKE '%NOTA_DE_CREDITO%') THEN
    DROP INDEX nucleo_financiero.uq_asiento_contable_documento_erp;
  END IF;
END $$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_asiento_contable_documento_erp
  ON asiento_contable (origen_tipo, origen_id)
  WHERE asiento_reversa_id IS NULL
    AND origen_tipo IN ('FACTURA_PROVEEDOR', 'PAGO_PROVEEDOR', 'CUENTA_POR_COBRAR', 'COBRO_ERP', 'NOTA_DE_CREDITO');

-- ALR-59 · compras, pagos, ventas y cobros de la empresa que el libro no tiene. Dos motivos: NO_LLEGO, el ERP lo avisó y el libro no
-- lo guardó (no salió, no lo procesó o lo rechazó); EN_ESPERA, lo guardó y todavía no lo pudo asentar (una cuenta sin definir o
-- ningún mes abierto). Con p_minutos en cero cuenta todo. No dice cuáles ni cuánto.
DROP FUNCTION IF EXISTS fn_ops_hechos_contables_en_espera();
CREATE OR REPLACE FUNCTION fn_ops_hechos_sin_asentar(p_minutos INTEGER)
RETURNS TABLE (motivo TEXT, hecho TEXT, cuantos BIGINT, desde TIMESTAMPTZ) AS $$
BEGIN
  -- Sin el plazo, ninguna fila cumpliría la comparación y la alarma daría cero: callada, no bien.
  IF p_minutos IS NULL THEN
    RAISE EXCEPTION 'ALR-59: falta el parámetro de minutos' USING ERRCODE = 'null_value_not_allowed';
  END IF;
  RETURN QUERY
  SELECT 'NO_LLEGO', coalesce(e.payload ->> 'hecho', 'SIN_DATO') || CASE WHEN e.tipo = 'erp.hecho_contable_anulado' THEN ' (anulación)' ELSE '' END,
         count(*), min(e.ocurrido_en)
    FROM erp.evento_dominio e
   WHERE e.tipo IN ('erp.hecho_contable', 'erp.hecho_contable_anulado')
     AND e.ocurrido_en <= now() - make_interval(mins => p_minutos)
     AND NOT EXISTS (
         SELECT 1 FROM nucleo_financiero.hecho_contable_recibido h
          WHERE h.origen_tipo = e.payload ->> 'origenTipo' AND h.origen_id::text = e.payload ->> 'origenId'
            AND (h.anulacion_id IS NOT NULL) = (e.tipo = 'erp.hecho_contable_anulado'))
   GROUP BY 1, 2
  UNION ALL
  SELECT 'EN_ESPERA', h.hecho || CASE WHEN h.anulacion_id IS NOT NULL THEN ' (anulación)' ELSE '' END, count(*), min(h.recibido_en)
    FROM nucleo_financiero.hecho_contable_recibido h
   WHERE h.recibido_en <= now() - make_interval(mins => p_minutos)
     AND NOT EXISTS (
         SELECT 1 FROM nucleo_financiero.asiento_contable a
          WHERE a.origen_tipo = h.origen_tipo AND a.origen_id = h.origen_id
            AND (a.asiento_reversa_id IS NOT NULL) = (h.anulacion_id IS NOT NULL))
   GROUP BY 1, 2;
END $$ LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;
REVOKE ALL ON FUNCTION fn_ops_hechos_sin_asentar(INTEGER) FROM PUBLIC;
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'rol_alarmas') THEN
    GRANT EXECUTE ON FUNCTION fn_ops_hechos_sin_asentar(INTEGER) TO rol_alarmas;
  END IF;
END $$;

-- R-CTB-24 · la plata de la empresa y la de la gente no se mezclan en un asiento
--
-- De la gente: la custodia (1.1.01), los bancos recaudadores (1.1.02), el efectivo en puntos de atención (1.1.03) y lo que se
-- les debe a usuarios y grupos (2.1). También las que explican cuánta plata tiene que haber en la custodia: comisiones por cobrar y
-- deuda de morosos (1.2.01 y 1.2.02), impuestos de esas comisiones (2.2), lo que se le debe a los negocios (2.3.02) y las comisiones
-- ganadas (4.1). Un asiento de la empresa contra una de ellas cambia lo esperado sin mover la custodia: tapa un faltante o lo inventa.
-- Son las que suma fn_ops_diferencia_de_custodia: una cuenta nueva allá va también acá (lo exige CustodiaClasificadaTest).
-- De la empresa: sus bancos (1.1.04) y todo documento del ERP. Un asiento que toca los dos
-- lados sería plata de la gente pagando un gasto de la empresa, o al revés. Pasar una comisión ya ganada al banco propio
-- también cae acá: Contabilidad tiene que definir antes cómo se aprueba. Se mira al COMMIT y por cada línea
-- que entra: así también la ve en un borrador al que las líneas le llegan después.
CREATE OR REPLACE FUNCTION fn_ctb_masas_separadas() RETURNS trigger AS $$
DECLARE v_de_la_gente BOOLEAN; v_de_la_empresa BOOLEAN; v_origen TEXT;
BEGIN
  -- Se toma el asiento: dos transacciones que le agregan una línea a la vez al mismo borrador se ven una a la otra.
  SELECT origen_tipo INTO v_origen FROM asiento_contable WHERE id = NEW.asiento_id FOR NO KEY UPDATE;
  SELECT COALESCE(bool_or(c.codigo ~ '^(1\.1\.0[123]|1\.2\.0[12]|2\.1|2\.2|2\.3\.02|4\.1)(\.|$)'), FALSE), COALESCE(bool_or(c.codigo ~ '^1\.1\.04(\.|$)'), FALSE)
    INTO v_de_la_gente, v_de_la_empresa
    FROM movimiento_contable m JOIN cuenta_contable c ON c.id = m.cuenta_id
   WHERE m.asiento_id = NEW.asiento_id;
  IF v_de_la_gente AND (v_de_la_empresa
       OR v_origen IN ('FACTURA_PROVEEDOR', 'PAGO_PROVEEDOR', 'CUENTA_POR_COBRAR', 'COBRO_ERP', 'NOTA_DE_CREDITO')) THEN
    RAISE EXCEPTION 'R-CTB-24: el asiento % mezcla plata de la empresa con plata de la gente', NEW.asiento_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

-- El de la primera versión, que miraba el asiento: si queda, llama a esta función y no se confirma ningún asiento.
DROP TRIGGER IF EXISTS tg_asiento_masas_separadas ON asiento_contable;
CREATE CONSTRAINT TRIGGER tg_movimiento_masas_separadas
  AFTER INSERT ON movimiento_contable
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_masas_separadas();

-- R-CTB-20 · ningún asiento queda fuera de los períodos sin que se note
--
-- El libro es append-only: a los asientos escritos sin período no se les puede poner uno. Se ubican al leer, por su
-- fecha, con la misma regla del alta: el período de ese día o, si ya había cerrado cuando el asiento entró, el
-- siguiente. Se compara con el instante del cierre, que no cambia, así que la respuesta es siempre la misma.
CREATE OR REPLACE FUNCTION fn_ctb_periodo_de(p_fecha TIMESTAMPTZ) RETURNS UUID AS $$
  SELECT p.id FROM periodo_contable p
   WHERE p.fecha_fin >= (p_fecha AT TIME ZONE 'America/La_Paz')::date
     AND EXISTS (SELECT 1 FROM periodo_contable d
                  WHERE (p_fecha AT TIME ZONE 'America/La_Paz')::date BETWEEN d.fecha_inicio AND d.fecha_fin)
     AND NOT EXISTS (SELECT 1 FROM cierre_periodo_contable c
                      WHERE c.periodo_contable_id = p.id AND c.cerrado_en <= p_fecha)
   ORDER BY p.fecha_inicio, p.id LIMIT 1
$$ LANGUAGE sql STABLE;

-- El reporte de un mes cerrado no cambia: mayor y sumas y saldos ubican cada asiento en su período, no solo por su
-- fecha. El servicio no lee `erp`; esto le da lo único que necesita, cuándo empieza cada período.
CREATE OR REPLACE FUNCTION fn_ctb_inicios_de_periodo() RETURNS TABLE (periodo_id UUID, inicio DATE) AS $$
  SELECT p.id, p.fecha_inicio FROM periodo_contable p
$$ LANGUAGE sql STABLE;

CREATE INDEX ix_asiento_contable_sin_periodo
  ON asiento_contable (fecha) WHERE periodo_contable_id IS NULL;

-- Un mes no se cierra si en su ejercicio, hasta ese mes, queda un asiento que ningún período contiene.
CREATE OR REPLACE FUNCTION fn_ctb_cierre_sin_huecos() RETURNS trigger AS $$
DECLARE v_sueltos BIGINT;
BEGIN
  SELECT count(*) INTO v_sueltos
    FROM asiento_contable a, ejercicio_fiscal e
   WHERE e.id = NEW.ejercicio_fiscal_id AND a.periodo_contable_id IS NULL
     AND a.fecha >= (e.fecha_inicio::timestamp AT TIME ZONE 'America/La_Paz')
     AND a.fecha < ((NEW.fecha_fin + 1)::timestamp AT TIME ZONE 'America/La_Paz')
     AND fn_ctb_periodo_de(a.fecha) IS NULL;
  IF v_sueltos > 0 THEN
    RAISE EXCEPTION 'R-CTB-20: % asiento(s) hasta el % no pertenecen a ningún período; ábralo antes de cerrar',
                    v_sueltos, NEW.fecha_fin;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_periodo_cierre_sin_huecos
  BEFORE UPDATE OF estado ON periodo_contable
  FOR EACH ROW WHEN (NEW.estado = 'CERRADO' AND OLD.estado <> 'CERRADO')
  EXECUTE FUNCTION fn_ctb_cierre_sin_huecos();

-- R-CTB-19 · una transferencia nace con su asiento
--
-- NOT VALID a propósito: las filas viejas no lo tienen y el libro es append-only (R-AUD-01), así que no se completan
-- acá; se exige a toda fila nueva. Una transferencia sin asiento es, entonces, anterior a la regla.
ALTER TABLE transaccion_billetera DROP CONSTRAINT IF EXISTS ck_transferencia_con_asiento;
ALTER TABLE transaccion_billetera
  ADD CONSTRAINT ck_transferencia_con_asiento CHECK (
      tipo <> 'TRANSFERENCIA_P2P' OR asiento_contable_id IS NOT NULL
  ) NOT VALID;

-- R-CTB-02 · una cuenta sumarizadora es un total, no un destino de asiento
CREATE OR REPLACE FUNCTION fn_ctb_cuenta_de_movimiento() RETURNS trigger AS $$
DECLARE
  v_movimiento BOOLEAN;
BEGIN
  SELECT es_cuenta_de_movimiento INTO v_movimiento
    FROM cuenta_contable WHERE id = NEW.cuenta_id;
  IF v_movimiento IS DISTINCT FROM TRUE THEN
    RAISE EXCEPTION
      'R-CTB-02: la cuenta % es sumarizadora; no recibe movimientos directos',
      NEW.cuenta_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_movimiento_cuenta_de_movimiento
  BEFORE INSERT ON movimiento_contable
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_cuenta_de_movimiento();

-- Una cuenta no puede ser su propio padre.
ALTER TABLE cuenta_contable
  ADD CONSTRAINT ck_cuenta_contable_padre_distinto CHECK (
        cuenta_padre_id IS NULL OR cuenta_padre_id <> id),
  ADD CONSTRAINT ck_cuenta_contable_nivel CHECK (nivel >= 1);

-- R-CTB-03 · un presupuesto por centro de costo y ejercicio
ALTER TABLE presupuesto
  ADD CONSTRAINT uq_presupuesto_centro_ejercicio
    UNIQUE (centro_costo_id, ejercicio_fiscal_id),
  ADD CONSTRAINT ck_presupuesto_aprobacion CHECK (
        estado <> 'APROBADO' OR (aprobado_por IS NOT NULL AND aprobado_en IS NOT NULL));

ALTER TABLE partida_presupuestaria
  ADD CONSTRAINT uq_partida_presupuesto_cuenta_periodo
    UNIQUE (presupuesto_id, cuenta_contable_id, periodo_contable_id);

-- R-CTB-04 · una factura por proveedor y número, con saldo coherente
ALTER TABLE factura_proveedor
  ADD CONSTRAINT ck_factura_proveedor_pagado CHECK (
        monto_pagado >= 0 AND monto_pagado <= monto),
  -- El IVA es el que dice el papel: no se compara con una tasa, solo que sea parte del total.
  ADD CONSTRAINT ck_factura_proveedor_iva CHECK (
        iva_declarado IS NULL OR (iva_declarado >= 0 AND iva_declarado < monto)),
  ADD CONSTRAINT ck_factura_proveedor_vencimiento CHECK (
        fecha_vencimiento >= fecha_emision),
  ADD CONSTRAINT ck_factura_proveedor_aprobacion CHECK (
        estado = 'REGISTRADA' OR estado = 'ANULADA' OR aprobada_por IS NOT NULL);

-- La correccion de una anulada (R-CTB-18) repite su numero: es unica por la que corrige. Antes era una restriccion.
ALTER TABLE factura_proveedor DROP CONSTRAINT IF EXISTS uq_factura_proveedor_numero;
CREATE UNIQUE INDEX IF NOT EXISTS uq_factura_proveedor_numero
  ON factura_proveedor (tercero_comercial_id, numero_factura,
                        coalesce(correccion_de, '00000000-0000-0000-0000-000000000000'::uuid));

ALTER TABLE orden_compra
  ADD CONSTRAINT ck_orden_compra_aprobacion CHECK (
        estado = 'BORRADOR' OR estado = 'CANCELADA' OR aprobada_por IS NOT NULL);

-- R-CTB-05 · cuatro ojos sobre el egreso: quien aprueba no paga
CREATE OR REPLACE FUNCTION fn_ctb_segregacion_pago() RETURNS trigger AS $$
DECLARE
  v_factura factura_proveedor%ROWTYPE;
  v_aprobador UUID;
  v_cargador UUID;
  v_alta UUID;
BEGIN
  SELECT * INTO v_factura FROM factura_proveedor WHERE id = NEW.factura_proveedor_id;
  -- La aprobacion es una fila aparte; `factura_proveedor.aprobada_por` es la de las facturas anteriores a esa tabla.
  SELECT aprobada_por INTO v_aprobador FROM aprobacion_factura_proveedor WHERE factura_proveedor_id = v_factura.id;
  v_aprobador := coalesce(v_aprobador, v_factura.aprobada_por);
  IF v_aprobador IS NULL THEN
    RAISE EXCEPTION
      'R-CTB-05: la factura % no está aprobada; no se puede pagar',
      NEW.factura_proveedor_id;
  END IF;
  IF v_aprobador = NEW.autorizado_por THEN
    RAISE EXCEPTION
      'R-CTB-05: % aprobó la factura %; no puede además autorizar su pago',
      NEW.autorizado_por, NEW.factura_proveedor_id;
  END IF;
  -- Un autor que no consta no se compara con nadie: en SQL, un nulo no rechaza. Por eso se pregunta antes.
  v_cargador := erp.fn_ctb_autor('FACTURA', v_factura.id);
  v_alta := erp.fn_ctb_autor('PROVEEDOR', v_factura.tercero_comercial_id);
  IF v_cargador IS NULL OR v_alta IS NULL
     OR (v_factura.orden_compra_id IS NOT NULL AND erp.fn_ctb_autor('ORDEN', v_factura.orden_compra_id) IS NULL) THEN
    RAISE EXCEPTION 'R-CTB-05: no consta quién cargó la factura %, pidió su orden o dio de alta al proveedor; no se paga',
      NEW.factura_proveedor_id;
  END IF;
  IF NEW.autorizado_por IN (v_cargador, v_alta) THEN
    RAISE EXCEPTION
      'R-CTB-05: % cargó la factura % o dio de alta al proveedor; no puede además autorizar su pago',
      NEW.autorizado_por, NEW.factura_proveedor_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_pago_proveedor_segregacion
  BEFORE INSERT ON pago_a_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_segregacion_pago();

-- R-CTB-06 · no se cobra más de lo que se debe
ALTER TABLE cuenta_por_cobrar
  ADD CONSTRAINT ck_cxc_cobrado CHECK (
        monto_cobrado >= 0 AND monto_cobrado <= monto);

-- R-CTB-07 · una corrida de depreciación por activo y período
ALTER TABLE depreciacion_activo
  ADD CONSTRAINT uq_depreciacion_activo_periodo
    UNIQUE (activo_fijo_id, periodo_contable_id);

ALTER TABLE activo_fijo
  ADD CONSTRAINT ck_activo_fijo_depreciacion CHECK (
        depreciacion_acumulada >= 0
    AND depreciacion_acumulada <= costo_adquisicion - valor_residual),
  ADD CONSTRAINT ck_activo_fijo_residual CHECK (
        valor_residual >= 0 AND valor_residual <= costo_adquisicion);

-- R-CTB-08 · un solo estado financiero definitivo por período y tipo; antes del cierre, a lo sumo un provisorio
--
-- La situación va adentro de lo sellado (`datos`), así que el documento descargado también la dice. Los guardados antes de
-- esta regla no la traen y no se tocan (R-AUD-01): cuentan según si se generaron antes o después del cierre.
ALTER TABLE estado_financiero_generado DROP CONSTRAINT IF EXISTS uq_estado_financiero_periodo_tipo;
CREATE UNIQUE INDEX IF NOT EXISTS uq_estado_financiero_periodo_tipo_situacion
  ON estado_financiero_generado (periodo_contable_id, tipo, (datos ->> 'situacion'));

CREATE OR REPLACE FUNCTION fn_ctb_situacion_del_estado() RETURNS trigger AS $$
DECLARE v_situacion TEXT;
BEGIN
  SELECT CASE WHEN estado = 'CERRADO' THEN 'DEFINITIVO' ELSE 'PROVISORIO' END INTO v_situacion
    FROM periodo_contable WHERE id = NEW.periodo_contable_id FOR SHARE;
  IF NEW.datos ->> 'situacion' IS DISTINCT FROM v_situacion THEN
    RAISE EXCEPTION 'R-CTB-08: el estado del período % tiene que decir %', NEW.periodo_contable_id, v_situacion;
  END IF;
  IF EXISTS (
      SELECT 1 FROM estado_financiero_generado g
       WHERE g.periodo_contable_id = NEW.periodo_contable_id AND g.tipo = NEW.tipo AND g.datos ->> 'situacion' IS NULL
         AND v_situacion = CASE WHEN EXISTS (
               SELECT 1 FROM cierre_periodo_contable c
                WHERE c.periodo_contable_id = g.periodo_contable_id AND c.cerrado_en <= g.generado_en)
             THEN 'DEFINITIVO' ELSE 'PROVISORIO' END) THEN
    RAISE EXCEPTION 'R-CTB-08: el período % ya tiene su % %', NEW.periodo_contable_id, NEW.tipo, v_situacion;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_estado_financiero_situacion
  BEFORE INSERT ON estado_financiero_generado
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_situacion_del_estado();

ALTER TABLE linea_plantilla_asiento
  ADD CONSTRAINT uq_linea_plantilla_orden UNIQUE (plantilla_id, orden);

-- R-CTB-09 · el saldo contable se deriva del libro, igual que el de billetera
--
-- `cuenta_billetera.saldo_*` lo deriva el motor desde R-BIL-16; `cuenta_contable.saldo`
-- no tenía equivalente, y quedaba en manos de la aplicación hacer el
-- `UPDATE ... SET saldo = saldo + delta` en la misma transacción. Eso convierte en
-- promesa lo que en la billetera es garantía: basta un caso de uso nuevo que inserte
-- en `movimiento_contable` y se olvide del saldo para que el mayor deje de reflejar
-- la posición, y nada lo impida.
--
-- El signo lo da la NATURALEZA de la cuenta y no el lado del movimiento: en una
-- cuenta deudora (activo, egreso) el debe suma; en una acreedora (pasivo,
-- patrimonio, ingreso) suma el haber. Escribirlo en la base es lo que evita que
-- catorce servicios repitan esa tabla de signos, cada uno con su criterio.
--
-- El bloqueo de fila se toma ANTES de leer, por el mismo motivo que
-- `fn_bil_recalcular_saldos`: dos asientos simultáneos sobre la misma cuenta que
-- leyeran el libro a la vez calcularían ambos sobre un mayor incompleto.
--
-- Y se toma `FOR NO KEY UPDATE`, no `FOR UPDATE`. La diferencia no es cosmética: era un
-- INTERBLOQUEO. `FOR UPDATE` es más fuerte de lo que esta función necesita —solo escribe
-- `saldo`, que no es clave—, y al ser más fuerte que el lock que el `UPDATE` de abajo
-- toma por su cuenta, la fila se bloquea DOS veces en la misma transacción. Con eso, dos
-- asientos simultáneos sobre la misma cuenta se esperan en círculo: la primera toma la
-- fila, la segunda se encola en el *tuple lock* esperándola, y entonces la primera pide
-- ese mismo tuple lock para su `UPDATE` y queda esperando a la segunda.
--
-- Medido: la prueba de concurrencia de CU-24 fallaba cinco de cinco veces con «deadlock
-- detected» en una máquina con varios núcleos, y pasaba en el CI solo porque ahí los dos
-- hilos casi no coinciden. El registro de PostgreSQL lo mostró sin lugar a dudas: los dos
-- procesos insertando el movimiento de la MISMA cuenta, los dos dentro de este
-- `FOR UPDATE`. Con `FOR NO KEY UPDATE` el `UPDATE` no tiene que subir de nivel, se
-- bloquea una sola vez, y la segunda transacción simplemente espera su turno.
--
-- Cada movimiento suma lo suyo (R-CTB-22) en vez de volver a sumar la cuenta entera: con un millón de líneas eran 400 ms
-- por asiento, con la cuenta bloqueada, y ahora menos de 2. Lo que se pierde es que un saldo mal puesto se corregía solo en
-- el movimiento siguiente; por eso nadie más lo escribe, y todos los días se lo compara con el mayor.
CREATE OR REPLACE FUNCTION fn_ctb_saldos_distintos()
RETURNS TABLE (cuenta_id UUID, guardado NUMERIC, segun_el_mayor NUMERIC) AS $$
  -- Una sola sentencia, una sola foto: un asiento en curso no se ve ni en el saldo ni en sus líneas.
  SELECT c.id, c.saldo, CASE WHEN c.naturaleza = 'DEUDORA' THEN COALESCE(m.neto, 0) ELSE -COALESCE(m.neto, 0) END
    FROM cuenta_contable c
    LEFT JOIN (SELECT x.cuenta_id, SUM(x.debe - x.haber) AS neto FROM movimiento_contable x GROUP BY x.cuenta_id) m
      ON m.cuenta_id = c.id
   WHERE c.saldo <> CASE WHEN c.naturaleza = 'DEUDORA' THEN COALESCE(m.neto, 0) ELSE -COALESCE(m.neto, 0) END
$$ LANGUAGE sql STABLE;

-- Dice saldos: solo la corre el servicio que lleva el libro, para su control diario.
REVOKE ALL ON FUNCTION fn_ctb_saldos_distintos() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ctb_saldos_distintos() TO svc_nucleo_financiero;

-- La reparación, cuenta por cuenta y con el dueño de la base. La usa el ensayo de restauración; ningún servicio puede.
CREATE OR REPLACE FUNCTION fn_ctb_recalcular_saldo(p_cuenta UUID) RETURNS VOID AS $$
DECLARE v_saldo NUMERIC(16,2); v_naturaleza TEXT;
BEGIN
  SELECT naturaleza INTO v_naturaleza
    FROM cuenta_contable WHERE id = p_cuenta FOR NO KEY UPDATE;

  SELECT COALESCE(SUM(
           CASE WHEN v_naturaleza = 'DEUDORA' THEN debe - haber
                ELSE haber - debe END), 0)
    INTO v_saldo
    FROM movimiento_contable WHERE cuenta_id = p_cuenta;

  UPDATE cuenta_contable SET saldo = v_saldo WHERE id = p_cuenta;
END $$ LANGUAGE plpgsql;
REVOKE ALL ON FUNCTION fn_ctb_recalcular_saldo(UUID) FROM PUBLIC;

-- Antes de encender la suma por movimiento, una sola vez: con el mayor quieto, todo saldo tiene que ser el del mayor. Si uno
-- no lo es, el esquema no se aplica: la suma arrastraría esa diferencia para siempre. Contabilidad mira por qué
-- (SELECT * FROM fn_ctb_saldos_distintos()) y recién entonces se recalcula esa cuenta.
DO $$
DECLARE v_distintos BIGINT;
BEGIN
  IF EXISTS (SELECT 1 FROM pg_proc WHERE proname = 'fn_ctb_sincronizar_saldo' AND prosrc LIKE '%fn_ctb_recalcular_saldo%') THEN
    LOCK TABLE movimiento_contable IN SHARE ROW EXCLUSIVE MODE;
    SELECT count(*) INTO v_distintos FROM fn_ctb_saldos_distintos();
    IF v_distintos > 0 THEN
      RAISE EXCEPTION 'R-CTB-22: % cuenta(s) contable(s) con un saldo distinto del mayor; se revisan antes de aplicar', v_distintos;
    END IF;
  END IF;
END $$;

-- El UPDATE bloquea la fila y suma sobre lo último confirmado: dos asientos a la vez no se pisan. El orden entre cuentas lo
-- pone CU-24, que las bloquea todas por id antes de escribir.
CREATE OR REPLACE FUNCTION fn_ctb_sincronizar_saldo() RETURNS trigger AS $$
BEGIN
  UPDATE cuenta_contable
     SET saldo = saldo + CASE WHEN naturaleza = 'DEUDORA' THEN NEW.debe - NEW.haber ELSE NEW.haber - NEW.debe END
   WHERE id = NEW.cuenta_id;
  RETURN NULL;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_movimiento_contable_sincroniza_saldo
  AFTER INSERT ON movimiento_contable
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_sincronizar_saldo();

-- R-CTB-61 · un mes no se cierra con una nota de crédito sin asentar: la corrección recibida ese mes que no tiene su nota, o la
-- nota emitida ese mes que el libro no tiene. Solo mira el mes que se cierra.
CREATE OR REPLACE FUNCTION fn_ctb_cierre_sin_notas_pendientes() RETURNS trigger AS $$
DECLARE
  v_desde TIMESTAMPTZ := NEW.fecha_inicio::timestamp AT TIME ZONE 'America/La_Paz';
  v_hasta TIMESTAMPTZ := (NEW.fecha_fin + 1)::timestamp AT TIME ZONE 'America/La_Paz';
  v_pendientes BIGINT;
BEGIN
  SELECT (SELECT count(*) FROM erp.correccion_de_publicidad k
           WHERE k.recibida_en >= v_desde AND k.recibida_en < v_hasta
             AND NOT EXISTS (SELECT 1 FROM erp.nota_de_credito n WHERE n.id = k.id))
       + (SELECT count(*) FROM erp.nota_de_credito n
           WHERE n.emitida_en >= v_desde AND n.emitida_en < v_hasta
             AND NOT EXISTS (SELECT 1 FROM erp.enlace_asiento_documento e
                              WHERE e.origen_tipo = 'NOTA_DE_CREDITO' AND e.origen_id = n.id))
    INTO v_pendientes;
  IF v_pendientes > 0 THEN
    RAISE EXCEPTION 'R-CTB-61: % nota(s) de crédito de ese mes sin asentar', v_pendientes;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_periodo_cierre_sin_notas_pendientes ON periodo_contable;
CREATE TRIGGER tg_periodo_cierre_sin_notas_pendientes
  BEFORE UPDATE OF estado ON periodo_contable
  FOR EACH ROW WHEN (NEW.estado = 'CERRADO' AND OLD.estado <> 'CERRADO')
  EXECUTE FUNCTION fn_ctb_cierre_sin_notas_pendientes();

-- Un mes no se cierra con un saldo distinto del mayor. Se mira en el momento, no la constancia de la noche anterior.
CREATE OR REPLACE FUNCTION fn_ctb_cierre_con_saldos_del_mayor() RETURNS trigger AS $$
DECLARE v_distintos BIGINT;
BEGIN
  SELECT count(*) INTO v_distintos FROM fn_ctb_saldos_distintos();
  IF v_distintos > 0 THEN
    RAISE EXCEPTION 'R-CTB-22: % cuenta(s) contable(s) con un saldo distinto del mayor; se revisan antes de cerrar', v_distintos;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_periodo_cierre_saldos_del_mayor
  BEFORE UPDATE OF estado ON periodo_contable
  FOR EACH ROW WHEN (NEW.estado = 'CERRADO' AND OLD.estado <> 'CERRADO')
  EXECUTE FUNCTION fn_ctb_cierre_con_saldos_del_mayor();

-- Lo que lee la alarma: cuántas cuentas difieren y cuándo corrió el control por última vez. Sin filas, nunca corrió. No dice
-- qué cuentas ni cuánto.
CREATE OR REPLACE FUNCTION fn_ops_control_de_saldos_contables()
RETURNS TABLE (cuantos INTEGER, ultima_corrida TIMESTAMPTZ) AS $$
  SELECT c.cuentas_distintas, c.corrido_en
    FROM nucleo_financiero.control_saldo_contable c ORDER BY c.corrido_en DESC, c.id DESC LIMIT 1
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;
REVOKE ALL ON FUNCTION fn_ops_control_de_saldos_contables() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_control_de_saldos_contables() TO rol_alarmas;

-- ¿Lo que hay en custodia es lo que tiene que haber? Lo lee la alarma cada minuto: sale del saldo guardado de cada cuenta
-- (R-CTB-22), no de recorrer el mayor. Dice en cuántas monedas falta o sobra sin explicación, nunca cuánto.
-- Tiene que haber lo AJENO (personas, grupos, fondo de garantía, sin identificar y negocios) más lo RETENIDO: comisiones e
-- impuestos ya cobrados, que siguen en custodia. Sin lo retenido, una comisión acumulada taparía un faltante del mismo tamaño.
-- Lo que todavía no entró no se espera: las comisiones devengadas sin cobrar (1.2.01) se restan de lo retenido, y lo que el moroso
-- le debe al fondo de garantía (1.2.02) se resta SOLO del fondo. Garantía la anota contra 2.1.03 en cada recargo y en cada cobertura,
-- así que explica plata que le falta al fondo y a nadie más. Cualquier otra cuenta queda sin explicar, a propósito.
-- Cada cuenta ajena cuenta como mínimo cero: un fondo de garantía sobregirado no paga lo que se les debe a las personas, y restarlo
-- taparía un faltante. Lo retenido tampoco baja de cero. Es por cuenta, y cada cuenta es de una moneda (R-CTB-10). La custodia no lleva mínimo: en negativo, falta más.
-- `en_negativo` dice cuántas quedaron así y `cuentas_en_negativo` cuáles; por cuánto se ve en el tablero de Tesorería.
-- Provisorio hasta Contabilidad. Cuando exista el traspaso de lo retenido a la empresa, su cuenta de destino se resta acá: el
-- ingreso no baja con el traspaso, y mientras no se la sume la alarma lo va a decir.
-- Las columnas `en_camino` suman 1.1.02, lo cobrado que todavía no llegó a la custodia. La alarma mira esas: ningún asiento pasa
-- hoy 1.1.02 a 1.1.01, así que sin sumarlo faltaría siempre lo que pagó un moroso.
DROP FUNCTION IF EXISTS fn_ops_diferencia_de_custodia();
CREATE FUNCTION fn_ops_diferencia_de_custodia()
RETURNS TABLE (faltan INTEGER, sobran INTEGER, faltan_con_en_camino INTEGER, sobran_con_en_camino INTEGER,
               en_negativo INTEGER, cuentas_en_negativo TEXT, calculada_en TIMESTAMPTZ) AS $$
  WITH ajena AS (
    SELECT c.codigo, c.moneda, c.saldo FROM nucleo_financiero.cuenta_contable c
     WHERE c.codigo IN ('2.1.01', '2.1.02', '2.1.04', '2.3.02')
    UNION ALL
    SELECT '2.1.03', c.moneda, SUM(CASE c.codigo WHEN '2.1.03' THEN c.saldo ELSE -c.saldo END)
      FROM nucleo_financiero.cuenta_contable c
     WHERE c.codigo IN ('2.1.03', '1.2.02')
     GROUP BY c.moneda
  ), por_moneda AS (
    SELECT COALESCE(SUM(c.saldo) FILTER (WHERE c.codigo = '1.1.01'), 0) AS custodia,
           COALESCE(SUM(c.saldo) FILTER (WHERE c.codigo = '1.1.02'), 0) AS en_camino,
           COALESCE((SELECT SUM(GREATEST(a.saldo, 0)) FROM ajena a WHERE a.moneda = c.moneda), 0)
             + GREATEST(COALESCE(SUM(CASE c.codigo WHEN '1.2.01' THEN -c.saldo ELSE c.saldo END) FILTER (
                 WHERE c.codigo IN ('4.1.01', '4.1.02', '2.2.01', '2.2.02', '1.2.01')), 0), 0) AS esperada
      FROM nucleo_financiero.cuenta_contable c
     WHERE c.codigo IN ('1.1.01', '1.1.02', '2.1.01', '2.1.02', '2.1.03', '2.1.04', '2.3.02',
                        '4.1.01', '4.1.02', '2.2.01', '2.2.02', '1.2.01', '1.2.02')
     GROUP BY c.moneda
  )
  SELECT (count(*) FILTER (WHERE custodia < esperada))::integer,
         (count(*) FILTER (WHERE custodia > esperada))::integer,
         (count(*) FILTER (WHERE custodia + en_camino < esperada))::integer,
         (count(*) FILTER (WHERE custodia + en_camino > esperada))::integer,
         (SELECT count(*) FROM ajena WHERE saldo < 0)::integer,
         (SELECT string_agg(codigo || ' ' || moneda, ', ' ORDER BY codigo, moneda) FROM ajena WHERE saldo < 0),
         clock_timestamp()
    FROM por_moneda
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;
REVOKE ALL ON FUNCTION fn_ops_diferencia_de_custodia() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_diferencia_de_custodia() TO rol_alarmas;

-- R-CTB-25 · el libro contra las billeteras y contra el banco
--
-- Una sola sentencia, una sola foto. No repite R-CTB-22 (el saldo guardado contra el mayor) ni fn_ops_diferencia_de_custodia
-- (el libro contra el libro): acá el otro lado de la cuenta sale de otra parte. El reparto de billeteras por cuenta es PROVISORIO
-- hasta Contabilidad: lo invertido sigue siendo de la persona, y lo que el moroso debe (1.2.02) se resta solo del fondo, porque
-- la billetera del fondo recién sube cuando paga. Los demás tipos de billetera son internos y no tienen con qué compararse.
CREATE OR REPLACE FUNCTION fn_ctb_comparar_con_el_origen()
RETURNS TABLE (comparacion TEXT, clave TEXT, moneda TEXT, segun_libro NUMERIC, segun_origen NUMERIC, fecha_origen DATE) AS $$
  WITH cuentas(clave, codigo, signo) AS (VALUES
    ('PERSONAS', '2.1.01', 1), ('GRUPOS', '2.1.02', 1), ('FONDO_DE_GARANTIA', '2.1.03', 1), ('FONDO_DE_GARANTIA', '1.2.02', -1),
    ('SIN_IDENTIFICAR', '2.1.04', 1), ('NEGOCIOS', '2.3.02', 1)
  ), tipos(clave, tipo) AS (VALUES
    ('PERSONAS', 'USUARIO'), ('PERSONAS', 'CUSTODIA_INVERSION'), ('GRUPOS', 'GRUPO'),
    ('FONDO_DE_GARANTIA', 'FONDO_GARANTIA'), ('FONDO_DE_GARANTIA', 'FONDO_GRUPO'),
    ('SIN_IDENTIFICAR', 'SUSPENSO_NO_IDENTIFICADO'), ('NEGOCIOS', 'SOCIO_COMERCIAL'), ('NEGOCIOS', 'OBLIGACION_ALIADOS')
  ), libro AS (
    SELECT q.clave, c.moneda, SUM(q.signo * c.saldo) AS monto
      FROM cuentas q JOIN nucleo_financiero.cuenta_contable c ON c.codigo = q.codigo GROUP BY 1, 2
  ), billeteras AS (
    SELECT t.clave, b.moneda, SUM(b.saldo_total) AS monto
      FROM tipos t JOIN nucleo_financiero.cuenta_billetera b ON b.tipo = t.tipo GROUP BY 1, 2
  ), movido AS (
    SELECT m.cuenta_billetera_id AS id, SUM(CASE m.sentido WHEN 'CREDITO' THEN m.monto ELSE -m.monto END) AS monto
      FROM nucleo_financiero.movimiento_billetera m GROUP BY 1
  ), conciliada AS (
    -- El último día en que TODAS las cuentas de custodia activas de esa moneda tienen su conciliación.
    SELECT a.moneda, (SELECT k.fecha FROM nucleo_financiero.conciliacion_custodia k
                        JOIN nucleo_financiero.cuenta_custodia x ON x.id = k.cuenta_custodia_id
                       WHERE x.moneda = a.moneda AND x.estado = 'ACTIVA'
                       GROUP BY k.fecha HAVING count(DISTINCT x.id) = a.cuantas ORDER BY k.fecha DESC LIMIT 1) AS fecha
      FROM (SELECT u.moneda, count(*) AS cuantas FROM nucleo_financiero.cuenta_custodia u
             WHERE u.estado = 'ACTIVA' GROUP BY u.moneda) a
  )
  SELECT 'MASA', COALESCE(l.clave, b.clave), COALESCE(l.moneda, b.moneda)::text, COALESCE(l.monto, 0), COALESCE(b.monto, 0), NULL::date
    FROM libro l FULL JOIN billeteras b ON b.clave = l.clave AND b.moneda = l.moneda
  UNION ALL
  SELECT 'BILLETERA', c.id::text, c.moneda::text, COALESCE(v.monto, 0), c.saldo_total, NULL::date
    FROM nucleo_financiero.cuenta_billetera c LEFT JOIN movido v ON v.id = c.id
   WHERE c.saldo_total <> COALESCE(v.monto, 0)
  UNION ALL
  -- Los bancos recaudadores (1.1.02) entran: lo cobrado que va en camino está en el tránsito de la conciliación.
  SELECT 'CUSTODIA', 'BANCO', d.moneda::text,
         COALESCE((SELECT SUM(m.debe - m.haber) FROM nucleo_financiero.movimiento_contable m
                     JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                     JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                    WHERE c.codigo IN ('1.1.01', '1.1.02') AND c.moneda = d.moneda
                      AND (d.fecha IS NULL OR (a.fecha AT TIME ZONE 'America/La_Paz')::date <= d.fecha)), 0),
         (SELECT SUM(k.saldo_custodia + k.saldo_en_transito) FROM nucleo_financiero.conciliacion_custodia k
            JOIN nucleo_financiero.cuenta_custodia x ON x.id = k.cuenta_custodia_id
           WHERE x.moneda = d.moneda AND x.estado = 'ACTIVA' AND k.fecha = d.fecha),
         d.fecha
    FROM conciliada d
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;
REVOKE ALL ON FUNCTION fn_ctb_comparar_con_el_origen() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ctb_comparar_con_el_origen() TO svc_nucleo_financiero;

ALTER TABLE resultado_control_contable
  ADD CONSTRAINT uq_resultado_control_contable UNIQUE (control_contable_id, comparacion, clave, moneda),
  ADD CONSTRAINT ck_resultado_control_contable_coherente CHECK (
        (resultado = 'SIN_DATO') = (segun_origen IS NULL)
    AND (segun_origen IS NULL OR (resultado = 'IGUAL') = (segun_libro = segun_origen))
    AND (NOT confirmada OR resultado = 'DISTINTO'));

-- R-CTB-26 · el caso: uno abierto por diferencia, y dos personas para cerrarlo
CREATE UNIQUE INDEX uq_caso_contable_sin_cerrar
  ON caso_contable (comparacion, clave, moneda) WHERE estado <> 'CERRADO';

ALTER TABLE caso_contable
  ADD CONSTRAINT ck_caso_contable_explicado CHECK (
        (estado = 'ABIERTO') = (explicado_por IS NULL)
    AND (explicado_por IS NULL) = (explicado_en IS NULL)
    AND (explicado_por IS NULL) = (explicacion IS NULL)
    AND (explicacion IS NULL OR btrim(explicacion) <> '')),
  ADD CONSTRAINT ck_caso_contable_devuelto CHECK (
        (devuelto_por IS NULL) = (motivo_devolucion IS NULL)
    AND (devuelto_por IS NULL OR estado = 'ABIERTO')
    AND (motivo_devolucion IS NULL OR btrim(motivo_devolucion) <> '')),
  ADD CONSTRAINT ck_caso_contable_cerrado CHECK (
        (estado = 'CERRADO') = (cerrado_por IS NOT NULL)
    AND (cerrado_por IS NULL) = (cerrado_en IS NULL)
    AND (cerrado_por IS NULL OR cerrado_por <> explicado_por));

CREATE OR REPLACE FUNCTION fn_ctb_caso_contable() RETURNS trigger AS $$
DECLARE v_control UUID;
BEGIN
  IF TG_OP = 'INSERT' THEN
    IF NEW.estado <> 'ABIERTO' OR NEW.devuelto_por IS NOT NULL THEN
      RAISE EXCEPTION 'R-CTB-26: un caso contable nace ABIERTO';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM resultado_control_contable r
                    WHERE r.control_contable_id = NEW.control_contable_id AND r.comparacion = NEW.comparacion
                      AND r.clave = NEW.clave AND r.moneda = NEW.moneda AND r.confirmada) THEN
      RAISE EXCEPTION 'R-CTB-26: un caso contable sale de una diferencia confirmada por el control';
    END IF;
    RETURN NEW;
  END IF;
  IF ROW(NEW.id, NEW.control_contable_id, NEW.comparacion, NEW.clave, NEW.moneda, NEW.diferencia_al_abrir, NEW.abierto_en)
     IS DISTINCT FROM
     ROW(OLD.id, OLD.control_contable_id, OLD.comparacion, OLD.clave, OLD.moneda, OLD.diferencia_al_abrir, OLD.abierto_en) THEN
    RAISE EXCEPTION 'R-CTB-26: lo que abrió el caso % no se edita', OLD.id;
  END IF;
  IF (OLD.estado, NEW.estado) NOT IN (('ABIERTO', 'EXPLICADO'), ('EXPLICADO', 'ABIERTO'), ('EXPLICADO', 'CERRADO')) THEN
    RAISE EXCEPTION 'R-CTB-26: el caso % no pasa de % a %', OLD.id, OLD.estado, NEW.estado;
  END IF;
  IF NEW.estado = 'ABIERTO' AND (NEW.devuelto_por IS NULL OR NEW.devuelto_por = OLD.explicado_por) THEN
    RAISE EXCEPTION 'R-CTB-26: la explicación del caso % la devuelve otra persona', OLD.id;
  END IF;
  IF NEW.estado = 'CERRADO' THEN
    IF ROW(NEW.explicado_por, NEW.explicado_en, NEW.explicacion)
       IS DISTINCT FROM ROW(OLD.explicado_por, OLD.explicado_en, OLD.explicacion) THEN
      RAISE EXCEPTION 'R-CTB-26: la explicación del caso % no se cambia al cerrarlo', OLD.id;
    END IF;
    SELECT c.id INTO v_control FROM control_contable c ORDER BY c.corrido_en DESC, c.id DESC LIMIT 1;
    -- Una billetera que coincide no deja fila; una masa y la custodia, siempre. Sin dato no es igual.
    IF EXISTS (SELECT 1 FROM resultado_control_contable r
                WHERE r.control_contable_id = v_control AND r.comparacion = OLD.comparacion AND r.clave = OLD.clave
                  AND r.moneda = OLD.moneda AND r.resultado <> 'IGUAL')
       OR (OLD.comparacion <> 'BILLETERA' AND NOT EXISTS (
             SELECT 1 FROM resultado_control_contable r
              WHERE r.control_contable_id = v_control AND r.comparacion = OLD.comparacion AND r.clave = OLD.clave
                AND r.moneda = OLD.moneda)) THEN
      RAISE EXCEPTION 'R-CTB-26: el último control todavía no da igual; el caso % no se cierra', OLD.id;
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_caso_contable_estado
  BEFORE INSERT OR UPDATE ON caso_contable
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_caso_contable();

-- El recorrido lo escribe la base: ningún cambio de estado queda sin su paso.
CREATE OR REPLACE FUNCTION fn_ctb_caso_contable_paso() RETURNS trigger AS $$
BEGIN
  INSERT INTO paso_caso_contable (id, caso_contable_id, paso, hecho_por, nota, ocurrido_en)
  VALUES (gen_random_uuid(), NEW.id,
          CASE WHEN NEW.devuelto_por IS NOT NULL THEN 'DEVUELTO' ELSE NEW.estado END,
          CASE NEW.estado WHEN 'EXPLICADO' THEN NEW.explicado_por WHEN 'CERRADO' THEN NEW.cerrado_por ELSE NEW.devuelto_por END,
          CASE NEW.estado WHEN 'EXPLICADO' THEN NEW.explicacion ELSE NEW.motivo_devolucion END,
          clock_timestamp());
  RETURN NULL;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_caso_contable_paso
  AFTER INSERT OR UPDATE ON caso_contable
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_caso_contable_paso();

-- Lo que leen ALR-73 y ALR-74: cuántos casos siguen sin cerrar, desde cuándo, cuántas comparaciones quedaron sin dato y cuándo
-- corrió el control. Nunca de quién ni cuánto. Una fila siempre; `ultima_corrida` vacía es que nunca corrió.
CREATE OR REPLACE FUNCTION fn_ops_control_contable()
RETURNS TABLE (casos_sin_cerrar INTEGER, sin_explicar INTEGER, desde TIMESTAMPTZ, sin_dato INTEGER, ultima_corrida TIMESTAMPTZ) AS $$
  SELECT (SELECT count(*) FROM nucleo_financiero.caso_contable WHERE estado <> 'CERRADO')::integer,
         (SELECT count(*) FROM nucleo_financiero.caso_contable WHERE estado = 'ABIERTO')::integer,
         (SELECT min(abierto_en) FROM nucleo_financiero.caso_contable WHERE estado <> 'CERRADO'),
         u.sin_dato, u.corrido_en
    FROM (SELECT 1) uno LEFT JOIN LATERAL (
      SELECT c.sin_dato, c.corrido_en FROM nucleo_financiero.control_contable c ORDER BY c.corrido_en DESC, c.id DESC LIMIT 1) u ON TRUE
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;
REVOKE ALL ON FUNCTION fn_ops_control_contable() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_control_contable() TO rol_alarmas;

-- R-CTB-10 · el movimiento y su cuenta hablan la misma moneda
--
-- fn_ctb_recalcular_saldo suma debe y haber de una cuenta sin mirar moneda: si una
-- cuenta recibiera BOB y USD, su saldo seria una suma de peras y manzanas. Cada cuenta
-- es de UNA moneda (un plan de cuentas en dos monedas tiene dos cuentas, con dos codigos)
-- y el movimiento tiene que coincidir. La cuenta tampoco cambia de moneda una vez que
-- tiene movimientos: reinterpretaria todo su historico.
--
-- El DEFAULT 'BOB' es TRANSITORIO y declarado: erp todavia inserta cuentas y
-- movimientos sin moneda (fixturas incluidas) y el sistema opero siempre en bolivianos.
-- nucleo-financiero (el unico que escribe el mayor, invariante 12) la informa siempre
-- de forma explicita. Se retira el DEFAULT cuando erp la informe.
ALTER TABLE cuenta_contable ALTER COLUMN moneda SET DEFAULT 'BOB';
ALTER TABLE movimiento_contable ALTER COLUMN moneda SET DEFAULT 'BOB';

CREATE OR REPLACE FUNCTION fn_ctb_moneda_movimiento() RETURNS trigger AS $$
DECLARE v_moneda CHAR(3);
BEGIN
  SELECT moneda INTO v_moneda FROM cuenta_contable WHERE id = NEW.cuenta_id;
  IF v_moneda IS DISTINCT FROM NEW.moneda THEN
    RAISE EXCEPTION 'R-CTB-10: el movimiento es en % y la cuenta % es en %',
                    NEW.moneda, NEW.cuenta_id, v_moneda;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_movimiento_contable_moneda
  BEFORE INSERT ON movimiento_contable
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_moneda_movimiento();

CREATE OR REPLACE FUNCTION fn_ctb_moneda_inmutable() RETURNS trigger AS $$
BEGIN
  IF NEW.moneda IS DISTINCT FROM OLD.moneda
     AND EXISTS (SELECT 1 FROM movimiento_contable WHERE cuenta_id = OLD.id) THEN
    RAISE EXCEPTION 'R-CTB-10: la cuenta % ya tiene movimientos y no cambia de moneda', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_cuenta_contable_moneda_inmutable
  BEFORE UPDATE OF moneda ON cuenta_contable
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_moneda_inmutable();

-- R-CTB-11 · un pago a proveedor por factura y clave de idempotencia
-- La clave se ampara en la factura (como R-DES-01 en la entrega). Es opcional en la base
-- porque los pagos anteriores a esta regla no la tienen: PostgreSQL trata dos NULL como
-- distintos, asi que esos pagos viejos no compiten entre si. Todo pago nuevo entra por
-- CU-103, que la exige (cabecera Idempotency-Key obligatoria). Entre un SELECT previo y el
-- INSERT entra el duplicado: el UNIQUE es lo que lo corta.
CREATE UNIQUE INDEX IF NOT EXISTS uq_pago_a_proveedor_clave
  ON pago_a_proveedor (factura_proveedor_id, clave_idempotencia);

-- R-CTB-12 · el pago va en la moneda de su factura
-- El saldo es una resta de importes, y solo tiene sentido dentro de una misma moneda (regla 91.1.2).
CREATE OR REPLACE FUNCTION fn_ctb_moneda_del_pago() RETURNS trigger AS $$
DECLARE
  v_moneda CHAR(3);
BEGIN
  SELECT moneda INTO v_moneda FROM factura_proveedor WHERE id = NEW.factura_proveedor_id;
  IF v_moneda IS DISTINCT FROM NEW.moneda THEN
    RAISE EXCEPTION 'R-CTB-12: la factura % es en % y el pago en %',
      NEW.factura_proveedor_id, v_moneda, NEW.moneda;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_pago_proveedor_moneda
  BEFORE INSERT ON pago_a_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_moneda_del_pago();

-- Hasta tener tipo de cambio registrado, una compra nueva va en bolivianos. Por disparador: las viejas quedan como están.
-- El nombre lo deja último: una orden aprobada se rechaza primero por estar congelada (R-CTB-14).
CREATE OR REPLACE FUNCTION fn_ctb_compra_en_bolivianos() RETURNS trigger AS $$
BEGIN
  IF NEW.moneda IS DISTINCT FROM 'BOB' THEN
    RAISE EXCEPTION 'R-CTB-12: por ahora las compras van en BOB; llegó %', NEW.moneda;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_orden_compra_solo_bolivianos
  BEFORE INSERT OR UPDATE OF moneda ON orden_compra
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_compra_en_bolivianos();

CREATE TRIGGER tg_factura_proveedor_solo_bolivianos
  BEFORE INSERT OR UPDATE OF moneda ON factura_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_compra_en_bolivianos();

-- R-CTB-13 · las facturas de una orden no superan juntas lo aprobado
-- La orden se bloquea ANTES de sumar, para que dos facturas a la vez se evaluen una detras de otra.
CREATE OR REPLACE FUNCTION fn_ctb_tope_de_la_orden() RETURNS trigger AS $$
DECLARE
  v_orden orden_compra%ROWTYPE;
  v_facturado NUMERIC;
BEGIN
  IF NEW.orden_compra_id IS NULL THEN
    RETURN NEW;
  END IF;
  SELECT * INTO v_orden FROM orden_compra WHERE id = NEW.orden_compra_id FOR UPDATE;
  IF v_orden.tercero_comercial_id IS DISTINCT FROM NEW.tercero_comercial_id THEN
    RAISE EXCEPTION 'R-CTB-13: la orden % es de otro proveedor', NEW.orden_compra_id;
  END IF;
  IF v_orden.estado IN ('BORRADOR', 'CANCELADA') THEN
    RAISE EXCEPTION 'R-CTB-13: la orden % está %; no admite facturas', NEW.orden_compra_id, v_orden.estado;
  END IF;
  IF v_orden.moneda <> NEW.moneda THEN
    RAISE EXCEPTION 'R-CTB-12: la orden % es en % y la factura en %',
      NEW.orden_compra_id, v_orden.moneda, NEW.moneda;
  END IF;
  SELECT coalesce(sum(monto), 0) INTO v_facturado
    FROM factura_proveedor WHERE orden_compra_id = NEW.orden_compra_id AND estado <> 'ANULADA'
     AND NOT erp.fn_ctb_anulado('FACTURA', id);
  IF v_facturado + NEW.monto > v_orden.monto_total THEN
    RAISE EXCEPTION 'R-CTB-13: la orden % aprobó %, ya se facturó % y la factura es de %',
      NEW.orden_compra_id, v_orden.monto_total, v_facturado, NEW.monto;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_factura_proveedor_tope_orden
  BEFORE INSERT ON factura_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_tope_de_la_orden();

-- R-CTB-14 · quien crea una orden de compra no la aprueba
-- `creada_por` es opcional por las ordenes de antes. Una orden sin autor no se aprueba hasta que alguien
-- la reconfirme (R-CTB-15): no hay como probar que son dos.
CREATE OR REPLACE FUNCTION fn_ctb_segregacion_orden() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'UPDATE' AND NEW.creada_por IS DISTINCT FROM OLD.creada_por THEN
    RAISE EXCEPTION 'R-CTB-14: el autor de la orden % no se cambia', OLD.id;
  END IF;
  IF TG_OP = 'UPDATE' AND OLD.aprobada_por IS NOT NULL
     AND (NEW.monto_total, NEW.moneda, NEW.tercero_comercial_id, NEW.aprobada_por)
         IS DISTINCT FROM (OLD.monto_total, OLD.moneda, OLD.tercero_comercial_id, OLD.aprobada_por) THEN
    RAISE EXCEPTION 'R-CTB-14: la orden % ya está aprobada; no cambia de monto, moneda, proveedor ni aprobador', OLD.id;
  END IF;
  IF NEW.aprobada_por IS NOT NULL
     AND (TG_OP = 'INSERT' OR NEW.aprobada_por IS DISTINCT FROM OLD.aprobada_por)
     AND coalesce(NEW.creada_por, erp.fn_ctb_autor('ORDEN', NEW.id), NEW.aprobada_por) = NEW.aprobada_por THEN
    RAISE EXCEPTION 'R-CTB-14: la orden % la aprueba otra persona que quien la creó', NEW.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_orden_compra_segregacion
  BEFORE INSERT OR UPDATE ON orden_compra
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_segregacion_orden();

-- R-CTB-15 · quien carga una factura no la aprueba
-- La factura nace sin aprobar y dice quien la cargo. La aprobacion es otra fila, unica por factura.
CREATE OR REPLACE FUNCTION fn_ctb_factura_nace_sin_aprobar() RETURNS trigger AS $$
BEGIN
  IF NEW.registrada_por IS NULL THEN
    RAISE EXCEPTION 'R-CTB-15: la factura dice quién la cargó';
  END IF;
  IF NEW.aprobada_por IS NOT NULL OR NEW.estado <> 'REGISTRADA' THEN
    RAISE EXCEPTION 'R-CTB-15: una factura nace REGISTRADA; la aprueba después otra persona';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_factura_proveedor_nace_sin_aprobar
  BEFORE INSERT ON factura_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_factura_nace_sin_aprobar();

-- El autor de un documento: el que consta o, en los de antes, quien lo reconfirmo. En el esquema de su dueno porque
-- tambien la llama el servicio, que no ve los demas.
CREATE OR REPLACE FUNCTION erp.fn_ctb_autor(p_tipo TEXT, p_id UUID) RETURNS UUID AS $$
  SELECT coalesce(
    CASE p_tipo
      WHEN 'PROVEEDOR' THEN (SELECT creado_por FROM erp.tercero_comercial WHERE id = p_id)
      WHEN 'ORDEN' THEN (SELECT creada_por FROM erp.orden_compra WHERE id = p_id)
      WHEN 'FACTURA' THEN (SELECT registrada_por FROM erp.factura_proveedor WHERE id = p_id)
      WHEN 'PRESUPUESTO' THEN (SELECT creado_por FROM erp.presupuesto WHERE id = p_id)
      WHEN 'CUENTA_POR_COBRAR' THEN (SELECT abierta_por FROM erp.cuenta_por_cobrar WHERE id = p_id)
    END,
    (SELECT reconfirmada_por FROM erp.reconfirmacion_de_autor WHERE documento_tipo = p_tipo AND documento_id = p_id))
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION fn_ctb_segregacion_aprobacion() RETURNS trigger AS $$
DECLARE
  v_factura factura_proveedor%ROWTYPE;
  v_cargador UUID;
  v_solicitante UUID;
  v_alta UUID;
BEGIN
  SELECT * INTO v_factura FROM factura_proveedor WHERE id = NEW.factura_proveedor_id;
  IF v_factura.estado <> 'REGISTRADA' THEN
    RAISE EXCEPTION 'R-CTB-15: la factura % está %; no se aprueba', v_factura.id, v_factura.estado;
  END IF;
  v_cargador := erp.fn_ctb_autor('FACTURA', v_factura.id);
  v_solicitante := erp.fn_ctb_autor('ORDEN', v_factura.orden_compra_id);
  v_alta := erp.fn_ctb_autor('PROVEEDOR', v_factura.tercero_comercial_id);
  IF v_cargador IS NULL OR v_alta IS NULL OR (v_factura.orden_compra_id IS NOT NULL AND v_solicitante IS NULL) THEN
    RAISE EXCEPTION 'R-CTB-15: no consta quién cargó la factura %, pidió su orden o dio de alta al proveedor; no se aprueba',
      v_factura.id;
  END IF;
  IF NEW.aprobada_por IN (v_cargador, v_solicitante, v_alta) THEN
    RAISE EXCEPTION 'R-CTB-15: % cargó la factura %, pidió su orden o dio de alta al proveedor; no la aprueba',
      NEW.aprobada_por, v_factura.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_aprobacion_factura_segregacion
  BEFORE INSERT ON aprobacion_factura_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_segregacion_aprobacion();

-- Un documento de antes, sin autor, lo reconfirma una sola persona, que pasa a responder por el. No puede ser quien ya
-- lo aprobo o lo pago: volveria a ser la misma persona en los dos lados.
CREATE OR REPLACE FUNCTION fn_ctb_reconfirmar_autor() RETURNS trigger AS $$
DECLARE
  v_existe BOOLEAN;
BEGIN
  v_existe := CASE NEW.documento_tipo
    WHEN 'PROVEEDOR' THEN EXISTS (SELECT 1 FROM tercero_comercial WHERE id = NEW.documento_id)
    WHEN 'ORDEN' THEN EXISTS (SELECT 1 FROM orden_compra WHERE id = NEW.documento_id)
    WHEN 'PRESUPUESTO' THEN EXISTS (SELECT 1 FROM presupuesto WHERE id = NEW.documento_id AND estado = 'BORRADOR')
    WHEN 'CUENTA_POR_COBRAR' THEN EXISTS (SELECT 1 FROM cuenta_por_cobrar WHERE id = NEW.documento_id)
    ELSE EXISTS (SELECT 1 FROM factura_proveedor WHERE id = NEW.documento_id) END;
  IF NOT v_existe THEN
    RAISE EXCEPTION 'R-CTB-15: el documento % % no existe', NEW.documento_tipo, NEW.documento_id;
  END IF;
  IF erp.fn_ctb_autor(NEW.documento_tipo, NEW.documento_id) IS NOT NULL THEN
    RAISE EXCEPTION 'R-CTB-15: el documento % % ya tiene autor', NEW.documento_tipo, NEW.documento_id;
  END IF;
  IF (NEW.documento_tipo = 'ORDEN' AND EXISTS (
        SELECT 1 FROM orden_compra WHERE id = NEW.documento_id AND aprobada_por = NEW.reconfirmada_por))
     OR (NEW.documento_tipo = 'CUENTA_POR_COBRAR' AND EXISTS (
        SELECT 1 FROM cobro_cuenta_por_cobrar WHERE cuenta_por_cobrar_id = NEW.documento_id AND registrado_por = NEW.reconfirmada_por))
     OR EXISTS (
        SELECT 1 FROM factura_proveedor f
          LEFT JOIN aprobacion_factura_proveedor a ON a.factura_proveedor_id = f.id
          LEFT JOIN pago_a_proveedor p ON p.factura_proveedor_id = f.id
         WHERE NEW.documento_id = CASE NEW.documento_tipo
                 WHEN 'PROVEEDOR' THEN f.tercero_comercial_id WHEN 'ORDEN' THEN f.orden_compra_id ELSE f.id END
           AND NEW.reconfirmada_por IN (a.aprobada_por, f.aprobada_por, p.autorizado_por)) THEN
    RAISE EXCEPTION 'R-CTB-15: % ya aprobó o pagó con el documento % %; lo reconfirma otra persona',
      NEW.reconfirmada_por, NEW.documento_tipo, NEW.documento_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_reconfirmacion_de_autor
  BEFORE INSERT ON reconfirmacion_de_autor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_reconfirmar_autor();

CREATE OR REPLACE FUNCTION fn_ctb_autor_del_proveedor_fijo() RETURNS trigger AS $$
BEGIN
  IF NEW.creado_por IS DISTINCT FROM OLD.creado_por THEN
    RAISE EXCEPTION 'R-CTB-15: quién dio de alta al proveedor % no se cambia', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_tercero_comercial_autor_fijo
  BEFORE UPDATE ON tercero_comercial
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_autor_del_proveedor_fijo();

-- R-CTB-16 · el comprobante del pago, obligatorio y sin repetir
-- Se compara sin espacios ni signos y en mayusculas; sin ceros a la izquierda solo si es todo numerico.
CREATE OR REPLACE FUNCTION erp.fn_ctb_normalizar(p_texto TEXT) RETURNS TEXT AS $$
  SELECT CASE WHEN v ~ '^[0-9]+$' THEN coalesce(nullif(ltrim(v, '0'), ''), '0') ELSE v END
    FROM (SELECT upper(regexp_replace(p_texto, '[^[:alnum:]]', '', 'g')) AS v) x
$$ LANGUAGE sql IMMUTABLE;

-- El que reemplaza a otro puede repetir su número (R-CTB-57): lo que el índice no ve lo mira fn_ctb_reemplazo_del_pago.
DROP INDEX IF EXISTS erp.uq_pago_a_proveedor_comprobante;
CREATE UNIQUE INDEX IF NOT EXISTS uq_pago_a_proveedor_comprobante_original
  ON pago_a_proveedor (forma_pago, erp.fn_ctb_normalizar(numero_comprobante))
  WHERE numero_comprobante IS NOT NULL AND reemplaza_a IS NULL;

-- R-CTB-04 · «F-12», «f 12» y «F12» son el mismo número: escrito distinto es la misma factura, y el mismo documento, el
-- mismo tercero. Va como disparador y no como índice: los de antes que ya se repitan no impiden aplicar el esquema.
--
-- El número de una factura puede ser serie y número: «1-12» y «11-2» son dos. Un separador entre dos dígitos se conserva y los
-- ceros a la izquierda se quitan en cada parte; los demás signos no cuentan. No es `fn_ctb_normalizar`, que los junta: esa
-- sostiene el índice de los comprobantes, y vale para un documento, que es un solo número («1.020.304»).
CREATE OR REPLACE FUNCTION erp.fn_ctb_normalizar_factura(p_texto TEXT) RETURNS TEXT AS $$
  SELECT regexp_replace(
           regexp_replace(
             regexp_replace(upper(replace(p_texto, '|', ' ')), '([0-9])[^[:alnum:]]+(?=[0-9])', '\1|', 'g'),
             '[^[:alnum:]|]', '', 'g'),
           '(^|\|)0+(?=[0-9]+(\||$))', '\1', 'g')
$$ LANGUAGE sql IMMUTABLE;

CREATE OR REPLACE FUNCTION fn_ctb_numero_parecido() RETURNS trigger AS $$
DECLARE
  v_clave TEXT := CASE TG_TABLE_NAME
    WHEN 'factura_proveedor' THEN 'numero_factura|' || (to_jsonb(NEW)->>'tercero_comercial_id') || '|'
                                  || erp.fn_ctb_normalizar_factura(to_jsonb(NEW)->>'numero_factura')
    ELSE 'tercero_documento|' || erp.fn_ctb_normalizar(to_jsonb(NEW)->>'numero_documento') END;
BEGIN
  PERFORM pg_advisory_xact_lock(hashtextextended(v_clave, 0::bigint));
  IF TG_TABLE_NAME = 'factura_proveedor' THEN
    IF EXISTS (SELECT 1 FROM factura_proveedor f
                WHERE f.tercero_comercial_id = NEW.tercero_comercial_id AND f.id <> NEW.id
                  AND erp.fn_ctb_normalizar_factura(f.numero_factura) = erp.fn_ctb_normalizar_factura(NEW.numero_factura)
                  AND f.correccion_de IS NOT DISTINCT FROM NEW.correccion_de) THEN
      RAISE EXCEPTION 'R-CTB-04: uq_factura_proveedor_numero, ese proveedor ya tiene una factura con ese número'
        USING ERRCODE = 'unique_violation';
    END IF;
  ELSIF coalesce(erp.fn_ctb_normalizar(NEW.numero_documento), '') IN ('', '0') THEN
    -- Sin letras ni números no identifica a nadie, y todos los así escritos pasarían por el mismo tercero.
    RAISE EXCEPTION 'R-CTB-04: el documento del tercero lleva letras o números' USING ERRCODE = 'check_violation';
  ELSIF EXISTS (SELECT 1 FROM tercero_comercial t
                 WHERE t.id <> NEW.id
                   AND erp.fn_ctb_normalizar(t.numero_documento) = erp.fn_ctb_normalizar(NEW.numero_documento)) THEN
    RAISE EXCEPTION 'R-CTB-04: uq_tercero_comercial_numero_documento, ese documento ya es de otro tercero'
      USING ERRCODE = 'unique_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_factura_proveedor_numero_parecido
  BEFORE INSERT ON factura_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_numero_parecido();

CREATE TRIGGER tg_tercero_comercial_documento_parecido
  BEFORE INSERT OR UPDATE OF numero_documento ON tercero_comercial
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_numero_parecido();

-- Por disparador y no por CHECK: los pagos de antes no lo tienen, y alguno puede ser en efectivo.
CREATE OR REPLACE FUNCTION fn_ctb_comprobante_del_pago() RETURNS trigger AS $$
BEGIN
  IF coalesce(erp.fn_ctb_normalizar(NEW.numero_comprobante), '') = '' THEN
    RAISE EXCEPTION 'R-CTB-16: el pago lleva el número de su comprobante';
  END IF;
  IF NEW.forma_pago = 'EFECTIVO' THEN
    RAISE EXCEPTION 'R-CTB-16: a un proveedor no se le paga en efectivo';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_pago_proveedor_comprobante
  BEFORE INSERT ON pago_a_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_comprobante_del_pago();

-- R-CTB-17 · el mes deja de recibir asientos antes de leer sus totales
-- EN_CIERRE no es ABIERTO: tg_asiento_periodo_abierto ya rechaza el asiento, así que lo que se suma es lo que se sella.
CREATE OR REPLACE FUNCTION fn_ctb_cierre_del_periodo() RETURNS trigger AS $$
BEGIN
  IF OLD.estado = 'CERRADO' THEN
    RAISE EXCEPTION 'R-CTB-17: el período contable % está CERRADO; no cambia más', OLD.id;
  END IF;
  IF (NEW.estado = 'EN_CIERRE') <> (NEW.cierre_en_curso IS NOT NULL) THEN
    RAISE EXCEPTION 'R-CTB-17: solo un período en cierre lleva su intento de cierre';
  END IF;
  IF NEW.estado = 'CERRADO' THEN
    IF OLD.estado <> 'EN_CIERRE' THEN
      RAISE EXCEPTION 'R-CTB-17: el período contable % pasa por EN_CIERRE antes de cerrarse', OLD.id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM cierre_periodo_contable WHERE periodo_contable_id = OLD.id) THEN
      RAISE EXCEPTION 'R-CTB-17: el período contable % no tiene la constancia de su cierre', OLD.id;
    END IF;
    -- El reloj es el de la base: la fecha de la constancia la escribe el servicio.
    IF (now() AT TIME ZONE 'America/La_Paz')::date <= OLD.fecha_fin THEN
      RAISE EXCEPTION 'R-CTB-17: el período contable % todavía no terminó', OLD.id;
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_periodo_contable_cierre
  BEFORE UPDATE ON periodo_contable
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_cierre_del_periodo();

-- R-CTB-30 · una factura de publicidad, una cuenta por cobrar
-- La cuenta se puede abrir por el evento de publicidad o a mano (CU-104). Los otros orígenes
-- quedan afuera: su dueño decide si admiten más de una cuenta.
CREATE UNIQUE INDEX IF NOT EXISTS uq_cuenta_por_cobrar_factura_publicidad
  ON cuenta_por_cobrar (origen_id)
  WHERE origen_tipo = 'FACTURA_PUBLICIDAD';

-- R-CTB-21 · la constancia de cada extracto entregado (ADR-097)
-- El mismo periodo se puede pedir muchas veces, en PDF y en CSV, y el del mes en curso cambia
-- cada dia: el indice que admitia uno solo por periodo se retira. Los datos de la emision van
-- todos o ninguno; ninguno es el de las filas anteriores a esta regla, que apuntan a un archivo.
DROP INDEX IF EXISTS nucleo_financiero.uq_estado_cuenta_billetera_cuenta_billetera_id_periodo_33629d;
ALTER TABLE estado_cuenta_billetera DROP CONSTRAINT IF EXISTS ck_extracto_emision_completa;
ALTER TABLE estado_cuenta_billetera
  ADD CONSTRAINT ck_extracto_emision_completa CHECK (
      (huella_codigo IS NULL AND formato IS NULL AND moneda IS NULL
       AND solicitado_por IS NULL AND motivo_tercero IS NULL AND url_archivo IS NOT NULL)
   OR (huella_codigo IS NOT NULL AND huella_codigo ~ '^[0-9a-f]{64}$'
       AND formato IS NOT NULL AND moneda IN ('BOB', 'USD') AND moneda IS NOT NULL
       AND solicitado_por IS NOT NULL AND entregado_en IS NOT NULL
       AND periodo_desde <= periodo_hasta)
  );
-- La razon social se busca sin acentos ni mayusculas.
CREATE EXTENSION IF NOT EXISTS unaccent WITH SCHEMA public;
CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA public;
CREATE OR REPLACE FUNCTION erp.fn_ctb_buscable(p_texto TEXT) RETURNS TEXT AS $$
  SELECT lower(public.unaccent('public.unaccent'::regdictionary, coalesce(p_texto, '')))
$$ LANGUAGE sql IMMUTABLE PARALLEL SAFE;
CREATE INDEX IF NOT EXISTS ix_tercero_comercial_busqueda
  ON erp.tercero_comercial USING gin (erp.fn_ctb_buscable(razon_social) public.gin_trgm_ops);

-- R-CTB-50 · quien crea un presupuesto o le agrega partidas no lo aprueba
-- Nace en borrador y dice quién lo creó; cada partida, quién la agregó. Uno de antes, sin autor, lo reconfirma una persona
-- (R-CTB-15) y lo aprueba otra. Aprobado, ya no cambia: solo se mueve lo ejecutado.
-- «PRESUPUESTO» no entraba en los diez caracteres con que nació la columna.
ALTER TABLE reconfirmacion_de_autor ALTER COLUMN documento_tipo TYPE VARCHAR(20);

CREATE OR REPLACE FUNCTION fn_ctb_segregacion_presupuesto() RETURNS trigger AS $$
DECLARE
  v_autor UUID;
BEGIN
  IF TG_OP = 'INSERT' THEN
    IF NEW.creado_por IS NULL THEN
      RAISE EXCEPTION 'R-CTB-50: el presupuesto dice quién lo creó';
    END IF;
    IF NEW.aprobado_por IS NOT NULL OR NEW.estado <> 'BORRADOR' THEN
      RAISE EXCEPTION 'R-CTB-50: un presupuesto nace en BORRADOR; lo aprueba después otra persona';
    END IF;
    RETURN NEW;
  END IF;
  IF (NEW.creado_por, NEW.centro_costo_id, NEW.ejercicio_fiscal_id, NEW.nombre)
     IS DISTINCT FROM (OLD.creado_por, OLD.centro_costo_id, OLD.ejercicio_fiscal_id, OLD.nombre) THEN
    RAISE EXCEPTION 'R-CTB-50: el presupuesto % no cambia de autor, centro, ejercicio ni nombre', OLD.id;
  END IF;
  IF OLD.estado <> 'BORRADOR' AND (NEW.estado = 'BORRADOR'
     OR (NEW.aprobado_por, NEW.aprobado_en) IS DISTINCT FROM (OLD.aprobado_por, OLD.aprobado_en)) THEN
    RAISE EXCEPTION 'R-CTB-50: el presupuesto % ya se aprobó; no vuelve atrás ni cambia de aprobador', OLD.id;
  END IF;
  IF OLD.estado = 'BORRADOR' AND NEW.estado <> 'BORRADOR' THEN
    v_autor := erp.fn_ctb_autor('PRESUPUESTO', OLD.id);
    IF v_autor IS NULL THEN
      RAISE EXCEPTION 'R-CTB-50: no consta quién creó el presupuesto %; antes lo reconfirma otra persona', OLD.id;
    END IF;
    -- Aprobar sin firma lo frena ck_presupuesto_aprobacion; cerrar sin haber aprobado, esto.
    IF (NEW.aprobado_por IS NULL AND NEW.estado <> 'APROBADO') OR NEW.aprobado_por = v_autor OR EXISTS (
         SELECT 1 FROM partida_presupuestaria WHERE presupuesto_id = OLD.id AND agregada_por = NEW.aprobado_por) THEN
      RAISE EXCEPTION 'R-CTB-50: el presupuesto % lo aprueba otra persona que quien lo creó o le agregó partidas', OLD.id;
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_presupuesto_segregacion
  BEFORE INSERT OR UPDATE ON presupuesto
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_segregacion_presupuesto();

CREATE OR REPLACE FUNCTION fn_ctb_partida_con_autor() RETURNS trigger AS $$
DECLARE
  v_estado TEXT;
BEGIN
  IF TG_OP = 'UPDATE' THEN
    IF to_jsonb(NEW) - 'monto_ejecutado' IS DISTINCT FROM to_jsonb(OLD) - 'monto_ejecutado' THEN
      RAISE EXCEPTION 'R-CTB-50: de la partida % solo cambia lo ejecutado', OLD.id;
    END IF;
    RETURN NEW;
  END IF;
  -- La fila del presupuesto queda tomada: aprobarlo a la vez espera y ve esta partida.
  SELECT estado INTO v_estado FROM presupuesto WHERE id = coalesce(NEW.presupuesto_id, OLD.presupuesto_id) FOR SHARE;
  IF v_estado <> 'BORRADOR' THEN
    RAISE EXCEPTION 'R-CTB-50: el presupuesto está %; sus partidas ya no cambian', v_estado;
  END IF;
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'R-CTB-50: una partida no se borra: no quedaría quién la sacó';
  END IF;
  IF NEW.agregada_por IS NULL THEN
    RAISE EXCEPTION 'R-CTB-50: la partida dice quién la agregó';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_partida_presupuestaria_autor
  BEFORE INSERT OR UPDATE OR DELETE ON partida_presupuestaria
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_partida_con_autor();

-- R-CTB-51 · una factura gasta solo del presupuesto de su centro
CREATE OR REPLACE FUNCTION fn_ctb_gasto_en_su_centro() RETURNS trigger AS $$
BEGIN
  IF NEW.movimiento = 'IMPUTACION' AND NOT EXISTS (
       SELECT 1 FROM factura_proveedor f
         JOIN presupuesto b ON b.centro_costo_id = f.centro_costo_id
         JOIN partida_presupuestaria p ON p.presupuesto_id = b.id
        WHERE f.id = NEW.factura_proveedor_id AND p.id = NEW.partida_presupuestaria_id) THEN
    RAISE EXCEPTION 'R-CTB-51: la factura % no gasta de una partida que no es de su centro de costo', NEW.factura_proveedor_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_ejecucion_presupuestaria_centro
  BEFORE INSERT ON ejecucion_presupuestaria
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_gasto_en_su_centro();

-- R-CTB-52 · quien abre una cuenta por cobrar no registra su cobro
-- La que abre el sistema por un evento lleva el identificador del proceso: la cobra cualquier persona habilitada.
CREATE OR REPLACE FUNCTION fn_ctb_cuenta_con_autor() RETURNS trigger AS $$
BEGIN
  IF NEW.abierta_por IS NULL THEN
    RAISE EXCEPTION 'R-CTB-52: la cuenta por cobrar dice quién la abrió';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_cuenta_por_cobrar_autor
  BEFORE INSERT ON cuenta_por_cobrar
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_cuenta_con_autor();

CREATE OR REPLACE FUNCTION fn_ctb_segregacion_cobro() RETURNS trigger AS $$
DECLARE
  v_autor UUID := erp.fn_ctb_autor('CUENTA_POR_COBRAR', NEW.cuenta_por_cobrar_id);
BEGIN
  IF NEW.registrado_por IS NULL THEN
    RAISE EXCEPTION 'R-CTB-52: el cobro dice quién lo registró';
  END IF;
  IF v_autor IS NULL THEN
    RAISE EXCEPTION 'R-CTB-52: no consta quién abrió la cuenta %; antes lo reconfirma otra persona', NEW.cuenta_por_cobrar_id;
  END IF;
  IF v_autor = NEW.registrado_por THEN
    RAISE EXCEPTION 'R-CTB-52: el cobro de la cuenta % lo registra otra persona que quien la abrió', NEW.cuenta_por_cobrar_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_cobro_cuenta_por_cobrar_segregacion
  BEFORE INSERT ON cobro_cuenta_por_cobrar
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_segregacion_cobro();

-- R-CTB-53 · un hecho de un documento se informa al libro una vez
-- La puesta al día vuelve a mirar todos los documentos: sin esto, dos corridas a la vez informarían dos veces lo mismo.
CREATE UNIQUE INDEX IF NOT EXISTS uq_evento_dominio_hecho_contable
  ON erp.evento_dominio (agregado_id, (payload->>'hecho'))
  WHERE tipo = 'erp.hecho_contable';
CREATE UNIQUE INDEX IF NOT EXISTS uq_evento_dominio_hecho_contable_anulado
  ON erp.evento_dominio (agregado_id)
  WHERE tipo = 'erp.hecho_contable_anulado';

-- R-CTB-54 · un cobro por cuenta y clave de idempotencia, igual que el pago (R-CTB-11)
-- Los cobros de antes no tienen clave: dos NULL no compiten entre si.
CREATE UNIQUE INDEX IF NOT EXISTS uq_cobro_cuenta_por_cobrar_clave
  ON erp.cobro_cuenta_por_cobrar (cuenta_por_cobrar_id, clave_idempotencia);

-- R-CTB-18 · anular es agregar: un pedido con motivo y la resolucion de otra persona
-- El texto lleva un codigo (R-CTB-18/…) que el servicio traduce: la regla se escribe una sola vez, aca.
CREATE OR REPLACE FUNCTION erp.fn_ctb_anulado(p_tipo TEXT, p_id UUID) RETURNS BOOLEAN AS $$
  SELECT EXISTS (SELECT 1 FROM erp.anulacion_de_documento a
                   JOIN erp.resolucion_de_anulacion r ON r.anulacion_de_documento_id = a.id
                  WHERE a.documento_tipo = p_tipo AND a.documento_id = p_id AND r.resultado = 'CONFIRMADA')
$$ LANGUAGE sql STABLE;

-- R-CTB-57 · se anuló porque se cargó con un dato equivocado y todavía no se volvió a cargar: ese dinero salió.
CREATE OR REPLACE FUNCTION erp.fn_ctb_pago_por_reemplazar(p_id UUID) RETURNS BOOLEAN AS $$
  SELECT EXISTS (SELECT 1 FROM erp.anulacion_de_documento a
                   JOIN erp.resolucion_de_anulacion r ON r.anulacion_de_documento_id = a.id
                  WHERE a.documento_tipo = 'PAGO' AND a.documento_id = p_id AND a.caso = 'DATO_EQUIVOCADO'
                    AND r.resultado = 'CONFIRMADA')
     AND NOT EXISTS (SELECT 1 FROM erp.pago_a_proveedor n WHERE n.reemplaza_a = p_id)
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION erp.fn_ctb_anulacion_pendiente(p_tipo TEXT, p_id UUID) RETURNS BOOLEAN AS $$
  SELECT EXISTS (SELECT 1 FROM erp.anulacion_de_documento a
                  WHERE a.documento_tipo = p_tipo AND a.documento_id = p_id
                    AND NOT EXISTS (SELECT 1 FROM erp.resolucion_de_anulacion r
                                     WHERE r.anulacion_de_documento_id = a.id))
$$ LANGUAGE sql STABLE;

-- La anulación se avisó y el libro no respondió con su contra-asiento: todavía muestra un gasto o un pago que ya no existe.
CREATE OR REPLACE FUNCTION erp.fn_ctb_anulacion_sin_asentar(p_id UUID) RETURNS BOOLEAN AS $$
  SELECT EXISTS (SELECT 1 FROM erp.evento_dominio e
                  WHERE e.tipo = 'erp.hecho_contable_anulado' AND e.agregado_id = p_id
                    AND NOT EXISTS (SELECT 1 FROM erp.enlace_asiento_documento l
                                     WHERE l.origen_tipo = e.payload->>'origenTipo' AND l.origen_id = e.agregado_id
                                       AND l.hecho = 'ANULACION'))
$$ LANGUAGE sql STABLE;

-- El mismo candado que toman pagar, aprobar y cobrar: uno por factura o por cuenta (ADR-093).
CREATE OR REPLACE FUNCTION fn_ctb_candado_del_documento(p_tipo TEXT, p_id UUID) RETURNS VOID AS $$
BEGIN
  PERFORM pg_advisory_xact_lock(hashtextextended(
    CASE p_tipo
      WHEN 'FACTURA' THEN 'factura_proveedor|' || p_id
      WHEN 'PAGO' THEN 'factura_proveedor|' || (SELECT factura_proveedor_id FROM pago_a_proveedor WHERE id = p_id)
      WHEN 'COBRO' THEN 'cuenta_por_cobrar|' || (SELECT cuenta_por_cobrar_id FROM cobro_cuenta_por_cobrar WHERE id = p_id)
      ELSE 'cuenta_por_cobrar|' || p_id END, 0::bigint));
END $$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION fn_ctb_pedir_anulacion() RETURNS trigger AS $$
BEGIN
  PERFORM fn_ctb_candado_del_documento(NEW.documento_tipo, NEW.documento_id);
  IF NOT (CASE NEW.documento_tipo
      WHEN 'FACTURA' THEN EXISTS (SELECT 1 FROM factura_proveedor WHERE id = NEW.documento_id AND estado <> 'ANULADA')
      WHEN 'PAGO' THEN EXISTS (SELECT 1 FROM pago_a_proveedor WHERE id = NEW.documento_id)
      WHEN 'COBRO' THEN EXISTS (SELECT 1 FROM cobro_cuenta_por_cobrar WHERE id = NEW.documento_id)
      ELSE EXISTS (SELECT 1 FROM cuenta_por_cobrar WHERE id = NEW.documento_id) END) THEN
    RAISE EXCEPTION 'R-CTB-18/NO_EXISTE: no hay un documento % %', NEW.documento_tipo, NEW.documento_id;
  END IF;
  IF erp.fn_ctb_anulado(NEW.documento_tipo, NEW.documento_id)
     OR erp.fn_ctb_anulacion_pendiente(NEW.documento_tipo, NEW.documento_id) THEN
    RAISE EXCEPTION 'R-CTB-18/YA_PEDIDA: % % ya tiene una anulación', NEW.documento_tipo, NEW.documento_id;
  END IF;
  IF (NEW.documento_tipo IN ('PAGO', 'COBRO')) <> (NEW.caso IS NOT NULL)
     OR (NEW.documento_tipo <> 'PAGO' AND NEW.caso IS NOT DISTINCT FROM 'DATO_EQUIVOCADO')
     OR (NEW.documento_tipo = 'PAGO' AND NEW.caso = 'NUNCA_ENTRO') OR (NEW.documento_tipo = 'COBRO' AND NEW.caso = 'NUNCA_SALIO')
     OR (NEW.caso IS NOT DISTINCT FROM 'DINERO_VOLVIO') <> (coalesce(trim(NEW.numero_devolucion), '') <> '')
     OR trim(NEW.motivo) = '' THEN
    RAISE EXCEPTION 'R-CTB-18/FALTAN_DATOS: el motivo va siempre; en un pago o un cobro, el caso y, si el dinero volvió, su número';
  END IF;
  -- R-CTB-57: el dinero de un pago mal cargado salió. Lo pide otra persona que quien lo registró, y se corrige una vez.
  IF NEW.caso = 'DATO_EQUIVOCADO' AND EXISTS (
       SELECT 1 FROM pago_a_proveedor p WHERE p.id = NEW.documento_id AND p.reemplaza_a IS NOT NULL) THEN
    RAISE EXCEPTION 'R-CTB-18/YA_CORREGIDO: el pago % ya es la corrección de otro', NEW.documento_id;
  END IF;
  IF NEW.caso = 'DATO_EQUIVOCADO' AND NEW.sin_otra_persona IS DISTINCT FROM TRUE AND EXISTS (
       SELECT 1 FROM pago_a_proveedor p WHERE p.id = NEW.documento_id AND p.autorizado_por = NEW.solicitada_por) THEN
    RAISE EXCEPTION 'R-CTB-18/LO_PIDE_OTRA: % registró el pago; lo pide otra persona o deja dicho que no hay otra', NEW.solicitada_por;
  END IF;
  IF NEW.documento_tipo = 'FACTURA' AND EXISTS (
       SELECT 1 FROM pago_a_proveedor p
        WHERE p.factura_proveedor_id = NEW.documento_id
          AND (NOT erp.fn_ctb_anulado('PAGO', p.id) OR erp.fn_ctb_pago_por_reemplazar(p.id))
       UNION ALL
       -- De antes: el importe quedó en la factura, sin la fila de su pago.
       SELECT 1 FROM factura_proveedor f WHERE f.id = NEW.documento_id AND f.monto_pagado > 0) THEN
    RAISE EXCEPTION 'R-CTB-18/CON_MOVIMIENTOS: la factura % tiene pagos sin anular', NEW.documento_id;
  END IF;
  IF NEW.documento_tipo = 'CUENTA_POR_COBRAR' AND EXISTS (
       SELECT 1 FROM cobro_cuenta_por_cobrar k
        WHERE k.cuenta_por_cobrar_id = NEW.documento_id AND NOT erp.fn_ctb_anulado('COBRO', k.id)
       UNION ALL
       SELECT 1 FROM cuenta_por_cobrar c WHERE c.id = NEW.documento_id AND c.monto_cobrado > 0
       UNION ALL
       -- Con una nota, el contra-asiento de la cuenta entera restaría dos veces lo mismo.
       SELECT 1 FROM nota_de_credito n WHERE n.cuenta_por_cobrar_id = NEW.documento_id) THEN
    RAISE EXCEPTION 'R-CTB-18/CON_MOVIMIENTOS: la cuenta % tiene cobros sin anular o una nota de crédito', NEW.documento_id;
  END IF;
  -- Cada devolución del banco respalda un solo pago o cobro. El candado va por el número: dos pedidos a la vez se ven.
  IF NEW.numero_devolucion IS NOT NULL THEN
    PERFORM pg_advisory_xact_lock(hashtextextended('devolucion|' || erp.fn_ctb_normalizar(NEW.numero_devolucion), 0::bigint));
    IF EXISTS (SELECT 1 FROM anulacion_de_documento a
                WHERE erp.fn_ctb_normalizar(a.numero_devolucion) = erp.fn_ctb_normalizar(NEW.numero_devolucion)
                  AND NOT EXISTS (SELECT 1 FROM resolucion_de_anulacion r
                                   WHERE r.anulacion_de_documento_id = a.id AND r.resultado = 'DESCARTADA')) THEN
      RAISE EXCEPTION 'R-CTB-18/DEVOLUCION_REPETIDA: ese número de devolución ya respalda otra anulación';
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_anulacion_de_documento_pedir
  BEFORE INSERT ON anulacion_de_documento
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_pedir_anulacion();

-- Confirma otra persona que quien la pidio. La de un pago, tampoco quien lo hizo ni quien cargo la factura; la de un cobro,
-- tampoco quien lo registro ni quien abrio la cuenta. Descartarla
-- no mueve nada: la puede retirar cualquiera de las dos.
CREATE OR REPLACE FUNCTION fn_ctb_resolver_anulacion() RETURNS trigger AS $$
DECLARE
  v_pedido anulacion_de_documento%ROWTYPE;
BEGIN
  SELECT * INTO v_pedido FROM anulacion_de_documento WHERE id = NEW.anulacion_de_documento_id;
  PERFORM fn_ctb_candado_del_documento(v_pedido.documento_tipo, v_pedido.documento_id);
  -- Sin saber quién intervino no se puede decir que confirma otra persona.
  IF NEW.resultado = 'CONFIRMADA' AND EXISTS (
       SELECT 1 FROM pago_a_proveedor p
        WHERE v_pedido.documento_tipo = 'PAGO' AND p.id = v_pedido.documento_id
          AND erp.fn_ctb_autor('FACTURA', p.factura_proveedor_id) IS NULL
       UNION ALL
       SELECT 1 FROM cobro_cuenta_por_cobrar k
        WHERE v_pedido.documento_tipo = 'COBRO' AND k.id = v_pedido.documento_id
          AND (k.registrado_por IS NULL OR erp.fn_ctb_autor('CUENTA_POR_COBRAR', k.cuenta_por_cobrar_id) IS NULL)) THEN
    RAISE EXCEPTION 'R-CTB-18/SIN_AUTOR: no consta quién cargó o registró el documento de la anulación %; no se confirma',
      v_pedido.id;
  END IF;
  IF NEW.resultado = 'CONFIRMADA' AND (NEW.resuelta_por = v_pedido.solicitada_por OR EXISTS (
       SELECT 1 FROM pago_a_proveedor p
        WHERE v_pedido.documento_tipo = 'PAGO' AND p.id = v_pedido.documento_id
          AND NEW.resuelta_por IN (p.autorizado_por, erp.fn_ctb_autor('FACTURA', p.factura_proveedor_id))
       UNION ALL
       SELECT 1 FROM cobro_cuenta_por_cobrar k
        WHERE v_pedido.documento_tipo = 'COBRO' AND k.id = v_pedido.documento_id
          AND NEW.resuelta_por IN (k.registrado_por, erp.fn_ctb_autor('CUENTA_POR_COBRAR', k.cuenta_por_cobrar_id)))) THEN
    RAISE EXCEPTION 'R-CTB-18/MISMA_PERSONA: % pidió la anulación % o intervino en el documento; no la confirma',
      NEW.resuelta_por, v_pedido.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_resolucion_de_anulacion_segregacion
  BEFORE INSERT ON resolucion_de_anulacion
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_resolver_anulacion();

-- Con una anulacion pedida o confirmada, el documento no se aprueba, no se paga y no se cobra.
CREATE OR REPLACE FUNCTION fn_ctb_sin_anulacion() RETURNS trigger AS $$
DECLARE
  v_tipo TEXT := CASE TG_TABLE_NAME WHEN 'cobro_cuenta_por_cobrar' THEN 'CUENTA_POR_COBRAR' ELSE 'FACTURA' END;
  v_id UUID := (to_jsonb(NEW)->>CASE v_tipo WHEN 'FACTURA' THEN 'factura_proveedor_id' ELSE 'cuenta_por_cobrar_id' END)::uuid;
BEGIN
  PERFORM fn_ctb_candado_del_documento(v_tipo, v_id);
  IF erp.fn_ctb_anulado(v_tipo, v_id) OR erp.fn_ctb_anulacion_pendiente(v_tipo, v_id) THEN
    RAISE EXCEPTION 'R-CTB-18/ANULADO: % % está anulado o tiene una anulación pedida', v_tipo, v_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_aprobacion_factura_sin_anulacion
  BEFORE INSERT ON aprobacion_factura_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_sin_anulacion();

CREATE TRIGGER tg_pago_proveedor_sin_anulacion
  BEFORE INSERT ON pago_a_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_sin_anulacion();

CREATE TRIGGER tg_cobro_sin_anulacion
  BEFORE INSERT ON cobro_cuenta_por_cobrar
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_sin_anulacion();

-- R-CTB-04 y R-CTB-06 · no se paga ni se cobra más que el saldo
-- Lo que las notas de crédito ya le bajaron a una cuenta por cobrar (R-CTB-59).
-- R-CTB-59 · publicidad corrigió la factura de esa cuenta y ya puede volver a facturar: hasta que entre su nota, no se cobra.
CREATE OR REPLACE FUNCTION erp.fn_ctb_por_corregir(p_id UUID) RETURNS BOOLEAN AS $$
  SELECT EXISTS (SELECT 1 FROM erp.cuenta_por_cobrar c
                   JOIN erp.correccion_de_publicidad k ON k.factura_publicidad_id = c.origen_id
                  WHERE c.id = p_id AND c.origen_tipo = 'FACTURA_PUBLICIDAD'
                    AND NOT EXISTS (SELECT 1 FROM erp.nota_de_credito n WHERE n.id = k.id))
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION erp.fn_ctb_acreditado(p_id UUID) RETURNS NUMERIC AS $$
  SELECT coalesce(sum(n.monto), 0) FROM erp.nota_de_credito n WHERE n.cuenta_por_cobrar_id = p_id
$$ LANGUAGE sql STABLE;

-- Lo pagado o cobrado: lo que un documento de antes traía anotado en su fila, más sus movimientos sin anular. En una cuenta por
-- cobrar suma también sus notas de crédito: lo que queda es lo que todavía se le puede cobrar.
CREATE OR REPLACE FUNCTION erp.fn_ctb_saldado(p_tipo TEXT, p_id UUID) RETURNS NUMERIC AS $$
  SELECT CASE p_tipo
    WHEN 'FACTURA' THEN (SELECT f.monto_pagado FROM erp.factura_proveedor f WHERE f.id = p_id)
                        + (SELECT coalesce(sum(p.monto), 0) FROM erp.pago_a_proveedor p
                            WHERE p.factura_proveedor_id = p_id AND NOT erp.fn_ctb_anulado('PAGO', p.id))
    ELSE (SELECT c.monto_cobrado FROM erp.cuenta_por_cobrar c WHERE c.id = p_id)
         + (SELECT coalesce(sum(k.monto), 0) FROM erp.cobro_cuenta_por_cobrar k
             WHERE k.cuenta_por_cobrar_id = p_id AND NOT erp.fn_ctb_anulado('COBRO', k.id))
         + erp.fn_ctb_acreditado(p_id) END
$$ LANGUAGE sql STABLE;

-- Se suma después de tomar el candado del documento: dos movimientos a la vez se evalúan uno detrás de otro. El nombre de los
-- disparadores los deja últimos: antes se rechaza por quién paga, la moneda, la forma de pago o la anulación.
CREATE OR REPLACE FUNCTION fn_ctb_hasta_el_saldo() RETURNS trigger AS $$
DECLARE
  v_tipo TEXT := CASE TG_TABLE_NAME WHEN 'pago_a_proveedor' THEN 'FACTURA' ELSE 'CUENTA_POR_COBRAR' END;
  v_id UUID := (to_jsonb(NEW)->>CASE v_tipo WHEN 'FACTURA' THEN 'factura_proveedor_id' ELSE 'cuenta_por_cobrar_id' END)::uuid;
  v_monto NUMERIC;
  v_moneda CHAR(3);
  v_saldado NUMERIC;
BEGIN
  PERFORM fn_ctb_candado_del_documento(v_tipo, v_id);
  IF v_tipo = 'FACTURA' THEN
    SELECT monto, moneda INTO v_monto, v_moneda FROM factura_proveedor WHERE id = v_id;
  ELSE
    SELECT monto, moneda INTO v_monto, v_moneda FROM cuenta_por_cobrar WHERE id = v_id;
    IF erp.fn_ctb_por_corregir(v_id) THEN
      RAISE EXCEPTION 'R-CTB-59: la factura de publicidad de la cuenta % se corrigió y su nota todavía no entró', v_id;
    END IF;
    IF NEW.moneda IS DISTINCT FROM v_moneda THEN
      RAISE EXCEPTION 'R-CTB-06: la cuenta % es en % y el cobro en %', v_id, v_moneda, NEW.moneda;
    END IF;
  END IF;
  v_saldado := erp.fn_ctb_saldado(v_tipo, v_id);
  IF v_saldado + NEW.monto > v_monto THEN
    RAISE EXCEPTION '%: % de % supera su saldo', CASE v_tipo WHEN 'FACTURA' THEN 'R-CTB-04' ELSE 'R-CTB-06' END,
      CASE v_tipo WHEN 'FACTURA' THEN 'el pago' ELSE 'el cobro' END, v_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_pago_proveedor_tope
  BEFORE INSERT ON pago_a_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_hasta_el_saldo();

CREATE TRIGGER tg_cobro_tope
  BEFORE INSERT ON cobro_cuenta_por_cobrar
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_hasta_el_saldo();

-- R-CTB-59 · la nota de crédito baja el saldo de una cuenta por cobrar, sin pasarse
-- Si lo cobrado y la nota juntos superan la cuenta, queda un saldo a favor del cliente: no entra hasta que Contabilidad decida.
CREATE OR REPLACE FUNCTION fn_ctb_nota_de_credito() RETURNS trigger AS $$
DECLARE v_monto NUMERIC; v_moneda CHAR(3);
BEGIN
  PERFORM fn_ctb_candado_del_documento('CUENTA_POR_COBRAR', NEW.cuenta_por_cobrar_id);
  SELECT monto, moneda INTO v_monto, v_moneda FROM cuenta_por_cobrar WHERE id = NEW.cuenta_por_cobrar_id;
  IF NEW.moneda IS DISTINCT FROM v_moneda THEN
    RAISE EXCEPTION 'R-CTB-59: la cuenta % es en % y la nota en %', NEW.cuenta_por_cobrar_id, v_moneda, NEW.moneda;
  END IF;
  IF erp.fn_ctb_anulado('CUENTA_POR_COBRAR', NEW.cuenta_por_cobrar_id)
     OR erp.fn_ctb_anulacion_pendiente('CUENTA_POR_COBRAR', NEW.cuenta_por_cobrar_id) THEN
    RAISE EXCEPTION 'R-CTB-59: la cuenta % está anulada o tiene una anulación pedida', NEW.cuenta_por_cobrar_id;
  END IF;
  IF erp.fn_ctb_saldado('CUENTA_POR_COBRAR', NEW.cuenta_por_cobrar_id) + NEW.monto > v_monto THEN
    RAISE EXCEPTION 'R-CTB-59: la nota de la cuenta % supera su saldo', NEW.cuenta_por_cobrar_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_nota_de_credito ON nota_de_credito;
CREATE TRIGGER tg_nota_de_credito
  BEFORE INSERT ON nota_de_credito
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_nota_de_credito();

CREATE OR REPLACE FUNCTION fn_ctb_correccion_de_factura() RETURNS trigger AS $$
BEGIN
  IF NEW.correccion_de IS NOT NULL AND NOT EXISTS (
       SELECT 1 FROM factura_proveedor f
        WHERE f.id = NEW.correccion_de AND f.tercero_comercial_id = NEW.tercero_comercial_id
          AND erp.fn_ctb_normalizar_factura(f.numero_factura) = erp.fn_ctb_normalizar_factura(NEW.numero_factura) AND erp.fn_ctb_anulado('FACTURA', f.id)) THEN
    RAISE EXCEPTION 'R-CTB-18/CORRECCION: solo se corrige una factura anulada, del mismo proveedor y número';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_factura_proveedor_correccion
  BEFORE INSERT ON factura_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_correccion_de_factura();

-- R-CTB-57 · corregir un pago cargado con un dato equivocado
CREATE UNIQUE INDEX IF NOT EXISTS uq_pago_a_proveedor_reemplaza_a
  ON erp.pago_a_proveedor (reemplaza_a);

-- Mientras falta volver a cargarlo, la factura no admite otro pago: se vería impaga y se pagaría dos veces. El candado del
-- comprobante hace que dos pagos de facturas distintas con el mismo número se evalúen uno detrás de otro.
CREATE OR REPLACE FUNCTION fn_ctb_reemplazo_del_pago() RETURNS trigger AS $$
BEGIN
  PERFORM fn_ctb_candado_del_documento('FACTURA', NEW.factura_proveedor_id);
  IF NEW.reemplaza_a IS NULL AND EXISTS (
       SELECT 1 FROM pago_a_proveedor p
        WHERE p.factura_proveedor_id = NEW.factura_proveedor_id AND erp.fn_ctb_pago_por_reemplazar(p.id)) THEN
    RAISE EXCEPTION 'R-CTB-57: la factura % tiene un pago por volver a cargar; va primero', NEW.factura_proveedor_id;
  END IF;
  IF NEW.reemplaza_a IS NOT NULL AND NOT EXISTS (
       SELECT 1 FROM pago_a_proveedor p
        WHERE p.id = NEW.reemplaza_a AND p.factura_proveedor_id = NEW.factura_proveedor_id
          AND erp.fn_ctb_pago_por_reemplazar(p.id)) THEN
    RAISE EXCEPTION 'R-CTB-57: el pago % no espera que se lo vuelva a cargar en esta factura', NEW.reemplaza_a;
  END IF;
  PERFORM pg_advisory_xact_lock(hashtextextended(
    'comprobante|' || NEW.forma_pago || '|' || erp.fn_ctb_normalizar(NEW.numero_comprobante), 0::bigint));
  IF EXISTS (SELECT 1 FROM pago_a_proveedor p
              WHERE p.forma_pago = NEW.forma_pago AND p.id IS DISTINCT FROM NEW.reemplaza_a
                AND erp.fn_ctb_normalizar(p.numero_comprobante) = erp.fn_ctb_normalizar(NEW.numero_comprobante)) THEN
    RAISE EXCEPTION 'R-CTB-16: ese comprobante ya respalda otro pago';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_pago_proveedor_reemplazo
  BEFORE INSERT ON pago_a_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_reemplazo_del_pago();

-- R-CTB-58 · el archivo que respalda una factura
CREATE OR REPLACE FUNCTION erp.fn_ctb_sin_lugar_para_archivos(p_id UUID) RETURNS BOOLEAN AS $$
  SELECT count(*) >= 5 FROM erp.archivo_de_factura a WHERE a.factura_proveedor_id = p_id
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION fn_ctb_archivo_de_factura() RETURNS trigger AS $$
BEGIN
  PERFORM fn_ctb_candado_del_documento('FACTURA', NEW.factura_proveedor_id);
  IF NEW.clave_objeto NOT LIKE 's3://factura/' || NEW.factura_proveedor_id || '/%' OR NEW.hash_sha256 !~ '^[0-9a-f]{64}$' THEN
    RAISE EXCEPTION 'R-CTB-58: el archivo va en la carpeta de su factura y con su huella';
  END IF;
  -- Con el candado tomado: la anulación que se confirma mientras el archivo sube ya se ve.
  IF erp.fn_ctb_anulado('FACTURA', NEW.factura_proveedor_id)
     OR EXISTS (SELECT 1 FROM erp.factura_proveedor f WHERE f.id = NEW.factura_proveedor_id AND f.estado = 'ANULADA') THEN
    RAISE EXCEPTION 'R-CTB-58: la factura % está anulada y no recibe archivos', NEW.factura_proveedor_id;
  END IF;
  -- El mismo papel otra vez no ocupa lugar: lo descarta el ON CONFLICT de quien inserta, o la unicidad.
  IF erp.fn_ctb_sin_lugar_para_archivos(NEW.factura_proveedor_id)
     AND NOT EXISTS (SELECT 1 FROM erp.archivo_de_factura a
                      WHERE a.factura_proveedor_id = NEW.factura_proveedor_id AND a.hash_sha256 = NEW.hash_sha256) THEN
    RAISE EXCEPTION 'R-CTB-58: la factura % ya tiene cinco archivos', NEW.factura_proveedor_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_archivo_de_factura
  BEFORE INSERT ON archivo_de_factura
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_archivo_de_factura();

-- R-CTB-56 · el tope de compra: lo propone una persona y lo confirma otra
-- El provisorio se siembra sin autor y rige sin confirmar; el servicio no puede escribir uno así.
ALTER TABLE tope_de_compra
  ADD CONSTRAINT ck_tope_de_compra_autor CHECK (provisorio OR propuesto_por IS NOT NULL);

-- El confirmado que todavía no empezó, si nadie lo canceló. Hay uno solo: el siguiente que se confirma lo cancela.
CREATE OR REPLACE FUNCTION erp.fn_ctb_tope_cancelado(p_tope UUID) RETURNS BOOLEAN AS $$
  SELECT EXISTS (SELECT 1 FROM erp.tope_de_compra n
                   JOIN erp.resolucion_de_tope r ON r.tope_de_compra_id = n.id AND r.resultado = 'CONFIRMADO'
                  WHERE n.cancela_a = p_tope)
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION erp.fn_ctb_tope_programado(p_moneda TEXT) RETURNS UUID AS $$
  SELECT t.id FROM erp.tope_de_compra t
    JOIN erp.resolucion_de_tope r ON r.tope_de_compra_id = t.id AND r.resultado = 'CONFIRMADO'
   WHERE t.moneda = p_moneda AND t.vigente_desde > (now() AT TIME ZONE 'America/La_Paz')::date
     AND NOT erp.fn_ctb_tope_cancelado(t.id)
   ORDER BY r.resuelto_en DESC LIMIT 1
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION fn_ctb_proponer_tope() RETURNS trigger AS $$
BEGIN
  -- El disparador corre como el dueño: quién escribe lo dice la sesión, entre por su usuario o con SET ROLE.
  IF NEW.provisorio AND (session_user LIKE 'svc\_%' OR current_setting('role', true) LIKE 'svc\_%') THEN
    RAISE EXCEPTION 'R-CTB-56/PROVISORIO: un tope provisorio sólo se siembra';
  END IF;
  IF NOT NEW.provisorio THEN
    PERFORM pg_advisory_xact_lock(hashtextextended('tope_de_compra|' || NEW.moneda, 0::bigint));
    IF NEW.vigente_desde < (now() AT TIME ZONE 'America/La_Paz')::date THEN
      RAISE EXCEPTION 'R-CTB-56/HACIA_ATRAS: un tope no rige antes de proponerse';
    END IF;
    IF EXISTS (SELECT 1 FROM tope_de_compra t
                WHERE t.moneda = NEW.moneda AND NOT t.provisorio
                  AND NOT EXISTS (SELECT 1 FROM resolucion_de_tope r WHERE r.tope_de_compra_id = t.id)) THEN
      RAISE EXCEPTION 'R-CTB-56/YA_PROPUESTO: ya hay un cambio esperando respuesta';
    END IF;
    -- Quien propone dice qué programado cancela: si no es el que hay, miró otra cosa.
    IF NEW.cancela_a IS DISTINCT FROM erp.fn_ctb_tope_programado(NEW.moneda) THEN
      RAISE EXCEPTION 'R-CTB-56/CAMBIO_LO_PROGRAMADO: el tope programado no es el que se miró al proponer';
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_tope_de_compra_proponer
  BEFORE INSERT ON tope_de_compra
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_proponer_tope();

CREATE OR REPLACE FUNCTION fn_ctb_resolver_tope() RETURNS trigger AS $$
DECLARE v_tope tope_de_compra%ROWTYPE;
BEGIN
  SELECT * INTO v_tope FROM tope_de_compra WHERE id = NEW.tope_de_compra_id;
  IF v_tope.provisorio THEN
    RAISE EXCEPTION 'R-CTB-56/NADA_QUE_RESOLVER: el provisorio se reemplaza, no se confirma';
  END IF;
  IF NEW.resultado = 'CONFIRMADO' AND NEW.resuelto_por = v_tope.propuesto_por THEN
    RAISE EXCEPTION 'R-CTB-56/MISMA_PERSONA: quien propuso el tope no lo confirma';
  END IF;
  PERFORM pg_advisory_xact_lock(hashtextextended('tope_de_compra|' || v_tope.moneda, 0::bigint));
  -- El programado pudo empezar a regir mientras esto esperaba: ya no se cancela, y hay que volver a mirarlo.
  IF NEW.resultado = 'CONFIRMADO' AND v_tope.cancela_a IS DISTINCT FROM erp.fn_ctb_tope_programado(v_tope.moneda) THEN
    RAISE EXCEPTION 'R-CTB-56/CAMBIO_LO_PROGRAMADO: el tope programado cambió desde que se propuso';
  END IF;
  -- Confirmado tarde rige desde la confirmación: lo que ya se aprobó no cambia y el historial no miente.
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_resolucion_de_tope_segregacion
  BEFORE INSERT ON resolucion_de_tope
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_resolver_tope();

-- El importe que rige un día en una moneda; nulo si no hay ninguno, y entonces no se exige otra firma.
CREATE OR REPLACE FUNCTION erp.fn_ctb_tope_vigente(p_moneda TEXT, p_dia DATE) RETURNS NUMERIC AS $$
  SELECT x.monto FROM (
    SELECT t.monto, t.provisorio, t.propuesto_en,
           greatest(t.vigente_desde, (r.resuelto_en AT TIME ZONE 'America/La_Paz')::date) AS desde, r.resuelto_en
      FROM erp.tope_de_compra t
      LEFT JOIN erp.resolucion_de_tope r ON r.tope_de_compra_id = t.id
     WHERE t.moneda = p_moneda AND (t.provisorio OR r.resultado = 'CONFIRMADO') AND NOT erp.fn_ctb_tope_cancelado(t.id)) x
   WHERE x.desde <= p_dia
   ORDER BY x.provisorio, x.desde DESC, x.resuelto_en DESC NULLS LAST, x.propuesto_en DESC LIMIT 1
$$ LANGUAGE sql STABLE;

-- R-CTB-60 · la cuenta bancaria de un proveedor: la propone una persona, la confirma otra y hay una espera antes de pagarle
-- El número va cifrado por el servicio; acá sólo se ven sus últimos cuatro dígitos (R-SEG-01).
ALTER TABLE cuenta_de_proveedor
  ADD CONSTRAINT ck_cuenta_de_proveedor_sin_claro CHECK (
      numero_enmascarado ~ '^\*{4}[0-9]{4}$' AND numero_cuenta_cifrado LIKE 'enc:v1:%');
ALTER TABLE cuenta_de_proveedor
  ADD CONSTRAINT ck_cuenta_de_proveedor_version_llave CHECK (version_llave >= 1);

-- Una confirmada dice desde cuándo se le paga, siempre después de confirmarla; una descartada no.
ALTER TABLE resolucion_de_cuenta_de_proveedor
  ADD CONSTRAINT ck_resolucion_de_cuenta_espera CHECK (
      (resultado = 'CONFIRMADA' AND pagable_desde IS NOT NULL AND pagable_desde > resuelta_en)
   OR (resultado = 'DESCARTADA' AND pagable_desde IS NULL));

CREATE OR REPLACE FUNCTION erp.fn_ctb_candado_de_cuentas(p_tercero UUID) RETURNS void AS $$
  SELECT pg_advisory_xact_lock(hashtextextended('cuenta_de_proveedor|' || p_tercero, 0::bigint))
$$ LANGUAGE sql;

-- La última confirmada es la que vale; nula si el proveedor no tiene ninguna.
CREATE OR REPLACE FUNCTION erp.fn_ctb_cuenta_vigente(p_tercero UUID) RETURNS UUID AS $$
  SELECT c.id FROM erp.cuenta_de_proveedor c
    JOIN erp.resolucion_de_cuenta_de_proveedor r ON r.cuenta_de_proveedor_id = c.id AND r.resultado = 'CONFIRMADA'
   WHERE c.tercero_comercial_id = p_tercero
   ORDER BY r.resuelta_en DESC, c.propuesta_en DESC, c.id DESC LIMIT 1
$$ LANGUAGE sql STABLE;

-- Hasta cuándo no entra un pago porque el proveedor cambió su cuenta; nulo si no hay espera. Volver a cargar un pago que se
-- anuló por un dato equivocado (R-CTB-57) no espera por la plata que ya salió: hasta su importe, y sólo si fue antes del cambio.
CREATE OR REPLACE FUNCTION erp.fn_ctb_espera_de_la_cuenta(p_factura UUID, p_monto NUMERIC, p_reemplaza_a UUID)
RETURNS TIMESTAMPTZ AS $$
  SELECT r.pagable_desde FROM erp.factura_proveedor f
    JOIN erp.resolucion_de_cuenta_de_proveedor r
      ON r.cuenta_de_proveedor_id = erp.fn_ctb_cuenta_vigente(f.tercero_comercial_id)
   WHERE f.id = p_factura AND r.pagable_desde > clock_timestamp()
     AND NOT EXISTS (SELECT 1 FROM erp.pago_a_proveedor a
                      WHERE a.id = p_reemplaza_a AND a.factura_proveedor_id = p_factura
                        AND a.monto >= p_monto AND a.fecha_pago < r.resuelta_en)
$$ LANGUAGE sql VOLATILE;

-- Quien propuso o confirmó la cuenta vigente no autoriza lo que se paga en ella.
CREATE OR REPLACE FUNCTION erp.fn_ctb_intervino_en_la_cuenta(p_factura UUID, p_persona UUID) RETURNS BOOLEAN AS $$
  SELECT EXISTS (SELECT 1 FROM erp.factura_proveedor f
                   JOIN erp.cuenta_de_proveedor c ON c.id = erp.fn_ctb_cuenta_vigente(f.tercero_comercial_id)
                   JOIN erp.resolucion_de_cuenta_de_proveedor r ON r.cuenta_de_proveedor_id = c.id
                  WHERE f.id = p_factura AND p_persona IN (c.propuesta_por, r.resuelta_por))
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION fn_ctb_proponer_cuenta() RETURNS trigger AS $$
BEGIN
  PERFORM erp.fn_ctb_candado_de_cuentas(NEW.tercero_comercial_id);
  IF NOT EXISTS (SELECT 1 FROM tercero_comercial WHERE id = NEW.tercero_comercial_id AND tipo IN ('PROVEEDOR', 'AMBOS')) THEN
    RAISE EXCEPTION 'R-CTB-60/NO_ES_PROVEEDOR: % no es un proveedor', NEW.tercero_comercial_id;
  END IF;
  IF EXISTS (SELECT 1 FROM cuenta_de_proveedor c
              WHERE c.tercero_comercial_id = NEW.tercero_comercial_id
                AND NOT EXISTS (SELECT 1 FROM resolucion_de_cuenta_de_proveedor r WHERE r.cuenta_de_proveedor_id = c.id)) THEN
    RAISE EXCEPTION 'R-CTB-60/YA_PROPUESTA: ya hay una cuenta de ese proveedor esperando respuesta';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_cuenta_de_proveedor_proponer
  BEFORE INSERT ON cuenta_de_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_proponer_cuenta();

CREATE OR REPLACE FUNCTION fn_ctb_resolver_cuenta() RETURNS trigger AS $$
DECLARE v_cuenta cuenta_de_proveedor%ROWTYPE;
BEGIN
  SELECT * INTO v_cuenta FROM cuenta_de_proveedor WHERE id = NEW.cuenta_de_proveedor_id;
  PERFORM erp.fn_ctb_candado_de_cuentas(v_cuenta.tercero_comercial_id);
  IF NEW.resultado = 'CONFIRMADA' AND NEW.resuelta_por = v_cuenta.propuesta_por THEN
    RAISE EXCEPTION 'R-CTB-60/MISMA_PERSONA: quien propuso la cuenta no la confirma';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_resolucion_de_cuenta_segregacion
  BEFORE INSERT ON resolucion_de_cuenta_de_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_resolver_cuenta();

-- El candado hace que un pago y una confirmación a la vez se vean.
CREATE OR REPLACE FUNCTION fn_ctb_pago_sin_espera() RETURNS trigger AS $$
DECLARE v_hasta TIMESTAMPTZ;
BEGIN
  PERFORM erp.fn_ctb_candado_de_cuentas(
    (SELECT tercero_comercial_id FROM factura_proveedor WHERE id = NEW.factura_proveedor_id));
  IF erp.fn_ctb_intervino_en_la_cuenta(NEW.factura_proveedor_id, NEW.autorizado_por) THEN
    RAISE EXCEPTION 'R-CTB-60: % intervino en la cuenta del proveedor; no autoriza el pago de la factura %',
      NEW.autorizado_por, NEW.factura_proveedor_id;
  END IF;
  v_hasta := erp.fn_ctb_espera_de_la_cuenta(NEW.factura_proveedor_id, NEW.monto, NEW.reemplaza_a);
  IF v_hasta IS NOT NULL THEN
    RAISE EXCEPTION 'R-CTB-60: la cuenta del proveedor de la factura % cambió; no se le paga hasta %',
      NEW.factura_proveedor_id, v_hasta;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_pago_proveedor_sin_espera
  BEFORE INSERT ON pago_a_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_pago_sin_espera();

-- A qué cuenta salió la transferencia lo pone la base, no quien escribe el pago. El pago que vuelve a cargar otro
-- (R-CTB-57) es la misma plata: hereda la de aquel, aunque el proveedor haya cambiado de cuenta después.
CREATE OR REPLACE FUNCTION fn_ctb_pago_cuenta_usada() RETURNS trigger AS $$
DECLARE v_tercero UUID;
BEGIN
  SELECT tercero_comercial_id INTO v_tercero FROM factura_proveedor WHERE id = NEW.factura_proveedor_id;
  PERFORM erp.fn_ctb_candado_de_cuentas(v_tercero);
  NEW.cuenta_de_proveedor_id := CASE
    WHEN NEW.forma_pago <> 'TRANSFERENCIA' THEN NULL
    WHEN NEW.reemplaza_a IS NOT NULL THEN
      (SELECT a.cuenta_de_proveedor_id FROM erp.pago_a_proveedor a WHERE a.id = NEW.reemplaza_a)
    ELSE erp.fn_ctb_cuenta_vigente(v_tercero) END;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_pago_proveedor_cuenta_usada
  BEFORE INSERT ON pago_a_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_pago_cuenta_usada();

-- R-CTB-55 · desde el tope, otra persona más
CREATE OR REPLACE FUNCTION fn_ctb_exige_segunda() RETURNS trigger AS $$
BEGIN
  -- Partir la compra no la evita: tambien la pide la que, junto con las del mismo proveedor en siete dias, llega al tope.
  SELECT coalesce(f.monto >= erp.fn_ctb_tope_vigente(f.moneda, (now() AT TIME ZONE 'America/La_Paz')::date), FALSE)
         OR erp.fn_ctb_compra_partida(f.id) IS NOT NULL
    INTO NEW.exige_segunda FROM factura_proveedor f WHERE f.id = NEW.factura_proveedor_id;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_aprobacion_factura_exige_segunda
  BEFORE INSERT ON aprobacion_factura_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_exige_segunda();

CREATE OR REPLACE FUNCTION erp.fn_ctb_espera_segunda(p_factura UUID) RETURNS BOOLEAN AS $$
  SELECT EXISTS (SELECT 1 FROM erp.aprobacion_factura_proveedor a
                  WHERE a.factura_proveedor_id = p_factura AND a.exige_segunda
                    AND NOT EXISTS (SELECT 1 FROM erp.segunda_aprobacion_factura s
                                     WHERE s.factura_proveedor_id = p_factura))
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION fn_ctb_segunda_aprobacion() RETURNS trigger AS $$
DECLARE v_factura factura_proveedor%ROWTYPE;
BEGIN
  SELECT * INTO v_factura FROM factura_proveedor WHERE id = NEW.factura_proveedor_id;
  PERFORM fn_ctb_candado_del_documento('FACTURA', NEW.factura_proveedor_id);
  IF NOT erp.fn_ctb_espera_segunda(NEW.factura_proveedor_id) THEN
    RAISE EXCEPTION 'R-CTB-55: la factura % no espera una segunda aprobación', NEW.factura_proveedor_id;
  END IF;
  IF EXISTS (SELECT 1 FROM (VALUES (erp.fn_ctb_autor('FACTURA', v_factura.id)),
                                   (erp.fn_ctb_autor('PROVEEDOR', v_factura.tercero_comercial_id)),
                                   (CASE WHEN v_factura.orden_compra_id IS NOT NULL
                                         THEN erp.fn_ctb_autor('ORDEN', v_factura.orden_compra_id)
                                         ELSE '00000000-0000-0000-0000-000000000000'::uuid END),
                                   ((SELECT aprobada_por FROM aprobacion_factura_proveedor
                                      WHERE factura_proveedor_id = v_factura.id))) q(persona)
              WHERE q.persona IS NULL OR q.persona = NEW.aprobada_por) THEN
    RAISE EXCEPTION 'R-CTB-55: % ya intervino en la factura %, o no consta quién lo hizo; no da la segunda aprobación',
      NEW.aprobada_por, v_factura.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_segunda_aprobacion_segregacion
  BEFORE INSERT ON segunda_aprobacion_factura
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_segunda_aprobacion();

CREATE TRIGGER tg_segunda_aprobacion_sin_anulacion
  BEFORE INSERT ON segunda_aprobacion_factura
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_sin_anulacion();

CREATE OR REPLACE FUNCTION fn_ctb_pago_con_firmas() RETURNS trigger AS $$
BEGIN
  IF erp.fn_ctb_espera_segunda(NEW.factura_proveedor_id) THEN
    RAISE EXCEPTION 'R-CTB-55: la factura % espera una segunda aprobación; no se paga', NEW.factura_proveedor_id;
  END IF;
  IF EXISTS (SELECT 1 FROM segunda_aprobacion_factura
              WHERE factura_proveedor_id = NEW.factura_proveedor_id AND aprobada_por = NEW.autorizado_por) THEN
    RAISE EXCEPTION 'R-CTB-55: % dio la segunda aprobación de la factura %; no la paga',
      NEW.autorizado_por, NEW.factura_proveedor_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_pago_proveedor_con_firmas
  BEFORE INSERT ON pago_a_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_pago_con_firmas();

-- El dia de carga lo pone la base, no quien escribe. Las facturas de antes no lo tienen y cuentan solo por emision.
CREATE OR REPLACE FUNCTION fn_ctb_factura_cargada() RETURNS trigger AS $$
BEGIN
  NEW.cargada_en := now();
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_factura_proveedor_cargada
  BEFORE INSERT ON factura_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_factura_cargada();

-- Partir una compra: lo que ese proveedor factura en siete días corridos que incluyen a esta, si junto llega al tope y sola
-- no. Avisa a quien aprueba y, al aprobarse, exige la segunda firma (R-CTB-55).
CREATE OR REPLACE FUNCTION erp.fn_ctb_compra_partida(p_factura UUID) RETURNS NUMERIC AS $$
  SELECT max(x.suma) FROM erp.factura_proveedor f
   CROSS JOIN LATERAL generate_series(0, 6) d
   CROSS JOIN LATERAL generate_series(0, 6) c
   CROSS JOIN LATERAL (
     SELECT sum(o.monto) AS suma FROM erp.factura_proveedor o
      WHERE o.tercero_comercial_id = f.tercero_comercial_id AND o.moneda = f.moneda
        -- Por la fecha de emision, que la escribe quien carga, o por el dia en que se cargo, que la pone la base.
        AND (o.id = f.id
             OR o.fecha_emision BETWEEN f.fecha_emision - d AND f.fecha_emision - d + 6
             OR (o.cargada_en AT TIME ZONE 'America/La_Paz')::date
                BETWEEN (f.cargada_en AT TIME ZONE 'America/La_Paz')::date - c
                    AND (f.cargada_en AT TIME ZONE 'America/La_Paz')::date - c + 6)
        AND o.estado <> 'ANULADA' AND NOT erp.fn_ctb_anulado('FACTURA', o.id)
        -- Las que solas llegan al tope ya llevan su segunda firma: no arrastran a las chicas de esa semana.
        AND o.monto < erp.fn_ctb_tope_vigente(o.moneda, (now() AT TIME ZONE 'America/La_Paz')::date)) x
   WHERE f.id = p_factura
     AND f.monto < erp.fn_ctb_tope_vigente(f.moneda, (now() AT TIME ZONE 'America/La_Paz')::date)
     AND x.suma >= erp.fn_ctb_tope_vigente(f.moneda, (now() AT TIME ZONE 'America/La_Paz')::date)
$$ LANGUAGE sql STABLE;

-- R-CTB-62 · el extracto de la empresa entra una vez
CREATE UNIQUE INDEX IF NOT EXISTS uq_extracto_de_empresa_huella ON extracto_de_empresa (huella);
CREATE UNIQUE INDEX IF NOT EXISTS uq_linea_de_extracto_orden ON linea_de_extracto_de_empresa (extracto_de_empresa_id, orden);

-- R-CTB-63 · dos personas en la rendición de gastos
CREATE OR REPLACE FUNCTION fn_ctb_rendicion_entre_dos() RETURNS trigger AS $$
DECLARE v_rindio UUID;
BEGIN
  -- Se toma la rendición: resolver y agregar un gasto a la vez se ven uno al otro.
  SELECT rendida_por INTO v_rindio FROM erp.rendicion_de_gastos WHERE id = NEW.rendicion_de_gastos_id FOR NO KEY UPDATE;
  IF TG_TABLE_NAME = 'resolucion_de_rendicion' THEN
    IF NEW.resuelta_por = v_rindio THEN
      RAISE EXCEPTION 'R-CTB-63: % rindió esos gastos; no puede además resolverlos', NEW.resuelta_por;
    END IF;
  ELSIF EXISTS (SELECT 1 FROM erp.resolucion_de_rendicion r WHERE r.rendicion_de_gastos_id = NEW.rendicion_de_gastos_id) THEN
    RAISE EXCEPTION 'R-CTB-63: la rendición % ya está resuelta; no admite gastos', NEW.rendicion_de_gastos_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

-- El unico de una resolucion por rendicion lo crea el modelo con otro nombre; este quedaba repetido en una base ya actualizada.
DROP INDEX IF EXISTS erp.uq_resolucion_de_rendicion;
DROP TRIGGER IF EXISTS tg_rendicion_entre_dos ON resolucion_de_rendicion;
CREATE TRIGGER tg_rendicion_entre_dos BEFORE INSERT ON resolucion_de_rendicion
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_rendicion_entre_dos();
DROP TRIGGER IF EXISTS tg_rendicion_cerrada ON gasto_de_rendicion;
CREATE TRIGGER tg_rendicion_cerrada BEFORE INSERT ON gasto_de_rendicion
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_rendicion_entre_dos();

-- R-CTB-65 · un comprobante se rinde una sola vez (salvo que su rendición se haya rechazado)
CREATE INDEX IF NOT EXISTS ix_gasto_de_rendicion_comprobante
  ON gasto_de_rendicion (fecha, (lower(btrim(numero_comprobante))));

CREATE OR REPLACE FUNCTION fn_ctb_comprobante_una_vez() RETURNS trigger AS $$
BEGIN
  -- Dos cargas a la vez del mismo comprobante hacen fila acá. Las filas sin emisor (anteriores) chocan por número y fecha.
  PERFORM pg_advisory_xact_lock(hashtextextended(
    'ctb-comprobante:' || lower(btrim(NEW.numero_comprobante)) || ':' || NEW.fecha::text, 0));
  IF EXISTS (SELECT 1 FROM erp.gasto_de_rendicion g
              WHERE g.fecha = NEW.fecha AND lower(btrim(g.numero_comprobante)) = lower(btrim(NEW.numero_comprobante))
                AND (g.emisor IS NULL OR NEW.emisor IS NULL OR lower(btrim(g.emisor)) = lower(btrim(NEW.emisor)))
                AND NOT EXISTS (SELECT 1 FROM erp.resolucion_de_rendicion r
                                 WHERE r.rendicion_de_gastos_id = g.rendicion_de_gastos_id AND r.resultado = 'RECHAZADA')) THEN
    RAISE EXCEPTION 'R-CTB-65: ese comprobante ya está en otra rendición';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_comprobante_una_vez ON gasto_de_rendicion;
CREATE TRIGGER tg_comprobante_una_vez BEFORE INSERT ON gasto_de_rendicion
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_comprobante_una_vez();

-- R-CTB-64 · contratos con proveedores
CREATE UNIQUE INDEX IF NOT EXISTS uq_contrato_con_proveedor_numero ON contrato_con_proveedor (tercero_comercial_id, numero);
CREATE UNIQUE INDEX IF NOT EXISTS uq_contrato_reemplazado ON contrato_con_proveedor (reemplaza_a) WHERE reemplaza_a IS NOT NULL;
ALTER TABLE contrato_con_proveedor DROP CONSTRAINT IF EXISTS ck_contrato_con_proveedor_vigencia;
ALTER TABLE contrato_con_proveedor ADD CONSTRAINT ck_contrato_con_proveedor_vigencia CHECK (
      fecha_fin >= fecha_inicio AND (monto IS NULL) = (moneda IS NULL) AND (monto IS NULL OR monto > 0));

CREATE OR REPLACE FUNCTION fn_ctb_contrato_reemplaza() RETURNS trigger AS $$
BEGIN
  IF NEW.reemplaza_a IS NOT NULL AND NOT EXISTS (SELECT 1 FROM erp.contrato_con_proveedor c
       WHERE c.id = NEW.reemplaza_a AND c.tercero_comercial_id = NEW.tercero_comercial_id) THEN
    RAISE EXCEPTION 'R-CTB-64: un contrato solo reemplaza a otro del mismo proveedor';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_contrato_reemplaza ON contrato_con_proveedor;
CREATE TRIGGER tg_contrato_reemplaza BEFORE INSERT ON contrato_con_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_ctb_contrato_reemplaza();
```

---

### Lo que miran las alarmas (E6)

`rol_alarmas` no puede leer el contenido de los eventos: ahí hay importes de personas. Estas funciones le contestan
solo **cuántos** y **desde cuándo**. Corren con los privilegios del dueño y nadie más las ejecuta. Llevan `row_security = off`:
si el dueño no pudiera ver todas las filas, fallan en vez de contestar un cero falso.

```sql
-- ALR-11 · plata que un servicio ya movio o cobro y nucleo-financiero todavia no aplico o no asento. La marca de consumo es la
-- prueba: se escribe en la misma transaccion que el asiento (ConsumoDeAsientos y sus hermanos). Se mira cada par evento y
-- consumidor: la devolucion del fondo tiene dos (el asiento y la billetera de cada persona) y puede fallar uno solo. Un evento sin
-- partidas (devengo exonerado) no pide nada, y del consumo de socios cuentan solo las transacciones donde interviene un socio. Los
-- pares los compara con los oyentes de nucleo AlarmasDeDineroContratoTest.
CREATE OR REPLACE FUNCTION fn_ops_pedidos_de_dinero_sin_aplicar(p_minutos INTEGER)
RETURNS TABLE (tipo TEXT, consumidor TEXT, cuantos BIGINT, desde TIMESTAMPTZ) AS $$
  WITH pedidos AS (
    SELECT e.id, e.tipo, e.ocurrido_en, e.estado, 'nucleo-financiero.asientos-de-eventos' AS consumidor
      FROM entregas.evento_dominio e WHERE e.tipo = 'entregas.desembolso_acreditado' AND jsonb_array_length(COALESCE(e.payload #> '{asiento,partidas}', '[]'::jsonb)) > 0
    UNION ALL
    -- El contra-asiento de una entrega que el banco devolvio.
    SELECT e.id, e.tipo, e.ocurrido_en, e.estado, 'nucleo-financiero.asientos-de-eventos'
      FROM entregas.evento_dominio e WHERE e.tipo = 'entregas.entrega_reversada' AND jsonb_array_length(COALESCE(e.payload #> '{asiento,partidas}', '[]'::jsonb)) > 0
    UNION ALL
    SELECT e.id, e.tipo, e.ocurrido_en, e.estado, 'nucleo-financiero.asientos-de-eventos'
      FROM tarifas.evento_dominio e WHERE e.tipo = 'tarifas.comision_devengada' AND jsonb_array_length(COALESCE(e.payload #> '{asiento,partidas}', '[]'::jsonb)) > 0
    UNION ALL
    SELECT e.id, e.tipo, e.ocurrido_en, e.estado, 'nucleo-financiero.asientos-de-eventos'
      FROM garantia.evento_dominio e
     WHERE e.tipo IN ('garantia.fondo_devuelto', 'garantia.cobertura_aplicada', 'garantia.deuda_abonada',
                      'garantia.recargo_aplicado', 'garantia.recargo_anulado', 'garantia.fondo_cerrado',
                      'garantia.cobertura_reintegrada', 'garantia.partida_devuelta')
       AND jsonb_array_length(COALESCE(e.payload #> '{asiento,partidas}', '[]'::jsonb)) > 0
    UNION ALL
    SELECT e.id, e.tipo, e.ocurrido_en, e.estado, 'nucleo-financiero.comision-devuelta'
      FROM tarifas.evento_dominio e WHERE e.tipo = 'tarifas.comision_devuelta'
    UNION ALL
    SELECT e.id, e.tipo, e.ocurrido_en, e.estado, 'nucleo-financiero.aportes-cobrados'
      FROM aportes.evento_dominio e WHERE e.tipo = 'aportes.aporte_cobrado'
    UNION ALL
    -- CU-173: el asiento de lo que entro y no se pudo aplicar a una cuota, y el que lo deshace.
    SELECT e.id, e.tipo, e.ocurrido_en, e.estado, 'nucleo-financiero.asientos-de-eventos'
      FROM aportes.evento_dominio e WHERE e.tipo IN ('aportes.pago_por_aplicar_registrado', 'aportes.pago_por_aplicar_reversada')
       AND jsonb_array_length(COALESCE(e.payload #> '{asiento,partidas}', '[]'::jsonb)) > 0
    UNION ALL
    SELECT e.id, e.tipo, e.ocurrido_en, e.estado, 'nucleo-financiero.reembolsos-ejecutados'
      FROM aportes.evento_dominio e WHERE e.tipo = 'aportes.reembolso_ejecutado'
    UNION ALL
    SELECT e.id, e.tipo, e.ocurrido_en, e.estado, 'nucleo-financiero.fondo-devuelto-billeteras'
      FROM garantia.evento_dominio e WHERE e.tipo = 'garantia.fondo_devuelto'
    UNION ALL
    -- CU-215: al terminar un grupo, lo que le toca a cada uno. Sin aplicar, nadie cobra lo que quedo.
    SELECT e.id, e.tipo, e.ocurrido_en, e.estado, 'nucleo-financiero.reparto-del-cierre'
      FROM grupos.evento_dominio e WHERE e.tipo = 'grupos.reparto_del_cierre'
    UNION ALL
    SELECT e.id, e.tipo, e.ocurrido_en, e.estado, 'nucleo-financiero.mayor-de-socios'
      FROM nucleo_financiero.evento_dominio e
     WHERE e.tipo IN ('nucleo_financiero.pago_a_aliado_asentado', 'nucleo_financiero.retiro_pagado',
                      'nucleo_financiero.transaccion_reversada')
       AND EXISTS (SELECT 1 FROM nucleo_financiero.movimiento_billetera m
                     JOIN nucleo_financiero.cuenta_billetera b ON b.id = m.cuenta_billetera_id
                    WHERE b.tipo = 'SOCIO_COMERCIAL'
                      AND m.transaccion_id = COALESCE(e.payload ->> 'transaccionOriginalId', e.payload ->> 'transaccionId')::uuid)
  )
  SELECT p.tipo::text, p.consumidor, count(*), min(p.ocurrido_en)
    FROM pedidos p
   WHERE p.ocurrido_en < now() - make_interval(mins => p_minutos)
     AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.evento_consumido c
                      WHERE c.id_evento = p.id AND c.consumidor = p.consumidor)
   GROUP BY p.tipo, p.consumidor
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-13 · devoluciones que un fondo de garantia no pudo descontar (R-GAR-20) y siguen sin resolver.
CREATE OR REPLACE FUNCTION fn_ops_devoluciones_sin_resolver(p_horas INTEGER)
RETURNS TABLE (cuantos BIGINT, desde TIMESTAMPTZ) AS $$
  SELECT count(*), min(d.detectado_en)
    FROM garantia.devolucion_sin_saldo d
   WHERE d.detectado_en < now() - make_interval(hours => p_horas)
     AND NOT EXISTS (SELECT 1 FROM garantia.movimiento_fondo m
                      WHERE m.fondo_id = d.fondo_id AND m.tipo = 'AJUSTE_CONTABLE'
                        AND m.referencia_tipo = d.camino AND m.referencia_id = d.transaccion_devolucion_id)
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-86 · fondos de grupo que necesitan a Tesoreria: no alcanzaron a cubrir, estan bajo el umbral o su cierre quedo frenado.
CREATE OR REPLACE FUNCTION fn_ops_fondos_de_grupo_con_problema()
RETURNS TABLE (motivo TEXT, cuantos BIGINT, desde TIMESTAMPTZ) AS $$
  SELECT 'SIN_SALDO_PARA_CUBRIR', count(*), min(c.solicitada_en)
    FROM garantia.cobertura_incumplimiento c
    JOIN garantia.fondo_garantia f ON f.id = c.fondo_id
   WHERE c.estado = 'RECHAZADA' AND c.motivo_rechazo = 'FONDO_SIN_SALDO' AND f.estado <> 'CERRADO'
  HAVING count(*) > 0
  UNION ALL
  SELECT 'BAJO_EL_UMBRAL', count(DISTINCT e.agregado_id), min(e.ocurrido_en)
    FROM garantia.evento_dominio e
   WHERE e.tipo = 'garantia.fondo_en_alerta' AND e.ocurrido_en > now() - interval '25 hours'
  HAVING count(*) > 0
  UNION ALL
  SELECT 'CIERRE_FRENADO', count(*), min(e.ocurrido_en)
    FROM garantia.evento_dominio e
    JOIN garantia.fondo_garantia f ON f.grupo_id = e.agregado_id AND f.estado <> 'CERRADO'
   WHERE e.tipo = 'garantia.cierre_frenado'
  HAVING count(*) > 0
  UNION ALL
  SELECT 'PARTIDA_A_ACLARAR', count(*), min(m.fecha)
    FROM garantia.movimiento_fondo m
   WHERE m.referencia_tipo IN ('PARTIDA_EN_FONDO', 'PARTIDA_EN_POZO')
     AND NOT EXISTS (SELECT 1 FROM garantia.movimiento_fondo a
                      WHERE a.fondo_id = m.fondo_id
                        AND a.clave_idempotencia IN ('ANULA_ACLARAR|' || m.referencia_id, 'RESOLVER|' || m.referencia_id))
  HAVING count(*) > 0
  UNION ALL
  -- El cobro se reverso despues de devolver su partida: esa plata salio dos veces y la mira Tesoreria.
  SELECT 'PARTIDA_DEVUELTA_REVERSADA', count(*), min(m.fecha)
    FROM garantia.movimiento_fondo m
   WHERE m.referencia_tipo = 'PARTIDA_DEVUELTA_REVERSADA'
  HAVING count(*) > 0
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-55 · plata que el banco cobro y no se pudo sumar: recargas (CU-174) y cuotas (CU-173) que esperan a Tesoreria.
CREATE OR REPLACE FUNCTION fn_ops_plata_sin_acreditar(p_minutos INTEGER)
RETURNS TABLE (origen TEXT, cuantos BIGINT, desde TIMESTAMPTZ) AS $$
  SELECT 'RECARGA', count(*), min(r.recibida_en)
    FROM nucleo_financiero.recarga_sin_acreditar r
   WHERE r.estado = 'PENDIENTE' AND r.recibida_en < now() - make_interval(mins => p_minutos)
  HAVING count(*) > 0
  UNION ALL
  SELECT 'CUOTA', count(*), min(p.recibido_en)
    FROM aportes.pago_sin_aplicar p
   WHERE p.estado = 'PENDIENTE' AND p.recibido_en < now() - make_interval(mins => p_minutos)
  HAVING count(*) > 0
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-19 · reversos autorizados que no se pudieron hacer porque la plata ya se habia gastado (AP-CU14-03): quedan sin transaccion de
-- reverso. No hay todavia una operacion que los cierre: siguen contando hasta que exista (decision de negocio).
CREATE OR REPLACE FUNCTION fn_ops_restituciones_pendientes(p_horas INTEGER)
RETURNS TABLE (cuantos BIGINT, desde TIMESTAMPTZ) AS $$
  SELECT count(*), min(r.ejecutada_en)
    FROM nucleo_financiero.reverso_transaccion r
   WHERE r.estado = 'EJECUTADO' AND r.transaccion_reverso_id IS NULL
     AND r.ejecutada_en < now() - make_interval(hours => p_horas)
     AND nucleo_financiero.fn_bil_restitucion_pendiente(r.id) > 0
     -- Un acuerdo que va al dia no pide nada; apenas se atrasa, vuelve. Un cierre pedido y sin autorizar sigue contando (CU-245).
     AND NOT nucleo_financiero.fn_bil_acuerdo_al_dia(r.id, (now() AT TIME ZONE 'America/La_Paz')::date)
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- Cargos bajo su minimo despues de aplicada D-1 (alarma ALR-79).
CREATE OR REPLACE FUNCTION fn_ops_cargos_bajo_minimo()
RETURNS TABLE (cuantos INTEGER, desde TIMESTAMPTZ) AS $$
  SELECT count(*)::int, min(d.aplicada_en)
    FROM identidad.decision_de_acceso d
    CROSS JOIN (VALUES (ARRAY['RESPONSABLE_SEGURIDAD'], 2), (ARRAY['TESORERIA'], 1),
                       (ARRAY['SUPER_ADMIN', 'ADMIN_PLATAFORMA', 'INTERNAL_IDENTITY_ADMIN'], 2)) AS m(cargos, minimo)
   WHERE d.codigo = 'D-1'
     AND (SELECT count(DISTINCT a.usuario_id)
            FROM identidad.asignacion_rol a
            JOIN identidad.rol r ON r.id = a.rol_id
            JOIN identidad.usuario u ON u.id = a.usuario_id
           WHERE r.codigo = ANY (m.cargos) AND a.revocada_en IS NULL
             AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now()) AND u.estado = 'ACTIVO') < m.minimo
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;
REVOKE ALL ON FUNCTION fn_ops_cargos_bajo_minimo() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_cargos_bajo_minimo() TO rol_alarmas;

-- ALR-06 · personal con cargo de administracion o seguridad que nunca confirmo su correo, por cargo. Solo cuenta: no dice quien.
CREATE OR REPLACE FUNCTION fn_ops_administradores_sin_correo()
RETURNS TABLE (rol TEXT, cuantos BIGINT) AS $$
  SELECT CASE WHEN grouping(r.codigo) = 1 THEN 'TODOS' ELSE r.codigo::text END, count(DISTINCT u.id)
    FROM identidad.usuario u
    JOIN identidad.asignacion_rol a ON a.usuario_id = u.id
    JOIN identidad.rol r ON r.id = a.rol_id
   WHERE u.estado = 'ACTIVO' AND u.correo_verificado_en IS NULL AND a.revocada_en IS NULL
     AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now())
     AND r.codigo IN ('SUPER_ADMIN', 'ADMIN_PLATAFORMA', 'SYSTEMS_ADMIN', 'RESPONSABLE_SEGURIDAD')
   GROUP BY GROUPING SETS ((r.codigo), ())
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-07 · lo que al control de operaciones de Cumplimiento le falta, por motivo (R-UIF-20 y R-UIF-21). Solo conteos: ni quien
-- ni que operacion. `anteriores` es un dato: lo de antes de que rigieran los umbrales no dispara la alarma.
CREATE OR REPLACE FUNCTION fn_ops_control_de_operaciones(p_dias INTEGER, p_horas INTEGER, p_minutos INTEGER)
RETURNS TABLE (sin_registro BIGINT, sin_medir BIGINT, sin_recibir BIGINT, anteriores BIGINT, umbrales_desde DATE) AS $$
  WITH rige AS (SELECT min(vigente_desde) AS desde FROM catalogo.umbral_reporte_uif WHERE activo)
  SELECT (SELECT count(*) FROM cumplimiento.fn_uif_formularios_faltantes(current_date - p_dias, current_date)),
         (SELECT count(*) FROM cumplimiento.operacion_evaluada_uif
           WHERE estado IN ('PENDIENTE_TIPO_CAMBIO', 'PENDIENTE_UMBRAL')
             AND registrada_en < now() - make_interval(hours => p_horas)
             AND fecha_operacion >= coalesce(rige.desde, '-infinity')),
         (SELECT count(*) FROM nucleo_financiero.transaccion_billetera t
           WHERE t.estado = 'APLICADA' AND t.registrada_en >= current_date - p_dias
             AND t.registrada_en < now() - make_interval(mins => p_minutos)
             AND NOT EXISTS (SELECT 1 FROM cumplimiento.operacion_evaluada_uif o WHERE o.transaccion_id = t.id)),
         (SELECT count(*) FROM cumplimiento.operacion_evaluada_uif
           WHERE estado IN ('PENDIENTE_TIPO_CAMBIO', 'PENDIENTE_UMBRAL') AND fecha_operacion < rige.desde),
         rige.desde
    FROM rige
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-85 · lo que solo espera una cotizacion reciente: avisa aparte y ALR-07 lo descuenta. Mismo recorte que `sin_medir` de ALR-07;
-- pasados `p_dias` desde el dia de la operacion deja de contar aca y vuelve a ser de ALR-07.
CREATE OR REPLACE FUNCTION fn_ops_sin_cotizacion(p_horas INTEGER, p_dias INTEGER)
RETURNS TABLE (cuantas BIGINT, desde DATE) AS $$
  SELECT count(*), min(o.fecha_operacion) FROM cumplimiento.operacion_evaluada_uif o
   WHERE o.estado = 'PENDIENTE_TIPO_CAMBIO'
     AND o.registrada_en < now() - make_interval(hours => p_horas)
     AND o.fecha_operacion >= coalesce((SELECT min(vigente_desde) FROM catalogo.umbral_reporte_uif WHERE activo), '-infinity')
     AND o.fecha_operacion >= (now() AT TIME ZONE 'America/La_Paz')::date - p_dias
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-41 · personas con la identidad aprobada y la cuenta todavia en revision. Solo cuantas y desde cuando: no dice quienes.
CREATE OR REPLACE FUNCTION fn_ops_aprobadas_sin_activar(p_minutos INTEGER)
RETURNS TABLE (cuantas BIGINT, desde TIMESTAMPTZ) AS $$
  SELECT count(DISTINCT u.id), min(v.resuelta_en)
    FROM identidad.usuario u
    JOIN kyc.verificacion_kyc v ON v.usuario_id = u.id
   WHERE u.estado IN ('INCOMPLETO_KYC', 'PENDIENTE_VERIFICACION')
     AND v.estado = 'APROBADA' AND v.resuelta_en < now() - make_interval(mins => p_minutos)
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-60 · cambios de quien atiende un negocio que publicidad todavia no aviso al chat. Solo cuantos: ni de quien ni de que negocio.
CREATE OR REPLACE FUNCTION fn_ops_accesos_de_negocio_sin_avisar()
RETURNS TABLE (cuantos BIGINT) AS $$
  SELECT count(*) FROM publicidad.representante_socio_comercial r
   WHERE r.rol IS NOT NULL AND (r.version_difundida IS NULL OR r.version_difundida < coalesce(r.version, 0))
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-61 · cuotas que nucleo-financiero debito y aportes no puede dar por pagadas: el pago figura rechazado, o no existe. Sale de
-- lo guardado y no de un contador, que se pierde si aportes se cae. Deja de contar cuando el debito se revierte y la plata vuelve.
CREATE OR REPLACE FUNCTION fn_ops_debitos_sin_cuota()
RETURNS TABLE (motivo TEXT, cuantos BIGINT, desde TIMESTAMPTZ) AS $$
  WITH debitos AS (
    SELECT e.ocurrido_en, (e.payload ->> 'pagoId')::uuid AS pago_id, (e.payload ->> 'transaccionId')::uuid AS transaccion_id
      FROM nucleo_financiero.evento_dominio e WHERE e.tipo = 'nucleo_financiero.aporte_aplicado'
  ), sin_cuota AS (
    SELECT d.*, CASE WHEN EXISTS (SELECT 1 FROM aportes.pago p WHERE p.id = d.pago_id) THEN 'RECHAZADO' ELSE 'SIN_PAGO' END AS motivo
      FROM debitos d
     WHERE NOT EXISTS (SELECT 1 FROM aportes.pago p WHERE p.id = d.pago_id)
        OR EXISTS (SELECT 1 FROM aportes.historial_estado_pago h WHERE h.pago_id = d.pago_id AND h.estado_nuevo = 'RECHAZADO')
  )
  SELECT s.motivo, count(*), min(s.ocurrido_en)
    FROM sin_cuota s
   WHERE NOT EXISTS (SELECT 1 FROM nucleo_financiero.reverso_transaccion r
                      WHERE r.transaccion_original_id = s.transaccion_id AND r.estado = 'EJECUTADO'
                        AND r.transaccion_reverso_id IS NOT NULL)
   GROUP BY s.motivo
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-62 · el pago automatico, segun las constancias. Cada corrida deja una fila al empezar y otra al cerrar, que apunta a la primera;
-- la del dia es a las 00:30 de La Paz y se le da hasta la 01:00. SIN_CORRIDA: hoy no empezo ninguna, y cuenta a quienes ya lo tenian
-- encendido a esa hora. SIN_TERMINAR: la ultima se corto, o empezo hace mas de una hora y no cerro. SIN_PEDIR: cuotas que la ultima
-- no pudo pedir. Una cortada no cuenta si otra termino despues de que esa empezo: miro las mismas cuotas. Sin nadie encendido no
-- cuenta nada, y con la funcion apagada aportes no deja a nadie encendido.
CREATE OR REPLACE FUNCTION fn_ops_pago_automatico(p_ahora TIMESTAMPTZ)
RETURNS TABLE (motivo TEXT, cuantas BIGINT, ultima_corrida TIMESTAMPTZ) AS $$
  WITH reloj AS (
    SELECT (p_ahora AT TIME ZONE 'America/La_Paz')::date AS hoy,
           (p_ahora AT TIME ZONE 'America/La_Paz')::time >= TIME '01:00' AS ya_debia_correr
  ), encendidas AS (
    SELECT p.actualizado_en FROM aportes.preferencia_pago_automatico p WHERE p.activo AND p.encendido_por IS NOT NULL
  ), filas AS (
    SELECT c.* FROM aportes.corrida_pago_automatico c, reloj r
     WHERE c.corrida_en <= p_ahora AND c.dia >= CASE WHEN r.ya_debia_correr THEN r.hoy ELSE r.hoy - 1 END
  ), corridas AS (
    SELECT i.corrida_en AS empezo, coalesce(f.corrida_en, i.corrida_en) AS cerro, coalesce(f.terminada, false) AS terminada,
           coalesce(f.sin_datos + f.fallidas, 0) AS sin_pedir
      FROM filas i LEFT JOIN filas f ON f.inicio_id = i.id
     WHERE i.inicio_id IS NULL AND (f.id IS NOT NULL OR i.corrida_en < p_ahora - interval '1 hour')
  ), ultima AS (
    SELECT c.* FROM corridas c
     WHERE EXISTS (SELECT 1 FROM encendidas)
       AND (c.terminada OR NOT EXISTS (SELECT 1 FROM corridas o WHERE o.terminada AND o.cerro > c.empezo))
     ORDER BY c.cerro DESC, c.empezo DESC LIMIT 1
  )
  SELECT 'SIN_CORRIDA', count(*), (SELECT max(c.corrida_en) FROM aportes.corrida_pago_automatico c)
    FROM encendidas e, reloj r
   WHERE r.ya_debia_correr AND e.actualizado_en < (r.hoy + TIME '00:30') AT TIME ZONE 'America/La_Paz'
     AND NOT EXISTS (SELECT 1 FROM filas)
  HAVING count(*) > 0
  UNION ALL
  SELECT 'SIN_TERMINAR', 1, u.cerro FROM ultima u WHERE NOT u.terminada
  UNION ALL
  SELECT 'SIN_PEDIR', u.sin_pedir, u.cerro FROM ultima u WHERE u.sin_pedir > 0
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-68 · accesos de un negocio negados porque un cambio no se pudo aplicar en el chat. Solo cuantos: ni de quien ni de que negocio.
CREATE OR REPLACE FUNCTION fn_ops_accesos_sin_verificar()
RETURNS TABLE (cuantos BIGINT) AS $$
  -- Una marca ya superada (la aplico una replica que no la conoce) no cuenta.
  SELECT count(*) FROM conversaciones.miembro_socio_chat WHERE version_sin_aplicar >= version_origen
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-71 · grupos que cerraron su ciclo hace mas de p_dias y siguen sin saber si fueron «Grupo perfecto». `sin_revisar`: los que hace mas
-- de tres horas que nadie mira (la revision corre cada hora). No dice de que grupo.
CREATE OR REPLACE FUNCTION fn_ops_logros_pendientes(p_dias INTEGER)
RETURNS TABLE (cuantos BIGINT, desde TIMESTAMPTZ, sin_revisar BIGINT) AS $$
  SELECT count(*), min(l.pendiente_desde),
         count(*) FILTER (WHERE coalesce(l.revisado_en, l.pendiente_desde) < now() - interval '3 hours')
    FROM transparencia.logro_pendiente l
   WHERE l.estado = 'PENDIENTE' AND l.pendiente_desde < now() - make_interval(days => p_dias)
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-72 · grupos con un pago devuelto por el banco a alguien que se retiro y del que no se sabe si ya habia cobrado: nadie lo puede
-- pagar ni repartir hasta que una persona lo diga. Cuantos y desde cuando se devolvio el mas viejo: ni que grupo ni quien. Es la misma
-- regla que RepartoDelGrupoRepositorio.NO_SE_SABE_DE_QUIEN: las compara CU65AlarmaDeTurnoSinDuenoTest.
CREATE OR REPLACE FUNCTION fn_ops_devueltas_sin_saber_de_quien()
RETURNS TABLE (cuantos BIGINT, desde TIMESTAMPTZ) AS $$
  SELECT count(DISTINCT t.grupo_id), min(t.devuelto_en)
    FROM grupos.turno t
   WHERE t.estado <> 'COBRADO' AND t.devuelto_en IS NOT NULL
     AND EXISTS (SELECT 1 FROM grupos.solicitud_retiro s WHERE s.participante_id = t.cobrado_por AND s.ya_habia_cobrado IS NULL)
     AND NOT EXISTS (SELECT 1 FROM grupos.solicitud_retiro s WHERE s.participante_id = t.cobrado_por AND s.ya_habia_cobrado)
     AND NOT EXISTS (SELECT 1 FROM grupos.cupo c JOIN grupos.participante p ON p.id = c.participante_id
                      WHERE c.id = t.cupo_id AND p.estado IN ('ACEPTADO_PENDIENTE_FIRMA', 'ACTIVO', 'EN_MORA', 'SUSPENDIDO'))
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-77 · reclamos sin contestar cuyo limite vigente ya paso o llega dentro de `p_horas`, esperen o no que alguien autorice su
-- devolucion (CU-52, R-CON-10). Cuantos y el limite mas cercano: ni que reclamo ni de quien. Cuenta lo mismo que
-- TareasAbiertasRepositorio.cuentas mas los ya vencidos: los compara CU52AtenderTareasTest.
CREATE OR REPLACE FUNCTION fn_ops_reclamos_por_vencer(p_horas INTEGER)
RETURNS TABLE (cuantos BIGINT, desde TIMESTAMPTZ) AS $$
  SELECT count(*), min(coalesce(r.plazo_prorrogado_hasta, r.plazo_respuesta))
    FROM cumplimiento.reclamo_cliente r
   WHERE r.estado IN ('INGRESADO', 'EN_ANALISIS')
     AND coalesce(r.plazo_prorrogado_hasta, r.plazo_respuesta) < now() + make_interval(hours => p_horas)
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-05 · correos que salieron en las ultimas 24 horas, por aviso. Solo cuenta: ni a quien ni que decian. Va por funcion porque
-- `notificacion` tiene politica de fila, y leida directo le llegaria vacia al rol, sin error.
CREATE OR REPLACE FUNCTION fn_ops_correos_del_dia()
RETURNS TABLE (aviso TEXT, correos BIGINT) AS $$
  SELECT coalesce(v.tipo::text, 'SIN_TIPO'), count(*)
    FROM notificaciones.envio_notificacion e
    LEFT JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
    LEFT JOIN notificaciones.evento_notificable v ON v.id = n.evento_id
   WHERE e.canal = 'CORREO' AND e.enviado_en > now() - interval '24 hours'
   GROUP BY 1
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-05 (sigue) · los correos que mando identidad en las ultimas 24 horas, por parte del cupo, y los de alta que pidio cada red,
-- sin decir cual. Solo cuenta: ni de quien son ni la huella de la red.
CREATE OR REPLACE FUNCTION fn_ops_correos_de_identidad()
RETURNS TABLE (parte TEXT, correos BIGINT) AS $$
  SELECT c.parte::text, count(*)
    FROM identidad.envio_de_correo c
   WHERE c.devuelto_en IS NULL AND c.reservado_en > now() - interval '24 hours'
   GROUP BY c.parte
  UNION ALL
  SELECT 'ALTA_DE_UNA_RED', count(*)
    FROM identidad.envio_de_correo c
   WHERE c.devuelto_en IS NULL AND c.reservado_en > now() - interval '24 hours' AND c.huella_de_red IS NOT NULL
     AND c.parte = 'ALTA'
   GROUP BY c.huella_de_red
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-16 · avisos de seguridad obligatorios (a los superusuarios) de las ultimas 24 horas que no salieron. ENVIADO quiere decir
-- que el proveedor lo acepto, no que llego. El resultado lo dice el ENVIO: la notificacion queda EN_COLA aunque su correo haya
-- salido, y aunque haya agotado los reintentos.
CREATE OR REPLACE FUNCTION fn_ops_avisos_de_seguridad_sin_salir(p_minutos INTEGER)
RETURNS TABLE (estado TEXT, cuantos BIGINT, desde TIMESTAMPTZ) AS $$
  SELECT a.estado, count(*), min(a.creada_en)
    FROM (
      SELECT CASE WHEN EXISTS (SELECT 1 FROM notificaciones.envio_notificacion v
                                WHERE v.notificacion_id = n.id AND v.estado IN ('FALLIDO', 'RECHAZADO', 'EXPIRADO'))
                  THEN 'FALLIDA' ELSE n.estado::text END AS estado,
             n.creada_en, n.programada_para
        FROM notificaciones.notificacion n
        JOIN notificaciones.evento_notificable e ON e.id = n.evento_id
       WHERE e.tipo = 'ACCESO_DE_OPERADOR_CAMBIADO'
         AND n.creada_en > now() - interval '24 hours'
         AND NOT EXISTS (SELECT 1 FROM notificaciones.envio_notificacion v
                          WHERE v.notificacion_id = n.id
                            AND v.estado IN ('ACEPTADO_POR_PROVEEDOR', 'ENVIADO', 'ENTREGADO', 'LEIDO'))
    ) a
   WHERE a.estado IN ('SUPRIMIDA', 'FALLIDA')
      OR (a.estado IN ('CREADA', 'PROGRAMADA', 'EN_COLA') AND a.programada_para < now() - make_interval(mins => p_minutos))
   GROUP BY a.estado
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-18 · compras del marketplace que quedaron a medio pedir: publicidad se cayo entre apartar la plata y anotarlo. No tienen
-- intentos, asi que la medida de compras trabadas (ALR-09) no las cuenta: aca se cuentan por antiguedad.
CREATE OR REPLACE FUNCTION fn_ops_compras_a_medio_pedir(p_minutos INTEGER)
RETURNS TABLE (cuantos BIGINT, desde TIMESTAMPTZ) AS $$
  SELECT count(*), min(c.creada_en)
    FROM publicidad.compra_a_aliado c
   WHERE c.estado = 'PENDIENTE_RETENCION' AND c.creada_en < now() - make_interval(mins => p_minutos)
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

REVOKE ALL ON FUNCTION fn_ops_pedidos_de_dinero_sin_aplicar(INTEGER) FROM PUBLIC;
REVOKE ALL ON FUNCTION fn_ops_plata_sin_acreditar(INTEGER) FROM PUBLIC;
REVOKE ALL ON FUNCTION fn_ops_devoluciones_sin_resolver(INTEGER) FROM PUBLIC;
REVOKE ALL ON FUNCTION fn_ops_fondos_de_grupo_con_problema() FROM PUBLIC;
REVOKE ALL ON FUNCTION fn_ops_administradores_sin_correo() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_administradores_sin_correo() TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_control_de_operaciones(INTEGER, INTEGER, INTEGER) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_control_de_operaciones(INTEGER, INTEGER, INTEGER) TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_sin_cotizacion(INTEGER, INTEGER) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_sin_cotizacion(INTEGER, INTEGER) TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_aprobadas_sin_activar(INTEGER) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_aprobadas_sin_activar(INTEGER) TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_accesos_de_negocio_sin_avisar() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_accesos_de_negocio_sin_avisar() TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_debitos_sin_cuota() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_debitos_sin_cuota() TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_pago_automatico(TIMESTAMPTZ) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_pago_automatico(TIMESTAMPTZ) TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_accesos_sin_verificar() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_accesos_sin_verificar() TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_logros_pendientes(INTEGER) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_logros_pendientes(INTEGER) TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_devueltas_sin_saber_de_quien() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_devueltas_sin_saber_de_quien() TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_reclamos_por_vencer(INTEGER) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_reclamos_por_vencer(INTEGER) TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_correos_del_dia() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_correos_del_dia() TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_correos_de_identidad() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_correos_de_identidad() TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_avisos_de_seguridad_sin_salir(INTEGER) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_avisos_de_seguridad_sin_salir(INTEGER) TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_compras_a_medio_pedir(INTEGER) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_compras_a_medio_pedir(INTEGER) TO rol_alarmas;
GRANT EXECUTE ON FUNCTION fn_ops_pedidos_de_dinero_sin_aplicar(INTEGER) TO rol_alarmas;
GRANT EXECUTE ON FUNCTION fn_ops_plata_sin_acreditar(INTEGER) TO rol_alarmas;
GRANT EXECUTE ON FUNCTION fn_ops_devoluciones_sin_resolver(INTEGER) TO rol_alarmas;
GRANT EXECUTE ON FUNCTION fn_ops_fondos_de_grupo_con_problema() TO rol_alarmas;
-- ALR-21, 22 y 23 · incidentes que abrio el sistema (R-AUD-17) y nadie resolvio todavia, por el hecho que los abrio.
CREATE OR REPLACE FUNCTION fn_ops_incidentes_detectados()
RETURNS TABLE (origen TEXT, cuantos BIGINT, desde TIMESTAMPTZ) AS $$
  SELECT i.origen_evento::text, count(*), min(i.detectado_en)
    FROM auditoria.incidente_operativo i
   WHERE i.origen_evento IS NOT NULL AND i.estado <> 'RESUELTO'
   GROUP BY i.origen_evento
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-25 · 1 si la ultima cotizacion del Banco Central es mas vieja que p_dias, o si nunca se cargo ninguna.
CREATE OR REPLACE FUNCTION fn_ops_cotizacion_vieja(p_dias INTEGER)
RETURNS TABLE (cuantos BIGINT, ultima DATE) AS $$
  SELECT (CASE WHEN max(t.fecha) >= (now() AT TIME ZONE 'America/La_Paz')::date - p_dias THEN 0 ELSE 1 END)::bigint, max(t.fecha)
    FROM catalogo.tipo_cambio t
   WHERE t.fuente = 'BCB'
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-58 · medidas sobre cuentas de personas que esperan que conste el aviso. Solo cuantas y desde cuando: ni de quien ni que caso.
CREATE OR REPLACE FUNCTION fn_ops_medidas_sin_aviso(p_dias INTEGER)
RETURNS TABLE (cuantas BIGINT, desde TIMESTAMPTZ) AS $$
  SELECT count(*), min(e.propuesta_en)
    FROM identidad.expediente_medida_cuenta e
    LEFT JOIN LATERAL (SELECT max(t.revisado_en) AS listo_en FROM identidad.texto_de_medida_cuenta t
                        WHERE t.expediente_medida_cuenta_id = e.id AND t.tipo = 'HECHOS'
                          AND t.revision = 'APROBADO') t ON TRUE
   WHERE e.cerrada_en IS NULL
     AND ((e.decidida_en IS NULL AND e.fecha_limite_descargo IS NULL
           AND coalesce(t.listo_en, e.propuesta_en) < now() - make_interval(days => p_dias))
       OR (e.avisada_por = 'CORREO' AND e.decidida_en IS NOT NULL AND EXISTS (
             SELECT 1 FROM identidad.hecho_del_aviso_de_medida h
              WHERE h.expediente_medida_cuenta_id = e.id AND h.hecho = 'CORREO_RECHAZADO'
                AND h.ocurrido_en >= coalesce(t.listo_en, e.propuesta_en))))
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-08 · un control sobre personas que quedo a medias: altas que esperan y recorrido sin terminar. Solo conteos.
CREATE OR REPLACE FUNCTION fn_ops_recorrido_a_medias(p_minutos INTEGER, p_horas INTEGER)
RETURNS TABLE (altas_en_espera BIGINT, recorrido_sin_terminar BIGINT) AS $$
  SELECT (SELECT count(*) FROM cumplimiento.persona_por_cribar
           WHERE cribada_en IS NULL AND pedido_en < now() - make_interval(mins => p_minutos)),
         (SELECT count(*) FROM (SELECT terminado_en, empezado_en FROM cumplimiento.recorrido_de_lista
                                 ORDER BY empezado_en DESC LIMIT 1) r
           WHERE r.terminado_en IS NULL AND r.empezado_en < now() - make_interval(hours => p_horas))
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-40 · registros que nacieron despues del reporte de su mes. Solo cuantos y desde que dia.
CREATE OR REPLACE FUNCTION fn_ops_registros_fuera_de_reporte()
RETURNS TABLE (cuantos BIGINT, desde DATE) AS $$
  SELECT count(*), min(f.registrada_en)::date FROM cumplimiento.fn_uif_registros_fuera_de_reporte() f
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

-- ALR-42 · controles sobre personas apagados donde se exigen. Solo cuantos.
CREATE OR REPLACE FUNCTION fn_ops_controles_apagados()
RETURNS TABLE (cuantos BIGINT) AS $$
  SELECT count(*) FROM cumplimiento.control_de_personas WHERE exigido AND NOT encendido
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;

REVOKE ALL ON FUNCTION fn_ops_medidas_sin_aviso(INTEGER) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_medidas_sin_aviso(INTEGER) TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_recorrido_a_medias(INTEGER, INTEGER) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_recorrido_a_medias(INTEGER, INTEGER) TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_registros_fuera_de_reporte() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_registros_fuera_de_reporte() TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_controles_apagados() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_controles_apagados() TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_cotizacion_vieja(INTEGER) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_cotizacion_vieja(INTEGER) TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_incidentes_detectados() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_incidentes_detectados() TO rol_alarmas;
REVOKE ALL ON FUNCTION fn_ops_restituciones_pendientes(INTEGER) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION fn_ops_restituciones_pendientes(INTEGER) TO rol_alarmas;

-- El evaluador pregunta una vez por minuto: sin esto recorreria el outbox entero de cada servicio.
CREATE INDEX IF NOT EXISTS ix_aportes_evtdom_dinero ON aportes.evento_dominio (ocurrido_en)
  WHERE tipo IN ('aportes.aporte_cobrado', 'aportes.reembolso_ejecutado');
CREATE INDEX IF NOT EXISTS ix_tarifas_evtdom_dinero ON tarifas.evento_dominio (ocurrido_en)
  WHERE tipo IN ('tarifas.comision_devengada', 'tarifas.comision_devuelta');
CREATE INDEX IF NOT EXISTS ix_entregas_evtdom_dinero ON entregas.evento_dominio (ocurrido_en)
  WHERE tipo = 'entregas.desembolso_acreditado';
CREATE INDEX IF NOT EXISTS ix_entregas_evtdom_reversada ON entregas.evento_dominio (ocurrido_en)
  WHERE tipo = 'entregas.entrega_reversada';
CREATE INDEX IF NOT EXISTS ix_nucleo_evtdom_dinero_socios ON nucleo_financiero.evento_dominio (ocurrido_en)
  WHERE tipo IN ('nucleo_financiero.pago_a_aliado_asentado', 'nucleo_financiero.retiro_pagado', 'nucleo_financiero.transaccion_reversada');
-- ALR-61: los debitos de cuotas, que se miran todos.
CREATE INDEX IF NOT EXISTS ix_nucleo_evtdom_aporte_aplicado ON nucleo_financiero.evento_dominio (ocurrido_en)
  WHERE tipo = 'nucleo_financiero.aporte_aplicado';
```

## R-PUB — Publicidad y campañas

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-PUB-01 | Un anunciante es organizador o socio comercial, nunca ambos ni ninguno | Integridad del modelo · RN-18 | [[CU-110 Dar de alta un anunciante y su cuenta publicitaria]] |
| R-PUB-02 | Una cuenta publicitaria por anunciante, y su gasto no supera el límite | Política comercial | [[CU-110 Dar de alta un anunciante y su cuenta publicitaria]] |
| R-PUB-03 | Una campaña aprobada tiene aprobador; el consumo no excede el presupuesto | Control interno | [[CU-111 Crear y aprobar una campaña publicitaria]] |
| R-PUB-04 | Ninguna pieza creativa se entrega sin revisión aprobada | Moderación previa | [[CU-112 Moderar una pieza creativa]] |
| R-PUB-05 | Quien sube una pieza creativa no la modera | Segregación de funciones | [[CU-112 Moderar una pieza creativa]] |
| R-PUB-06 | Un período de facturación por cuenta publicitaria | Trazabilidad del ingreso | [[CU-114 Liquidar y facturar el gasto publicitario]] |
| R-PUB-07 | Una publicación del catálogo de aliados tiene vigencia coherente, precio en bolivianos (la moneda del contrato del catálogo) y un orden de listado estable | Regla 91.1.2 (importe con moneda) · 96.6.2 (orden determinista) | CORR-C H4 · `CatalogoDeAliadosTest` |
| R-PUB-08 | Una compra a un aliado se identifica por su clave de idempotencia, reserva stock sin pasarse del total y cambia de estado con la precondición en la escritura | Regla 91.1.4 (idempotencia) · 96.3.2 (precondición en la escritura) | CORR-C H5 · `CompraAAliadoTest` |
| R-PUB-09 | Una categoría de la tienda es un concepto codificado con código e ícono de forma estable, y la búsqueda del catálogo se respalda con índices de texto normalizado (sin acentos ni mayúsculas) | Regla 97.4.7 (conceptos codificados) · 96.6.4 (búsqueda normalizada con índice) | MKT Ola 1 H1.S1–H1.S2 · `CatalogoDeAliadosTest` |
| R-PUB-10 | Una reseña existe solo para una compra con la entrega confirmada, la escribe quien compró, es una por compra, copia producto y socio de la compra, no cambia de autor ni de compra, su respuesta es una sola y no se edita, y una persona denuncia una reseña una sola vez | Regla 91.2 (invariante en la base) · 90.1.3 (objeto) · D8 | MKT Ola 1 H1.S4 · `ResenaDeCompraTest` |
| R-PUB-11 | Una sugerencia al socio la habilita una compra entregada del mismo socio y de quien sugiere, y no cambia de compra, socio, autor ni clave | Regla 91.2 (invariante en la base) · D1 | MKT Ola 1 H1.S4 · `SugerenciaAlSocioTest` |
| R-PUB-12 | Un socio con expediente KYB se activa solo con el expediente APROBADO (también al insertarlo); aprobar exige cribado limpio y referenciado, KYC del representante y un operador distinto de quien lo abrió; APROBADO y RECHAZADO son terminales y un socio ACTIVO no tiene un expediente sin aprobar | D11 · segregación de funciones · regla 91.2 | [[CU-143 Dar de alta un socio comercial con su expediente KYB]] |
| R-PUB-13 | Un documento vigente por tipo y socio (salvo OTRO) | Evidencia sin ambigüedad (D11) | [[CU-143 Dar de alta un socio comercial con su expediente KYB]] |
| R-PUB-17 | Una sucursal tiene ubicación dentro de rango, horario en lista y nombre único en su negocio; una compra solo se retira en una sucursal activa de ese negocio y no la cambia después | Regla 91.2 (invariante en la base) · 90.1.3 (objeto) | [[CU-168 Administrar las sucursales del socio]] · [[CU-139 Comprar a un aliado con saldo retenido]] |
| R-PUB-18 | Una publicación tiene como mucho nueve fotos adicionales, cada una en su lugar y con su propia pieza moderada | R-PUB-04 (moderación previa) | [[CU-147 Gestionar los productos del socio]] |
| R-PUB-19 | Una persona guarda una publicación una sola vez y solo ella ve lo que guardó | Regla 90.2 (datos de la persona) | [[CU-169 Guardar publicaciones de la tienda]] |
| R-PUB-20 | Una compra tiene un solo código de entrega vigente; usado o anulado no vuelve a servir | NIST SP 800-63B-4 (un uso) · Regla 90.2.9 (solo el hash) | [[CU-167 Entregar una compra con un código de un solo uso]] |
| R-PUB-21 | Una compra pasa a entrega confirmada solo con un código usado o con un reclamo decidido a favor del negocio (CU-162), y queda quién y cuándo | Regla 91.3 (nada se paga antes de confirmarse) · 91.2 | [[CU-167 Entregar una compra con un código de un solo uso]] |
| R-PUB-22 | Cada cambio de rol o de acceso de un representante sube su versión en uno, y ninguna otra escritura la cambia | Regla 98.3.4 (consumidor idempotente y con desorden) · 98.4.3 (desfase de la réplica) | [[CU-145 Invitar y administrar a los usuarios del socio]] |
| R-PUB-14 | Una importación de catálogo cuadra sus filas, solo se confirma sin errores y CONFIRMADA o DESCARTADA no cambian más | D12 · nada se publica sin vista previa | [[CU-144 Cargar el catálogo de un socio]] |
| R-PUB-43 | Quien crea una campaña no la aprueba | Segregación de funciones | [[CU-111 Crear y aprobar una campaña publicitaria]] |
| R-PUB-44 | Se cobra un solo toque por cada vista servida | Regla 91.2 (invariante en la base) · condición 113 | [[CU-113 Entregar un anuncio y medir su desempeño]] |
| R-PUB-40 | Las líneas de una factura de publicidad suman su total y van en su moneda, al cerrar la transacción que las escribe | Regla 91.2 (invariante en la base) | [[CU-114 Liquidar y facturar el gasto publicitario]] |
| R-PUB-41 | Un comprobante fiscal respalda una sola factura de publicidad | Regla 91.2 (invariante en la base) | [[CU-114 Liquidar y facturar el gasto publicitario]] |
| R-PUB-42 | El comprobante de una factura de publicidad es por el mismo importe y la misma moneda, y no está anulado ni rechazado | Regla 91.2 (invariante en la base) | [[CU-114 Liquidar y facturar el gasto publicitario]] |
| R-PUB-50 | Solo se factura un mes terminado, en hora de La Paz y según el reloj de la base | Control interno · ingreso completo | [[CU-114 Liquidar y facturar el gasto publicitario]] |
| R-PUB-51 | Cada línea de la factura dice de qué mes es lo que cobra; lo que quedó afuera de un mes entra en la factura siguiente | Control interno · ingreso completo | [[CU-114 Liquidar y facturar el gasto publicitario]] |
| R-PUB-52 | La cuenta por cobrar de una factura de publicidad tiene su mismo importe y moneda | Regla 91.1.5 (una sola verdad) | [[CU-114 Liquidar y facturar el gasto publicitario]] |
| R-PUB-53 | Una factura de publicidad se corrige con una nota por su total, pedida y aprobada por personas distintas, una sola vigente a la vez, y nunca si ya se cobró | Regla 91.1.3 · segregación de funciones | [[CU-114 Liquidar y facturar el gasto publicitario]] |
| R-PUB-54 | Una declaración de no tener relación con un negocio vale como mucho un año | Condición 190 | [[CU-145 Invitar y administrar a los usuarios del socio]] |
| R-PUB-30 | Quien cargó algo del expediente KYB (datos, documentos, representante o beneficiarios) no lo aprueba, y con beneficiarios finales declarados todos tienen el cribado limpio | Segregación de funciones · regla 91.2 | [[CU-143 Dar de alta un socio comercial con su expediente KYB]] |
| R-PUB-31 | Un socio opera con un solo paquete vigente a la vez, y solo se le asigna estando ACTIVO; un socio con expediente publica solo con un paquete vigente | E7 · regla 91.2 (invariante en la base) | [[CU-143 Dar de alta un socio comercial con su expediente KYB]] |
| R-PUB-32 | Los topes del paquete vigente (productos, usuarios, categorías, importación y publicidad) se cumplen aunque dos personas carguen a la vez | E7 · regla 96.3.2 (precondición en la escritura) | [[CU-143 Dar de alta un socio comercial con su expediente KYB]] |
| R-PUB-33 | Un permiso o una sucursal se otorga una sola vez a la vez a cada usuario del socio, y quien lo quita queda registrado | R-SEG-08 · regla 96.8.3 | [[CU-145 Invitar y administrar a los usuarios del socio]] |
| R-PUB-34 | Un beneficiario final declarado por participación lleva su porcentaje, entre 0 y 100, y los vigentes no suman más de 100 | D.S. 4904, art. 17 | [[CU-143 Dar de alta un socio comercial con su expediente KYB]] |
| R-PUB-35 | Quien deja de ser representante legal de un negocio queda registrado en la misma escritura y no se borra: sigue contando como parte de ese negocio | Segregación de funciones · condición 190 | [[CU-143 Dar de alta un socio comercial con su expediente KYB]] |

```sql
-- R-PUB-01 · exactamente una referencia según el tipo de anunciante
ALTER TABLE anunciante
  ADD CONSTRAINT ck_anunciante_tipo_exclusivo CHECK (
        (tipo = 'ORGANIZADOR'
           AND usuario_creador_id IS NOT NULL AND socio_comercial_id IS NULL)
     OR (tipo = 'SOCIO_COMERCIAL'
           AND socio_comercial_id IS NOT NULL AND usuario_creador_id IS NULL));

-- R-PUB-02 · una cuenta publicitaria por anunciante
ALTER TABLE cuenta_publicitaria
  ADD CONSTRAINT uq_cuenta_publicitaria_anunciante UNIQUE (anunciante_id),
  ADD CONSTRAINT ck_cuenta_publicitaria_consumo CHECK (
        saldo_consumido_mes >= 0
    AND (limite_gasto_mensual IS NULL
         OR saldo_consumido_mes <= limite_gasto_mensual));

-- R-PUB-03 · presupuesto consumido acotado, y aprobación con responsable
ALTER TABLE campana_publicitaria
  ADD CONSTRAINT ck_campana_pub_consumo CHECK (
        presupuesto_consumido >= 0
    AND presupuesto_consumido <= presupuesto_total),
  ADD CONSTRAINT ck_campana_pub_aprobacion CHECK (
        estado IN ('BORRADOR', 'EN_REVISION', 'RECHAZADA')
     OR aprobada_por IS NOT NULL),
  ADD CONSTRAINT ck_campana_pub_vigencia CHECK (
        fecha_fin IS NULL OR fecha_fin > fecha_inicio);

-- R-PUB-43 · quien crea una campaña no la aprueba (las de antes no guardaron quién la creó)
ALTER TABLE campana_publicitaria
  ADD CONSTRAINT ck_campana_pub_cuatro_ojos CHECK (
        creada_por IS NULL OR aprobada_por IS NULL
     OR aprobada_por <> creada_por);

-- R-PUB-43 · sin autor registrado no entra en entrega: ni se aprueba ni se reanuda. Las que ya estaban ACTIVA siguen hasta su
-- fecha. El autor no se completa ni se cambia después: la salida es duplicarla, y la copia guarda el suyo.
CREATE OR REPLACE FUNCTION publicidad.fn_pub_campana_con_autor() RETURNS trigger AS $$
BEGIN
  IF NEW.creada_por IS DISTINCT FROM OLD.creada_por THEN
    RAISE EXCEPTION 'R-PUB-43: el autor de la campaña % no se cambia', NEW.id USING ERRCODE = 'check_violation';
  END IF;
  IF NEW.estado = 'ACTIVA' AND OLD.estado <> 'ACTIVA' AND NEW.creada_por IS NULL THEN
    RAISE EXCEPTION 'R-PUB-43: la campaña % no tiene autor registrado; se duplica', NEW.id USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_campana_publicitaria_con_autor
  BEFORE UPDATE OF estado, creada_por ON publicidad.campana_publicitaria
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_campana_con_autor();

-- R-PUB-04 · moderación previa: sin pieza aprobada no hay anuncio
CREATE OR REPLACE FUNCTION fn_pub_creativa_aprobada() RETURNS trigger AS $$
DECLARE
  v_estado TEXT;
BEGIN
  SELECT estado_moderacion INTO v_estado
    FROM pieza_creativa WHERE id = NEW.pieza_creativa_id;
  IF v_estado IS DISTINCT FROM 'APROBADA' THEN
    RAISE EXCEPTION
      'R-PUB-04: la pieza creativa % está %; no puede entregarse',
      NEW.pieza_creativa_id, coalesce(v_estado, 'inexistente');
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_anuncio_creativa_aprobada
  BEFORE INSERT ON anuncio
  FOR EACH ROW EXECUTE FUNCTION fn_pub_creativa_aprobada();

-- R-PUB-05 · quien sube no se autoaprueba
ALTER TABLE revision_creativa
  ADD CONSTRAINT ck_revision_creativa_motivo CHECK (
        decision <> 'RECHAZADA' OR motivo IS NOT NULL);

CREATE OR REPLACE FUNCTION fn_pub_moderador_distinto() RETURNS trigger AS $$
DECLARE
  v_anunciante UUID;
  v_dueno UUID;
  v_subida_por UUID;
BEGIN
  SELECT p.anunciante_id, p.subida_por INTO v_anunciante, v_subida_por
    FROM pieza_creativa p WHERE p.id = NEW.pieza_creativa_id;

  -- D8-B (2026-12-10): el usuario duenio del anunciante (anunciante.usuario_dueno_id, dato de este esquema) no puede
  -- moderar su propia pieza. Ya no se llega al esquema `organizador`: se retira con D25 (CONTRAER_H5S1M3).
  SELECT a.usuario_dueno_id INTO v_dueno
    FROM anunciante a
   WHERE a.id = v_anunciante;

  IF v_dueno IS NOT NULL
     AND v_dueno = NEW.revisada_por THEN
    RAISE EXCEPTION
      'R-PUB-05: % es el anunciante de la pieza %; no puede moderarla',
      NEW.revisada_por, NEW.pieza_creativa_id;
  END IF;

  IF v_subida_por = NEW.revisada_por THEN
    RAISE EXCEPTION
      'R-PUB-05: % subio la pieza %; no puede moderarla',
      NEW.revisada_por, NEW.pieza_creativa_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_revision_creativa_moderador
  BEFORE INSERT ON revision_creativa
  FOR EACH ROW EXECUTE FUNCTION fn_pub_moderador_distinto();

-- R-PUB-06 · un período de facturación por cuenta publicitaria
ALTER TABLE factura_publicidad
  ADD CONSTRAINT uq_factura_publicidad_cuenta_periodo
    UNIQUE (cuenta_publicitaria_id, periodo);

ALTER TABLE espacio_publicitario
  ADD CONSTRAINT ck_espacio_pub_capacidad CHECK (capacidad_maxima_simultanea > 0);

-- R-PUB-07 · catálogo de aliados (CU-138): vigencia coherente, precio en BOB (la misma
-- moneda que admite el contrato `PrecioDelCatalogo`; REV-C R-C-10) y
-- el índice que respalda el orden del listado (vigente_desde DESC, id DESC) solo
-- sobre lo que se muestra.
ALTER TABLE publicacion_comercial
  ADD CONSTRAINT ck_publicacion_comercial_vigencia
    CHECK (vigente_hasta IS NULL OR vigente_hasta > vigente_desde);

ALTER TABLE publicacion_comercial
  ADD CONSTRAINT ck_publicacion_comercial_moneda CHECK (moneda = 'BOB');

CREATE INDEX IF NOT EXISTS ix_publicacion_comercial_catalogo
  ON publicacion_comercial (vigente_desde DESC, id DESC)
  WHERE estado = 'PUBLICADA';

-- R-PUB-08 · compra a un aliado (CORR-C H5): stock coherente, la compra nunca pasa
-- del total, y el cierre unico lo da el UPDATE ... WHERE estado = <el esperado>.
ALTER TABLE publicacion_comercial
  ADD CONSTRAINT ck_publicacion_comercial_stock CHECK (
      stock_reservado >= 0 AND (stock_total IS NULL OR stock_reservado <= stock_total));

ALTER TABLE compra_a_aliado
  ADD CONSTRAINT ck_compra_a_aliado_moneda CHECK (moneda = 'BOB');

ALTER TABLE compra_a_aliado
  ADD CONSTRAINT ck_compra_a_aliado_retenida CHECK (
      estado IN ('PENDIENTE_RETENCION', 'RECHAZADA') OR retencion_id IS NOT NULL);

ALTER TABLE representante_socio_comercial
  ADD CONSTRAINT uq_representante_socio_usuario UNIQUE (socio_comercial_id, usuario_id);

CREATE INDEX IF NOT EXISTS ix_compra_a_aliado_pendientes
  ON compra_a_aliado (actualizada_en)
  WHERE estado IN ('PENDIENTE_RETENCION', 'ENTREGA_CONFIRMADA');

-- R-PUB-09 · categorías de la tienda (MKT Ola 1, CU-140): concepto codificado estable y la
-- búsqueda normalizada. Las extensiones van al esquema public, a la vista de todos los roles.
-- La expresión indexada es EXACTAMENTE la que tiene que usar la consulta (`normalizar_busqueda(...)
-- LIKE '%' || normalizar_busqueda(:q) || '%'`): otra expresión no usa el índice.
ALTER TABLE publicidad.categoria_comercial
  ADD CONSTRAINT ck_categoria_comercial_codigo CHECK (codigo ~ '^[A-Z][A-Z0-9_]{1,39}$');

ALTER TABLE publicidad.categoria_comercial
  ADD CONSTRAINT ck_categoria_comercial_icono CHECK (icono_clave ~ '^[a-z][a-z0-9_]{1,59}$');

CREATE EXTENSION IF NOT EXISTS unaccent WITH SCHEMA public;

CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA public;

CREATE OR REPLACE FUNCTION publicidad.normalizar_busqueda(texto TEXT) RETURNS TEXT AS $$
  SELECT lower(public.unaccent('public.unaccent'::regdictionary, coalesce(texto, '')))
$$ LANGUAGE sql IMMUTABLE PARALLEL SAFE;

CREATE INDEX IF NOT EXISTS ix_pieza_creativa_busqueda
  ON publicidad.pieza_creativa USING gin (publicidad.normalizar_busqueda(titulo || ' ' || coalesce(texto, '')) public.gin_trgm_ops);

CREATE INDEX IF NOT EXISTS ix_socio_comercial_busqueda
  ON publicidad.socio_comercial USING gin (publicidad.normalizar_busqueda(razon_social) public.gin_trgm_ops);

CREATE INDEX IF NOT EXISTS ix_publicacion_comercial_categoria_catalogo
  ON publicidad.publicacion_comercial (categoria_id, vigente_desde DESC, id DESC)
  WHERE estado = 'PUBLICADA';

-- R-PUB-10 · reseña de una compra (MKT Ola 1, CU-141): la elegibilidad se verifica en la
-- escritura, no en un `if` previo. Todo calificado con su esquema: una función no puede
-- depender del search_path de la conexión que escribe. Cuentan como entregadas ENTREGA_CONFIRMADA y PAGADA.
CREATE OR REPLACE FUNCTION publicidad.fn_pub_resena_elegible() RETURNS trigger AS $$
DECLARE
  v_comprador UUID;
  v_estado TEXT;
  v_publicacion UUID;
  v_socio UUID;
BEGIN
  SELECT comprada_por, estado, publicacion_comercial_id, socio_comercial_id
    INTO v_comprador, v_estado, v_publicacion, v_socio
    FROM publicidad.compra_a_aliado WHERE id = NEW.compra_a_aliado_id;
  IF v_comprador IS DISTINCT FROM NEW.escrita_por
     OR v_estado IS NULL OR v_estado NOT IN ('ENTREGA_CONFIRMADA', 'PAGADA')
     OR v_publicacion IS DISTINCT FROM NEW.publicacion_comercial_id
     OR v_socio IS DISTINCT FROM NEW.socio_comercial_id THEN
    RAISE EXCEPTION
      'R-PUB-10: la compra % no habilita esta resena', NEW.compra_a_aliado_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_resena_compra_elegible
  BEFORE INSERT ON publicidad.resena_compra
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_resena_elegible();

-- A8 (una respuesta, no editable): una vez escrita, la respuesta del socio, quién, cuándo y su
-- clave no cambian (hallazgo 7 de R0 #613).
CREATE OR REPLACE FUNCTION publicidad.fn_pub_resena_inmutable() RETURNS trigger AS $$
BEGIN
  IF NEW.compra_a_aliado_id IS DISTINCT FROM OLD.compra_a_aliado_id
     OR NEW.escrita_por IS DISTINCT FROM OLD.escrita_por
     OR NEW.publicacion_comercial_id IS DISTINCT FROM OLD.publicacion_comercial_id
     OR NEW.socio_comercial_id IS DISTINCT FROM OLD.socio_comercial_id
     OR NEW.clave_idempotencia IS DISTINCT FROM OLD.clave_idempotencia THEN
    RAISE EXCEPTION 'R-PUB-10: la resena % no cambia de compra ni de autor', OLD.id;
  END IF;
  IF OLD.respuesta_socio IS NOT NULL
     AND (NEW.respuesta_socio, NEW.respondida_por, NEW.respondida_en, NEW.clave_respuesta)
         IS DISTINCT FROM (OLD.respuesta_socio, OLD.respondida_por, OLD.respondida_en, OLD.clave_respuesta) THEN
    RAISE EXCEPTION 'R-PUB-10: la respuesta de la resena % es una sola y no se edita', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_resena_compra_inmutable
  BEFORE UPDATE ON publicidad.resena_compra
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_resena_inmutable();

-- La respuesta viaja con su Idempotency-Key (responderResena): las cuatro columnas juntas o ninguna,
-- y la clave es única entre las reseñas que la tienen (hallazgo 3 de R0 #613).
ALTER TABLE publicidad.resena_compra
  ADD CONSTRAINT ck_resena_compra_respuesta CHECK (
      (respuesta_socio IS NULL AND respondida_por IS NULL AND respondida_en IS NULL AND clave_respuesta IS NULL)
   OR (respuesta_socio IS NOT NULL AND respondida_por IS NOT NULL AND respondida_en IS NOT NULL
       AND clave_respuesta IS NOT NULL));

CREATE UNIQUE INDEX IF NOT EXISTS uq_resena_compra_clave_respuesta
  ON publicidad.resena_compra (clave_respuesta)
  WHERE clave_respuesta IS NOT NULL;

ALTER TABLE publicidad.denuncia_resena
  ADD CONSTRAINT uq_denuncia_resena_denunciante UNIQUE (resena_compra_id, denunciada_por);

-- R-PUB-11 · sugerencia al socio (MKT Ola 1, CU-142): la habilita una compra entregada del
-- mismo socio y de quien sugiere.
CREATE OR REPLACE FUNCTION publicidad.fn_pub_sugerencia_elegible() RETURNS trigger AS $$
DECLARE
  v_comprador UUID;
  v_estado TEXT;
  v_socio UUID;
BEGIN
  SELECT comprada_por, estado, socio_comercial_id
    INTO v_comprador, v_estado, v_socio
    FROM publicidad.compra_a_aliado WHERE id = NEW.compra_a_aliado_id;
  IF v_comprador IS DISTINCT FROM NEW.sugerida_por
     OR v_estado IS NULL OR v_estado NOT IN ('ENTREGA_CONFIRMADA', 'PAGADA')
     OR v_socio IS DISTINCT FROM NEW.socio_comercial_id THEN
    RAISE EXCEPTION
      'R-PUB-11: la compra % no habilita esta sugerencia', NEW.compra_a_aliado_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_sugerencia_socio_elegible
  BEFORE INSERT ON publicidad.sugerencia_socio
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_sugerencia_elegible();

-- La sugerencia solo cambia de estado (LEIDA, OCULTA): un UPDATE no puede eludir R-PUB-11
-- cambiando la compra, el socio, el autor o la clave (hallazgo 4 de R0 #613).
CREATE OR REPLACE FUNCTION publicidad.fn_pub_sugerencia_inmutable() RETURNS trigger AS $$
BEGIN
  IF NEW.compra_a_aliado_id IS DISTINCT FROM OLD.compra_a_aliado_id
     OR NEW.socio_comercial_id IS DISTINCT FROM OLD.socio_comercial_id
     OR NEW.sugerida_por IS DISTINCT FROM OLD.sugerida_por
     OR NEW.clave_idempotencia IS DISTINCT FROM OLD.clave_idempotencia THEN
    RAISE EXCEPTION 'R-PUB-11: la sugerencia % no cambia de compra, socio, autor ni clave', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_sugerencia_socio_inmutable
  BEFORE UPDATE ON publicidad.sugerencia_socio
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_sugerencia_inmutable();

-- R-PUB-12 · expediente KYB (MKT Ola 2, CU-143): aprobar exige cribado limpio, KYC del
-- representante y un operador distinto de quien abrio el expediente; y un socio CON expediente
-- pasa a ACTIVO solo si ese expediente esta APROBADO. Expandir (97.3.5): los socios sin
-- expediente (alta de CU-110 anterior a la Ola 2) siguen el camino viejo hasta que L1 lo retire.
ALTER TABLE publicidad.expediente_kyb_socio
  ADD CONSTRAINT ck_expediente_kyb_socio_aprobado CHECK (
        estado <> 'APROBADO'
     OR (resultado_cribado IN ('SIN_COINCIDENCIA', 'DESCARTADA')
         -- el resultado sale de un cribado_contraparte de cumplimiento, no se escribe a mano (H5 de R0 #620);
         -- la FK no cruza servicios, la referencia por valor si es obligatoria
         AND cribado_id IS NOT NULL
         AND kyc_representante_aprobado
         AND resuelto_por IS NOT NULL AND resuelto_en IS NOT NULL)),
  ADD CONSTRAINT ck_expediente_kyb_socio_cuatro_ojos CHECK (
        resuelto_por IS NULL OR resuelto_por <> abierto_por);

CREATE OR REPLACE FUNCTION publicidad.fn_pub_socio_activo_con_expediente() RETURNS trigger AS $$
BEGIN
  -- INSERT incluido (hallazgo H4 de R0 #620): en un INSERT, OLD es NULL y cuenta como «no era ACTIVO».
  IF NEW.estado = 'ACTIVO' AND (TG_OP = 'INSERT' OR OLD.estado IS DISTINCT FROM 'ACTIVO')
     AND EXISTS (SELECT 1 FROM publicidad.expediente_kyb_socio e WHERE e.socio_comercial_id = NEW.id)
     AND NOT EXISTS (SELECT 1 FROM publicidad.expediente_kyb_socio e
                      WHERE e.socio_comercial_id = NEW.id AND e.estado = 'APROBADO') THEN
    RAISE EXCEPTION 'R-PUB-12: el socio % no tiene el expediente KYB aprobado', NEW.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_socio_comercial_activo_con_expediente
  BEFORE INSERT OR UPDATE OF estado ON publicidad.socio_comercial
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_socio_activo_con_expediente();

-- R-PUB-12 · el otro lado (hallazgo H4 de R0 #620): APROBADO y RECHAZADO son terminales (CU-143 6c,
-- AP-CU143-07) y la decision no se reescribe; y un socio ACTIVO no puede tener un expediente que no
-- este APROBADO (un expediente nuevo sobre un socio ya activo, o uno que deja de estar aprobado).
-- Reverificar a un socio activo exige suspenderlo antes, en la misma transaccion (A2-R1-1).
CREATE OR REPLACE FUNCTION publicidad.fn_pub_expediente_kyb_coherente() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'UPDATE' AND OLD.estado IN ('APROBADO', 'RECHAZADO')
     AND (NEW.estado, NEW.socio_comercial_id, NEW.cribado_id, NEW.resultado_cribado, NEW.listas_simuladas,
          NEW.kyc_representante_aprobado, NEW.motivo_decision, NEW.abierto_por, NEW.resuelto_por,
          NEW.resuelto_en, NEW.clave_idempotencia)
         IS DISTINCT FROM
         (OLD.estado, OLD.socio_comercial_id, OLD.cribado_id, OLD.resultado_cribado, OLD.listas_simuladas,
          OLD.kyc_representante_aprobado, OLD.motivo_decision, OLD.abierto_por, OLD.resuelto_por,
          OLD.resuelto_en, OLD.clave_idempotencia) THEN
    RAISE EXCEPTION 'R-PUB-12: el expediente % ya esta %; la decision no cambia', OLD.id, OLD.estado;
  END IF;
  IF NEW.estado <> 'APROBADO'
     AND EXISTS (SELECT 1 FROM publicidad.socio_comercial s
                  WHERE s.id = NEW.socio_comercial_id AND s.estado = 'ACTIVO') THEN
    RAISE EXCEPTION 'R-PUB-12: el socio % esta ACTIVO; su expediente no puede quedar %',
          NEW.socio_comercial_id, NEW.estado;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_expediente_kyb_socio_coherente
  BEFORE INSERT OR UPDATE ON publicidad.expediente_kyb_socio
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_expediente_kyb_coherente();

-- R-PUB-13 · un documento vigente por tipo y socio: el nuevo reemplaza al anterior (OTRO admite varios).
CREATE UNIQUE INDEX uq_documento_socio_comercial_vigente
  ON publicidad.documento_socio_comercial (socio_comercial_id, tipo)
  WHERE estado = 'VIGENTE' AND tipo <> 'OTRO';

-- R-PUB-14 · importacion de catalogo (MKT Ola 2, CU-144): las filas cuadran, se confirma solo sin
-- errores y con autor, y CONFIRMADA o DESCARTADA son terminales.
ALTER TABLE publicidad.importacion_catalogo
  ADD CONSTRAINT ck_importacion_catalogo_filas CHECK (filas_validas + filas_con_error = filas_total),
  ADD CONSTRAINT ck_importacion_catalogo_confirmada CHECK (
        estado <> 'CONFIRMADA'
     OR (filas_con_error = 0 AND confirmada_por IS NOT NULL AND confirmada_en IS NOT NULL));

CREATE OR REPLACE FUNCTION publicidad.fn_pub_importacion_terminal() RETURNS trigger AS $$
BEGIN
  IF OLD.estado IN ('CONFIRMADA', 'DESCARTADA') THEN
    RAISE EXCEPTION 'R-PUB-14: la importacion % ya esta %; no cambia mas', OLD.id, OLD.estado;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_importacion_catalogo_terminal
  BEFORE UPDATE ON publicidad.importacion_catalogo
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_importacion_terminal();

-- R-PUB-30 · quien cargo no aprueba (E7, CU-143): R-PUB-12 solo miraba a quien ABRIO el expediente; quien subio los
-- documentos o designo al representante podia aprobarlo. Y un beneficiario final con el cribado sin limpiar no deja aprobar.
CREATE OR REPLACE FUNCTION publicidad.fn_pub_expediente_carga_no_aprueba() RETURNS trigger AS $$
BEGIN
  IF NEW.estado = 'APROBADO' AND OLD.estado IS DISTINCT FROM 'APROBADO' THEN
    IF EXISTS (SELECT 1 FROM publicidad.actuacion_expediente_kyb a
                WHERE a.socio_comercial_id = NEW.socio_comercial_id AND a.realizada_por = NEW.resuelto_por
                  AND a.tipo IN ('DATOS', 'DOCUMENTO', 'REPRESENTANTE', 'BENEFICIARIOS')) THEN
      RAISE EXCEPTION 'R-PUB-30: quien cargo el expediente % no lo aprueba', NEW.id USING ERRCODE = 'check_violation';
    END IF;
    IF EXISTS (SELECT 1 FROM publicidad.beneficiario_final_socio b
                WHERE b.socio_comercial_id = NEW.socio_comercial_id AND b.sustituido_en IS NULL
                  AND (b.resultado_cribado IS NULL OR b.resultado_cribado NOT IN ('SIN_COINCIDENCIA', 'DESCARTADA'))) THEN
      RAISE EXCEPTION 'R-PUB-30: el expediente % tiene un beneficiario final sin cribado limpio', NEW.id
        USING ERRCODE = 'check_violation';
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_expediente_kyb_socio_carga_no_aprueba
  BEFORE UPDATE ON publicidad.expediente_kyb_socio
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_expediente_carga_no_aprueba();

-- R-PUB-31 · un paquete vigente por socio (E7). GENERAL no tiene topes: es lo que todo negocio ya podia hacer. Vive aca y
-- no en un seeder porque la migracion de los negocios que ya operan lo necesita antes de que el trigger lo exija.
-- El contenido y el precio de los demas paquetes son una decision de negocio pendiente (PLAN de E7, D1).
CREATE UNIQUE INDEX uq_paquete_asignado_socio_vigente
  ON publicidad.paquete_asignado_socio (socio_comercial_id) WHERE vigente_hasta IS NULL;
ALTER TABLE publicidad.paquete_asignado_socio
  ADD CONSTRAINT ck_paquete_asignado_socio_vigencia CHECK (vigente_hasta IS NULL OR vigente_hasta >= vigente_desde);
CREATE UNIQUE INDEX uq_paquete_socio_categoria_vigente
  ON publicidad.paquete_socio_categoria (paquete_socio_id, categoria_id) WHERE retirada_en IS NULL;
ALTER TABLE publicidad.paquete_socio
  ADD CONSTRAINT ck_paquete_socio_topes CHECK (
        COALESCE(max_productos, 1) > 0 AND COALESCE(max_sucursales, 1) > 0 AND COALESCE(max_usuarios, 1) > 0);

INSERT INTO publicidad.paquete_socio
    (id, codigo, nombre, descripcion, incluye_chat, incluye_publicidad, incluye_importacion, todas_las_categorias,
     estado, version, creado_en)
VALUES ('e7000000-0000-4000-8000-000000000001', 'GENERAL', 'General',
        'Todo habilitado y sin topes: lo que cada negocio podia hacer antes de que existieran los paquetes.',
        TRUE, TRUE, TRUE, TRUE, 'ACTIVO', 0, '2026-12-25T00:00:00Z')
ON CONFLICT (codigo) DO NOTHING;

-- Migracion: los negocios que ya operaban siguen igual. Los aprobados desde E7 dejan la actuacion DECISION y pasan por
-- el paso de paquete. Se distingue por ese rastro y no por una fecha, que dependeria de cuando se despliegue.
INSERT INTO publicidad.paquete_asignado_socio
    (socio_comercial_id, paquete_socio_id, motivo, clave_idempotencia, vigente_desde)
SELECT s.id, 'e7000000-0000-4000-8000-000000000001', 'Migracion E7: el negocio ya operaba', 'E7-MIGRACION:' || s.id, now()
  FROM publicidad.socio_comercial s
 WHERE s.estado IN ('ACTIVO', 'SUSPENDIDO')
   AND NOT EXISTS (SELECT 1 FROM publicidad.paquete_asignado_socio a WHERE a.socio_comercial_id = s.id)
   AND NOT EXISTS (SELECT 1 FROM publicidad.actuacion_expediente_kyb x
                    WHERE x.socio_comercial_id = s.id AND x.tipo = 'DECISION')
ON CONFLICT DO NOTHING;

CREATE OR REPLACE FUNCTION publicidad.fn_pub_paquete_solo_activo() RETURNS trigger AS $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM publicidad.socio_comercial s
                  WHERE s.id = NEW.socio_comercial_id AND s.estado IN ('ACTIVO', 'SUSPENDIDO')) THEN
    RAISE EXCEPTION 'R-PUB-31: el socio % no esta aprobado; no se le habilita un paquete', NEW.socio_comercial_id
      USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_paquete_asignado_socio_activo
  BEFORE INSERT ON publicidad.paquete_asignado_socio
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_paquete_solo_activo();

-- R-PUB-32 · los topes del paquete vigente. La fila de la asignacion se bloquea (FOR UPDATE) antes de contar: dos altas
-- simultaneas se ordenan y la segunda ve a la primera. Bajar un tope no borra lo que ya existe: impide sumar.
CREATE OR REPLACE FUNCTION publicidad.fn_pub_paquete_vigente(p_socio UUID) RETURNS publicidad.paquete_socio AS $$
DECLARE
  v_paquete UUID;
  v publicidad.paquete_socio;
BEGIN
  SELECT a.paquete_socio_id INTO v_paquete FROM publicidad.paquete_asignado_socio a
   WHERE a.socio_comercial_id = p_socio AND a.vigente_hasta IS NULL FOR UPDATE;
  IF v_paquete IS NOT NULL THEN
    SELECT * INTO v FROM publicidad.paquete_socio WHERE id = v_paquete;
  END IF;
  RETURN v;
END $$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION publicidad.fn_pub_publicacion_en_paquete() RETURNS trigger AS $$
DECLARE
  v publicidad.paquete_socio;
  v_viva BOOLEAN := NEW.estado <> 'RETIRADA' AND (TG_OP = 'INSERT' OR OLD.estado = 'RETIRADA');
BEGIN
  IF TG_OP = 'UPDATE' AND NEW.estado = OLD.estado AND NEW.categoria_id IS NOT DISTINCT FROM OLD.categoria_id THEN
    RETURN NEW;
  END IF;
  IF NEW.estado = 'RETIRADA' OR (TG_OP = 'UPDATE' AND NEW.estado = 'PAUSADA') THEN
    RETURN NEW; -- pausar o retirar nunca lo frena un paquete
  END IF;
  v := publicidad.fn_pub_paquete_vigente(NEW.socio_comercial_id);
  IF v.id IS NULL THEN
    IF NEW.estado = 'PUBLICADA'
       AND EXISTS (SELECT 1 FROM publicidad.expediente_kyb_socio e WHERE e.socio_comercial_id = NEW.socio_comercial_id) THEN
      RAISE EXCEPTION 'R-PUB-31: el socio % no tiene un paquete vigente', NEW.socio_comercial_id
        USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
  END IF;
  IF v_viva AND v.max_productos IS NOT NULL
     AND (SELECT count(*) FROM publicidad.publicacion_comercial p
           WHERE p.socio_comercial_id = NEW.socio_comercial_id AND p.estado <> 'RETIRADA' AND p.id <> NEW.id)
         >= v.max_productos THEN
    RAISE EXCEPTION 'R-PUB-32: el paquete % admite % productos', v.codigo, v.max_productos USING ERRCODE = 'check_violation';
  END IF;
  IF NOT v.todas_las_categorias
     AND NOT EXISTS (SELECT 1 FROM publicidad.paquete_socio_categoria c
                      WHERE c.paquete_socio_id = v.id AND c.categoria_id = NEW.categoria_id AND c.retirada_en IS NULL) THEN
    RAISE EXCEPTION 'R-PUB-32: el paquete % no admite esa categoria', v.codigo USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_publicacion_comercial_en_paquete
  BEFORE INSERT OR UPDATE OF estado, categoria_id ON publicidad.publicacion_comercial
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_publicacion_en_paquete();

CREATE OR REPLACE FUNCTION publicidad.fn_pub_usuario_en_paquete() RETURNS trigger AS $$
DECLARE
  v publicidad.paquete_socio;
BEGIN
  IF NEW.estado <> 'ACTIVO' OR NEW.rol IS NULL
     OR (TG_OP = 'UPDATE' AND OLD.estado = 'ACTIVO' AND OLD.rol IS NOT NULL) THEN
    RETURN NEW;
  END IF;
  v := publicidad.fn_pub_paquete_vigente(NEW.socio_comercial_id);
  IF v.id IS NOT NULL AND v.max_usuarios IS NOT NULL
     AND (SELECT count(*) FROM publicidad.representante_socio_comercial r
           WHERE r.socio_comercial_id = NEW.socio_comercial_id AND r.estado = 'ACTIVO' AND r.rol IS NOT NULL
             AND r.id <> NEW.id) >= v.max_usuarios THEN
    RAISE EXCEPTION 'R-PUB-32: el paquete % admite % usuarios', v.codigo, v.max_usuarios USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_representante_socio_en_paquete
  BEFORE INSERT OR UPDATE OF estado, rol ON publicidad.representante_socio_comercial
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_usuario_en_paquete();

CREATE OR REPLACE FUNCTION publicidad.fn_pub_importacion_en_paquete() RETURNS trigger AS $$
DECLARE
  v publicidad.paquete_socio;
BEGIN
  v := publicidad.fn_pub_paquete_vigente(NEW.socio_comercial_id);
  IF v.id IS NOT NULL AND NOT v.incluye_importacion THEN
    RAISE EXCEPTION 'R-PUB-32: el paquete % no incluye la importacion de catalogo', v.codigo USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_importacion_catalogo_en_paquete
  BEFORE INSERT ON publicidad.importacion_catalogo
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_importacion_en_paquete();

CREATE OR REPLACE FUNCTION publicidad.fn_pub_campana_en_paquete() RETURNS trigger AS $$
DECLARE
  v_socio UUID;
  v publicidad.paquete_socio;
BEGIN
  SELECT a.socio_comercial_id INTO v_socio
    FROM publicidad.cuenta_publicitaria c JOIN publicidad.anunciante a ON a.id = c.anunciante_id
   WHERE c.id = NEW.cuenta_publicitaria_id;
  IF v_socio IS NULL THEN
    RETURN NEW; -- anunciante que no es un socio: no lleva paquete
  END IF;
  v := publicidad.fn_pub_paquete_vigente(v_socio);
  IF v.id IS NOT NULL AND NOT v.incluye_publicidad THEN
    RAISE EXCEPTION 'R-PUB-32: el paquete % no incluye publicidad', v.codigo USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_campana_publicitaria_en_paquete
  BEFORE INSERT ON publicidad.campana_publicitaria
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_campana_en_paquete();

-- R-PUB-33 · un permiso y una sucursal vigentes por usuario del socio; quitarlos los marca (no hay DELETE), con autor.
CREATE UNIQUE INDEX uq_permiso_usuario_socio_vigente
  ON publicidad.permiso_usuario_socio (representante_socio_comercial_id, permiso) WHERE revocado_en IS NULL;
CREATE UNIQUE INDEX uq_sucursal_usuario_socio_vigente
  ON publicidad.sucursal_usuario_socio (representante_socio_comercial_id, sucursal_id) WHERE revocado_en IS NULL;
ALTER TABLE publicidad.permiso_usuario_socio
  ADD CONSTRAINT ck_permiso_usuario_socio_revocacion CHECK ((revocado_en IS NULL) = (revocado_por IS NULL));
ALTER TABLE publicidad.sucursal_usuario_socio
  ADD CONSTRAINT ck_sucursal_usuario_socio_revocacion CHECK ((revocado_en IS NULL) = (revocado_por IS NULL));

-- R-PUB-34 · beneficiario final (E7, D.S. 4904 art. 17): por participacion lleva porcentaje; los vigentes no pasan de 100.
ALTER TABLE publicidad.beneficiario_final_socio
  ADD CONSTRAINT ck_beneficiario_final_socio_porcentaje CHECK (
        (porcentaje IS NULL AND criterio <> 'PARTICIPACION') OR (porcentaje > 0 AND porcentaje <= 100)),
  ADD CONSTRAINT ck_beneficiario_final_socio_cribado CHECK (resultado_cribado IS NULL OR cribado_id IS NOT NULL);

CREATE OR REPLACE FUNCTION publicidad.fn_pub_beneficiarios_suman_cien() RETURNS trigger AS $$
BEGIN
  IF (SELECT COALESCE(sum(porcentaje), 0) FROM publicidad.beneficiario_final_socio
       WHERE socio_comercial_id = NEW.socio_comercial_id AND sustituido_en IS NULL) > 100 THEN
    RAISE EXCEPTION 'R-PUB-34: los beneficiarios finales del socio % suman mas de 100', NEW.socio_comercial_id
      USING ERRCODE = 'check_violation';
  END IF;
  RETURN NULL;
END $$ LANGUAGE plpgsql;

CREATE CONSTRAINT TRIGGER tg_beneficiario_final_socio_suma
  AFTER INSERT OR UPDATE ON publicidad.beneficiario_final_socio DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_beneficiarios_suman_cien();

-- R-PUB-17 · sucursales (E3, CU-168): WGS 84 dentro de rango (RFC 7946 §4), horario en lista y nombre unico por negocio.
ALTER TABLE publicidad.sucursal_socio
  ADD CONSTRAINT ck_sucursal_socio_ubicacion CHECK (latitud BETWEEN -90 AND 90 AND longitud BETWEEN -180 AND 180),
  ADD CONSTRAINT ck_sucursal_socio_horario CHECK (jsonb_typeof(horario) = 'array');

CREATE UNIQUE INDEX IF NOT EXISTS uq_sucursal_socio_nombre
  ON publicidad.sucursal_socio (socio_comercial_id, publicidad.normalizar_busqueda(nombre));

CREATE INDEX IF NOT EXISTS ix_sucursal_socio_ubicacion
  ON publicidad.sucursal_socio (latitud, longitud)
  WHERE estado = 'ACTIVA';

-- R-PUB-17 · distancia en metros sobre la esfera (haversine, radio medio IUGG 6 371 008,8 m). Entera: el cursor de la
-- tienda la compara por igualdad. `least(1, ...)` evita que el redondeo pase de 1 en puntos opuestos.
CREATE OR REPLACE FUNCTION publicidad.distancia_metros(
  lat1 NUMERIC, lon1 NUMERIC, lat2 NUMERIC, lon2 NUMERIC) RETURNS INTEGER AS $$
  SELECT round(2 * 6371008.8 * asin(sqrt(least(1,
           power(sin(radians((lat2 - lat1)::float8) / 2), 2)
           + cos(radians(lat1::float8)) * cos(radians(lat2::float8))
             * power(sin(radians((lon2 - lon1)::float8) / 2), 2)))))::integer
$$ LANGUAGE sql IMMUTABLE PARALLEL SAFE;

CREATE OR REPLACE FUNCTION publicidad.fn_pub_compra_sucursal() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'UPDATE' THEN
    IF NEW.sucursal_socio_id IS DISTINCT FROM OLD.sucursal_socio_id THEN
      RAISE EXCEPTION 'R-PUB-17: la compra % no cambia de sucursal', OLD.id;
    END IF;
    RETURN NEW;
  END IF;
  IF NEW.sucursal_socio_id IS NOT NULL AND NOT EXISTS (
       SELECT 1 FROM publicidad.sucursal_socio s
        WHERE s.id = NEW.sucursal_socio_id AND s.socio_comercial_id = NEW.socio_comercial_id
          AND s.estado = 'ACTIVA') THEN
    RAISE EXCEPTION 'R-PUB-17: la sucursal % no entrega esta compra', NEW.sucursal_socio_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_compra_a_aliado_sucursal
  BEFORE INSERT OR UPDATE ON publicidad.compra_a_aliado
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_compra_sucursal();

-- R-PUB-35 · el representante reemplazado queda anotado en la misma escritura, venga de donde venga el cambio.
CREATE OR REPLACE FUNCTION publicidad.fn_pub_representante_reemplazado() RETURNS trigger AS $$
BEGIN
  INSERT INTO publicidad.representante_legal_anterior (socio_comercial_id, representante_id, reemplazado_en)
  VALUES (OLD.id, OLD.representante_legal_id, now());
  RETURN NULL;
END $$ LANGUAGE plpgsql SET search_path = pg_catalog, pg_temp;

CREATE TRIGGER tg_representante_reemplazado
  AFTER UPDATE OF representante_legal_id ON publicidad.socio_comercial
  FOR EACH ROW WHEN (OLD.representante_legal_id IS NOT NULL
                     AND NEW.representante_legal_id IS DISTINCT FROM OLD.representante_legal_id)
  EXECUTE FUNCTION publicidad.fn_pub_representante_reemplazado();

-- R-PUB-35 · quien es parte del negocio, para la base: su representante legal, el de hoy o cualquiera anterior, y quien tiene un
-- vinculo activo. Quien es o fue dueno lo dice el servidor (`VinculosConElNegocio`), que compara el documento con kyc.
CREATE OR REPLACE FUNCTION publicidad.es_parte_del_negocio(p_socio UUID, p_usuario UUID) RETURNS BOOLEAN AS $$
  SELECT EXISTS (SELECT 1 FROM publicidad.socio_comercial s
                  WHERE s.id = p_socio AND s.representante_legal_id = p_usuario)
      OR EXISTS (SELECT 1 FROM publicidad.cribado_de_socio c
                  WHERE c.socio_comercial_id = p_socio AND c.representante_id = p_usuario)
      OR EXISTS (SELECT 1 FROM publicidad.representante_socio_comercial r
                  WHERE r.socio_comercial_id = p_socio AND r.usuario_id = p_usuario AND r.estado = 'ACTIVO')
      OR EXISTS (SELECT 1 FROM publicidad.representante_legal_anterior a
                  WHERE a.socio_comercial_id = p_socio AND a.representante_id = p_usuario)
$$ LANGUAGE sql STABLE;

-- R-PUB-35 · un negocio con una coincidencia confirmada que cumplimiento no libero.
CREATE OR REPLACE FUNCTION publicidad.negocio_frenado(p_socio UUID) RETURNS BOOLEAN AS $$
  SELECT EXISTS (SELECT 1 FROM publicidad.cribado_de_socio c
                  WHERE c.socio_comercial_id = p_socio AND c.resultado = 'CONFIRMADA' AND c.liberado_en IS NULL)
      -- o confirmada sin que aca haya un control que la respalde (condicion 168)
      OR EXISTS (SELECT 1 FROM publicidad.coincidencia_por_aclarar m
                  WHERE m.socio_comercial_id = p_socio AND m.estado = 'ABIERTA')
$$ LANGUAGE sql STABLE PARALLEL SAFE;

ALTER TABLE publicidad.cribado_de_socio
  ADD CONSTRAINT ck_cribado_de_socio_liberado CHECK (
      (liberado_en IS NULL AND liberado_por IS NULL)
   OR (liberado_en IS NOT NULL AND liberado_por IS NOT NULL AND resultado = 'CONFIRMADA'
       -- la libera otra persona; vacio solo si el aviso que la confirmo no decia quien fue
       AND liberado_por IS DISTINCT FROM resuelto_por));

-- R-PUB-35 · la marca nace abierta y se aclara una vez. A mano la levanta otra persona, sin relacion con el negocio.
ALTER TABLE publicidad.coincidencia_por_aclarar
  ADD CONSTRAINT ck_coincidencia_por_aclarar_cierre CHECK (
      (estado = 'ABIERTA') = (aclarada_en IS NULL)
  AND (estado = 'LIBERADA') = (aclarada_por IS NOT NULL)
  AND (aclarada_por IS NULL OR aclarada_por IS DISTINCT FROM confirmada_por));

CREATE OR REPLACE FUNCTION publicidad.fn_pub_coincidencia_por_aclarar() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    IF NEW.estado <> 'ABIERTA' THEN
      RAISE EXCEPTION 'R-PUB-35: una coincidencia por aclarar nace abierta' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
  END IF;
  IF OLD.estado <> 'ABIERTA'
     OR (to_jsonb(NEW) - 'estado' - 'aclarada_por' - 'aclarada_en')
        <> (to_jsonb(OLD) - 'estado' - 'aclarada_por' - 'aclarada_en') THEN
    RAISE EXCEPTION 'R-PUB-35: la coincidencia por aclarar % se aclara una vez y no se reescribe', OLD.cribado_id
      USING ERRCODE = 'check_violation';
  END IF;
  IF NEW.aclarada_por IS NOT NULL AND publicidad.es_parte_del_negocio(OLD.socio_comercial_id, NEW.aclarada_por) THEN
    RAISE EXCEPTION 'R-PUB-35: quien es parte del negocio no libera su coincidencia %', OLD.cribado_id
      USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_coincidencia_por_aclarar
  BEFORE INSERT OR UPDATE ON publicidad.coincidencia_por_aclarar
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_coincidencia_por_aclarar();

-- ALR-50 · controles de un negocio confirmados sin respaldo y todavia abiertos: cuantos y desde cuando, nunca de quien.
CREATE OR REPLACE FUNCTION fn_ops_coincidencias_por_aclarar()
RETURNS TABLE (cuantos BIGINT, desde TIMESTAMPTZ) AS $$
  SELECT count(*), min(m.recibida_en)
    FROM publicidad.coincidencia_por_aclarar m
   WHERE m.estado = 'ABIERTA'
$$ LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp SET row_security = off;
REVOKE ALL ON FUNCTION fn_ops_coincidencias_por_aclarar() FROM PUBLIC;
-- El rol de las alarmas llega con E6; sin el, la funcion queda para el dueño del esquema.
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'rol_alarmas') THEN
    GRANT EXECUTE ON FUNCTION fn_ops_coincidencias_por_aclarar() TO rol_alarmas;
  END IF;
END $$;

CREATE INDEX IF NOT EXISTS ix_cribado_de_socio_abiertos
  ON publicidad.cribado_de_socio (creado_en, cribado_id)
  WHERE resultado = 'COINCIDENCIA_POTENCIAL' OR (resultado = 'CONFIRMADA' AND liberado_en IS NULL);

-- Un control se resuelve una vez y se libera una vez; lo demas de la fila no cambia. Borrar, ningun servicio puede.
CREATE OR REPLACE FUNCTION publicidad.fn_pub_cribado_de_socio_transicion() RETURNS trigger AS $$
BEGIN
  IF (to_jsonb(NEW) - 'resultado' - 'resuelto_por' - 'resuelto_en' - 'liberado_por' - 'liberado_en')
     <> (to_jsonb(OLD) - 'resultado' - 'resuelto_por' - 'resuelto_en' - 'liberado_por' - 'liberado_en') THEN
    RAISE EXCEPTION 'R-PUB-35: el control en listas % no se reescribe', OLD.cribado_id USING ERRCODE = 'check_violation';
  END IF;
  IF OLD.resultado = 'COINCIDENCIA_POTENCIAL' AND NEW.resultado IN ('CONFIRMADA', 'DESCARTADA')
     AND NEW.resuelto_en IS NOT NULL AND NEW.liberado_en IS NULL THEN
    IF publicidad.es_parte_del_negocio(OLD.socio_comercial_id, NEW.resuelto_por) THEN
      RAISE EXCEPTION 'R-PUB-35: quien es parte del negocio no resuelve su coincidencia %', OLD.cribado_id
        USING ERRCODE = 'check_violation';
    END IF;
  ELSIF OLD.resultado = 'CONFIRMADA' AND OLD.liberado_en IS NULL AND NEW.liberado_en IS NOT NULL
     AND (NEW.resultado, NEW.resuelto_por, NEW.resuelto_en) IS NOT DISTINCT FROM (OLD.resultado, OLD.resuelto_por, OLD.resuelto_en) THEN
    IF publicidad.es_parte_del_negocio(OLD.socio_comercial_id, NEW.liberado_por) THEN
      RAISE EXCEPTION 'R-PUB-35: quien es parte del negocio no libera su coincidencia %', OLD.cribado_id
        USING ERRCODE = 'check_violation';
    END IF;
  ELSE
    RAISE EXCEPTION 'R-PUB-35: el control en listas % ya esta %; no cambia mas', OLD.cribado_id, OLD.resultado
      USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_cribado_de_socio_transicion
  BEFORE UPDATE ON publicidad.cribado_de_socio
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_cribado_de_socio_transicion();

-- Todo control que se apoya en el expediente o en un beneficiario queda en la lista, lo escriba quien lo escriba.
CREATE OR REPLACE FUNCTION publicidad.fn_pub_anotar_cribado_del_expediente() RETURNS trigger AS $$
BEGIN
  IF NEW.cribado_id IS NOT NULL AND NEW.resultado_cribado IS NOT NULL THEN
    INSERT INTO publicidad.cribado_de_socio
        (socio_comercial_id, cribado_id, sobre, nombre, documento, representante_id, resultado, listas_simuladas, creado_en)
    SELECT s.id, NEW.cribado_id, 'NEGOCIO', s.razon_social, s.numero_documento, s.representante_legal_id,
           NEW.resultado_cribado, NEW.listas_simuladas, now()
      FROM publicidad.socio_comercial s WHERE s.id = NEW.socio_comercial_id
    ON CONFLICT DO NOTHING;
  END IF;
  RETURN NULL;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_expediente_kyb_socio_anotar_cribado
  AFTER INSERT OR UPDATE ON publicidad.expediente_kyb_socio
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_anotar_cribado_del_expediente();

CREATE OR REPLACE FUNCTION publicidad.fn_pub_anotar_cribado_del_beneficiario() RETURNS trigger AS $$
BEGIN
  IF NEW.cribado_id IS NOT NULL AND NEW.resultado_cribado IS NOT NULL THEN
    INSERT INTO publicidad.cribado_de_socio
        (socio_comercial_id, cribado_id, sobre, nombre, documento, resultado, listas_simuladas, creado_en)
    VALUES (NEW.socio_comercial_id, NEW.cribado_id, 'BENEFICIARIO', NEW.nombre, NEW.documento, NEW.resultado_cribado,
            NEW.listas_simuladas, now())
    ON CONFLICT DO NOTHING;
  END IF;
  RETURN NULL;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_beneficiario_final_socio_anotar_cribado
  AFTER INSERT OR UPDATE ON publicidad.beneficiario_final_socio
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_anotar_cribado_del_beneficiario();

-- Migracion: los controles de antes, tambien los que un cambio de dueno o de representante ya habia borrado del expediente.
INSERT INTO publicidad.cribado_de_socio
    (socio_comercial_id, cribado_id, sobre, nombre, documento, representante_id, resultado, listas_simuladas, resuelto_por,
     resuelto_en, creado_en, liberado_por, liberado_en)
SELECT s.id, c.id, CASE WHEN b.id IS NULL THEN 'NEGOCIO' ELSE 'BENEFICIARIO' END, coalesce(b.nombre, s.razon_social),
       coalesce(b.documento, s.numero_documento), CASE WHEN b.id IS NULL THEN c.usuario_id END, c.resultado,
       c.listas_simuladas, c.resuelto_por, c.resuelto_en, c.creado_en, c.liberado_por, c.liberado_en
  FROM cumplimiento.cribado_contraparte c
  JOIN publicidad.socio_comercial s ON s.id = c.referencia_id
  LEFT JOIN LATERAL (SELECT x.id, x.nombre, x.documento FROM publicidad.beneficiario_final_socio x
                      WHERE x.cribado_id = c.id ORDER BY x.declarado_en LIMIT 1) b ON TRUE
ON CONFLICT DO NOTHING;

-- La decision: ni frenado, ni con algo sin resolver, ni por alguien del negocio, ni por quien resolvio la coincidencia.
CREATE OR REPLACE FUNCTION publicidad.fn_pub_expediente_sin_freno() RETURNS trigger AS $$
BEGIN
  IF NEW.resuelto_por IS NOT NULL AND NEW.resuelto_por IS DISTINCT FROM OLD.resuelto_por
     AND publicidad.es_parte_del_negocio(NEW.socio_comercial_id, NEW.resuelto_por) THEN
    RAISE EXCEPTION 'R-PUB-35: quien es parte del negocio no decide su expediente %', NEW.id
      USING ERRCODE = 'check_violation';
  END IF;
  IF NEW.estado = 'APROBADO' AND OLD.estado IS DISTINCT FROM 'APROBADO' THEN
    IF EXISTS (SELECT 1 FROM publicidad.cribado_de_socio c
                WHERE c.socio_comercial_id = NEW.socio_comercial_id
                  AND (c.resultado = 'COINCIDENCIA_POTENCIAL'
                       OR (c.resultado = 'CONFIRMADA' AND c.liberado_en IS NULL)))
       OR publicidad.negocio_frenado(NEW.socio_comercial_id) THEN
      RAISE EXCEPTION 'R-PUB-35: el expediente % tiene una coincidencia sin resolver o sin liberar', NEW.id
        USING ERRCODE = 'check_violation';
    END IF;
    IF EXISTS (SELECT 1 FROM publicidad.cribado_de_socio c
                WHERE c.socio_comercial_id = NEW.socio_comercial_id
                  AND NEW.resuelto_por IN (c.resuelto_por, c.liberado_por))
       OR EXISTS (SELECT 1 FROM publicidad.coincidencia_por_aclarar m
                   WHERE m.socio_comercial_id = NEW.socio_comercial_id
                     AND NEW.resuelto_por IN (m.confirmada_por, m.aclarada_por)) THEN
      RAISE EXCEPTION 'R-PUB-35: quien resolvio una coincidencia del expediente % no lo aprueba', NEW.id
        USING ERRCODE = 'check_violation';
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_expediente_kyb_socio_sin_freno
  BEFORE UPDATE ON publicidad.expediente_kyb_socio
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_expediente_sin_freno();

-- R-PUB-33 · la sucursal que se le da a un usuario existe y es de SU negocio (E3, sobre la tabla de E7).
ALTER TABLE publicidad.sucursal_usuario_socio
  ADD CONSTRAINT fk_sucursal_usuario_socio_sucursal
  FOREIGN KEY (sucursal_id) REFERENCES publicidad.sucursal_socio (id);

CREATE OR REPLACE FUNCTION publicidad.fn_pub_sucursal_del_mismo_socio() RETURNS trigger AS $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM publicidad.representante_socio_comercial r
                   JOIN publicidad.sucursal_socio s ON s.socio_comercial_id = r.socio_comercial_id
                  WHERE r.id = NEW.representante_socio_comercial_id AND s.id = NEW.sucursal_id) THEN
    RAISE EXCEPTION 'R-PUB-33: la sucursal % no es del negocio de ese usuario', NEW.sucursal_id
      USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_sucursal_usuario_socio_mismo_socio
  BEFORE INSERT OR UPDATE OF sucursal_id, representante_socio_comercial_id ON publicidad.sucursal_usuario_socio
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_sucursal_del_mismo_socio();

-- R-PUB-12 · solo vende un negocio verificado (E3): con el expediente KYB APROBADO. Un socio ACTIVO anterior a la Ola 2, sin
-- expediente, no aparece en la tienda ni se le compra hasta que lo complete. La usan la tienda y la compra.
CREATE OR REPLACE FUNCTION publicidad.socio_verificado(p_socio UUID) RETURNS BOOLEAN AS $$
  SELECT EXISTS (SELECT 1 FROM publicidad.expediente_kyb_socio e
                  WHERE e.socio_comercial_id = p_socio AND e.estado = 'APROBADO')
     AND NOT publicidad.negocio_frenado(p_socio) -- R-PUB-35: frenado por cumplimiento, no vende
$$ LANGUAGE sql STABLE PARALLEL SAFE;

-- R-PUB-08 · cancelar primero deja su pedido escrito: con el pedido hecho, la entrega no se confirma (E3, CU-139).
ALTER TABLE publicidad.compra_a_aliado
  ADD CONSTRAINT ck_compra_a_aliado_cancelacion CHECK (
      cancelacion_pedida_en IS NULL OR estado IN ('RETENIDA', 'LIBERADA')),
  ADD CONSTRAINT ck_compra_a_aliado_intentos CHECK (intentos_de_cierre IS NULL OR intentos_de_cierre >= 0);

CREATE INDEX IF NOT EXISTS ix_compra_a_aliado_cancelandose
  ON publicidad.compra_a_aliado (cancelacion_pedida_en)
  WHERE estado = 'RETENIDA' AND cancelacion_pedida_en IS NOT NULL;

-- Las cerradas sin cargo que se vuelven a mirar, por si nucleo aparto su saldo tarde (E3, CU-139).
CREATE INDEX IF NOT EXISTS ix_compra_a_aliado_por_revisar
  ON publicidad.compra_a_aliado (proximo_intento_en)
  WHERE estado = 'RECHAZADA' AND proximo_intento_en IS NOT NULL;

-- R-PUB-18 · fotos adicionales (E3, CU-147). El lugar es unico y se revisa al cerrar la transaccion: reordenar mueve
-- varias filas y el estado intermedio repite lugares. Quitar es una baja logica (ningun servicio tiene DELETE): la
-- quitada libera su lugar, y por eso es una exclusion parcial y no un UNIQUE.
ALTER TABLE publicidad.publicacion_imagen
  ADD CONSTRAINT ck_publicacion_imagen_orden CHECK (orden BETWEEN 1 AND 9);

ALTER TABLE publicidad.publicacion_imagen
  ADD CONSTRAINT uq_publicacion_imagen_orden
  EXCLUDE USING btree (publicacion_comercial_id WITH =, orden WITH =) WHERE (quitada_en IS NULL)
  DEFERRABLE INITIALLY DEFERRED;

-- R-PUB-19 · un guardado por persona y publicacion (E3, CU-169). Quitarlo es una baja logica; guardar de nuevo la revive.
ALTER TABLE publicidad.publicacion_guardada
  ADD CONSTRAINT uq_publicacion_guardada_persona UNIQUE (usuario_id, publicacion_comercial_id);

CREATE INDEX IF NOT EXISTS ix_publicacion_guardada_lista
  ON publicidad.publicacion_guardada (usuario_id, guardada_en DESC, id DESC) WHERE quitada_en IS NULL;

-- R-PUB-20 · el codigo y las claves de una compra son del sistema: ni quien compro ni el negocio los leen de la base. No
-- llevan usuario_id, asi que el recorrido de politicas por titular no las alcanza (regla 90.1.3, denegar por omision).
DO $$
DECLARE
  t TEXT;
BEGIN
  FOREACH t IN ARRAY ARRAY['codigo_de_entrega', 'compra_a_aliado_operacion'] LOOP
    EXECUTE format('ALTER TABLE publicidad.%I ENABLE ROW LEVEL SECURITY', t);
    EXECUTE format('ALTER TABLE publicidad.%I FORCE ROW LEVEL SECURITY', t);
    EXECUTE format('DROP POLICY IF EXISTS pol_%s_sistema ON publicidad.%I', t, t);
    EXECUTE format('CREATE POLICY pol_%s_sistema ON publicidad.%I FOR ALL TO rol_aplicacion '
                   'USING (fn_seg_es_sistema()) WITH CHECK (fn_seg_es_sistema())', t, t);
  END LOOP;
END $$;

-- R-PUB-20 · un codigo de entrega vigente por compra (E3, CU-167); usado o anulado es terminal.
ALTER TABLE publicidad.codigo_de_entrega
  ADD CONSTRAINT ck_codigo_de_entrega_vigencia CHECK (vence_en > emitido_en),
  ADD CONSTRAINT ck_codigo_de_entrega_cierre CHECK (usado_en IS NULL OR anulado_en IS NULL),
  ADD CONSTRAINT ck_codigo_de_entrega_hash CHECK (codigo_hash ~ '^[0-9a-f]{64}$');

CREATE UNIQUE INDEX IF NOT EXISTS uq_codigo_de_entrega_vigente
  ON publicidad.codigo_de_entrega (compra_a_aliado_id)
  WHERE usado_en IS NULL AND anulado_en IS NULL;

CREATE OR REPLACE FUNCTION publicidad.fn_pub_codigo_terminal() RETURNS trigger AS $$
BEGIN
  IF OLD.usado_en IS NOT NULL OR OLD.anulado_en IS NOT NULL
     OR NEW.compra_a_aliado_id IS DISTINCT FROM OLD.compra_a_aliado_id
     OR NEW.codigo_hash IS DISTINCT FROM OLD.codigo_hash
     OR NEW.emitido_en IS DISTINCT FROM OLD.emitido_en
     OR NEW.vence_en IS DISTINCT FROM OLD.vence_en
     OR NEW.intentos < OLD.intentos THEN
    RAISE EXCEPTION 'R-PUB-20: el codigo % ya se cerro o no admite ese cambio', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_codigo_de_entrega_terminal
  BEFORE UPDATE ON publicidad.codigo_de_entrega
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_codigo_terminal();

-- R-PUB-21 · nadie cobra sin el codigo de quien compro (E3, CU-167). Las confirmadas antes de esta regla no se tocan: el
-- trigger mira la TRANSICION.
CREATE OR REPLACE FUNCTION publicidad.fn_pub_entrega_con_codigo() RETURNS trigger AS $$
BEGIN
  IF NEW.estado = 'ENTREGA_CONFIRMADA' AND OLD.estado IS DISTINCT FROM 'ENTREGA_CONFIRMADA'
     AND (NEW.entregada_en IS NULL OR NEW.entregada_por IS NULL
          OR (NEW.reclamo_decision IS DISTINCT FROM 'NEGOCIO'
              AND NOT EXISTS (SELECT 1 FROM publicidad.codigo_de_entrega c
                               WHERE c.compra_a_aliado_id = NEW.id AND c.usado_en IS NOT NULL))) THEN
    RAISE EXCEPTION 'R-PUB-21: la compra % no tiene un codigo de entrega usado', NEW.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_compra_a_aliado_entrega_con_codigo
  BEFORE UPDATE OF estado ON publicidad.compra_a_aliado
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_entrega_con_codigo();

-- R-PUB-22 · la version de un vinculo (CU-145): el que consume el aviso se queda con la mayor, asi que solo puede subir.
-- La pone la base para que ningun camino de escritura se la olvide. `version_difundida` es la ultima que se aviso.
CREATE OR REPLACE FUNCTION publicidad.fn_pub_version_de_miembro() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    NEW.version := 1;
    NEW.version_difundida := NULL;
  ELSIF NEW.rol IS DISTINCT FROM OLD.rol OR NEW.estado IS DISTINCT FROM OLD.estado
        OR NEW.alcance_sucursales IS DISTINCT FROM OLD.alcance_sucursales
        OR coalesce(NEW.version, 0) = coalesce(OLD.version, 0) + 1 THEN
    -- Cambiar solo los permisos o las sucursales tambien la sube; lo pide quien edita, y siempre es de a uno.
    NEW.version := coalesce(OLD.version, 0) + 1;
  ELSIF NEW.version IS DISTINCT FROM OLD.version THEN
    RAISE EXCEPTION 'R-PUB-22: la version del vinculo % solo sube', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_representante_socio_version
  BEFORE INSERT OR UPDATE ON publicidad.representante_socio_comercial
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_version_de_miembro();

CREATE INDEX IF NOT EXISTS ix_representante_socio_sin_difundir
  ON publicidad.representante_socio_comercial (id)
  WHERE rol IS NOT NULL AND (version_difundida IS NULL OR version_difundida < coalesce(version, 0));

-- R-PUB-44 · un solo toque cobrado por vista servida
-- La base pone la vista en `vista_cobrada` cuando el toque cuesta, y el índice no deja otra. Los toques de antes quedan en
-- NULL: podía haber varios cobrados sobre la misma vista, y `clic_anuncio` es de solo agregar.
CREATE OR REPLACE FUNCTION publicidad.fn_pub_vista_cobrada() RETURNS trigger AS $$
BEGIN
  NEW.vista_cobrada := CASE WHEN NEW.costo > 0 THEN NEW.impresion_id END;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_clic_anuncio_vista_cobrada ON clic_anuncio;
CREATE TRIGGER tg_clic_anuncio_vista_cobrada
  BEFORE INSERT ON clic_anuncio
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_vista_cobrada();

CREATE UNIQUE INDEX IF NOT EXISTS uq_clic_anuncio_vista_cobrada
  ON clic_anuncio (vista_cobrada)
  WHERE vista_cobrada IS NOT NULL;

-- R-PUB-40 · las líneas de la factura suman su total, en su moneda
-- Diferido: la factura y sus líneas se escriben en sentencias distintas de la misma transacción. Se dispara al
-- insertar cualquiera de las dos, así una línea agregada después a una factura emitida tampoco pasa.
CREATE OR REPLACE FUNCTION fn_pub_factura_cuadra() RETURNS trigger AS $$
DECLARE
  v_factura UUID;
  v_total   NUMERIC;
  v_moneda  TEXT;
  v_lineas  NUMERIC;
  v_otras   INT;
BEGIN
  IF TG_TABLE_NAME = 'factura_publicidad' THEN
    v_factura := NEW.id;
  ELSE
    v_factura := NEW.factura_publicidad_id;
  END IF;
  SELECT monto_total, moneda INTO v_total, v_moneda
    FROM publicidad.factura_publicidad WHERE id = v_factura;
  SELECT COALESCE(SUM(monto), 0), count(*) FILTER (WHERE moneda <> v_moneda)
    INTO v_lineas, v_otras
    FROM publicidad.linea_factura_publicidad WHERE factura_publicidad_id = v_factura;
  IF v_lineas IS DISTINCT FROM v_total OR v_otras > 0 THEN
    RAISE EXCEPTION 'R-PUB-40: las lineas de la factura % suman % y su total es % (% en otra moneda)',
                    v_factura, v_lineas, v_total, v_otras;
  END IF;
  RETURN NULL;
END $$ LANGUAGE plpgsql;

CREATE CONSTRAINT TRIGGER tg_factura_publicidad_cuadra
  AFTER INSERT ON factura_publicidad
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW EXECUTE FUNCTION fn_pub_factura_cuadra();

CREATE CONSTRAINT TRIGGER tg_linea_factura_publicidad_cuadra
  AFTER INSERT ON linea_factura_publicidad
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW EXECUTE FUNCTION fn_pub_factura_cuadra();

-- R-PUB-41 · un comprobante fiscal respalda una sola factura de publicidad
CREATE UNIQUE INDEX IF NOT EXISTS uq_factura_publicidad_comprobante
  ON factura_publicidad (factura_electronica_id)
  WHERE factura_electronica_id IS NOT NULL;

-- R-PUB-42 · el comprobante dice lo mismo que la factura que respalda
-- La base es la única que ve los dos lados: `publicidad` no lee las tablas de `tarifas`. SECURITY DEFINER por eso. El
-- comprobante que no se encuentra se rechaza igual: no se da por bueno lo que no se pudo comparar.
CREATE OR REPLACE FUNCTION publicidad.fn_pub_comprobante_coincide() RETURNS trigger AS $$
BEGIN
  IF NEW.factura_electronica_id IS NOT NULL AND NOT EXISTS (
       SELECT 1 FROM tarifas.factura_electronica e
        WHERE e.id = NEW.factura_electronica_id
          AND e.monto_total = NEW.monto_total
          AND e.moneda = NEW.moneda
          AND e.estado_fiscal NOT IN ('ANULADA', 'RECHAZADA')) THEN
    RAISE EXCEPTION 'R-PUB-42: el comprobante % no respalda la factura %: importe, moneda o estado',
                    NEW.factura_electronica_id, NEW.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp;

DROP TRIGGER IF EXISTS tg_factura_publicidad_comprobante ON factura_publicidad;
CREATE TRIGGER tg_factura_publicidad_comprobante
  BEFORE INSERT ON factura_publicidad
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_pub_comprobante_coincide();

-- R-PUB-50 · solo se factura un mes terminado, según el reloj de la base
-- Con una hora de margen: una vista empezada a las 23:59 puede guardarse después de la medianoche. No mira las facturas
-- que ya están: rige para las nuevas.
CREATE OR REPLACE FUNCTION fn_pub_mes_terminado() RETURNS trigger AS $$
BEGIN
  IF now() < (((NEW.periodo || '-01')::date + INTERVAL '1 month') AT TIME ZONE 'America/La_Paz') + INTERVAL '1 hour' THEN
    RAISE EXCEPTION 'R-PUB-50: el mes % todavía no terminó; lo que se consuma después no se cobraría', NEW.periodo;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_factura_publicidad_mes_terminado ON factura_publicidad;
CREATE TRIGGER tg_factura_publicidad_mes_terminado
  BEFORE INSERT ON factura_publicidad
  FOR EACH ROW EXECUTE FUNCTION fn_pub_mes_terminado();

-- R-PUB-51 · cada línea dice de qué mes es lo que cobra, y ese mes no es posterior al de su factura
-- Lo que quedó afuera de una factura entra en la siguiente con su mes, sin tocar la anterior. Por eso la misma campaña
-- puede tener dos líneas en una factura: el índice viejo no lo admitía.
DROP INDEX IF EXISTS publicidad.uq_linea_factura_publicidad_campana_publicitaria_id_fa_2fbd9f;

CREATE OR REPLACE FUNCTION fn_pub_linea_con_periodo() RETURNS trigger AS $$
DECLARE
  v_periodo TEXT;
BEGIN
  SELECT periodo INTO v_periodo FROM publicidad.factura_publicidad WHERE id = NEW.factura_publicidad_id;
  NEW.periodo_consumo := coalesce(NEW.periodo_consumo, v_periodo);
  IF NEW.periodo_consumo !~ '^[0-9]{4}-(0[1-9]|1[0-2])$' OR NEW.periodo_consumo > v_periodo THEN
    RAISE EXCEPTION 'R-PUB-51: la línea es de % y su factura de %', NEW.periodo_consumo, v_periodo;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_linea_factura_publicidad_periodo ON linea_factura_publicidad;
CREATE TRIGGER tg_linea_factura_publicidad_periodo
  BEFORE INSERT ON linea_factura_publicidad
  FOR EACH ROW EXECUTE FUNCTION fn_pub_linea_con_periodo();

-- R-PUB-52 · la cuenta por cobrar de una factura de publicidad cobra lo que dice la factura
-- La base es la única que ve los dos lados: `erp` no lee las tablas de `publicidad`. SECURITY DEFINER por eso. No compara
-- al anunciante: los dos servicios todavía no comparten su identidad.
CREATE OR REPLACE FUNCTION erp.fn_ctb_cuenta_de_publicidad() RETURNS trigger AS $$
BEGIN
  IF NEW.origen_tipo = 'FACTURA_PUBLICIDAD' AND NOT EXISTS (
       SELECT 1 FROM publicidad.factura_publicidad f
        WHERE f.id = NEW.origen_id AND f.monto_total = NEW.monto AND f.moneda = NEW.moneda) THEN
    RAISE EXCEPTION 'R-PUB-52: la cuenta por cobrar no coincide con la factura de publicidad %: no existe, u otro importe o moneda',
                    NEW.origen_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp;

DROP TRIGGER IF EXISTS tg_cuenta_por_cobrar_publicidad ON cuenta_por_cobrar;
CREATE TRIGGER tg_cuenta_por_cobrar_publicidad
  BEFORE INSERT ON cuenta_por_cobrar
  FOR EACH ROW EXECUTE FUNCTION erp.fn_ctb_cuenta_de_publicidad();
-- R-PUB-54 · la declaracion de no tener relacion vale como mucho un año; que deje de valer al cambiar el representante lo
-- decide la consulta, contra representante_legal_anterior.
ALTER TABLE declaracion_sin_vinculo DROP CONSTRAINT IF EXISTS ck_declaracion_sin_vinculo_vigencia;
ALTER TABLE declaracion_sin_vinculo
  ADD CONSTRAINT ck_declaracion_sin_vinculo_vigencia
    CHECK (vence_en > declarada_en AND vence_en <= declarada_en + interval '1 year');
-- R-PUB-53 · la factura no se toca: se corrige con una nota por su total, entre dos personas
ALTER TABLE nota_credito_publicidad
  ADD CONSTRAINT ck_nota_credito_publicidad_segregacion CHECK (resuelta_por IS NULL OR resuelta_por <> solicitada_por);
ALTER TABLE nota_credito_publicidad
  ADD CONSTRAINT ck_nota_credito_publicidad_resolucion
    CHECK ((estado = 'PENDIENTE') = (resuelta_por IS NULL) AND (resuelta_por IS NULL) = (resuelta_en IS NULL));
CREATE UNIQUE INDEX IF NOT EXISTS uq_nota_credito_publicidad_vigente
  ON nota_credito_publicidad (factura_publicidad_id)
  WHERE estado <> 'RECHAZADA';

CREATE OR REPLACE FUNCTION fn_pub_nota_de_credito() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    IF NEW.estado <> 'PENDIENTE' OR NOT EXISTS (
         SELECT 1 FROM publicidad.factura_publicidad f
          WHERE f.id = NEW.factura_publicidad_id AND f.monto_total = NEW.monto AND f.moneda = NEW.moneda
            AND f.estado <> 'COBRADA') THEN
      RAISE EXCEPTION 'R-PUB-53: la nota de la factura % nace pendiente y por su total', NEW.factura_publicidad_id
        USING ERRCODE = 'check_violation';
    END IF;
  ELSIF OLD.estado <> 'PENDIENTE'
     OR (NEW.id, NEW.factura_publicidad_id, NEW.motivo, NEW.monto, NEW.moneda, NEW.solicitada_por, NEW.solicitada_en)
        IS DISTINCT FROM
        (OLD.id, OLD.factura_publicidad_id, OLD.motivo, OLD.monto, OLD.moneda, OLD.solicitada_por, OLD.solicitada_en) THEN
    RAISE EXCEPTION 'R-PUB-53: la nota % ya no se modifica', OLD.id USING ERRCODE = 'check_violation';
  END IF;
  IF NEW.estado <> 'RECHAZADA' AND EXISTS (
       SELECT 1 FROM publicidad.cobro_de_factura_publicidad c
        WHERE c.factura_publicidad_id = NEW.factura_publicidad_id AND c.cobrado_en IS NOT NULL) THEN
    RAISE EXCEPTION 'R-PUB-53: la factura % ya tiene cobros', NEW.factura_publicidad_id
      USING ERRCODE = 'check_violation';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_nota_credito_publicidad ON nota_credito_publicidad;
CREATE TRIGGER tg_nota_credito_publicidad
  BEFORE INSERT OR UPDATE ON nota_credito_publicidad
  FOR EACH ROW EXECUTE FUNCTION fn_pub_nota_de_credito();
```

---

## R-ENL — Enlaces para compartir

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-ENL-01 | El código de un enlace es al azar, con forma fija, y no cambia nunca | Está impreso en un QR · ADR-088 | [[CU-185 Crear y administrar un enlace corto con su QR]] |
| R-ENL-02 | Un enlace solo redirige a un destino https con una propuesta aprobada de ese mismo enlace | OWASP, redirección abierta · regla 91.2 (invariante en la base) | [[CU-185 Crear y administrar un enlace corto con su QR]] |
| R-ENL-03 | Un destino fuera de la lista permitida lo aprueba otra persona, y una decisión tomada no cambia | Segregación de funciones | [[CU-185 Crear y administrar un enlace corto con su QR]] |
| R-ENL-04 | Un enlace tiene a lo sumo una propuesta de destino pendiente | Quien aprueba decide sobre una sola cosa | [[CU-185 Crear y administrar un enlace corto con su QR]] |
| R-ENL-05 | Una versión de página no se edita ni se borra; solo cambia de estado hacia adelante | Lo que vio el público se puede demostrar · ADR-089 | CU-186 Armar y publicar una página de enlaces |
| R-ENL-06 | Una página muestra solo una versión publicada suya, y su código no cambia | El enlace repartido no puede pasar a mostrar otra cosa | CU-186 Armar y publicar una página de enlaces |
| R-ENL-07 | Una página con destinos fuera de la lista la aprueba otra persona, y hay una sola esperando | Segregación de funciones | CU-186 Armar y publicar una página de enlaces |
| R-ENL-08 | Las aperturas se cuentan en una sola fila por recurso, día, tipo y robot | Contar no puede duplicar filas bajo concurrencia; no se guarda quién abrió | CU-187 Ver las estadísticas de enlaces y páginas |

```sql
-- R-ENL-01 · el codigo tiene forma fija (sin caracteres que se confunden) y no cambia.
ALTER TABLE publicidad.enlace_corto
  ADD CONSTRAINT ck_enlace_corto_codigo CHECK (codigo ~ '^[2-9A-HJ-NP-Za-km-z]{10}$');

CREATE OR REPLACE FUNCTION publicidad.fn_enl_enlace_coherente() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'UPDATE' AND (NEW.codigo, NEW.creado_por, NEW.creado_en)
     IS DISTINCT FROM (OLD.codigo, OLD.creado_por, OLD.creado_en) THEN
    RAISE EXCEPTION 'R-ENL-01: el enlace % no cambia de codigo ni de autor', OLD.id;
  END IF;
  -- R-ENL-02 · el destino vigente sale SIEMPRE de una propuesta aprobada de este enlace.
  IF NEW.destino_vigente IS NOT NULL
     AND (TG_OP = 'INSERT' OR NEW.destino_vigente IS DISTINCT FROM OLD.destino_vigente)
     AND NOT EXISTS (SELECT 1 FROM publicidad.propuesta_destino_enlace p
                      WHERE p.enlace_corto_id = NEW.id AND p.estado = 'APROBADA'
                        AND p.destino = NEW.destino_vigente) THEN
    RAISE EXCEPTION 'R-ENL-02: el destino del enlace % no esta aprobado', NEW.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_enlace_corto_coherente
  BEFORE INSERT OR UPDATE ON publicidad.enlace_corto
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_enl_enlace_coherente();

-- R-ENL-02 · con destino redirige o esta en pausa; sin destino, ninguna de las dos.
ALTER TABLE publicidad.enlace_corto
  ADD CONSTRAINT ck_enlace_corto_destino CHECK ((estado = 'SIN_DESTINO') = (destino_vigente IS NULL));
ALTER TABLE publicidad.propuesta_destino_enlace
  ADD CONSTRAINT ck_propuesta_destino_enlace_https CHECK (destino ~ '^https://[a-z0-9]');

-- R-ENL-03 · cuatro ojos: lo de la lista permitida se aprueba solo; lo demas, con otra persona.
ALTER TABLE publicidad.propuesta_destino_enlace
  ADD CONSTRAINT ck_propuesta_destino_enlace_cuatro_ojos CHECK (
        (via = 'LISTA_PERMITIDA' AND resuelta_por IS NULL AND estado = 'APROBADA')
     OR (via = 'OTRA_PERSONA' AND (
            (estado IN ('PENDIENTE', 'REEMPLAZADA') AND resuelta_por IS NULL)
         OR (estado IN ('APROBADA', 'RECHAZADA') AND resuelta_por IS NOT NULL
             AND resuelta_en IS NOT NULL AND resuelta_por <> propuesta_por)))),
  ADD CONSTRAINT ck_propuesta_destino_enlace_rechazo CHECK (
        estado <> 'RECHAZADA' OR length(btrim(coalesce(motivo_decision, ''))) > 0);

CREATE OR REPLACE FUNCTION publicidad.fn_enl_propuesta_decidida() RETURNS trigger AS $$
BEGIN
  IF OLD.estado <> 'PENDIENTE' THEN
    RAISE EXCEPTION 'R-ENL-03: la propuesta % ya esta %; no cambia mas', OLD.id, OLD.estado;
  END IF;
  IF (NEW.enlace_corto_id, NEW.destino, NEW.anfitrion, NEW.via, NEW.propuesta_por, NEW.propuesta_en)
     IS DISTINCT FROM
     (OLD.enlace_corto_id, OLD.destino, OLD.anfitrion, OLD.via, OLD.propuesta_por, OLD.propuesta_en) THEN
    RAISE EXCEPTION 'R-ENL-03: lo propuesto en % no se edita; se propone otro destino', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_propuesta_destino_enlace_decidida
  BEFORE UPDATE ON publicidad.propuesta_destino_enlace
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_enl_propuesta_decidida();

-- R-ENL-04 · una sola propuesta pendiente por enlace.
CREATE UNIQUE INDEX uq_propuesta_destino_enlace_pendiente
  ON publicidad.propuesta_destino_enlace (enlace_corto_id)
  WHERE estado = 'PENDIENTE';

-- R-ENL-05 · una version de pagina es inmutable: solo cambia de estado, y solo hacia adelante (CU-186).
ALTER TABLE publicidad.pagina_enlaces
  ADD CONSTRAINT ck_pagina_enlaces_codigo CHECK (codigo ~ '^[2-9A-HJ-NP-Za-km-z]{10}$');

CREATE OR REPLACE FUNCTION publicidad.fn_enl_version_inmutable() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'R-ENL-05: la version % no se borra', OLD.id;
  END IF;
  IF (NEW.pagina_enlaces_id, NEW.numero, NEW.contenido, NEW.via, NEW.restaurada_de, NEW.propuesta_por, NEW.propuesta_en)
     IS DISTINCT FROM
     (OLD.pagina_enlaces_id, OLD.numero, OLD.contenido, OLD.via, OLD.restaurada_de, OLD.propuesta_por, OLD.propuesta_en) THEN
    RAISE EXCEPTION 'R-ENL-05: la version % no se edita; se publica otra', OLD.id;
  END IF;
  IF OLD.estado = 'PENDIENTE' AND NEW.estado IN ('PUBLICADA', 'RECHAZADA', 'REEMPLAZADA') THEN
    RETURN NEW;
  END IF;
  IF OLD.estado = 'PUBLICADA' AND NEW.estado = 'REEMPLAZADA'
     AND (NEW.resuelta_por, NEW.resuelta_en, NEW.motivo_decision)
         IS NOT DISTINCT FROM (OLD.resuelta_por, OLD.resuelta_en, OLD.motivo_decision) THEN
    RETURN NEW;
  END IF;
  RAISE EXCEPTION 'R-ENL-05: la version % esta % y no pasa a %', OLD.id, OLD.estado, NEW.estado;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_version_pagina_enlaces_inmutable
  BEFORE UPDATE OR DELETE ON publicidad.version_pagina_enlaces
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_enl_version_inmutable();

-- R-ENL-06 · lo publicado es siempre una version PUBLICADA de la misma pagina; codigo y autor no cambian.
CREATE OR REPLACE FUNCTION publicidad.fn_enl_pagina_coherente() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'UPDATE' AND (NEW.codigo, NEW.creado_por, NEW.creado_en)
     IS DISTINCT FROM (OLD.codigo, OLD.creado_por, OLD.creado_en) THEN
    RAISE EXCEPTION 'R-ENL-06: la pagina % no cambia de codigo ni de autor', OLD.id;
  END IF;
  IF NEW.version_publicada_id IS NOT NULL AND NOT EXISTS (
       SELECT 1 FROM publicidad.version_pagina_enlaces v
        WHERE v.id = NEW.version_publicada_id AND v.pagina_enlaces_id = NEW.id AND v.estado = 'PUBLICADA') THEN
    RAISE EXCEPTION 'R-ENL-06: la pagina % solo muestra una version publicada suya', NEW.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_pagina_enlaces_coherente
  BEFORE INSERT OR UPDATE ON publicidad.pagina_enlaces
  FOR EACH ROW EXECUTE FUNCTION publicidad.fn_enl_pagina_coherente();

-- R-ENL-07 · cuatro ojos en las paginas, con la misma regla que los destinos (R-ENL-03).
ALTER TABLE publicidad.version_pagina_enlaces
  ADD CONSTRAINT ck_version_pagina_enlaces_cuatro_ojos CHECK (
        (via = 'LISTA_PERMITIDA' AND resuelta_por IS NULL AND estado IN ('PUBLICADA', 'REEMPLAZADA'))
     OR (via = 'OTRA_PERSONA' AND (
            (estado IN ('PENDIENTE', 'REEMPLAZADA') AND resuelta_por IS NULL)
         OR (estado IN ('PUBLICADA', 'RECHAZADA', 'REEMPLAZADA') AND resuelta_por IS NOT NULL
             AND resuelta_en IS NOT NULL AND resuelta_por <> propuesta_por)))),
  ADD CONSTRAINT ck_version_pagina_enlaces_rechazo CHECK (
        estado <> 'RECHAZADA' OR length(btrim(coalesce(motivo_decision, ''))) > 0);

CREATE UNIQUE INDEX uq_version_pagina_enlaces_numero
  ON publicidad.version_pagina_enlaces (pagina_enlaces_id, numero);
CREATE UNIQUE INDEX uq_version_pagina_enlaces_pendiente
  ON publicidad.version_pagina_enlaces (pagina_enlaces_id)
  WHERE estado = 'PENDIENTE';

-- R-ENL-08 · un contador por recurso, dia, tipo y robot.
CREATE UNIQUE INDEX uq_apertura_diaria
  ON publicidad.apertura_diaria (recurso_tipo, recurso_id, dia, tipo, robot);
```

---

## R-CHT — Conversaciones del marketplace

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-CHT-01 | El contenido de un mensaje (autor, lado, tipo, texto, ubicación, secuencia, id de cliente y fecha de envío) no se modifica: solo cambian la moderación, el borrado para todos y la purga por retención, que vacía el contenido una sola vez, nunca antes de `retener_hasta` (que es posterior al envío) ni con una denuncia `ABIERTA` sobre el mensaje | Evidencia para disputas (D16) · Regla 91.2 (invariante en la base) | [[CU-152 Enviar un mensaje al socio o al cliente]] · [[CU-157 Borrar un mensaje]] |
| R-CHT-02 | El contenido de un mensaje es coherente con su tipo: texto con texto, ubicación con latitud y longitud dentro de rango, imagen/instantánea/audio sin ubicación, sistema con texto; un mensaje purgado no tiene contenido | Integridad del modelo · D10 | [[CU-152 Enviar un mensaje al socio o al cliente]] |
| R-CHT-03 | El feed de eventos de una conversación es append-only y su versión es única por conversación | Entrega exactamente una vez percibida (ADR-071) | [[CU-153 Recibir mensajes en tiempo real y reanudar tras un corte]] |
| R-CHT-04 | Los contadores de una conversación (última secuencia y última versión) y las posiciones de entrega y lectura de cada participante nunca retroceden | Orden y reanudación (ADR-071) · Regla 96.3.2 (precondición en la escritura) | [[CU-153 Recibir mensajes en tiempo real y reanudar tras un corte]] |
| R-CHT-05 | Un adjunto se ata a un único mensaje, de la misma conversación y del mismo autor que lo subió, y una vez atado no cambia de mensaje | Regla 90.1.3 (objeto) · ADR-034 | [[CU-152 Enviar un mensaje al socio o al cliente]] |
| R-CHT-06 | Una conversación sólo se guarda en una carpeta de su mismo socio, y una carpeta no cambia de socio | Regla 96.3.2 (precondición en la escritura) · 96.5.4 (sin cruce entre organizaciones) | [[CU-155 Organizar la bandeja del socio en carpetas]] |
| R-CHT-07 | Un boleto de tiempo real se consume una sola vez, nunca vuelve a estar disponible, vence a más tardar 5 minutos después de emitido, no se consume ya vencido y no se emite con fecha futura (margen de reloj de 5 s) | ADR-071 (boleto de un uso) · Regla 90.1.11 | [[CU-153 Recibir mensajes en tiempo real y reanudar tras un corte]] |

```sql
-- R-CHT-01 · el contenido de un mensaje no se modifica (MKT Ola 3, CU-152/CU-157). Solo cambian
-- estado_moderacion, borrado_para_todos_en (una vez) y la purga por retencion, que vacia texto y
-- ubicacion junto con contenido_purgado_en (una vez), y solo con retener_hasta vencido y sin una
-- denuncia ABIERTA sobre el mensaje (D16: la evidencia de una disputa no se purga). Todo calificado
-- con su esquema.
CREATE OR REPLACE FUNCTION conversaciones.fn_cht_mensaje_inmutable() RETURNS trigger AS $$
DECLARE
  v_purga BOOLEAN := OLD.contenido_purgado_en IS NULL AND NEW.contenido_purgado_en IS NOT NULL;
BEGIN
  IF NEW.conversacion_id IS DISTINCT FROM OLD.conversacion_id
     OR NEW.secuencia IS DISTINCT FROM OLD.secuencia
     OR NEW.autor_id IS DISTINCT FROM OLD.autor_id
     OR NEW.lado IS DISTINCT FROM OLD.lado
     OR NEW.id_cliente IS DISTINCT FROM OLD.id_cliente
     OR NEW.tipo IS DISTINCT FROM OLD.tipo
     OR NEW.enviado_en IS DISTINCT FROM OLD.enviado_en
     OR NEW.retener_hasta IS DISTINCT FROM OLD.retener_hasta THEN
    RAISE EXCEPTION 'R-CHT-01: el mensaje % no cambia de autor, tipo ni lugar', OLD.id;
  END IF;
  IF OLD.contenido_purgado_en IS NOT NULL AND NEW.contenido_purgado_en IS DISTINCT FROM OLD.contenido_purgado_en THEN
    RAISE EXCEPTION 'R-CHT-01: el mensaje % ya fue purgado', OLD.id;
  END IF;
  IF OLD.borrado_para_todos_en IS NOT NULL AND NEW.borrado_para_todos_en IS DISTINCT FROM OLD.borrado_para_todos_en THEN
    RAISE EXCEPTION 'R-CHT-01: el mensaje % ya fue borrado para todos', OLD.id;
  END IF;
  IF v_purga THEN
    IF now() < OLD.retener_hasta THEN
      RAISE EXCEPTION 'R-CHT-01: el mensaje % se conserva hasta %', OLD.id, OLD.retener_hasta;
    END IF;
    IF EXISTS (SELECT 1 FROM conversaciones.denuncia_mensaje d
                WHERE d.mensaje_chat_id = OLD.id AND d.estado = 'ABIERTA') THEN
      RAISE EXCEPTION 'R-CHT-01: el mensaje % tiene una denuncia abierta y no se purga', OLD.id;
    END IF;
    IF NEW.texto IS NOT NULL OR NEW.latitud IS NOT NULL OR NEW.longitud IS NOT NULL
       OR NEW.etiqueta_ubicacion IS NOT NULL THEN
      RAISE EXCEPTION 'R-CHT-01: la purga del mensaje % vacia todo el contenido', OLD.id;
    END IF;
  ELSIF NEW.texto IS DISTINCT FROM OLD.texto
     OR NEW.latitud IS DISTINCT FROM OLD.latitud
     OR NEW.longitud IS DISTINCT FROM OLD.longitud
     OR NEW.etiqueta_ubicacion IS DISTINCT FROM OLD.etiqueta_ubicacion THEN
    RAISE EXCEPTION 'R-CHT-01: el contenido del mensaje % no se edita', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_mensaje_chat_inmutable
  BEFORE UPDATE ON conversaciones.mensaje_chat
  FOR EACH ROW EXECUTE FUNCTION conversaciones.fn_cht_mensaje_inmutable();

-- R-CHT-01 · la denuncia y la purga se serializan sobre la fila del mensaje (R1 N-1). Con READ
-- COMMITTED el EXISTS de la purga no ve una denuncia sin confirmar, y la FK de la denuncia solo toma
-- FOR KEY SHARE, compatible con el UPDATE de la purga. El FOR UPDATE de aca hace esperar a una de las
-- dos: si la purga gano, la denuncia se rechaza; si gano la denuncia, la purga re-evalua el EXISTS
-- con una instantanea nueva y se rechaza. Supuesto (ambiguedad R1-A1, a confirmar con Pablo): la
-- denuncia sobre un mensaje ya purgado se rechaza, porque no queda evidencia que revisar.
CREATE OR REPLACE FUNCTION conversaciones.fn_cht_denuncia_bloquea_purga() RETURNS trigger AS $$
DECLARE
  v_purgado TIMESTAMPTZ;
BEGIN
  IF TG_OP = 'UPDATE' THEN
    -- R2 H-1: la denuncia no se mueve de mensaje ni se reabre; solo ABIERTA -> PROCEDENTE/IMPROCEDENTE.
    -- Sin reabrir ni mover no hay forma de crear una ABIERTA nueva por UPDATE, asi que no hace falta
    -- el candado del mensaje (el INSERT es el unico camino que crea denuncias ABIERTAS).
    IF NEW.mensaje_chat_id IS DISTINCT FROM OLD.mensaje_chat_id
       OR NEW.denunciada_por IS DISTINCT FROM OLD.denunciada_por
       OR NEW.motivo IS DISTINCT FROM OLD.motivo THEN
      RAISE EXCEPTION 'R-CHT-01: la denuncia % no cambia de mensaje, denunciante ni motivo', OLD.id;
    END IF;
    IF OLD.estado <> 'ABIERTA' AND NEW.estado IS DISTINCT FROM OLD.estado THEN
      RAISE EXCEPTION 'R-CHT-01: la denuncia % ya esta resuelta (%) y no se reabre', OLD.id, OLD.estado;
    END IF;
    RETURN NEW;
  END IF;
  SELECT contenido_purgado_en INTO v_purgado FROM conversaciones.mensaje_chat
   WHERE id = NEW.mensaje_chat_id FOR UPDATE;
  IF v_purgado IS NOT NULL THEN
    RAISE EXCEPTION 'R-CHT-01: el mensaje % ya fue purgado y no admite denuncia', NEW.mensaje_chat_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_denuncia_mensaje_bloquea_purga
  BEFORE INSERT OR UPDATE ON conversaciones.denuncia_mensaje
  FOR EACH ROW EXECUTE FUNCTION conversaciones.fn_cht_denuncia_bloquea_purga();

-- R-CHT-01 · la retencion empieza despues del envio: un mensaje no nace ya vencido.
ALTER TABLE conversaciones.mensaje_chat
  ADD CONSTRAINT ck_mensaje_chat_retencion CHECK (retener_hasta > enviado_en);

-- R-CHT-02 · contenido coherente con el tipo. Un mensaje purgado no tiene contenido.
ALTER TABLE conversaciones.mensaje_chat
  ADD CONSTRAINT ck_mensaje_chat_contenido CHECK (
      (contenido_purgado_en IS NOT NULL
         AND texto IS NULL AND latitud IS NULL AND longitud IS NULL AND etiqueta_ubicacion IS NULL)
   OR (contenido_purgado_en IS NULL AND tipo IN ('TEXTO', 'SISTEMA')
         AND texto IS NOT NULL AND length(btrim(texto)) > 0
         AND latitud IS NULL AND longitud IS NULL AND etiqueta_ubicacion IS NULL)
   OR (contenido_purgado_en IS NULL AND tipo IN ('IMAGEN', 'INSTANTANEA', 'AUDIO')
         AND latitud IS NULL AND longitud IS NULL AND etiqueta_ubicacion IS NULL)
   OR (contenido_purgado_en IS NULL AND tipo = 'UBICACION'
         AND latitud IS NOT NULL AND longitud IS NOT NULL
         AND latitud BETWEEN -90 AND 90 AND longitud BETWEEN -180 AND 180));

-- R-CHT-04 · los contadores y las posiciones de lectura nunca retroceden.
CREATE OR REPLACE FUNCTION conversaciones.fn_cht_contadores_monotonos() RETURNS trigger AS $$
BEGIN
  IF TG_TABLE_NAME = 'conversacion' THEN
    IF NEW.ultima_secuencia < OLD.ultima_secuencia OR NEW.ultima_version < OLD.ultima_version THEN
      RAISE EXCEPTION 'R-CHT-04: los contadores de la conversacion % no retroceden', OLD.id;
    END IF;
    IF NEW.cliente_id IS DISTINCT FROM OLD.cliente_id
       OR NEW.socio_comercial_id IS DISTINCT FROM OLD.socio_comercial_id THEN
      RAISE EXCEPTION 'R-CHT-04: la conversacion % no cambia de cliente ni de socio', OLD.id;
    END IF;
  ELSE
    IF NEW.ultima_secuencia_entregada < OLD.ultima_secuencia_entregada
       OR NEW.ultima_secuencia_leida < OLD.ultima_secuencia_leida THEN
      RAISE EXCEPTION 'R-CHT-04: la lectura del participante % no retrocede', OLD.id;
    END IF;
    IF NEW.conversacion_id IS DISTINCT FROM OLD.conversacion_id
       OR NEW.usuario_id IS DISTINCT FROM OLD.usuario_id OR NEW.lado IS DISTINCT FROM OLD.lado THEN
      RAISE EXCEPTION 'R-CHT-04: el participante % no cambia de conversacion ni de lado', OLD.id;
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_conversacion_contadores
  BEFORE UPDATE ON conversaciones.conversacion
  FOR EACH ROW EXECUTE FUNCTION conversaciones.fn_cht_contadores_monotonos();

CREATE TRIGGER tg_participante_conversacion_lectura
  BEFORE UPDATE ON conversaciones.participante_conversacion
  FOR EACH ROW EXECUTE FUNCTION conversaciones.fn_cht_contadores_monotonos();

-- R-CHT-05 · un adjunto se ata a un unico mensaje, de la misma conversacion y del mismo autor.
CREATE OR REPLACE FUNCTION conversaciones.fn_cht_adjunto_atado() RETURNS trigger AS $$
DECLARE
  v_conversacion UUID;
  v_autor UUID;
BEGIN
  IF TG_OP = 'UPDATE' AND OLD.mensaje_chat_id IS NOT NULL
     AND NEW.mensaje_chat_id IS DISTINCT FROM OLD.mensaje_chat_id THEN
    RAISE EXCEPTION 'R-CHT-05: el adjunto % ya esta atado a un mensaje', OLD.id;
  END IF;
  IF TG_OP = 'UPDATE' AND (NEW.conversacion_id IS DISTINCT FROM OLD.conversacion_id
     OR NEW.subido_por IS DISTINCT FROM OLD.subido_por OR NEW.clave_objeto IS DISTINCT FROM OLD.clave_objeto
     OR NEW.hash_archivo IS DISTINCT FROM OLD.hash_archivo) THEN
    RAISE EXCEPTION 'R-CHT-05: el adjunto % no cambia de dueno ni de objeto', OLD.id;
  END IF;
  IF NEW.mensaje_chat_id IS NOT NULL THEN
    SELECT conversacion_id, autor_id INTO v_conversacion, v_autor
      FROM conversaciones.mensaje_chat WHERE id = NEW.mensaje_chat_id;
    IF v_conversacion IS DISTINCT FROM NEW.conversacion_id OR v_autor IS DISTINCT FROM NEW.subido_por THEN
      RAISE EXCEPTION 'R-CHT-05: el adjunto % no es de esa conversacion o de ese autor', NEW.id;
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_adjunto_chat_atado
  BEFORE INSERT OR UPDATE ON conversaciones.adjunto_chat
  FOR EACH ROW EXECUTE FUNCTION conversaciones.fn_cht_adjunto_atado();

-- R-CHT-06 · una conversacion solo va a una carpeta de su mismo socio, y la carpeta no cambia de
-- socio (la FK simple carpeta_chat_id no lo impide: el generador no emite FK compuestas).
CREATE OR REPLACE FUNCTION conversaciones.fn_cht_carpeta_del_socio() RETURNS trigger AS $$
DECLARE
  v_socio UUID;
BEGIN
  IF TG_TABLE_NAME = 'carpeta_chat' THEN
    IF NEW.socio_comercial_id IS DISTINCT FROM OLD.socio_comercial_id THEN
      RAISE EXCEPTION 'R-CHT-06: la carpeta % no cambia de socio', OLD.id;
    END IF;
    RETURN NEW;
  END IF;
  IF NEW.carpeta_chat_id IS NOT NULL THEN
    SELECT socio_comercial_id INTO v_socio
      FROM conversaciones.carpeta_chat WHERE id = NEW.carpeta_chat_id;
    IF v_socio IS DISTINCT FROM NEW.socio_comercial_id THEN
      RAISE EXCEPTION 'R-CHT-06: la carpeta % es de otro socio', NEW.carpeta_chat_id;
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_conversacion_carpeta_del_socio
  BEFORE INSERT OR UPDATE OF carpeta_chat_id, socio_comercial_id ON conversaciones.conversacion
  FOR EACH ROW EXECUTE FUNCTION conversaciones.fn_cht_carpeta_del_socio();

CREATE TRIGGER tg_carpeta_chat_socio_fijo
  BEFORE UPDATE OF socio_comercial_id ON conversaciones.carpeta_chat
  FOR EACH ROW EXECUTE FUNCTION conversaciones.fn_cht_carpeta_del_socio();

-- R-CHT-07 · boleto de tiempo real de un uso: consumido_en se escribe una vez y no vuelve a NULL;
-- el resto del boleto no cambia; vigencia maxima de 5 minutos desde la emision; no se consume ya
-- vencido (R1 N-2: el CHECK solo relaciona las dos columnas, no el reloj).
CREATE OR REPLACE FUNCTION conversaciones.fn_cht_boleto_un_uso() RETURNS trigger AS $$
BEGIN
  IF OLD.consumido_en IS NOT NULL AND NEW.consumido_en IS DISTINCT FROM OLD.consumido_en THEN
    RAISE EXCEPTION 'R-CHT-07: el boleto % ya fue consumido', OLD.id;
  END IF;
  IF OLD.consumido_en IS NULL AND NEW.consumido_en IS NOT NULL AND now() > OLD.vence_en THEN
    RAISE EXCEPTION 'R-CHT-07: el boleto % ya vencio', OLD.id;
  END IF;
  IF NEW.usuario_id IS DISTINCT FROM OLD.usuario_id OR NEW.sesion_id IS DISTINCT FROM OLD.sesion_id
     OR NEW.hash_boleto IS DISTINCT FROM OLD.hash_boleto OR NEW.emitido_en IS DISTINCT FROM OLD.emitido_en
     OR NEW.vence_en IS DISTINCT FROM OLD.vence_en OR NEW.ambito IS DISTINCT FROM OLD.ambito THEN
    RAISE EXCEPTION 'R-CHT-07: el boleto % no se re-arma', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_boleto_tiempo_real_un_uso
  BEFORE UPDATE ON conversaciones.boleto_tiempo_real
  FOR EACH ROW EXECUTE FUNCTION conversaciones.fn_cht_boleto_un_uso();

-- R-CHT-07 · un boleto no se emite con fecha futura (R1 N-2): sin esto, emitido_en = now() + 365 dias
-- con vence_en 5 min despues pasa el CHECK y deja un boleto valido por un ano. Margen de reloj: 5 s.
CREATE OR REPLACE FUNCTION conversaciones.fn_cht_boleto_emision() RETURNS trigger AS $$
BEGIN
  IF NEW.emitido_en > now() + interval '5 seconds' THEN
    RAISE EXCEPTION 'R-CHT-07: el boleto % no se emite con fecha futura', NEW.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_boleto_tiempo_real_emision
  BEFORE INSERT ON conversaciones.boleto_tiempo_real
  FOR EACH ROW EXECUTE FUNCTION conversaciones.fn_cht_boleto_emision();

ALTER TABLE conversaciones.boleto_tiempo_real
  ADD CONSTRAINT ck_boleto_tiempo_real_vigencia
  CHECK (vence_en > emitido_en AND vence_en <= emitido_en + interval '5 minutes');
```

---

## R-TKT — Tickets de soporte

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-TKT-01 | Los mensajes, las notas internas y el historial de un ticket son append-only | ADR-075 · evidencia de la atención | [[CU-160 Pedir ayuda y conversar con soporte]] |
| R-TKT-02 | Un ticket no cambia de persona, código, categoría ni fecha de apertura; sus contadores no retroceden y, cerrado, no se reabre | ADR-075 · Regla 96.3.2 (precondición en la escritura) | [[CU-161 Atender los tickets de soporte]] |
| R-TKT-03 | Un mensaje del lado PERSONA lo escribe la persona del ticket y uno del lado SOPORTE, el operador asignado; un adjunto se ata una sola vez a un mensaje de su ticket y de su autor | Regla 90.1.3 (objeto) | [[CU-160 Pedir ayuda y conversar con soporte]] |
| R-TKT-04 | El estado de un ticket es coherente con sus fechas y su asignación, y nadie atiende su propio ticket | Segregación de funciones · ADR-075 | [[CU-161 Atender los tickets de soporte]] |
| R-TKT-05 | La resolución de un reclamo de entrega la propone una persona y la confirma otra, se escribe una sola vez (solo cede si la entrega se confirmó con el código antes de ejecutarla), no la firma ninguna de las partes, y su ticket no se resuelve ni se cierra mientras el reclamo sigue abierto | Regla 91.4 (debido proceso) · Segregación de funciones | [[CU-162 Resolver el reclamo de entrega de un negocio]] |
| R-TKT-06 | La encuesta de un ticket va de 1 a 5, es una sola y solo existe si el ticket ya está cerrado | Evidencia de la atención | [[CU-160 Pedir ayuda y conversar con soporte]] |
| R-TKT-07 | Dos respuestas guardadas activas no llevan el mismo título, y su versión solo crece | Regla 96.3.2 (precondición en la escritura) | [[CU-161 Atender los tickets de soporte]] |

```sql
-- R-TKT-01 · la garantia es el sellado append-only (sql/35_append_only), emitido desde la lista
-- APPEND_ONLY del modelo: mensaje_ticket, nota_ticket y evento_ticket.

-- R-TKT-02 · identidad fija, contadores que no retroceden y cierre definitivo.
CREATE OR REPLACE FUNCTION conversaciones.fn_tkt_ticket_guardas() RETURNS trigger AS $$
BEGIN
  IF NEW.persona_id IS DISTINCT FROM OLD.persona_id OR NEW.codigo IS DISTINCT FROM OLD.codigo
     OR NEW.id_cliente IS DISTINCT FROM OLD.id_cliente OR NEW.categoria IS DISTINCT FROM OLD.categoria
     OR NEW.asunto IS DISTINCT FROM OLD.asunto OR NEW.abierto_en IS DISTINCT FROM OLD.abierto_en
     OR NEW.referencia_tipo IS DISTINCT FROM OLD.referencia_tipo
     OR NEW.referencia_id IS DISTINCT FROM OLD.referencia_id THEN
    RAISE EXCEPTION 'R-TKT-02: el ticket % no cambia de persona ni de origen', OLD.id;
  END IF;
  IF NEW.ultima_secuencia < OLD.ultima_secuencia OR NEW.ultima_version < OLD.ultima_version
     OR NEW.leido_persona < OLD.leido_persona OR NEW.leido_soporte < OLD.leido_soporte THEN
    RAISE EXCEPTION 'R-TKT-02: los contadores del ticket % no retroceden', OLD.id;
  END IF;
  IF OLD.estado = 'CERRADO' AND NEW.estado <> 'CERRADO' THEN
    RAISE EXCEPTION 'R-TKT-02: el ticket % esta cerrado y no se reabre', OLD.id;
  END IF;
  IF OLD.primera_respuesta_en IS NOT NULL
     AND NEW.primera_respuesta_en IS DISTINCT FROM OLD.primera_respuesta_en THEN
    RAISE EXCEPTION 'R-TKT-02: la primera respuesta del ticket % no se reescribe', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_ticket_atencion_guardas
  BEFORE UPDATE ON conversaciones.ticket_atencion
  FOR EACH ROW EXECUTE FUNCTION conversaciones.fn_tkt_ticket_guardas();

-- R-TKT-03 · quien escribe de cada lado.
CREATE OR REPLACE FUNCTION conversaciones.fn_tkt_autor_del_lado() RETURNS trigger AS $$
DECLARE
  v_persona UUID;
  v_operador UUID;
BEGIN
  SELECT persona_id, asignado_a INTO v_persona, v_operador
    FROM conversaciones.ticket_atencion WHERE id = NEW.ticket_atencion_id;
  IF (NEW.lado = 'PERSONA' AND NEW.autor_id IS DISTINCT FROM v_persona)
     OR (NEW.lado = 'SOPORTE' AND NEW.autor_id IS DISTINCT FROM v_operador) THEN
    RAISE EXCEPTION 'R-TKT-03: el autor del mensaje % no es de ese lado del ticket', NEW.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_mensaje_ticket_autor
  BEFORE INSERT ON conversaciones.mensaje_ticket
  FOR EACH ROW EXECUTE FUNCTION conversaciones.fn_tkt_autor_del_lado();

CREATE OR REPLACE FUNCTION conversaciones.fn_tkt_adjunto_atado() RETURNS trigger AS $$
DECLARE
  v_ticket UUID;
  v_autor UUID;
BEGIN
  IF TG_OP = 'UPDATE' THEN
    IF OLD.mensaje_ticket_id IS NOT NULL AND NEW.mensaje_ticket_id IS DISTINCT FROM OLD.mensaje_ticket_id THEN
      RAISE EXCEPTION 'R-TKT-03: el adjunto % ya esta atado a un mensaje', OLD.id;
    END IF;
    IF NEW.ticket_atencion_id IS DISTINCT FROM OLD.ticket_atencion_id
       OR NEW.subido_por IS DISTINCT FROM OLD.subido_por OR NEW.clave_objeto IS DISTINCT FROM OLD.clave_objeto
       OR NEW.hash_archivo IS DISTINCT FROM OLD.hash_archivo THEN
      RAISE EXCEPTION 'R-TKT-03: el adjunto % no cambia de dueno ni de objeto', OLD.id;
    END IF;
  END IF;
  IF NEW.mensaje_ticket_id IS NOT NULL THEN
    SELECT ticket_atencion_id, autor_id INTO v_ticket, v_autor
      FROM conversaciones.mensaje_ticket WHERE id = NEW.mensaje_ticket_id;
    IF v_ticket IS DISTINCT FROM NEW.ticket_atencion_id OR v_autor IS DISTINCT FROM NEW.subido_por THEN
      RAISE EXCEPTION 'R-TKT-03: el adjunto % no es de ese ticket o de ese autor', NEW.id;
    END IF;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_adjunto_ticket_atado
  BEFORE INSERT OR UPDATE ON conversaciones.adjunto_ticket
  FOR EACH ROW EXECUTE FUNCTION conversaciones.fn_tkt_adjunto_atado();

-- R-TKT-04 · estado coherente, y nadie atiende su propio ticket.
ALTER TABLE conversaciones.ticket_atencion
  ADD CONSTRAINT ck_ticket_atencion_no_a_si_mismo CHECK (asignado_a IS NULL OR asignado_a <> persona_id);
ALTER TABLE conversaciones.ticket_atencion
  ADD CONSTRAINT ck_ticket_atencion_coherente CHECK (
      (estado <> 'ABIERTO' OR asignado_a IS NULL)
  AND (estado NOT IN ('EN_ATENCION', 'ESPERANDO_PERSONA', 'RESUELTO') OR asignado_a IS NOT NULL)
  AND ((estado = 'ESPERANDO_PERSONA') = (pausado_desde IS NOT NULL))
  AND (estado <> 'RESUELTO' OR resuelto_en IS NOT NULL)
  AND ((estado = 'CERRADO') = (cerrado_en IS NOT NULL))
  AND ((referencia_tipo IS NULL) = (referencia_id IS NULL)));

-- R-TKT-05 · una sola resolucion, de alguien que no es parte, y el ticket espera al reclamo.
ALTER TABLE conversaciones.reclamo_entrega
  ADD CONSTRAINT ck_reclamo_entrega_coherente CHECK (
      ((estado = 'RESUELTO') = (resolucion IS NOT NULL))
  AND ((resolucion IS NULL) = (motivo_resolucion IS NULL))
  AND ((resolucion IS NULL) = (resuelto_por IS NULL))
  AND ((resolucion IS NULL) = (resuelto_en IS NULL))
  AND ((estado = 'CERRADO') = (causa_cierre IS NOT NULL))
  AND ((causa_cierre IS NULL) = (cerrado_en IS NULL))
  AND (estado <> 'EN_REVISION' OR respondido_en IS NOT NULL));
ALTER TABLE conversaciones.reclamo_entrega
  ADD CONSTRAINT ck_reclamo_entrega_no_es_parte CHECK (
      cliente_id <> abierto_por
  AND (resuelto_por IS NULL OR (resuelto_por <> cliente_id AND resuelto_por <> abierto_por)));
-- Dos personas: la propuesta esta entera o no esta, y solo se resuelve lo que propuso OTRA. NOT VALID: lo resuelto
-- antes de la regla no se reescribe.
ALTER TABLE conversaciones.reclamo_entrega
  ADD CONSTRAINT ck_reclamo_entrega_dos_personas CHECK (
      ((propuesta_resolucion IS NULL) = (propuesta_motivo IS NULL))
  AND ((propuesta_resolucion IS NULL) = (propuesta_por IS NULL))
  AND ((propuesta_resolucion IS NULL) = (propuesta_en IS NULL))
  AND (propuesta_por IS NULL OR (propuesta_por <> cliente_id AND propuesta_por <> abierto_por))
  AND (estado <> 'RESUELTO' OR (propuesta_por IS NOT NULL AND resuelto_por <> propuesta_por
       AND resolucion = propuesta_resolucion AND motivo_resolucion = propuesta_motivo))) NOT VALID;

-- R-TKT-05 (lado de la compra): la decision es una de dos y no hay reclamo a medias sin su motivo.
ALTER TABLE publicidad.compra_a_aliado
  ADD CONSTRAINT ck_compra_a_aliado_reclamo CHECK (
      (reclamo_decision IS NULL OR reclamo_decision IN ('NEGOCIO', 'CLIENTE'))
  AND ((reclamo_id IS NULL) = (reclamo_motivo IS NULL))
  AND ((reclamo_id IS NULL) = (reclamo_abierto_por IS NULL))
  AND ((reclamo_id IS NULL) = (reclamo_abierto_en IS NULL))
  AND ((reclamo_respuesta IS NULL) = (reclamo_respondido_en IS NULL))
  AND (reclamo_respondido_en IS NULL OR reclamo_responder_hasta IS NOT NULL)
  AND (reclamo_id IS NOT NULL OR (reclamo_responder_hasta IS NULL AND reclamo_decision IS NULL
       AND reclamo_terminado_en IS NULL)));

CREATE OR REPLACE FUNCTION conversaciones.fn_tkt_reclamo_guardas() RETURNS trigger AS $$
BEGIN
  -- La unica reescritura: la entrega se confirmo con el codigo antes de que la resolucion se ejecutara.
  IF OLD.estado = 'CERRADO' OR (OLD.estado = 'RESUELTO'
     AND (NEW.estado <> 'CERRADO' OR NEW.causa_cierre IS DISTINCT FROM 'ENTREGADA_CON_CODIGO')) THEN
    RAISE EXCEPTION 'R-TKT-05: el reclamo de entrega % ya termino y no se reescribe', OLD.id;
  END IF;
  IF NEW.ticket_atencion_id IS DISTINCT FROM OLD.ticket_atencion_id
     OR NEW.compra_id IS DISTINCT FROM OLD.compra_id OR NEW.cliente_id IS DISTINCT FROM OLD.cliente_id
     OR NEW.socio_comercial_id IS DISTINCT FROM OLD.socio_comercial_id
     OR NEW.abierto_por IS DISTINCT FROM OLD.abierto_por OR NEW.motivo IS DISTINCT FROM OLD.motivo
     OR NEW.monto IS DISTINCT FROM OLD.monto OR NEW.moneda IS DISTINCT FROM OLD.moneda
     OR NEW.vence_respuesta_en IS DISTINCT FROM OLD.vence_respuesta_en
     OR NEW.abierto_en IS DISTINCT FROM OLD.abierto_en THEN
    RAISE EXCEPTION 'R-TKT-05: el reclamo de entrega % no cambia de partes, importe ni plazo', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_reclamo_entrega_guardas
  BEFORE UPDATE ON conversaciones.reclamo_entrega
  FOR EACH ROW EXECUTE FUNCTION conversaciones.fn_tkt_reclamo_guardas();

CREATE OR REPLACE FUNCTION conversaciones.fn_tkt_espera_al_reclamo() RETURNS trigger AS $$
BEGIN
  IF NEW.estado IN ('RESUELTO', 'CERRADO') AND NEW.estado IS DISTINCT FROM OLD.estado
     AND EXISTS (SELECT 1 FROM conversaciones.reclamo_entrega r
                  WHERE r.ticket_atencion_id = NEW.id AND r.estado IN ('ESPERANDO_CLIENTE', 'EN_REVISION')) THEN
    RAISE EXCEPTION 'R-TKT-05: el ticket % tiene un reclamo de entrega sin resolver', NEW.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_ticket_atencion_espera_al_reclamo
  BEFORE UPDATE OF estado ON conversaciones.ticket_atencion
  FOR EACH ROW EXECUTE FUNCTION conversaciones.fn_tkt_espera_al_reclamo();

-- R-TKT-06 · una encuesta de 1 a 5, y solo de un ticket cerrado (que no se reabre: R-TKT-02).
ALTER TABLE conversaciones.encuesta_ticket
  ADD CONSTRAINT ck_encuesta_ticket_escala CHECK (puntaje BETWEEN 1 AND 5);

CREATE OR REPLACE FUNCTION conversaciones.fn_tkt_encuesta_de_cerrado() RETURNS trigger AS $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM conversaciones.ticket_atencion t
                  WHERE t.id = NEW.ticket_atencion_id AND t.estado = 'CERRADO') THEN
    RAISE EXCEPTION 'R-TKT-06: el ticket % todavia no esta cerrado', NEW.ticket_atencion_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_encuesta_ticket_de_cerrado
  BEFORE INSERT ON conversaciones.encuesta_ticket
  FOR EACH ROW EXECUTE FUNCTION conversaciones.fn_tkt_encuesta_de_cerrado();

-- R-TKT-07 · el titulo encuentra una sola respuesta activa, y nadie pisa el cambio de otro.
CREATE UNIQUE INDEX uq_respuesta_guardada_titulo_activa
  ON conversaciones.respuesta_guardada (lower(titulo)) WHERE activa;

CREATE OR REPLACE FUNCTION conversaciones.fn_tkt_respuesta_version() RETURNS trigger AS $$
BEGIN
  IF NEW.version <> OLD.version + 1 THEN
    RAISE EXCEPTION 'R-TKT-07: la respuesta guardada % avanza de a una version', OLD.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_respuesta_guardada_version
  BEFORE UPDATE ON conversaciones.respuesta_guardada
  FOR EACH ROW EXECUTE FUNCTION conversaciones.fn_tkt_respuesta_version();
```

## R-INV — Inversiones voluntarias

| Código | Regla | Obliga | Se verifica en |
| --- | --- | --- | --- |
| R-INV-01 | Un dato sintético nunca es apto para producción; las condiciones son coherentes con el tipo de producto | Prohibido inferir parámetros financieros (97.5.4) | `evidencia/carril-D/ADR-inversiones.md` |
| R-INV-02 | La orden usa el consentimiento del mismo titular, sobre la versión de condiciones del mismo producto | Consentimiento versionado | `evidencia/carril-D/ADR-inversiones.md` |
| R-INV-03 | El comprobante separa principal, interés, impuesto y comisión: neto = principal + interés − impuesto − comisión | Trazabilidad del dinero | `evidencia/carril-D/ADR-inversiones.md` |
| R-INV-04 | Una posición es coherente con su tipo: DPF con vencimiento y sin cuotas; fondo con cuotas, valor de entrada y marca máxima | Integridad del modelo | `evidencia/carril-D/ADR-inversiones.md` |
| R-INV-05 | Las cuotas o el depósito ya comprometidos en un rescate en curso no se pueden volver a ofrecer | Rechazo de doble disponibilidad | `evidencia/carril-D/ADR-inversiones.md` |
| R-INV-06 | Toda instrucción al libro es única por clave de idempotencia y no se da por aplicada sin su referencia | Idempotencia de dinero | `evidencia/carril-D/ADR-inversiones.md` |
| R-INV-07 | La comisión de éxito sólo grava lo que supera la marca máxima previa, y esa marca no decrece | Protección del inversor | `evidencia/carril-D/ADR-inversiones.md` |
| R-INV-08 | El interés pagado por el emisor se concilia contra el devengo propio: o coincide o queda como discrepancia | Conciliación | `evidencia/carril-D/ADR-inversiones.md` |
| R-INV-09 | El interés que se reparte al titular coincide con su posición, su período y la retención del comprobante, y se concilia contra el devengo propio: o coincide o queda como discrepancia con su motivo | Conciliación, trazabilidad del dinero | `evidencia/carril-I2/H11-S1-M3-distribucion-de-intereses.md` |
| R-INV-10 | Una corrida de una operación de inversiones es única por operación y clave de idempotencia, nace en curso y solo termina con su fecha de fin y, si falló, su error | Idempotencia de operaciones | `evidencia/carril-I2/H10-S1-trabajos-idempotencia.md` |
| R-INV-11 | Un devengo o un reintento pedido a mano lo aprueba o lo rechaza otra persona que quien lo pidió, y recién al aprobar corre | Segregación de funciones · E13/E17 | [[CU-123 Devengar y valorar una posición de inversión]] |

```sql
-- R-INV-01 · sintético => no apto para producción ; condiciones coherentes con el tipo
ALTER TABLE version_condiciones
  ADD CONSTRAINT ck_version_condiciones_sintetico CHECK (
        origen_datos <> 'SINTETICO' OR apto_produccion = FALSE),
  ADD CONSTRAINT ck_version_condiciones_hora_corte CHECK (
        hora_corte IS NULL OR hora_corte ~ '^([01][0-9]|2[0-3]):[0-5][0-9]$');

CREATE OR REPLACE FUNCTION fn_inv_condiciones_coherentes() RETURNS trigger AS $$
DECLARE
  v_tipo TEXT;
BEGIN
  SELECT tipo INTO v_tipo FROM producto_inversion WHERE id = NEW.producto_inversion_id;
  IF v_tipo = 'DPF' AND (NEW.plazo_dias IS NULL OR NEW.base_dias IS NULL
                         OR NEW.tasa_nominal_anual IS NULL OR NEW.tasa_retencion IS NULL) THEN
    RAISE EXCEPTION 'R-INV-01: un DPF necesita plazo, base de días, tasa y retención declarados';
  END IF;
  IF v_tipo = 'FONDO' AND (NEW.dias_rescate IS NULL OR NEW.hora_corte IS NULL
                           OR NEW.plazo_dias IS NOT NULL OR NEW.tasa_nominal_anual IS NOT NULL) THEN
    RAISE EXCEPTION 'R-INV-01: un fondo necesita días de rescate y hora de corte, y no declara plazo ni tasa fija';
  END IF;
  IF v_tipo IS NULL THEN
    RAISE EXCEPTION 'R-INV-01: el producto % no existe', NEW.producto_inversion_id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_version_condiciones_coherentes
  BEFORE INSERT ON version_condiciones
  FOR EACH ROW EXECUTE FUNCTION fn_inv_condiciones_coherentes();

-- R-INV-02 · la orden usa el consentimiento del mismo titular y de la misma versión
ALTER TABLE orden_inversion
  ADD CONSTRAINT ck_orden_inv_rechazo CHECK (
        estado <> 'RECHAZADA' OR motivo_rechazo IS NOT NULL),
  ADD CONSTRAINT ck_orden_inv_confirmada CHECK (
        estado <> 'CONFIRMADA' OR transaccion_externa IS NOT NULL);

CREATE OR REPLACE FUNCTION fn_inv_orden_consentida() RETURNS trigger AS $$
DECLARE
  v_usuario UUID;
  v_version UUID;
  v_producto UUID;
BEGIN
  SELECT c.usuario_id, c.version_condiciones_id INTO v_usuario, v_version
    FROM consentimiento_inversion c WHERE c.id = NEW.consentimiento_inversion_id;
  SELECT v.producto_inversion_id INTO v_producto
    FROM version_condiciones v WHERE v.id = NEW.version_condiciones_id;
  IF v_usuario IS DISTINCT FROM NEW.usuario_id
     OR v_version IS DISTINCT FROM NEW.version_condiciones_id
     OR v_producto IS DISTINCT FROM NEW.producto_inversion_id THEN
    RAISE EXCEPTION 'R-INV-02: la orden % no coincide con el consentimiento que la respalda',
      NEW.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_orden_inversion_consentida
  BEFORE INSERT ON orden_inversion
  FOR EACH ROW EXECUTE FUNCTION fn_inv_orden_consentida();

-- R-INV-03 · el comprobante se descompone sin residuo
ALTER TABLE comprobante_inversion
  ADD CONSTRAINT ck_comprobante_inv_neto CHECK (
        neto = principal + interes - impuesto - comision),
  ADD CONSTRAINT ck_comprobante_inv_costo_base CHECK (
        costo_base = principal + perdida_realizada),
  ADD CONSTRAINT ck_comprobante_inv_sentido CHECK (
        (tipo = 'SUSCRIPCION' AND sentido_titular = 'DEBITO'
           AND interes = 0 AND impuesto = 0 AND comision = 0 AND perdida_realizada = 0)
     OR (tipo = 'LIQUIDACION' AND sentido_titular = 'CREDITO')),
  ADD CONSTRAINT ck_comprobante_inv_resultado CHECK (
        perdida_realizada = 0 OR interes = 0);

-- R-INV-04 · una posición es coherente con su tipo
ALTER TABLE posicion_inversion
  ADD CONSTRAINT ck_posicion_inv_tipo CHECK (
        (tipo = 'DPF' AND cuotas IS NULL AND marca_maxima IS NULL
           AND valor_cuota_entrada IS NULL AND fecha_vencimiento IS NOT NULL)
     OR (tipo = 'FONDO' AND cuotas IS NOT NULL AND marca_maxima IS NOT NULL
           AND valor_cuota_entrada IS NOT NULL AND fecha_vencimiento IS NULL)),
  ADD CONSTRAINT ck_posicion_inv_cierre CHECK (
        (estado = 'CERRADA') = (cerrada_en IS NOT NULL)),
  ADD CONSTRAINT ck_posicion_inv_cerrada_sin_cuotas CHECK (
        estado <> 'CERRADA' OR cuotas IS NULL OR cuotas = 0),
  ADD CONSTRAINT ck_posicion_inv_vencimiento CHECK (
        fecha_vencimiento IS NULL OR fecha_vencimiento > fecha_constitucion);

-- R-INV-05 · doble disponibilidad
ALTER TABLE rescate_inversion
  ADD CONSTRAINT ck_rescate_inv_cuotas CHECK (
        (tipo IN ('VENCIMIENTO', 'ANTICIPADO') AND cuotas IS NULL)
     OR (tipo IN ('PARCIAL', 'TOTAL') AND cuotas IS NOT NULL)),
  ADD CONSTRAINT ck_rescate_inv_rechazo CHECK (
        estado <> 'RECHAZADO' OR motivo_rechazo IS NOT NULL);

-- Un depósito se rescata una sola vez, mientras no haya sido rechazado.
CREATE UNIQUE INDEX IF NOT EXISTS uq_rescate_inv_dpf_vigente
  ON rescate_inversion (posicion_inversion_id)
  WHERE tipo IN ('VENCIMIENTO', 'ANTICIPADO') AND estado <> 'RECHAZADO';

-- Las cuotas en rescate (todavía no confirmado por el aliado) nunca superan las que quedan.
CREATE OR REPLACE FUNCTION fn_inv_doble_disponibilidad() RETURNS trigger AS $$
DECLARE
  v_cuotas NUMERIC(18,6);
  v_en_curso NUMERIC(18,6);
BEGIN
  IF NEW.cuotas IS NULL THEN
    RETURN NEW;
  END IF;
  -- El bloqueo de la posición serializa dos rescates concurrentes sobre las mismas cuotas.
  SELECT cuotas INTO v_cuotas FROM posicion_inversion
   WHERE id = NEW.posicion_inversion_id FOR UPDATE;
  SELECT COALESCE(SUM(cuotas), 0) INTO v_en_curso FROM rescate_inversion
   WHERE posicion_inversion_id = NEW.posicion_inversion_id
     AND estado IN ('SOLICITADO', 'PENDIENTE', 'INCIERTO');
  IF v_cuotas IS NULL OR NEW.cuotas + v_en_curso > v_cuotas THEN
    RAISE EXCEPTION
      'R-INV-05: las cuotas pedidas (%) más las ya comprometidas (%) superan las disponibles (%)',
      NEW.cuotas, v_en_curso, coalesce(v_cuotas, 0);
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_rescate_inversion_doble_disponibilidad
  BEFORE INSERT ON rescate_inversion
  FOR EACH ROW EXECUTE FUNCTION fn_inv_doble_disponibilidad();

-- R-INV-06 · instrucciones al libro
ALTER TABLE instruccion_libro
  ADD CONSTRAINT ck_instruccion_libro_aplicada CHECK (
        estado <> 'APLICADA' OR (aplicada_en IS NOT NULL AND referencia_libro IS NOT NULL));

-- R-INV-07 · comisión de éxito con marca máxima previa
ALTER TABLE comision_exito
  ADD CONSTRAINT ck_comision_exito_marca CHECK (marca_maxima_nueva >= marca_maxima_previa),
  ADD CONSTRAINT ck_comision_exito_sin_base CHECK (base_elegible > 0 OR comision = 0),
  ADD CONSTRAINT ck_comision_exito_tope CHECK (comision <= base_elegible);

-- ... y la marca máxima de la posición tampoco baja: cobrar dos veces el mismo tramo de
-- ganancia empieza por una marca que se quedó atrás después de un rescate parcial.
CREATE OR REPLACE FUNCTION fn_inv_marca_no_decrece() RETURNS trigger AS $$
BEGIN
  IF NEW.marca_maxima IS NOT NULL
     AND (OLD.marca_maxima IS NULL OR NEW.marca_maxima < OLD.marca_maxima) THEN
    RAISE EXCEPTION 'R-INV-07: la marca máxima de la posición % no puede bajar (de % a %)',
      NEW.id, OLD.marca_maxima, NEW.marca_maxima;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_posicion_inversion_marca_no_decrece
  BEFORE UPDATE OF marca_maxima ON posicion_inversion
  FOR EACH ROW EXECUTE FUNCTION fn_inv_marca_no_decrece();

-- R-INV-08 · conciliación del interés pagado contra el devengo propio
ALTER TABLE conciliacion_interes
  ADD CONSTRAINT ck_conciliacion_interes_periodo CHECK (periodo_desde <= periodo_hasta),
  ADD CONSTRAINT ck_conciliacion_interes_estado CHECK (
        (estado = 'CONCILIADA'
           AND interes_devengado = interes_externo
           AND retencion_calculada = retencion_externa)
     OR (estado = 'DISCREPANCIA'
           AND (interes_devengado <> interes_externo
                OR retencion_calculada <> retencion_externa)));

ALTER TABLE devengo_dpf
  ADD CONSTRAINT ck_devengo_dpf_acumulado CHECK (monto <= interes_acumulado);

-- R-INV-09 · el interés repartido coincide con titular, período y retención, y se concilia con el devengo
ALTER TABLE distribucion_interes
  ADD CONSTRAINT ck_distribucion_interes_periodo CHECK (periodo_desde <= periodo_hasta),
  ADD CONSTRAINT ck_distribucion_interes_esperado CHECK (
        interes_esperado = interes_devengado - penalizacion),
  ADD CONSTRAINT ck_distribucion_interes_neto CHECK (
        retencion <= interes_pagado AND interes_neto = interes_pagado - retencion),
  ADD CONSTRAINT ck_distribucion_interes_estado CHECK (
        (estado = 'CONCILIADA' AND motivo_discrepancia IS NULL
           AND interes_esperado = interes_pagado)
     OR (estado = 'DISCREPANCIA' AND motivo_discrepancia IS NOT NULL
           AND interes_esperado <> interes_pagado));

CREATE OR REPLACE FUNCTION fn_inv_distribucion_coherente() RETURNS trigger AS $$
DECLARE
  v_usuario UUID;
  v_desde DATE;
  v_interes NUMERIC(14,2);
  v_impuesto NUMERIC(14,2);
BEGIN
  SELECT p.usuario_id, p.fecha_constitucion INTO v_usuario, v_desde
    FROM posicion_inversion p WHERE p.id = NEW.posicion_inversion_id;
  SELECT c.interes, c.impuesto INTO v_interes, v_impuesto
    FROM comprobante_inversion c
   WHERE c.origen_id = NEW.rescate_inversion_id AND c.tipo = 'LIQUIDACION';
  IF v_usuario IS DISTINCT FROM NEW.usuario_id THEN
    RAISE EXCEPTION 'R-INV-09: el interés % no se reparte al titular de la posición', NEW.id;
  END IF;
  IF v_desde IS DISTINCT FROM NEW.periodo_desde THEN
    RAISE EXCEPTION 'R-INV-09: el período del interés % no arranca en la constitución de la posición', NEW.id;
  END IF;
  IF v_interes IS DISTINCT FROM NEW.interes_pagado OR v_impuesto IS DISTINCT FROM NEW.retencion THEN
    RAISE EXCEPTION 'R-INV-09: el interés % no coincide con el interés y la retención del comprobante', NEW.id;
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_distribucion_interes_coherente
  BEFORE INSERT ON distribucion_interes
  FOR EACH ROW EXECUTE FUNCTION fn_inv_distribucion_coherente();

-- R-INV-10 · una corrida por operación y clave; terminada solo con su fin
ALTER TABLE corrida_trabajo
  ADD CONSTRAINT ck_corrida_trabajo_fin CHECK (
        (estado IN ('PEDIDA', 'EN_CURSO')) = (terminada_en IS NULL)),
  ADD CONSTRAINT ck_corrida_trabajo_error CHECK (
        estado <> 'FALLIDA' OR error IS NOT NULL);

-- R-INV-11 · dos personas: devengar y reintentar instrucciones mueven plata de las personas. Si lo pide una persona (API)
-- y no el reloj, la corrida nace PEDIDA y otra la aprueba. Lo que solo se le prohibe a un servicio va en el WHEN: la
-- funcion corre como su dueno y adentro no se ve quien escribe.
CREATE OR REPLACE FUNCTION fn_inv_segunda_persona_de_corrida() RETURNS trigger AS $$
BEGIN
  IF TG_NARGS > 0 THEN RAISE EXCEPTION 'R-INV-11: %', TG_ARGV[0]; END IF;
  IF NEW.pedida_por IS DISTINCT FROM OLD.pedida_por AND NEW.pedida_por IS NOT NULL THEN
    RAISE EXCEPTION 'R-INV-11: quien pidió la corrida no se cambia';
  END IF;
  IF OLD.estado = 'PEDIDA' THEN
    IF (NEW.operacion, NEW.origen, NEW.parametro, NEW.hash_solicitud)
         IS DISTINCT FROM (OLD.operacion, OLD.origen, OLD.parametro, OLD.hash_solicitud) THEN
      RAISE EXCEPTION 'R-INV-11: lo que se pidió no se cambia al aprobarlo';
    END IF;
    IF NEW.motivo IS DISTINCT FROM OLD.motivo THEN
      RAISE EXCEPTION 'R-INV-11: el motivo de lo que se pidió no se cambia';
    END IF;
    IF NEW.estado = 'RECHAZADA' THEN
      IF OLD.pedida_por IS NULL OR NEW.rechazada_por IS NULL
         OR NEW.aprobada_por IS NOT NULL OR length(btrim(coalesce(NEW.motivo_rechazo, ''))) = 0 THEN
        RAISE EXCEPTION 'R-INV-11: se rechaza o se retira una corrida pedida, y se dice por qué';
      END IF;
    ELSIF NEW.estado <> 'PEDIDA'
       AND (OLD.pedida_por IS NULL OR NEW.aprobada_por IS NULL OR NEW.aprobada_por = OLD.pedida_por) THEN
      RAISE EXCEPTION 'R-INV-11: la corrida la aprueba otra persona que quien la pidió';
    END IF;
  ELSIF NEW.aprobada_por IS DISTINCT FROM OLD.aprobada_por AND NEW.aprobada_por IS NOT NULL THEN
    RAISE EXCEPTION 'R-INV-11: quién aprobó la corrida se escribe al aprobarla, y no se cambia';
  END IF;
  IF (OLD.estado = 'RECHAZADA' OR (NEW.estado = 'RECHAZADA' AND OLD.estado <> 'PEDIDA')
      OR (NEW.rechazada_por IS NOT NULL AND NEW.estado <> 'RECHAZADA'))
     AND (OLD.estado, OLD.rechazada_por, OLD.motivo_rechazo)
         IS DISTINCT FROM (NEW.estado, NEW.rechazada_por, NEW.motivo_rechazo) THEN
    RAISE EXCEPTION 'R-INV-11: solo se rechaza una corrida pedida, y una rechazada no se vuelve a decidir';
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER tg_corrida_trabajo_segunda_persona
  BEFORE UPDATE ON corrida_trabajo
  FOR EACH ROW EXECUTE FUNCTION fn_inv_segunda_persona_de_corrida();

CREATE TRIGGER tg_corrida_trabajo_nace_pedida
  BEFORE INSERT ON corrida_trabajo
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND NEW.origen = 'API'
        AND NEW.operacion IN ('DEVENGAR', 'REINTENTAR_INSTRUCCIONES')
        AND (NEW.estado <> 'PEDIDA' OR NEW.pedida_por IS NULL))
  EXECUTE FUNCTION fn_inv_segunda_persona_de_corrida('lo que pide una persona nace pedido y con quien lo pidió');

CREATE TRIGGER tg_corrida_trabajo_personas_no_se_borran
  BEFORE UPDATE ON corrida_trabajo
  FOR EACH ROW WHEN (current_user LIKE 'svc\_%' AND (
        (OLD.pedida_por IS NOT NULL AND NEW.pedida_por IS NULL)
     OR (OLD.aprobada_por IS NOT NULL AND NEW.aprobada_por IS NULL)
     OR (OLD.origen <> 'API' AND NEW.origen = 'API')))
  EXECUTE FUNCTION fn_inv_segunda_persona_de_corrida('quién pidió y quién aprobó no se borran, y el origen no se cambia');
```


---

## Roles de base de datos

```sql
-- rol_aplicacion   : la API
-- rol_backoffice   : soporte y operaciones
-- rol_cumplimiento : oficial de cumplimiento y analistas
-- rol_auditor      : solo lectura, incluso de tablas selladas
-- rol_migracion    : DDL, sin acceso a datos de producción
DO $$
DECLARE r TEXT;
BEGIN
  FOREACH r IN ARRAY ARRAY['rol_aplicacion','rol_backoffice','rol_cumplimiento',
                           'rol_auditor','rol_migracion'] LOOP
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = r) THEN
      EXECUTE format('CREATE ROLE %I NOLOGIN', r);
    END IF;
  END LOOP;
END $$;

-- La aplicación se conecta como rol_aplicacion y NUNCA como dueña del esquema.
-- No es un detalle de higiene: el dueño de una tabla omite sus políticas RLS
-- siempre, incluso con FORCE activado sobre otros roles. Una API que se conecta
-- como dueña convierte toda la sección R-SEG-03 en decoración.
GRANT USAGE ON SCHEMA public TO
  rol_aplicacion, rol_backoffice, rol_cumplimiento, rol_auditor;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA public TO rol_aplicacion;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO rol_aplicacion;
GRANT SELECT ON ALL TABLES IN SCHEMA public TO
  rol_auditor, rol_backoffice, rol_cumplimiento;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public FROM rol_auditor;
REVOKE DELETE ON ALL TABLES IN SCHEMA public FROM rol_aplicacion;

-- `ALL TABLES` sólo alcanza a las que existen en este momento. Sin privilegios
-- por omisión, cada tabla nueva nace invisible para el auditor y sin permisos
-- para la aplicación, y nadie se entera hasta que algo falla en producción.
ALTER DEFAULT PRIVILEGES IN SCHEMA public
  GRANT SELECT, INSERT, UPDATE ON TABLES TO rol_aplicacion;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
  GRANT SELECT ON TABLES TO rol_auditor, rol_backoffice, rol_cumplimiento;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
  GRANT USAGE, SELECT ON SEQUENCES TO rol_aplicacion;

-- El rol de aplicación no puede tocar catálogos regulatorios
REVOKE INSERT, UPDATE, DELETE ON
    umbral_reporte_uif, limite_operativo_billetera, catalogo_reporte_regulatorio,
    impuesto, tarifario, concepto_tarifa, regla_tarifa, licencia_regulatoria,
    politica_interna, matriz_riesgo_lft, regla_monitoreo_lft
FROM rol_aplicacion;

-- El auditor lee todo, incluidos datos personales, y por eso su lectura también
-- deja huella: es un rol privilegiado a efectos de RLS (fn_seg_rol_privilegiado)
-- y toda consulta suya sobre datos sensibles debe registrarse en
-- registro_acceso_datos con justificación (R-SEG-02). El privilegio de ver todo
-- y la obligación de explicar por qué van juntos.
COMMENT ON ROLE rol_auditor IS
  'Sólo lectura sobre todo el esquema. Su acceso a datos personales exige '
  'registro en registro_acceso_datos con justificación (R-SEG-02).';
```

> [!important] Por qué el rol de la aplicación no edita los catálogos
> Si la API pudiera cambiar un umbral, un límite o un tarifario, un bug o un
> atacante podrían apagar el cumplimiento sin dejar rastro. Esos catálogos se
> cargan por **seeder versionado en el repositorio**, con revisión, no desde la
> aplicación.

## Índices que sostienen los controles

```sql
-- Vencimientos: tableros de control diario
CREATE INDEX ix_reclamo_vencidos ON reclamo_cliente (plazo_respuesta)
  WHERE estado IN ('INGRESADO','EN_ANALISIS');
CREATE INDEX ix_caso_vencidos ON caso_investigacion_lft (plazo_limite)
  WHERE estado <> 'CERRADO';
CREATE INDEX ix_requerimiento_vencidos ON requerimiento_autoridad (plazo_respuesta)
  WHERE estado <> 'RESPONDIDO';
CREATE INDEX ix_reporte_vencidos ON reporte_regulatorio (fecha_limite)
  WHERE estado <> 'ENVIADO';
CREATE INDEX ix_revision_kyc_vencidas ON revision_periodica_kyc (fecha_programada)
  WHERE estado <> 'EJECUTADA';
CREATE INDEX ix_ddd_por_vencer ON debida_diligencia (vence_en)
  WHERE estado = 'COMPLETA';
-- CU-18 · la cola del operador: la cuenta destino que mas espera, primero (sin fecha = anterior a guardarla)
CREATE INDEX ix_cuenta_benef_por_verificar ON cuenta_bancaria_beneficiario (en_espera_desde NULLS FIRST, id)
  WHERE estado_verificacion IN ('PENDIENTE','EN_REVISION');

-- Extracto y auditoría de dinero
CREATE INDEX ix_movimiento_cuenta_fecha
  ON movimiento_billetera (cuenta_billetera_id, registrado_en DESC);
CREATE INDEX ix_transaccion_ocurrida ON transaccion_billetera USING brin (ocurrida_en);

-- Motor de umbrales
CREATE INDEX ix_operelev_periodo ON registro_operacion_relevante (periodo_remision, formulario)
  WHERE NOT exento;
CREATE INDEX ix_operelev_usuario_fecha
  ON registro_operacion_relevante (usuario_id, fecha_operacion DESC);
```

## Consultas de verificación

Se corren en cada despliegue y en el control diario. **Todas deben devolver cero
filas.**

```sql
-- 1) Transacciones descuadradas
SELECT t.id FROM transaccion_billetera t
  JOIN movimiento_billetera m ON m.transaccion_id = t.id
 WHERE t.estado = 'APLICADA'
 GROUP BY t.id
HAVING SUM(CASE WHEN m.sentido='DEBITO' THEN m.monto ELSE -m.monto END) <> 0;

-- 2) Saldo cacheado que no coincide con el libro
SELECT c.id, c.saldo_disponible, SUM(CASE WHEN m.sentido='CREDITO' THEN m.monto
                                          ELSE -m.monto END) AS calculado
  FROM cuenta_billetera c
  LEFT JOIN movimiento_billetera m ON m.cuenta_billetera_id = c.id
 GROUP BY c.id, c.saldo_disponible
HAVING c.saldo_disponible + c.saldo_retenido
     <> COALESCE(SUM(CASE WHEN m.sentido='CREDITO' THEN m.monto ELSE -m.monto END),0);

-- 3) Días con encaje incumplido
SELECT fecha, ratio_cobertura FROM conciliacion_custodia WHERE NOT cumple_encaje;

-- 4) Obligaciones de reporte vencidas
SELECT codigo, periodo, fecha_limite FROM reporte_regulatorio r
  JOIN catalogo_reporte_regulatorio c ON c.id = r.catalogo_reporte_id
 WHERE r.estado <> 'ENVIADO' AND r.fecha_limite < current_date;

-- 5) Entregas con comisión no trazable al tarifario
SELECT d.id FROM deduccion_entrega d
  LEFT JOIN cargo_comision cc ON cc.deduccion_entrega_id = d.id
 WHERE d.tipo = 'COMISION_PLATAFORMA' AND cc.id IS NULL;

-- 6) Reclamos cerrados favorables sin reparación
SELECT codigo FROM reclamo_cliente
 WHERE estado='CERRADO' AND resultado='FAVORABLE'
   AND monto_reclamado IS NOT NULL AND devolucion_comision_id IS NULL;

-- 7) R-AUD-10 · eslabones rotos en la cadena de transacciones
-- Cada fila debe apuntar al hash de su predecesora por secuencia. Detecta tanto
-- una alteración como una eliminación: si falta un eslabón, el siguiente queda
-- apuntando a un hash que ya no existe.
SELECT t.id, t.secuencia, t.hash_anterior, prev.hash_registro AS esperado
  FROM transaccion_billetera t
  LEFT JOIN LATERAL (
        SELECT p.hash_registro FROM transaccion_billetera p
         WHERE p.secuencia < t.secuencia
         ORDER BY p.secuencia DESC LIMIT 1) prev ON TRUE
 WHERE t.hash_anterior IS DISTINCT FROM prev.hash_registro;

-- 8) R-AUD-10 · eslabones rotos en la cadena de la bitácora
SELECT b.id, b.secuencia, b.hash_anterior, COALESCE(prev.hash_registro, repeat('0',64)) AS esperado
  FROM bitacora_evento b
  LEFT JOIN LATERAL (
        SELECT p.hash_registro FROM bitacora_evento p
         WHERE p.secuencia < b.secuencia
         ORDER BY p.secuencia DESC LIMIT 1) prev ON TRUE
 WHERE b.hash_anterior IS DISTINCT FROM COALESCE(prev.hash_registro, repeat('0',64));

-- 9) R-AUD-10 · patas huérfanas o transacciones aplicadas sin patas
-- Las patas no entran en el hash del encabezado (ver R-AUD-03): esta consulta es
-- la que cubre ese flanco.
SELECT m.id AS movimiento_huerfano, NULL::uuid AS transaccion_sin_patas
  FROM movimiento_billetera m
  LEFT JOIN transaccion_billetera t ON t.id = m.transaccion_id
 WHERE t.id IS NULL
UNION ALL
SELECT NULL, t.id FROM transaccion_billetera t
 WHERE t.estado = 'APLICADA'
   AND NOT EXISTS (SELECT 1 FROM movimiento_billetera m WHERE m.transaccion_id = t.id);

-- 10) R-BIL-20 · transacciones que mezclan monedas
SELECT t.id, t.moneda, c.moneda AS moneda_cuenta
  FROM transaccion_billetera t
  JOIN movimiento_billetera m ON m.transaccion_id = t.id
  JOIN cuenta_billetera c ON c.id = m.cuenta_billetera_id
 WHERE c.moneda <> t.moneda;

-- 11) R-SEG-03 · tablas con datos de titular sin RLS forzada
--     Recorre todos los esquemas de servicio. Filtraba por `public`, igual que la
--     funcion que aplica RLS, asi que devolvia cero filas SIEMPRE: la verificacion
--     que debia denunciar el agujero lo estaba tapando.
SELECT n.nspname || '.' || c.relname FROM pg_class c
  JOIN pg_namespace n ON n.oid = c.relnamespace
 WHERE n.nspname NOT IN ('pg_catalog','information_schema','pg_toast')
   AND n.nspname NOT LIKE 'pg_temp%'
   AND c.relkind = 'r'
   AND EXISTS (SELECT 1 FROM pg_attribute a
                WHERE a.attrelid = c.oid AND a.attname = 'usuario_id'
                  AND NOT a.attisdropped)
   AND NOT c.relrowsecurity;

-- 12) R-CTB-09 · R-CTB-22 · saldo contable en caché que no coincide con el mayor
--     El equivalente contable de la consulta 2: el saldo es caché, el libro es la
--     verdad, y si difieren gana el libro y hay que explicar por qué.
SELECT c.id, c.codigo, c.saldo AS cacheado, COALESCE(l.derivado, 0) AS derivado
  FROM cuenta_contable c
  LEFT JOIN LATERAL (
        SELECT SUM(CASE WHEN c.naturaleza = 'DEUDORA' THEN m.debe - m.haber
                        ELSE m.haber - m.debe END) AS derivado
          FROM movimiento_contable m WHERE m.cuenta_id = c.id) l ON TRUE
 WHERE c.saldo <> COALESCE(l.derivado, 0);

-- 13) R-AUD-11 · asientos donde el estado y el enlace de reversa se contradicen
--     La restricción lo impide al insertar; esta consulta detecta lo que hubiera
--     entrado antes de que existiera.
SELECT id, numero, estado, asiento_reversa_id
  FROM asiento_contable
 WHERE (estado = 'REVERSADO') <> (asiento_reversa_id IS NOT NULL);

-- R-REP-07 · huecos entre etapas consecutivas de un mismo modelo
--     La restriccion impide el solape; el hueco solo se ve mirando la vecina. Un
--     puntaje que cae en un hueco se queda sin etapa.
SELECT a.modelo_id, a.codigo, a.hasta, s.codigo AS siguiente, s.desde
  FROM etapa a
  JOIN LATERAL (
        SELECT b.codigo, b.desde FROM etapa b
         WHERE b.modelo_id = a.modelo_id AND b.orden > a.orden
         ORDER BY b.orden LIMIT 1) s ON TRUE
 WHERE s.desde <> a.hasta;

-- R-AUD-05 / R-AUD-13 · asientos en firme que no cuadran, con menos de dos líneas
--     o con alguna línea negativa o de dos lados (TYA-DINERO-001). Las reglas lo
--     impiden desde ahora; esta consulta encuentra lo que haya entrado antes. Lo que
--     aparezca se corrige con contra-asiento, nunca con UPDATE (regla 91.1.3).
SELECT a.id, a.estado, count(m.id) AS lineas,
       COALESCE(SUM(m.debe),0) AS debe, COALESCE(SUM(m.haber),0) AS haber
  FROM asiento_contable a
  LEFT JOIN movimiento_contable m ON m.asiento_id = a.id
 WHERE a.estado IN ('CONFIRMADO', 'REVERSADO')
 GROUP BY a.id, a.estado
HAVING count(m.id) < 2
    OR COALESCE(SUM(m.debe),0) <> COALESCE(SUM(m.haber),0)
    OR bool_or(m.debe < 0 OR m.haber < 0 OR (m.debe = 0) = (m.haber = 0));
```

## Cómo se aplica

El SQL de este documento se extrae a archivos ejecutables:

```bash
python3 scripts/generar_ddl.py     # esquema completo + catálogo + verificaciones
```

- `sql/40_reglas/restricciones.sql` — las restricciones de este documento
- `sql/50_verificacion/verificaciones.sql` — las consultas de control
- `sql/35_append_only/append_only.sql` — el sellado de las tablas append-only,
  emitido desde la lista `APPEND_ONLY` del modelo

El documento es la fuente de verdad; los `.sql` son derivados. Si hay que cambiar
una restricción, **se edita acá** y se regenera.

> [!tip] Verificado contra PostgreSQL
> El esquema completo aplica sin errores sobre PostgreSQL 16 y
> `sql/50_verificacion/prueba_humo.sql` comprueba que las restricciones
> **rechazan efectivamente** lo que deben rechazar: **68 comprobaciones, todas
> en OK**, incluidas saldo negativo, transacción descuadrada, doble
> idempotencia, `UPDATE` sobre tablas selladas, retención sin vencimiento,
> umbral sin cita normativa, vigencias solapadas, techo de límite superado y
> conversión sin tipo de cambio.
>
> Ejecutar la prueba contra una base ya sembrada destapó tres defectos que la
> revisión de escritorio no había visto: `fn_lim_evaluar` no aplicaba el techo
> en la primera operación de la ventana (comparación contra `NULL`), el saldo
> disponible no se mantenía desde el libro, y un `CHECK` incondicional impedía
> que las cuentas técnicas de contrapartida operaran en negativo. Los tres están
> corregidos.

## Ver también

[[Cumplimiento]] — qué norma obliga cada regla ·
[[_CasosDeUso]] — dónde se ejercita ·
[[_Entidades]] · [[Index]]
