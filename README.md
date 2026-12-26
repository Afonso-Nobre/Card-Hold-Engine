# Card hold engine

Handles a card payment from hold to final charge, including when messages arrive late, twice or out of order.

Work in progress.

## Run it

Needs Java 21 and Docker.

```
docker compose up -d
./gradlew run
curl localhost:8080/health
```

## Test it

```
./gradlew test
```
