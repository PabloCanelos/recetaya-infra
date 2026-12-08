# EFT — Validación funcional CRUD

Cuenta individual AWS Academy terminada en 0043, región us-east-1.
Lote sintético EFT-CRUD-3f1ff70f54. Se preservaron la cuenta de demostración
MEDICO y todos los registros acreditados en IE18.

## Resultados

| Servicio | Resultado final |
| --- | --- |
| Auth | Alta REST 201 del usuario sintético 2, lectura 200, edición y relectura 200, borrado 204 y ausencia 404. Se verificó que no estuviera referenciado por Recetas ni Dispensación. |
| Inventario | Alta, lectura, edición y relectura 200 del medicamento, sucursal y stock sintéticos 2. La cantidad disponible persistió de 1 a 2 sin reserva. Se verificaron dependencias y se borraron en orden stock, medicamento y sucursal. Los tres GET posteriores devolvieron 404. |
| Recetas | Alta 201 por Gateway de la receta 2 con cantidad 3 y un solo medicamento. Se observó PENDIENTE_RESERVA en el alta y RESERVA_RECHAZADA en un GET posterior. El detalle persistió, la reserva por receta devolvió 404 y el stock sintético permaneció disponible 2 y reservado 0. Tras verificar que no quedara dispensación asociada, el borrado devolvió 204 y el GET devolvió 404. El listado de detalles quedó vacío. |
| Dispensación | Alta 201 de un registro sintético con un detalle y referencia a la receta de prueba. Lectura, cambio de estado local y relectura 200. Borrado 204, GET por ID 404 y listado de detalles vacío. Esta prueba acredita persistencia del registro de Dispensación. |

El primer verificador de Dispensación rechazó por error el ID 1, que
correspondía a la primera alta de ese servicio. La solicitud de alta ya había
devuelto 201. La continuación encontró una única dispensación por el ID de
la receta de prueba, verificó su estado y referencia sintética y completó la
edición y el borrado sobre la misma fila. No se repitió el POST.

Quedaron fuera de este lote el CRUD administrativo de roles, el alta por
Gateway con un JWT real de FARMACEUTICO, y la confirmación o cancelación
de una reserva existente. No se amplió la política de rutas ni el alcance de
Dispensación a un flujo de entrega con actualización de Inventario.

## Integridad y continuidad

Las respuestas de los registros protegidos de IE18 fueron iguales antes
y después de cada ejecución. La receta 1 conservó STOCK_RESERVADO, la
reserva 1 ACTIVA y el stock 1 disponible 0 y reservado 1. La cuenta MEDICO
de demostración también coincidió en el control del primer lote.
El control final SSM ef35583f-f884-4f07-8c77-50aa9a598cab devolvió ambos
nodos Ready/Active y los cinco servicios 1/1. La HTTP API conservó sus siete
rutas y su política. SQS–Lambda siguió Enabled con lote 1.

## Evidencia HTTP

IE4 se respalda con los endpoints operativos, IE5 con las respuestas y
controles negativos, e IE7 con las lecturas posteriores a las escrituras y
las comprobaciones de ausencia. En la red privada se usa el ID de ejecución
SSM para correlación. El Gateway también devolvió su propio ID de solicitud.
Las lecturas internas de integridad y espera sin etiqueta quedan resumidas
en las comprobaciones de estado anteriores.

### Alta, lecturas y actualizaciones

SSM a70e3fa3-50ca-400d-8a64-1b394cd391a7

| Comprobación | Solicitud | HTTP | ID Gateway |
| --- | --- | --- | --- |
| Auth alta | POST /api/v1/usuarios | 201 | - |
| Auth lectura | GET /api/v1/usuarios/2 | 200 | - |
| Auth edición | PUT /api/v1/usuarios/2 | 200 | - |
| Auth relectura | GET /api/v1/usuarios/2 | 200 | - |
| Auth verificación de referencias | GET /api/v1/recetas | 200 | - |
| Auth borrado | DELETE /api/v1/usuarios/2 | 204 | - |
| Auth ausencia | GET /api/v1/usuarios/2 | 404 | - |
| Inventario alta medicamento | POST /api/v1/medicamentos | 200 | - |
| Inventario lectura medicamento | GET /api/v1/medicamentos/2 | 200 | - |
| Inventario edición medicamento | PUT /api/v1/medicamentos/2 | 200 | - |
| Inventario relectura medicamento | GET /api/v1/medicamentos/2 | 200 | - |
| Inventario alta sucursal | POST /api/v1/sucursales | 200 | - |
| Inventario lectura sucursal | GET /api/v1/sucursales/2 | 200 | - |
| Inventario edición sucursal | PUT /api/v1/sucursales/2 | 200 | - |
| Inventario relectura sucursal | GET /api/v1/sucursales/2 | 200 | - |
| Inventario alta stock | POST /api/v1/stock | 200 | - |
| Inventario lectura stock | GET /api/v1/stock/2 | 200 | - |
| Inventario edición stock | PUT /api/v1/stock/2 | 200 | - |
| Inventario relectura stock | GET /api/v1/stock/2 | 200 | - |
| Recetas alta Gateway | POST /api/v1/recetas | 201 | ICkELjJMoAMEVyQ= |
| Recetas lectura nueva | GET /api/v1/recetas/2 | 200 | - |
| Recetas relectura estado | GET /api/v1/recetas/2 | 200 | - |
| Recetas detalle persistido | GET /api/v1/detalle-recetas/receta/2 | 200 | - |
| Recetas sin reserva | GET /api/v1/reservas/receta/2 | 404 | - |
| Recetas stock sintético intacto | GET /api/v1/stock/2 | 200 | - |
| Dispensación alta | POST /api/v1/dispensaciones | 201 | - |

### Continuación y limpieza

SSM 00bc6b41-8d31-4159-8128-6a2d2d9cc0b4

| Comprobación | Solicitud | HTTP | ID Gateway |
| --- | --- | --- | --- |
| Recetas verifica identidad sintética | GET /api/v1/recetas/2 | 200 | - |
| Inventario verifica medicamento sintético | GET /api/v1/medicamentos/2 | 200 | - |
| Inventario verifica sucursal sintética | GET /api/v1/sucursales/2 | 200 | - |
| Inventario verifica stock sintético | GET /api/v1/stock/2 | 200 | - |
| Dispensación identifica el alta previa | GET /api/v1/dispensaciones/receta/2 | 200 | - |
| Dispensación lectura | GET /api/v1/dispensaciones/1 | 200 | - |
| Dispensación edición | PUT /api/v1/dispensaciones/1 | 200 | - |
| Dispensación relectura | GET /api/v1/dispensaciones/1 | 200 | - |
| Dispensación detalle consultado | GET /api/v1/detalles-dispensacion/dispensacion/1 | 200 | - |
| Dispensación vínculos antes del borrado | GET /api/v1/dispensaciones/receta/2 | 200 | - |
| Dispensación borrado | DELETE /api/v1/dispensaciones/1 | 204 | - |
| Dispensación ausencia | GET /api/v1/dispensaciones/1 | 404 | - |
| Dispensación ausencia de detalles | GET /api/v1/detalles-dispensacion/dispensacion/1 | 200 | - |
| Recetas verifica ausencia de reserva | GET /api/v1/reservas/receta/2 | 404 | - |
| Recetas verifica ausencia de dispensación | GET /api/v1/dispensaciones/receta/2 | 200 | - |
| Recetas borrado | DELETE /api/v1/recetas/2 | 204 | - |
| Recetas ausencia | GET /api/v1/recetas/2 | 404 | - |
| Recetas ausencia de detalles | GET /api/v1/detalle-recetas/receta/2 | 200 | - |
| Inventario comprueba stock sin reserva | GET /api/v1/stock/2 | 200 | - |
| Inventario comprueba referencias de reservas | GET /api/v1/reservas | 200 | - |
| Inventario comprueba referencias de recetas | GET /api/v1/recetas | 200 | - |
| Inventario borrado stock | DELETE /api/v1/stock/2 | 200 | - |
| Inventario ausencia stock | GET /api/v1/stock/2 | 404 | - |
| Inventario verifica ausencia de stock dependiente | GET /api/v1/stock | 200 | - |
| Inventario borrado medicamento | DELETE /api/v1/medicamentos/2 | 200 | - |
| Inventario ausencia medicamento | GET /api/v1/medicamentos/2 | 404 | - |
| Inventario borrado sucursal | DELETE /api/v1/sucursales/2 | 200 | - |
| Inventario ausencia sucursal | GET /api/v1/sucursales/2 | 404 | - |
