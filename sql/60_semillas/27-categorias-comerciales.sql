-- Categorías de la tienda de aliados (MKT Ola 1, CU-140): concepto codificado que alimenta el carrusel con íconos 3D y el filtro `categoria` del catálogo.
-- GENERADO desde infra/seeders/minimos/27-categorias-comerciales.json — no editar a mano.

-- Procedencia: lista propuesta por Claude en docs/trabajo/2026-12-05-marketplace-socios/PLAN.md §H1.S1 (2026-12-05) y APROBADA por Pablo el 2026-12-06 (decisión D7, registrada en DECISIONES.md): catálogo interno de AportaYa, sin fuente externa. El código es estable y es la clave pública de la API; icono_clave es el nombre del ícono 3D en packages/diseno_flutter/assets/categorias/<icono_clave>.webp (contrato de assets del lote L4). Aprobada la lista, la resiembra no modifica filas existentes (DO NOTHING): el nombre, el orden y el ícono los administra el backoffice. `activa` NO se actualiza: la administra el backoffice (D7) y una resiembra no puede deshacer la decisión del operador (R0 #613, hallazgo 8).
INSERT INTO categoria_comercial (codigo, nombre, orden, icono_clave, activa) VALUES
  ('ALMACEN', 'Almacén y abarrotes', 10, 'almacen', TRUE),
  ('TECNOLOGIA', 'Tecnología', 20, 'tecnologia', TRUE),
  ('HOGAR', 'Hogar', 30, 'hogar', TRUE),
  ('SALUD_FARMACIA', 'Salud y farmacia', 40, 'salud_farmacia', TRUE),
  ('BELLEZA_CUIDADO', 'Belleza y cuidado personal', 50, 'belleza_cuidado', TRUE),
  ('MODA_CALZADO', 'Moda y calzado', 60, 'moda_calzado', TRUE),
  ('EDUCACION_LIBRERIA', 'Educación y librería', 70, 'educacion_libreria', TRUE),
  ('BEBES_NINOS', 'Bebés y niños', 80, 'bebes_ninos', TRUE),
  ('MASCOTAS', 'Mascotas', 90, 'mascotas', TRUE),
  ('DEPORTES', 'Deportes', 100, 'deportes', TRUE),
  ('FERRETERIA_CONSTRUCCION', 'Ferretería y construcción', 110, 'ferreteria_construccion', TRUE),
  ('RESTAURANTES_COMIDA', 'Restaurantes y comida', 120, 'restaurantes_comida', TRUE),
  ('MOVILIDAD_REPUESTOS', 'Movilidad y repuestos', 130, 'movilidad_repuestos', TRUE),
  ('SERVICIOS', 'Servicios', 140, 'servicios', TRUE)
ON CONFLICT (codigo) DO NOTHING;
