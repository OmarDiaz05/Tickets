-- Consecutivo de folio por año (Flyway V5).
-- Al crear un ticket se bloquea la fila del año (SELECT ... FOR UPDATE) y se reserva el siguiente
-- consecutivo, así dos creaciones simultáneas nunca calculan el mismo folio: la segunda espera a que
-- la primera confirme. La fila de cada año se crea con el primer ticket, partiendo del folio más alto
-- que ya exista en tickets (por eso no hace falta cargar datos aquí).
-- No editar: los cambios van en una migración nueva (V6__..., V7__...).

create table folios_consecutivos (
    anio integer not null,
    ultimo integer not null,
    primary key (anio)
);
