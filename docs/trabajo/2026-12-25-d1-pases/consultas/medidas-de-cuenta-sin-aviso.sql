-- CU-134 (regla 91.4) · cuentas frenadas o con una medida propuesta, sin el aviso registrado. SOLO LECTURA.
--
-- Una medida sin aviso no tiene plazo de descargo, y sin plazo no se confirma: queda abierta hasta que alguien registre el aviso
-- o el expediente prescriba. Las filas van a Cumplimiento.
--
-- Origen: E17, `docs/operacion/medidas-de-cuenta-sin-aviso.sql` (d74772dbd). Aca se agrega una linea: las cuentas de servicio no son personas.
-- Uso:   la funcion `sql` de la guia del pase, con la opcion -X
-- Rol:   el administrador de la base, o `svc_identidad` (la politica de fila solo muestra expedientes al personal y al proceso;
--        por eso se declara `app.rol = sistema`, solo dentro de esta transaccion).
-- Salida: identificadores internos, estados y dias. Ni nombres, ni documentos, ni causal, ni motivo.
--
-- «Aviso registrado» = `expediente_medida_cuenta.notificada_en` tiene fecha. Lo escribe `registrarNotificacionDeMedida`; es lo que
-- hace correr el plazo.
\pset pager off
BEGIN TRANSACTION READ ONLY;
SELECT set_config('app.rol', 'sistema', true) \g /dev/null

-- caso: CAUTELAR_SIN_AVISO  la cuenta ya esta frenada y a la persona no se le registro el aviso
--       PROPUESTA_SIN_AVISO la cuenta sigue andando y la medida espera el aviso
--       SIN_EXPEDIENTE      la cuenta de una persona esta frenada y no hay ningun expediente abierto que lo explique
WITH abiertos AS (
  SELECT e.id, e.usuario_id, e.estado, e.cautelar, e.notificada_en, e.propuesta_en, e.prescribe_en
    FROM identidad.expediente_medida_cuenta e
   WHERE e.cerrada_en IS NULL
), sin_aviso AS (
  SELECT CASE WHEN a.cautelar THEN 'CAUTELAR_SIN_AVISO' ELSE 'PROPUESTA_SIN_AVISO' END AS caso,
         a.usuario_id, u.estado AS estado_cuenta, a.id AS expediente_id, a.estado AS estado_expediente,
         floor(extract(epoch FROM now() - a.propuesta_en) / 86400)::int AS dias,
         floor(extract(epoch FROM a.prescribe_en - now()) / 86400)::int AS dias_para_prescribir
    FROM abiertos a JOIN identidad.usuario u ON u.id = a.usuario_id
   WHERE a.notificada_en IS NULL
), sin_expediente AS (
  -- No se guarda desde cuando esta frenada: los dias quedan vacios. El personal interno se suspende por otro camino (CU-08).
  SELECT 'SIN_EXPEDIENTE' AS caso, u.id AS usuario_id, u.estado AS estado_cuenta, NULL::uuid AS expediente_id,
         NULL::text AS estado_expediente, NULL::int AS dias, NULL::int AS dias_para_prescribir
    FROM identidad.usuario u
   WHERE u.estado IN ('SUSPENDIDO', 'BLOQUEADO_SEGURIDAD')
     AND NOT EXISTS (SELECT 1 FROM abiertos a WHERE a.usuario_id = u.id)
     AND NOT EXISTS (SELECT 1 FROM identidad.usuario_interno i WHERE i.usuario_id = u.id)
     AND NOT EXISTS (SELECT 1 FROM identidad.cuenta_servicio s WHERE s.usuario_id = u.id)
)
SELECT * FROM sin_aviso
UNION ALL
SELECT * FROM sin_expediente
ORDER BY caso, dias DESC NULLS LAST, usuario_id;

ROLLBACK;
