-- Cuantas cuentas del personal tienen hoy mas de un cargo. Solo cuenta: no quita ni cambia nada.
-- Cargo: rol vigente que se le puede dar al personal (RolesParaPersonalInterno).
SELECT count(*)::int AS cuentas_con_dos_cargos
  FROM (
    SELECT a.usuario_id
      FROM identidad.asignacion_rol a
      JOIN identidad.rol r ON r.id = a.rol_id
     WHERE a.revocada_en IS NULL
       AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now())
       AND r.ambito <> 'GRUPO'
       AND r.codigo NOT IN ('PARTICIPANTE', 'ORGANIZADOR', 'ANUNCIANTE')
       AND r.codigo NOT LIKE 'SERVICIO\_%'
     GROUP BY a.usuario_id
    HAVING count(*) > 1
  ) c;
