# EFT — RF08 y RF09, dispensación integrada

## Alcance y contratos

En la cuenta individual de AWS Academy, región us-east-1, se habilitó
POST /api/v1/dispensaciones con JWT FARMACEUTICO. El autorizador valida
la firma y entrega el ID autenticado al proxy. El proxy reemplaza el
encabezado de identidad con el valor del contexto del autorizador.
El endpoint acepta idReceta y obtiene los detalles de la reserva.

Dispensación guarda una operación PENDIENTE con unicidad por receta
antes de solicitar cambios remotos. Usa el PUT privado de Inventario
que bloquea reserva y stock y el PATCH existente de Recetas. Marca la
operación COMPLETADA tras confirmar ambos pasos. Si se pierde una
respuesta, relee el estado y continúa con el mismo comprobante. Un 202
conserva la operación pendiente para repetir el mismo POST con el mismo
farmacéutico. El reintento requiere intervención del cliente. El tramo
entre proxy y microservicio se apoya en el perímetro privado existente.

El sistema no aplica una transacción distribuida. Si el stock se
confirma y Recetas falla, existe un estado intermedio hasta el reintento.
Para una reversión, retirar primero la ruta POST y revisar cualquier
operación pendiente antes de volver a los binarios anteriores.

## Trazabilidad

- [Fork personal de Dispensación](https://github.com/PabloCanelos/recetaya-dispensacion/tree/47f77e6c7e6c720669ea1f4f8c87cf37de3e0db5).
  La revisión 47f77e6 es la desplegada. El commit 204064f solo cambia CI.
- [CI inicial de Dispensación](https://github.com/PabloCanelos/recetaya-dispensacion/actions/runs/48181644991).
  Compilación, pruebas, JAR y construcción de imagen pasaron. GHCR denegó
  la publicación del fork. Ambos nodos construyeron la imagen local desde
  el SHA verificado mediante SSM d260598a-754e-4e03-84fa-a5835c1659f1.
- [CI de Dispensación corregido](https://github.com/PabloCanelos/recetaya-dispensacion/actions/runs/48182538064).
  Ocho pruebas pasaron, incluida la prueba de contexto con MySQL y siete
  casos de coordinación. GHCR quedó omitido para esta rama.
- [CI serverless](https://github.com/PabloCanelos/recetaya-infra/actions/runs/48181475841).
  Autorizer JWT (40), proxy HTTP (14) y reserva-stock (13) pasaron.
  Se desplegaron los JAR de JWT y proxy de dd43b39. Reserva-stock quedó intacta.
- [Validación IE14](https://github.com/PabloCanelos/recetaya-infra/actions/runs/48183215483).
  Lint y ocho comprobaciones exitosas. Login es la única ruta pública.

La comprobación SQL previa devolvió cero dispensaciones y cero recetas
duplicadas. El despliegue SSM ff675227-d1d4-4148-becc-64b653f787d3
aplicó y verificó el índice único, actualizó solo Dispensación y verificó
los cinco servicios 1/1. El POST privado sin identidad devolvió 403.
Se añadió el rol de aplicación FARMACEUTICO y una cuenta sintética
activa, con contraseña BCrypt y credencial cifrada localmente.

## Prueba real por API Gateway

| Acción | HTTP | ID Gateway |
| --- | --- | --- |
| Login MEDICO | 200 | IFsAojKVoAMEbXQ= |
| Login FARMACEUTICO | 200 | IFsBMgKyIAMEVNA= |
| POST sin JWT | 401 | IFsBRhCwoAMEbRQ= |
| POST como MEDICO | 403 | IFsBWie9oAMEbBQ= |
| Consulta de recetas reservadas como FARMACEUTICO | 200 | IFsBsjdfIAMEVVw= |
| Alta de receta sintética | 201 | IFsENiNYIAMEViQ= |
| POST concurrente 1 | 201 | IFsGhheUIAMEWpw= |
| POST concurrente 2 | 200 | IFsGig-WIAMEVJA= |
| Repetición del POST | 200 | IFsG3h0KIAMEb6Q= |
| Listado de dispensaciones como FARMACEUTICO | 200 | IFsG8g-5oAMEVLw= |

Los POST concurrentes incluyeron un encabezado de identidad suministrado
por el cliente. Ambos comprobantes reflejaron la identidad del JWT y
el mismo ID de dispensación 2. El reintento también devolvió ese ID.

SSM 614d85b9-d1a1-4fb6-b671-2c956af0a4c0 verificó la receta sintética 3
en STOCK_RESERVADO, reserva 2 ACTIVA y stock 3 disponible 1 y reservado 1.

SSM 6b6a78f6-93e9-4970-9d8a-57f9606cdf30 verificó una sola dispensación
COMPLETADA, la receta y la reserva en DISPENSADA y stock disponible 1,
reservado 0. Las lecturas de los cinco registros de IE18 coincidieron
con la huella anterior al lote. SQS–Lambda permaneció Enabled, lote 1.

Los fallos parciales se simularon en pruebas automatizadas. AWS se usó
para concurrencia, autorización y persistencia reales. No se provocaron
interrupciones deliberadas de servicios en el entorno individual.
