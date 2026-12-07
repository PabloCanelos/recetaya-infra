# Despliegue de RecetaYa en Docker Swarm

Prepara dos equipos Linux con Docker Engine, uno para el manager y otro para el worker. Los nodos necesitan conectividad privada entre sí y acceso al registro de imágenes. Antes de iniciar, comprueba los puertos internos de Swarm entre los nodos, TCP 2377, TCP/UDP 7946 y UDP 4789.

## Nodos y secretos

1. En el manager, desde la raíz del repo, ejecuta `bash swarm/init-manager.sh IP_PRIVADA_MANAGER`. El script inicializa Swarm si está inactivo y etiqueta el manager como nodo de almacenamiento.
2. Desde el manager, consulta `docker swarm join-token worker`. Ejecuta el comando que devuelve en el worker. Trata el token como credencial del clúster.
3. En el manager, verifica ambos nodos con `docker node ls` y ejecuta `bash swarm/create-secrets.sh`. El script crea las credenciales del stack y conserva los secretos que ya existen.
4. En el manager, inicia sesión en `ghcr.io` con una cuenta que pueda leer los cuatro paquetes privados. `docker stack deploy --with-registry-auth` permite que el worker descargue las imágenes.

## Validar y desplegar

Desde la raíz de `recetaya-infra` en el manager:

```bash
set -a
. ./swarm/images.env
set +a
docker stack config --compose-file stack.yml >/dev/null
docker stack deploy --with-registry-auth --compose-file stack.yml recetaya
docker stack services recetaya
docker stack ps recetaya
```

`swarm/images.env` fija la versión de cada microservicio al commit publicado en GHCR. Los cuatro microservicios comparten la red `recetaya_backend` con MySQL. MySQL usa un volumen local y se ejecuta en el nodo etiquetado. Si ese nodo falla, recupera los datos de MySQL antes de levantar la base de datos en otro nodo.

Los servicios se prueban desde la red interna. MySQL se mantiene en esa red. El acceso del cliente se configura para la demostración.

## Actualizar un stack existente sin recrear servicios

Conserva una copia de `stack.yml` en el manager, reemplázalo por la versión actualizada y valida la configuración con `docker stack config -c stack.yml` después de cargar `swarm/images.env`. Para retirar el broker de un stack ya desplegado, elimina únicamente `recetaya_rabbitmq` con `docker service rm recetaya_rabbitmq`. Esta operación conserva los volúmenes y los secretos existentes. Comprueba los cinco servicios con `docker stack services recetaya`.

## Verificar el escalado

Cuando las tareas estén listas, comprueba Recetas, aumenta sus réplicas y repite la consulta:

```bash
docker run --rm --network recetaya_backend curlimages/curl --fail http://recetas:8080/api/v1/recetas
docker service scale recetaya_recetas=2
docker service ps recetaya_recetas
docker run --rm --network recetaya_backend curlimages/curl --fail http://recetas:8080/api/v1/recetas
```

Para el video, conserva la salida de `docker node ls`, `docker stack services recetaya` y `docker service ps recetaya_recetas`, junto con la prueba HTTP antes y después del escalado. La reserva asíncrona se verifica al integrar Recetas con Amazon SQS, AWS Lambda e Inventario.

## Desplegar con GitHub Actions

Los workflows de los microservicios prueban y publican las imágenes en GHCR. Para desplegar una versión, actualiza `swarm/images.env` con el SHA de la imagen publicada. El workflow de infraestructura valida el stack en cada PR. En `main`, un cambio de despliegue inicia la actualización si está configurado el manager. También se puede iniciar desde **Actions → Validar y desplegar Swarm → Run workflow** en `main`.

En **Settings → Secrets and variables → Actions** de `recetaya-infra`, crea la variable `SWARM_MANAGER_INSTANCE_ID` con el ID del manager y los secretos `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` y `AWS_SESSION_TOKEN` de Learner Lab. Renueva los tres cuando caduque la sesión. Configura primero los secretos y luego la variable, que habilita el job de AWS.

El manager debe estar en ejecución en `us-east-1`, registrado en Systems Manager, con los secretos de Swarm ya creados y el acceso a GHCR configurado para Docker como root. Comprueba que la sesión de Learner Lab permite `ssm:SendCommand` para el manager y `ssm:ListCommandInvocations` para consultar el resultado. Si aparece `AccessDenied`, guarda el mensaje para revisar el permiso.

La ejecución envía el stack del commit al manager y verifica los cuatro endpoints en la red interna de Swarm. Guarda el enlace al run, el SHA, los estados de los servicios y los códigos HTTP. Si necesitas desplegar manualmente otra versión, usa los archivos del commit correspondiente.

## Productor SQS de la EFT

En **ambos** nodos propios, desde una copia del fork, instala el mismo renovador antes de desplegar el stack. Usa el ID de tu cuenta AWS confirmada.

```bash
sudo install -D -m 0755 swarm/renew-eft-sqs.py /usr/local/libexec/recetaya-eft-sqs.py
sudo bash swarm/install-eft-sqs-renewer.sh "$AWS_EXPECTED_ACCOUNT"
```

El perfil EC2 del host solicita a STS una sesión de hasta 15 minutos, acotada a `sqs:SendMessage` sobre `recetaya-reservas-prueba`. El temporizador renueva cada 90 segundos. La sesión permanece en `/run` y el archivo se reemplaza de forma atómica. Solo Recetas monta ese directorio en lectura y usa `credential_process`. Un reinicio de la EC2 vuelve a crear el directorio y activa el temporizador. La renovación no reinicia la tarea.

Antes de la defensa, verifica en ambos nodos `systemctl is-active recetaya-eft-sqs.timer` y consulta `journalctl -u recetaya-eft-sqs.service` para comprobar una emisión reciente. Verifica el flujo con la cola propia y conserva únicamente el estado y la expiración de cada renovación. Evita imprimir el archivo de sesión. Si el permiso o el perfil dejan de estar disponibles, el temporizador registra el fallo y la última sesión caduca según su plazo.

Para revertir, restaura primero la especificación anterior de Recetas, con su URL de cola vacía y sin el montaje. Después deshabilita el temporizador y el servicio en ambos nodos y retira sus archivos y la sesión de `/run`. No purgues la cola como parte del rollback.

### Evidencia del productor · 7 de diciembre de 2026

- Worker emitió una sesión con su perfil desde SSM `54f7f0aa-a8d3-474c-94f6-c04b1b804e13`.
- Dos réplicas, una por nodo, respondieron HTTP 200. En SSM `6b372c40-617d-4c0d-a443-5cf0884f9c29`, ambas tareas conservaron su identificador y cero reinicios mientras avanzó la expiración del archivo. Las dos sesiones renovadas denegaron `GetQueueAttributes`.
- POST único desde el worker, SSM `332c77f7-a7a8-419c-bfa8-87e01cd57442`, 19:25:14 de Chile. HTTP 201, receta sintética `1`, estado `PENDIENTE_RESERVA`. El log del productor confirmó el envío a SQS.
- La asociación SQS → Lambda se mantuvo deshabilitada. La reserva y el cambio de estado son evidencia de una etapa posterior y requieren preparar stock de prueba antes de consumir el mensaje.
