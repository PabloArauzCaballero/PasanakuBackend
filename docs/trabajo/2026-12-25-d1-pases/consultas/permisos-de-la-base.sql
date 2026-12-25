-- Solo lectura. Los permisos de la base misma no viajan en un respaldo: despues de restaurar o copiar una base hay que volver a
-- aplicar el esquema, y esto lo comprueba (condicion 131). No usar en su lugar sql/50_verificacion/prueba_humo.sql: siembra filas.
SELECT CASE WHEN count(*) = 0 THEN 'PARAR: no encontre los roles de servicio'
            WHEN count(*) FILTER (WHERE has_database_privilege(rolname, current_database(), 'TEMP') OR has_database_privilege(rolname, current_database(), 'CREATE')) = 0 THEN 'SEGUIR'
            ELSE 'PARAR: volver a aplicar el esquema' END AS permisos_de_la_base
  FROM pg_roles WHERE rolname LIKE 'svc\_%';
