#!/bin/sh
set -eu
# The image volume can initially contain a root-owned 0400 Erlang cookie.
# Give only the broker its cookie; do not broaden file permissions.
chown rabbitmq:rabbitmq /var/lib/rabbitmq
if [ -f /var/lib/rabbitmq/.erlang.cookie ]; then
  chown rabbitmq:rabbitmq /var/lib/rabbitmq/.erlang.cookie
  chmod 400 /var/lib/rabbitmq/.erlang.cookie
fi
exec docker-entrypoint.sh "$@"
