# Spring Boot + Jenkins + Docker + K3s + Prometheus/Grafana

A classroom-ready end-to-end CI/CD demonstration. It builds a small Spring Boot REST API, creates a Docker image, pushes it to Docker Hub, deploys two replicas to K3s, and exposes Prometheus metrics for monitoring.

> Training lab only. A single EC2 instance running Jenkins, K3s and monitoring is not production high availability. Two Kubernetes replicas on one node do not provide node-level fault tolerance.

## Architecture

```text
Developer --git push--> GitHub repository
                           |
                     webhook / Poll SCM
                           v
                    Jenkins on EC2
                 checkout -> Maven test
                   -> Docker build
                   -> Docker push
                           |
                           v
                       Docker Hub
                           |
                     K3s pulls image
                           v
                 Kubernetes on same EC2
                 Deployment: 2 replicas
                           |
                  NodePort Service :30080
                           |
                    Student browser

Monitoring namespace: Prometheus + Grafana
Spring Boot metrics: /actuator/prometheus
```

## Repository structure

```text
.
├── src/                         # Spring Boot source and test
├── k8s/                         # Namespace, Deployment, Service
├── monitoring/                  # Prometheus Helm values
├── scripts/                     # K3s and monitoring installers
├── Dockerfile
├── Jenkinsfile
└── pom.xml
```

## Prerequisites

- Ubuntu EC2 instance. For a combined teaching lab, 8 GiB RAM is a practical starting point; more is better.
- Java 17 and Maven for local build (Jenkins agent must also have Java 17 and Maven).
- Docker Engine and Jenkins installed.
- K3s and kubectl installed on the EC2 host.
- Helm 3 installed for the monitoring stack.
- A Docker Hub account and a public repository named `springboot-k8s-demo`.

AWS Free Tier eligibility and charges depend on account age, region, instance type, storage and current offer. Monitor costs; do not assume this entire stack is free.

## 1. Create your Docker Hub repository

Create a public repository named `springboot-k8s-demo` in Docker Hub.

In Jenkins, create a credential:
- Kind: Username with password
- ID: `dockerhub-creds`
- Username: your Docker Hub username
- Password: Docker Hub access token

## 2. Configure the Jenkinsfile

Edit `Jenkinsfile` and replace `DOCKERHUB_USERNAME` in the `IMAGE_NAME` environment variable with your Docker Hub username, for example:

```groovy
IMAGE_NAME = 'mydockeruser/springboot-k8s-demo'
```

The Jenkins agent needs:
- `java -version` showing Java 17
- `mvn -version`
- `docker --version`
- `kubectl get nodes` working as the Jenkins user

Do not expose Docker Hub passwords in the Jenkinsfile or Git repository.

### Jenkins-to-K3s access

Configure kubeconfig for the Jenkins user using a least-privilege Kubernetes service account/RBAC setup appropriate for your lab. For a disposable single-user classroom lab, an administrator may temporarily provide a kubeconfig, but this grants broad cluster access. Protect it as a Jenkins secret file credential and do not commit it to GitHub.

## 3. Clone and test on EC2

```bash
git clone https://github.com/YOUR_GITHUB_USERNAME/springboot-k8s-cicd-demo.git
cd springboot-k8s-cicd-demo
mvn clean verify
```

Run locally:

```bash
java -jar target/springboot-k8s-demo.jar
```

In another terminal:

```bash
curl http://localhost:8080/
curl http://localhost:8080/api/hello
curl http://localhost:8080/actuator/health
curl http://localhost:8080/actuator/prometheus
```

Stop the local app before using the Kubernetes NodePort demonstration if needed.

## 4. Install K3s (if not already installed)

```bash
chmod +x scripts/install-k3s.sh
./scripts/install-k3s.sh
```

After installation:

```bash
kubectl get nodes
kubectl get pods -A
```

The script configures kubeconfig for the default Ubuntu account. If your EC2 login user differs, adjust the username and home directory in the script.

## 5. Install Prometheus and Grafana

Install Helm 3 first, then:

```bash
chmod +x scripts/install-monitoring.sh
./scripts/install-monitoring.sh
```

Check:

```bash
kubectl get pods -n monitoring
kubectl get svc -n monitoring
```

## 6. Run the pipeline

1. Push this repository to GitHub.
2. Create a Jenkins Pipeline job.
3. Select Pipeline script from SCM.
4. SCM: Git; enter your repository URL; branch: `*/main`; script path: `Jenkinsfile`.
5. Add the Jenkins credential `dockerhub-creds`.
6. Edit `IMAGE_NAME` in the Jenkinsfile to your Docker Hub username.
7. Ensure the Jenkins agent can run Docker and kubectl.
8. Build the job.

The pipeline builds/tests, creates and pushes the versioned image, applies the Kubernetes manifests and waits for rollout.

## 7. Verify deployment

```bash
kubectl get all -n demo
kubectl get pods -n demo -o wide
kubectl rollout status deployment/springboot-app -n demo
```

Open:

```text
http://EC2_PUBLIC_IP:30080/
http://EC2_PUBLIC_IP:30080/api/hello
http://EC2_PUBLIC_IP:30080/actuator/health
```

Allow inbound TCP 30080 in the EC2 security group only from your own/student public IP ranges. Do not expose Jenkins port 8080 or Grafana publicly without authentication and network restrictions.

## 8. Verify self-healing

```bash
kubectl get pods -n demo
kubectl delete pod -n demo -l app=springboot-app
kubectl get pods -n demo -w
```

Explain that the Deployment controller creates replacement Pods to maintain the desired replica count. Both replicas are on the same EC2 node in this lab.

## 9. View Grafana securely

Use an SSH tunnel from your laptop:

```bash
ssh -i YOUR_KEY.pem -L 3000:127.0.0.1:3000 ubuntu@EC2_PUBLIC_IP
```

On EC2, run:

```bash
kubectl port-forward -n monitoring svc/monitoring-grafana 3000:80 --address 127.0.0.1
```

Open `http://localhost:3000`. Retrieve the initial admin password from the chart secret:

```bash
kubectl get secret -n monitoring monitoring-grafana   -o jsonpath='{.data.admin-password}' | base64 -d; echo
```

Default username is usually `admin`. Change the password after first login.

## 10. Optional: register the Spring Boot ServiceMonitor

The included `ServiceMonitor` requires Prometheus Operator (installed by kube-prometheus-stack) and a matching release label. Apply it after the app is deployed:

```bash
kubectl apply -f k8s/servicemonitor.yaml
```

If Prometheus does not discover it, inspect the chart's ServiceMonitor selector and adjust `metadata.labels.release` to match your Helm release configuration.

## 11. Demonstrate a code change and redeploy

Edit the response text in `HelloController.java`, then:

```bash
git add .
git commit -m "Update demo API response"
git push origin main
```

Trigger the Jenkins job (or configure a GitHub webhook / Poll SCM). Confirm the new image tag and rollout:

```bash
kubectl describe deployment springboot-app -n demo
kubectl get pods -n demo
curl http://EC2_PUBLIC_IP:30080/api/hello
```

## Troubleshooting

| Symptom | Checks |
|---|---|
| `mvn: command not found` | Install Maven or configure Maven tool in Jenkins |
| Docker permission denied | Verify Jenkins user Docker access and restart Jenkins session |
| Docker Hub denied | Check `dockerhub-creds`, username and access token |
| `ImagePullBackOff` | Check image name, tag, repository visibility and pull secret if private |
| `kubectl` permission denied | Check Jenkins user's kubeconfig and RBAC |
| NodePort not reachable | Check Service, Pod readiness, EC2 security group TCP 30080 and host firewall |
| Pods pending / OOMKilled | Check available RAM/CPU and resource requests/limits |
| ServiceMonitor not found | Confirm Prometheus Operator CRDs and selector labels |

## Cleanup

```bash
kubectl delete namespace demo
helm uninstall monitoring -n monitoring
```

If this EC2 instance is dedicated to the lab and you no longer need K3s, uninstall it using the K3s uninstall script provided by K3s. Stop or terminate EC2 when finished to avoid ongoing charges.

## Learning outcomes

Students should be able to explain and demonstrate Git-based source control, Jenkins CI/CD, Maven build and test, Docker image lifecycle, Kubernetes Deployments and Services, health probes, self-healing, Prometheus metrics and Grafana dashboards.
