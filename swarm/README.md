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
