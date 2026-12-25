-- Casos sinteticos para operadores-sin-ingreso.sql. Se corre antes que ella, en una transaccion que se deshace.
-- Esperado: C (sin correo), D (nadie lo comprobo) y E (tuvo autenticador). No salen A, B ni F.
begin; set local session_replication_role=replica;
create function pg_temp.mete(tabla text, fijos jsonb) returns uuid language plpgsql as $$ declare c record; cols text; vals text; ok text; x uuid := gen_random_uuid(); begin
 for c in select column_name n, data_type t, character_maximum_length l, is_nullable nu, column_default d from information_schema.columns where table_schema='identidad' and table_name=tabla loop
  if c.n='id' then cols:=concat_ws(',',cols,'id'); vals:=concat_ws(',',vals,quote_literal(x)); continue; end if;
  if fijos ? c.n then cols:=concat_ws(',',cols,c.n); vals:=concat_ws(',',vals,quote_nullable(fijos->>c.n)); continue; end if;
  continue when c.nu='YES' or c.d is not null;
  ok := null;
  select (regexp_match(pg_get_constraintdef(oid),'''([A-Z_]+)'''))[1] into ok from pg_constraint where conrelid=('identidad.'||tabla)::regclass and contype='c' and pg_get_constraintdef(oid) ~ ('\m'||c.n||'\M') limit 1;
  cols:=concat_ws(',',cols,c.n); vals:=concat_ws(',',vals,case when ok is not null then quote_literal(ok) when c.t='uuid' then 'gen_random_uuid()' when c.t like 'timestamp%' then 'now()' when c.t='date' then '''1990-01-01''' when c.t in ('integer','smallint','bigint','numeric') then '1' when c.t='boolean' then 'false' when c.t like 'json%' then '''{}''' else 'left(md5(random()::text),'||least(coalesce(c.l,20),20)||')' end);
 end loop; execute format('insert into identidad.%I (%s) values (%s)',tabla,cols,vals); return x; end $$;
do $$ declare u uuid; r uuid:=(select id from identidad.rol where codigo='SUPER_ADMIN'); k text; begin
 foreach k in array array['A-TOTP','B-INTERNO','C-SINCORREO','D-DUDOSO','E-BAJA','F-INACTIVO'] loop
  u:=pg_temp.mete('usuario',jsonb_build_object('codigo_publico',k,'estado',case when k like 'F%' then 'SUSPENDIDO' else 'ACTIVO' end,'correo',case when k like 'C%' then null else lower(k)||'@correo.example' end));
  perform pg_temp.mete('asignacion_rol',jsonb_build_object('usuario_id',u,'rol_id',r,'ambito','GLOBAL'));
  if k like 'B%' then perform pg_temp.mete('usuario_interno',jsonb_build_object('usuario_id',u)); end if;
  if k like 'A%' or k like 'E%' then perform pg_temp.mete('factor_mfa',jsonb_build_object('usuario_id',u,'tipo','TOTP','activo',(k like 'A%')::text,'confirmado_en',now(),'secreto_cifrado','enc:v1:x')); end if;
 end loop; end $$;
