-- Catálogos iniciales (Flyway V2): roles, estados de ticket, prioridades y categorías de falla.
-- Mismos valores que cargaba DataInitializer. Cada fila se inserta solo si no existe otra
-- con el mismo nombre, así que en una base que ya tiene los catálogos (Neon) no se duplica nada.
-- No editar: los cambios de catálogos van en una migración nueva (V3__..., V4__...).

-- Roles
insert into roles (nombre)
select 'Cliente' where not exists (select 1 from roles where nombre = 'Cliente');
insert into roles (nombre)
select 'Administrador' where not exists (select 1 from roles where nombre = 'Administrador');

-- Estados de ticket (orden del flujo, 1 a 6)
insert into estados_ticket (nombre, orden)
select 'Abierto', 1 where not exists (select 1 from estados_ticket where nombre = 'Abierto');
insert into estados_ticket (nombre, orden)
select 'Registrado', 2 where not exists (select 1 from estados_ticket where nombre = 'Registrado');
insert into estados_ticket (nombre, orden)
select 'En proceso', 3 where not exists (select 1 from estados_ticket where nombre = 'En proceso');
insert into estados_ticket (nombre, orden)
select 'En pausa', 4 where not exists (select 1 from estados_ticket where nombre = 'En pausa');
insert into estados_ticket (nombre, orden)
select 'Resuelto', 5 where not exists (select 1 from estados_ticket where nombre = 'Resuelto');
insert into estados_ticket (nombre, orden)
select 'Cerrado', 6 where not exists (select 1 from estados_ticket where nombre = 'Cerrado');

-- Prioridades (nivel 1 a 4)
insert into prioridades (nombre, nivel)
select 'Baja', 1 where not exists (select 1 from prioridades where nombre = 'Baja');
insert into prioridades (nombre, nivel)
select 'Media', 2 where not exists (select 1 from prioridades where nombre = 'Media');
insert into prioridades (nombre, nivel)
select 'Alta', 3 where not exists (select 1 from prioridades where nombre = 'Alta');
insert into prioridades (nombre, nivel)
select 'Crítica', 4 where not exists (select 1 from prioridades where nombre = 'Crítica');

-- Categorías de falla
insert into categorias_falla (nombre)
select 'Conectividad' where not exists (select 1 from categorias_falla where nombre = 'Conectividad');
insert into categorias_falla (nombre)
select 'Enrutamiento' where not exists (select 1 from categorias_falla where nombre = 'Enrutamiento');
insert into categorias_falla (nombre)
select 'Servicio web' where not exists (select 1 from categorias_falla where nombre = 'Servicio web');
insert into categorias_falla (nombre)
select 'DNS' where not exists (select 1 from categorias_falla where nombre = 'DNS');
insert into categorias_falla (nombre)
select 'Red inalámbrica' where not exists (select 1 from categorias_falla where nombre = 'Red inalámbrica');
