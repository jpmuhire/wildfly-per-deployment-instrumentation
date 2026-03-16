#!/usr/bin/env bash
# =============================================================================
# deploy-wildfly-azure.sh
# Deploy WildFly per-deployment OTel instrumentation on Azure VM
# Sends traces/metrics to Splunk Observability Cloud (eu2)
# =============================================================================
set -euo pipefail

# ── Configuration ──
RESOURCE_GROUP="rg-splunk-homelab"
LOCATION="westeurope"
VM_NAME="wildfly-otel-01"
VM_SIZE="Standard_D2s_v3"
VM_IMAGE="Ubuntu2204"
ADMIN_USER="azureuser"
SSH_KEY="$HOME/.ssh/id_rsa.pub"
NSG_NAME="${VM_NAME}-nsg"
VNET_NAME="${VM_NAME}-vnet"
PIP_NAME="${VM_NAME}-pip"
NIC_NAME="${VM_NAME}-nic"

# Splunk O11y Cloud
SPLUNK_ACCESS_TOKEN="VNVrIADIMj9f8ywBXvnzZA"
SPLUNK_REALM="eu2"

# Get user's public IP for NSG
MY_IP=$(curl -s https://api.ipify.org)

RED='\033[0;31m'; GREEN='\033[0;32m'; BLUE='\033[0;34m'; NC='\033[0m'
info()  { echo -e "${BLUE}[INFO]${NC} $1"; }
ok()    { echo -e "${GREEN}[OK]${NC} $1"; }
error() { echo -e "${RED}[ERROR]${NC} $1"; exit 1; }

# ── Step 1: NSG ──
info "Creating NSG with security rules..."
az network nsg create -g "$RESOURCE_GROUP" -n "$NSG_NAME" --location "$LOCATION" -o none

# SSH
az network nsg rule create -g "$RESOURCE_GROUP" --nsg-name "$NSG_NAME" \
    -n Allow-SSH --priority 100 --access Allow --protocol Tcp \
    --direction Inbound --source-address-prefixes "$MY_IP" \
    --destination-port-ranges 22 -o none

# WildFly HTTP (8080)
az network nsg rule create -g "$RESOURCE_GROUP" --nsg-name "$NSG_NAME" \
    -n Allow-WildFly --priority 110 --access Allow --protocol Tcp \
    --direction Inbound --source-address-prefixes "$MY_IP" \
    --destination-port-ranges 8080 -o none

# WildFly Management (9990)
az network nsg rule create -g "$RESOURCE_GROUP" --nsg-name "$NSG_NAME" \
    -n Allow-WildFly-Mgmt --priority 120 --access Allow --protocol Tcp \
    --direction Inbound --source-address-prefixes "$MY_IP" \
    --destination-port-ranges 9990 -o none

# OTel Collector Health (13133)
az network nsg rule create -g "$RESOURCE_GROUP" --nsg-name "$NSG_NAME" \
    -n Allow-OTel-Health --priority 130 --access Allow --protocol Tcp \
    --direction Inbound --source-address-prefixes "$MY_IP" \
    --destination-port-ranges 13133 -o none

ok "NSG created with rules for SSH, WildFly (8080/9990), OTel (13133)"

# ── Step 2: Networking ──
info "Creating VNet, PIP, NIC..."
az network vnet create -g "$RESOURCE_GROUP" -n "$VNET_NAME" \
    --address-prefix 10.1.0.0/16 --subnet-name default --subnet-prefix 10.1.0.0/24 \
    --location "$LOCATION" -o none

az network public-ip create -g "$RESOURCE_GROUP" -n "$PIP_NAME" \
    --sku Standard --allocation-method Static --location "$LOCATION" -o none

az network nic create -g "$RESOURCE_GROUP" -n "$NIC_NAME" \
    --vnet-name "$VNET_NAME" --subnet default \
    --network-security-group "$NSG_NAME" --public-ip-address "$PIP_NAME" -o none

PUBLIC_IP=$(az network public-ip show -g "$RESOURCE_GROUP" -n "$PIP_NAME" --query ipAddress -o tsv)
ok "Networking ready. Public IP: $PUBLIC_IP"

# ── Step 3: Create VM ──
info "Creating VM $VM_NAME ($VM_SIZE)..."
az vm create -g "$RESOURCE_GROUP" -n "$VM_NAME" \
    --nics "$NIC_NAME" --image "$VM_IMAGE" --size "$VM_SIZE" \
    --admin-username "$ADMIN_USER" --ssh-key-values "$SSH_KEY" \
    --os-disk-size-gb 30 -o none

az vm auto-shutdown -g "$RESOURCE_GROUP" -n "$VM_NAME" --time 2300 -o none
ok "VM created with auto-shutdown at 23:00 UTC"

# ── Step 4: Install Java, Maven, OTel Collector ──
info "Installing Java 17, Maven, and Splunk OTel Collector on VM..."
az vm run-command invoke -g "$RESOURCE_GROUP" -n "$VM_NAME" \
    --command-id RunShellScript --scripts "
# Java 17 + Maven
apt-get update -qq
apt-get install -y -qq openjdk-17-jdk maven git curl

# Splunk OpenTelemetry Collector
curl -sSL https://dl.signalfx.com/splunk-otel-collector.sh > /tmp/splunk-otel-collector.sh
sh /tmp/splunk-otel-collector.sh --realm $SPLUNK_REALM -- $SPLUNK_ACCESS_TOKEN

# Verify
java -version
mvn --version
systemctl status splunk-otel-collector --no-pager || true
echo INSTALL_DONE
" -o json | tee /tmp/wildfly-install.json

ok "Java 17, Maven, OTel Collector installed"

# ── Step 5: Copy project and build ──
info "Copying project files to VM..."
scp -o StrictHostKeyChecking=no -r \
    "$(dirname "$0")" \
    "$ADMIN_USER@$PUBLIC_IP:~/wildfly-per-deployment-instrumentation"

info "Building WAR files..."
ssh -o StrictHostKeyChecking=no "$ADMIN_USER@$PUBLIC_IP" bash -s <<'BUILD'
cd ~/wildfly-per-deployment-instrumentation/java-application-server
chmod +x build.sh
./build.sh
echo "BUILD DONE"
BUILD

ok "WARs built and deployed to WildFly"

# ── Step 6: Configure OTel Collector for Splunk O11y ──
info "Configuring OTel Collector..."
scp -o StrictHostKeyChecking=no \
    "$(dirname "$0")/agent_config_splunk_o11y.yaml" \
    "$ADMIN_USER@$PUBLIC_IP:~/agent_config.yaml"

ssh -o StrictHostKeyChecking=no "$ADMIN_USER@$PUBLIC_IP" bash -s <<OTEL_CONFIG
sudo cp ~/agent_config.yaml /etc/otel/collector/agent_config.yaml
sudo tee /etc/otel/collector/splunk-otel-collector.conf > /dev/null <<EOF
SPLUNK_ACCESS_TOKEN=$SPLUNK_ACCESS_TOKEN
SPLUNK_REALM=$SPLUNK_REALM
SPLUNK_CONFIG=/etc/otel/collector/agent_config.yaml
EOF
sudo systemctl restart splunk-otel-collector
sleep 5
sudo systemctl status splunk-otel-collector --no-pager
OTEL_CONFIG

ok "OTel Collector configured for Splunk O11y (eu2)"

# ── Step 7: Start WildFly ──
info "Starting WildFly..."
ssh -o StrictHostKeyChecking=no "$ADMIN_USER@$PUBLIC_IP" bash -s <<'START_WILDFLY'
cd ~/wildfly-per-deployment-instrumentation/java-application-server/wildfly-39.0.1.Final

# Bind to 0.0.0.0 so it's accessible externally
nohup bin/standalone.sh -b 0.0.0.0 -bmanagement 0.0.0.0 > /tmp/wildfly.log 2>&1 &
echo "WildFly PID: $!"

# Wait for startup
for i in $(seq 1 30); do
    if curl -s http://localhost:8080 > /dev/null 2>&1; then
        echo "WildFly is ready!"
        break
    fi
    sleep 5
done
START_WILDFLY

ok "WildFly started"

# ── Step 8: Verify ──
info "Verifying deployment..."
echo ""
echo "  WildFly:    http://$PUBLIC_IP:8080"
echo "  App1 test:  http://$PUBLIC_IP:8080/app1/test"
echo "  App1->App2: http://$PUBLIC_IP:8080/app1/otherservice"
echo "  App2:       http://$PUBLIC_IP:8080/app2/value"
echo "  Metrics:    http://$PUBLIC_IP:9990/metrics"
echo "  OTel:       http://$PUBLIC_IP:13133"
echo ""
echo "  Splunk O11y: https://app.eu2.signalfx.com"
echo ""

curl -s "http://$PUBLIC_IP:8080/app1/otherservice" && echo ""
ok "Deployment complete! Check Splunk O11y APM for traces."
