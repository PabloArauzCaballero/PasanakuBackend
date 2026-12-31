-- Precondicion SINTETICA (base desechable): los grupos de ejemplo se siembran sin su registro de alta; para el sistema nadie
-- los creo. Se completa el de GRP-DEMO-02 con su organizador de ejemplo, para poder darlo de alta como anunciante.
INSERT INTO grupos.alta_grupo (grupo_id, creador_id, clave_idempotencia, huella_solicitud, fondo_por_periodo)
SELECT g.id, u.id, gen_random_uuid(), repeat('0', 64), 0
  FROM grupos.grupo g, identidad.usuario u WHERE g.codigo_publico='GRP-DEMO-02' AND u.codigo_publico='USR000001';
