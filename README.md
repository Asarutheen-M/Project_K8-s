# Spring Boot + Jenkins + Docker + Kubernetes (K8s) + Prometheus/Grafana

A classroom-ready end-to-end CI/CD project. It builds a Spring Boot REST API, creates a Docker image, pushes it to Docker Hub, deploys two replicas to a Kubernetes cluster, and monitors application metrics using Prometheus and Grafana.

> **Training lab:** A single-node Kubernetes cluster is suitable for learning. Two replicas on one node do not provide node-level high availability. For production, use a multi-node cluster with appropriate security and availability configurations.

## Architecture

```text
Developer
   |
   | git push
   v
GitHub Repository
   |
   | Webhook / Poll SCM
   v
Jenkins on AWS EC2
   |
   | 1. Checkout source code
   | 2. Maven build and test
   | 3. Docker image build
   | 4. Docker image push
   v
Docker Hub
   |
   | Kubernetes pulls image
   v
Kubernetes Cluster on AWS EC2
   |
   | Deployment
   |    ├── Spring Boot Pod 1
   |    └── Spring Boot Pod 2
   |
   v
NodePort Service :30080
   |
   v
Student Browser

Monitoring:
Prometheus + Grafana
Spring Boot metrics: /actuator/prometheus
```

## Repository structure

```text
.
├── src/                         # Spring Boot source and tests
├── k8s/                         # Kubernetes YAML manifests
│   ├── namespace.yaml
│   ├── deployment.yaml
│   ├── service.yaml
│   └── servicemonitor.yaml
├── monitoring/                  # Prometheus Helm values
├── scripts/                     # Setup and monitoring scripts
├── Dockerfile
├── Jenkinsfile
└── pom.xml
```

## Prerequisites

- Ubuntu AWS EC2 instance or suitable Kubernetes worker/control-plane infrastructure.
- A working Kubernetes cluster.
- `kubectl` configured to access the cluster.
- Java 17 and Maven.
- Docker Engine.
- Jenkins.
- Helm 3 for installing the monitoring stack.
- Docker Hub account and a public repository named `springboot-k8s-demo`.

For a combined classroom lab, 8 GiB RAM is a practical starting point; more is recommended when running Jenkins, Kubernetes and monitoring together.

AWS charges depend on your instance, storage, region and account eligibility. Monitor costs.

## 1. Create Docker Hub repository

Create a public Docker Hub repository:

```text
springboot-k8s-demo
```

In Jenkins, create a credential:

- Kind: Username with password
- ID: `dockerhub-creds`
- Username: Your Docker Hub username
- Password: Docker Hub access token

## 2. Configure Jenkinsfile

Edit `Jenkinsfile` and replace the placeholder with your Docker Hub username:

```groovy
IMAGE_NAME = 'mydockeruser/springboot-k8s-demo'
```

The Jenkins agent must have:

```bash
java -version
mvn -version
docker --version
kubectl version --client
kubectl get nodes
```

Do not store Docker Hub passwords in your GitHub repository.

### Jenkins-to-Kubernetes access

Configure Kubernetes access for the Jenkins user or agent.

Recommended approach:

- Create a Kubernetes service account.
- Configure appropriate RBAC permissions.
- Store its kubeconfig securely in Jenkins credentials.
- Make the kubeconfig available to the pipeline.
- Never commit kubeconfig files or cluster credentials to GitHub.

For a classroom lab, an administrator kubeconfig may be used temporarily, but it provides broad cluster permissions and should not be used as a production solution.

## 3. Clone and test the application

```bash
git clone https://github.com/YOUR_GITHUB_USERNAME/springboot-k8s-cicd-demo.git

cd springboot-k8s-cicd-demo

mvn clean verify
```

Run locally:

```bash
java -jar target/springboot-k8s-demo.jar
```

Test the application:

```bash
curl http://localhost:8080/
curl http://localhost:8080/api/hello
curl http://localhost:8080/actuator/health
curl http://localhost:8080/actuator/prometheus
```

## 4. Verify Kubernetes cluster

Make sure your Kubernetes cluster is already installed and configured.

```bash
kubectl cluster-info
kubectl get nodes
kubectl get namespaces
kubectl get pods -A
```

All required nodes should be in the `Ready` state.

**Important:** This project does not install a Kubernetes distribution. You must provision your Kubernetes cluster separately, using your chosen setup such as kubeadm or a managed Kubernetes service.

## 5. Install Prometheus and Grafana

Make sure Helm 3 is installed.

Run:

```bash
kubectl create namespace monitoring

helm repo add prometheus-community https://prometheus-community.github.io/helm-charts

helm repo update
```

Install the monitoring stack:

```bash
helm upgrade --install monitoring prometheus-community/kube-prometheus-stack \
  --namespace monitoring \
  -f monitoring/prometheus-values.yaml
```

Verify:

```bash
kubectl get pods -n monitoring
kubectl get svc -n monitoring
```

## 6. Run Jenkins CI/CD pipeline

1. Push the project to GitHub.
2. Create a Jenkins Pipeline job.
3. Select **Pipeline script from SCM**.
4. Select Git as SCM.
5. Enter your GitHub repository URL.
6. Set branch to `*/main`.
7. Set script path to `Jenkinsfile`.
8. Configure the Jenkins credential `dockerhub-creds`.
9. Update the Docker Hub username in the Jenkinsfile.
10. Ensure Jenkins can access Docker and Kubernetes.
11. Run the Jenkins job.

The pipeline performs:

```text
GitHub Checkout
       |
       v
Maven Build and Test
       |
       v
Docker Image Build
       |
       v
Docker Hub Push
       |
       v
Kubernetes Deployment
       |
       v
Application Running
```

## 7. Verify Kubernetes deployment

```bash
kubectl get namespaces

kubectl get all -n demo

kubectl get pods -n demo -o wide

kubectl rollout status deployment/springboot-app -n demo
```

Access the application:

```text
http://EC2_PUBLIC_IP:30080/
http://EC2_PUBLIC_IP:30080/api/hello
http://EC2_PUBLIC_IP:30080/actuator/health
```

Allow inbound TCP port `30080` in the EC2 security group only from your permitted student or administrator IP ranges.

Do not expose Jenkins or Grafana publicly without appropriate authentication and network restrictions.

## 8. Demonstrate Kubernetes self-healing

Check the Pods:

```bash
kubectl get pods -n demo
```

Delete one Pod:

```bash
kubectl delete pod -n demo -l app=springboot-app
```

Watch Kubernetes recreate the Pod:

```bash
kubectl get pods -n demo -w
```

Explain to students:

- Deployment maintains the desired replica count.
- If a Pod fails or is deleted, Kubernetes creates a replacement.
- The Service provides a stable endpoint for accessing the application.
- The readiness and liveness probes help Kubernetes monitor application health.

## 9. Access Grafana securely

Create an SSH tunnel from your laptop:

```bash
ssh -i YOUR_KEY.pem -L 3000:127.0.0.1:3000 ubuntu@EC2_PUBLIC_IP
```

On the machine where you run `kubectl`, execute:

```bash
kubectl port-forward -n monitoring svc/monitoring-grafana 3000:80 --address 127.0.0.1
```

Open:

```text
http://localhost:3000
```

Get the Grafana admin password:

```bash
kubectl get secret -n monitoring monitoring-grafana \
  -o jsonpath='{.data.admin-password}' | base64 -d; echo
```

The default username is usually:

```text
admin
```

Change the password after your first login.

## 10. Configure Spring Boot monitoring

The project exposes Prometheus metrics through:

```text
/actuator/prometheus
```

The Kubernetes ServiceMonitor manifest is located at:

```text
k8s/servicemonitor.yaml
```

Apply it:

```bash
kubectl apply -f k8s/servicemonitor.yaml
```

This requires Prometheus Operator, which is included in the kube-prometheus-stack Helm chart.

If Prometheus does not discover the ServiceMonitor, check its labels and the Prometheus ServiceMonitor selector configuration.

## 11. Demonstrate code change and automatic deployment

Edit:

```text
src/main/java/com/training/demo/HelloController.java
```

Change the application response.

Push the changes:

```bash
git add .

git commit -m "Update Spring Boot application"

git push origin main
```

Trigger Jenkins using a GitHub webhook or Poll SCM.

Verify:

```bash
kubectl describe deployment springboot-app -n demo

kubectl get pods -n demo

curl http://EC2_PUBLIC_IP:30080/api/hello
```

## Troubleshooting

| Problem | What to check |
|---|---|
| Maven command not found | Install Maven or configure it in Jenkins |
| Docker permission denied | Check Jenkins user Docker permissions |
| Docker Hub authentication failed | Check Jenkins credentials and access token |
| ImagePullBackOff | Check Docker image name, tag and repository visibility |
| kubectl permission denied | Check kubeconfig and Kubernetes RBAC |
| NodePort not reachable | Check Service, Pod readiness, security group and firewall |
| Pods Pending | Check available cluster CPU and memory |
| Pods OOMKilled | Review memory requests and limits |
| ServiceMonitor not discovered | Check Prometheus Operator and selector labels |

## Cleanup

Delete the application:

```bash
kubectl delete namespace demo
```

Remove the monitoring stack:

```bash
helm uninstall monitoring -n monitoring
```

Delete the monitoring namespace if it is no longer required:

```bash
kubectl delete namespace monitoring
```

Stop or terminate unused AWS resources to avoid ongoing charges.

**Final project:** Deploy a Spring Boot application on Kubernetes using a Jenkins CI/CD pipeline and monitor it with Prometheus and Grafana.
