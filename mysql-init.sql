CREATE DATABASE IF NOT EXISTS db_inventario;
CREATE DATABASE IF NOT EXISTS recetaya_recetas;
CREATE DATABASE IF NOT EXISTS recetaya_dispensacion;

GRANT ALL PRIVILEGES ON db_inventario.* TO 'recetaya'@'%';
GRANT ALL PRIVILEGES ON recetaya_recetas.* TO 'recetaya'@'%';
GRANT ALL PRIVILEGES ON recetaya_dispensacion.* TO 'recetaya'@'%';
