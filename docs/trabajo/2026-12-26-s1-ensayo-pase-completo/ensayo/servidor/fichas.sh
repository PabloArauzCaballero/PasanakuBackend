#!/usr/bin/env bash
# Dato SINTETICO del ensayo: ficha de personal a los administradores de prueba. En TEST la guia pide hacerlo por pantalla, nunca asi.
AQUI=$(cd "$(dirname "$0")" && pwd); . "$AQUI/comun.sh"
q "insert into identidad.usuario_interno(usuario_id,departamento,cargo) select distinct u.id,'Ensayo','Administrador sintetico' from identidad.usuario u join identidad.asignacion_rol a on a.usuario_id=u.id and a.revocada_en is null join identidad.rol_permiso rp on rp.rol_id=a.rol_id join identidad.permiso p on p.id=rp.permiso_id and p.codigo in ('ACCESOS_ADMINISTRAR','USUARIOS_INTERNOS_GESTIONAR','ROLES_INTERNOS_GESTIONAR') where not exists (select 1 from identidad.cuenta_servicio c where c.usuario_id=u.id) on conflict (usuario_id) do nothing"
