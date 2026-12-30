# Running on Kubernetes locally

The manifests are checked against the Kubernetes API schemas in strict mode, but they have not been run in a cluster yet.

You need [kind](https://kind.sigs.k8s.io) and kubectl, and about 10 GB of memory for Docker.

```bash
docker compose build
kind create cluster --name seatrush
for s in web gateway event-service booking-service payment-service notification-service; do
  kind load docker-image "seatrush/$s" --name seatrush
done
kubectl kustomize --load-restrictor LoadRestrictionsNone infra/k8s/local | kubectl apply -f -
kubectl -n seatrush wait --for=condition=available deployment --all --timeout=10m
```

The services restart a few times until Postgres and Kafka accept connections. That is expected.

Tokens are issued for `localhost` addresses, so forward the same ports that Docker Compose uses:

```bash
kubectl -n seatrush port-forward service/web 3000:80 &
kubectl -n seatrush port-forward service/keycloak 8180:8080 &
```

Then open http://localhost:3000. The autoscaler needs [metrics-server](https://github.com/kubernetes-sigs/metrics-server),
which kind does not include. Without it, booking-service stays at two replicas.

Remove everything with `kind delete cluster --name seatrush`.
