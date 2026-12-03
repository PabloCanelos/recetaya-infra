# CloudFormation — RecetaYa API Gateway

Esta carpeta contiene una copia de la plantilla exportada del stack AWS existente `recetaya-api-routes` (región `us-east-1`).

## Alcance

- Crea/configura un autorizador tipo REQUEST que utiliza la Lambda JWT existente.
- Concede permiso de invocación a API Gateway.
- Define siete rutas HTTP: login, usuarios, GET/POST recetas, GET/POST medicamentos y GET dispensaciones.
- Reutiliza un API Gateway e integraciones existentes mediante parámetros (no crea las integraciones, SQS ni las funciones Lambda).

## CI/CD

`.github/workflows/cloudformation.yml` valida automáticamente esta plantilla en push y pull request mediante `cfn-lint`. El despliegue queda disponible únicamente bajo ejecución manual (`workflow_dispatch`, opción `desplegar=true`).

**Precaución:** antes de autorizar un despliegue, comparar la plantilla del repositorio con el stack en AWS y revisar su conjunto de cambios. No se debe ejecutar el despliegue sólo para obtener una captura. Los secretos AWS de la organización deben estar configurados para la ejecución autorizada.

## Comprobación desde consola AWS

1. CloudFormation → `recetaya-api-routes` → Plantilla: comparar con `recetaya-api-routes.yaml`.
2. Revisar estado del stack y sus parámetros; deben coincidir con el entorno.
3. Verificar las rutas en API Gateway y el autorizador JWT.

Esta plantilla cubre únicamente la configuración de API Gateway. La creación de la cola SQS y de las funciones Lambda se documenta y gestiona por separado.
