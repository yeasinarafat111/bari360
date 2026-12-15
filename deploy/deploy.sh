#!/usr/bin/env bash
# Build the jar, copy it to the server and restart the service.
# Usage: KEY=~/.ssh/azure.pem ./deploy/deploy.sh      (optional: HOST=user@host)
set -euo pipefail

: "${KEY:?Set KEY to the path of your SSH private key, e.g. KEY=~/.ssh/azure.pem}"
HOST="${HOST:-azureuser@172.197.222.180}"
JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk-amd64}"
export JAVA_HOME

cd "$(dirname "$0")/.."
./mvnw -q -DskipTests package
JAR=$(ls target/bari360-*.jar | grep -v original | head -n 1)

scp -i "$KEY" -o StrictHostKeyChecking=accept-new "$JAR" "$HOST:/tmp/bari360.jar"
ssh -i "$KEY" "$HOST" 'sudo install -o bari360 -g bari360 -m 640 /tmp/bari360.jar /opt/bari360/bari360.jar \
  && rm /tmp/bari360.jar \
  && sudo systemctl restart bari360 \
  && sleep 25 \
  && curl -fsS http://127.0.0.1:8080/actuator/health && echo'
echo "Deployed $JAR to $HOST"
