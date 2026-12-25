-- La condición de E3 (restricciones.sql, compra_a_aliado) aplicada a mano SOLO en la base descartable, para
-- recorrer la compra contra el servidor de dev. No es el arreglo: el arreglo va en la fuente, con el PR de E3.
DO $$
DECLARE c text := 'comprada_por = fn_seg_usuario_actual() OR fn_seg_rol_privilegiado() OR fn_seg_es_sistema()';
BEGIN
  EXECUTE 'ALTER POLICY pol_compra_a_aliado_titular_sel ON publicidad.compra_a_aliado USING (' || c || ')';
  EXECUTE 'ALTER POLICY pol_compra_a_aliado_titular_ins ON publicidad.compra_a_aliado WITH CHECK (' || c || ')';
  EXECUTE 'ALTER POLICY pol_compra_a_aliado_titular_upd ON publicidad.compra_a_aliado USING (' || c || ') WITH CHECK (' || c || ')';
END $$;
