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

`swarm/images.env` fija la versión de cada servicio al commit publicado en GHCR. Los cuatro servicios y sus dependencias comparten la red `recetaya_backend`. MySQL y RabbitMQ usan volúmenes locales y se ejecutan en el nodo etiquetado. Esa configuración conserva sus datos en el mismo nodo durante los reinicios. Un fallo de ese nodo requiere recuperar sus datos antes de volver a levantar las dependencias.

Los servicios se prueban desde la red interna. Para exponerlos al cliente se necesita el punto de acceso que se defina para la demostración. El stack mantiene MySQL y RabbitMQ dentro de la red interna.

## Verificar el escalado

Cuando las tareas estén listas, comprueba Recetas, aumenta sus réplicas y repite la consulta:

```bash
docker run --rm --network recetaya_backend curlimages/curl --fail http://recetas:8080/api/v1/recetas
docker service scale recetaya_recetas=2
docker service ps recetaya_recetas
docker run --rm --network recetaya_backend curlimages/curl --fail http://recetas:8080/api/v1/recetas
```

Para el video, conserva la salida de `docker node ls`, `docker stack services recetaya` y `docker service ps recetaya_recetas`, junto con la prueba HTTP antes y después del escalado. La reserva asíncrona con RabbitMQ se verifica al integrar el productor y el consumidor.
