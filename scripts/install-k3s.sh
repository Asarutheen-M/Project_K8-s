#!/usr/bin/env bash
set -euo pipefail
curl -sfL https://get.k3s.io | sh -
sudo install -d -m 0755 /home/ubuntu/.kube
sudo cp /etc/rancher/k3s/k3s.yaml /home/ubuntu/.kube/config
sudo chown ubuntu:ubuntu /home/ubuntu/.kube/config
echo 'K3s installed. Log in as ubuntu and run: kubectl get nodes'
